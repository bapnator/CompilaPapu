package com.compilapapu.pruebas;

import com.compilapapu.errores.ErrorCompilacion;
import com.compilapapu.lexico.AnalizadorLexico;
import com.compilapapu.lexico.TipoToken;
import com.compilapapu.lexico.Token;
import com.compilapapu.sintactico.AnalizadorSintactico;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Prueba de mutación de la recuperación de errores.
 *
 * Toma programas válidos y genera versiones con UN solo cambio. Hay dos tipos de cambio:
 *
 *  - por token (el de siempre): borrar el token, quitarle la última letra (solo palabras de 3
 *    o más letras: "cuadrada" → "cuadrad") o duplicarlo;
 *  - por carácter (--letras), como lo haría alguien que quiere "tronar" el compilador: quitar
 *    una letra al inicio, en medio o al final de cada token; voltear dos letras seguidas; y meter
 *    un carácter ("a", "x", "1", "@", ";", ".", "_", "#", "-", "=" o un espacio) al inicio, en
 *    medio o al final. En los textos solo se quita la comilla de apertura o la de cierre.
 *
 * Compila cada versión (léxico + sintáctico) y revisa:
 *  - que no truene (ninguna excepción ni ciclo infinito: cada compilación tiene 5 s);
 *  - que salga UN solo mensaje de error (más de uno son errores en cascada);
 *  - que el error salga en la línea del cambio (o en la de junto), no en otra parte del archivo.
 *
 * Algunas versiones siguen siendo programas válidos (borrar ":4" deja una nota que hereda la
 * duración; "vueltas" → "vuelta" es otro nombre): esas no tienen error que detectar y se cuentan
 * aparte, con cuántas de ellas reciben al menos una advertencia ("fase" sin declarar, parecida a "fse").
 *
 * Uso (desde la raíz del repositorio):
 *   java -cp demo/target/classes com.compilapapu.pruebas.PruebaMutacion [--letras] [-v] [archivos.ritmo...]
 * Sin archivos usa los cuatro programas válidos de ejemplos/ y proyectos/.
 * Con -v imprime cada versión que dio 2 o más mensajes o un error en otra línea, con sus errores.
 */
public final class PruebaMutacion {

    private static final List<String> PROGRAMAS = List.of(
            "proyectos/bosque_encantado.ritmo",
            "ejemplos/notas_con_letra.ritmo",
            "ejemplos/todas_las_construcciones.ritmo",
            "ejemplos/jefe_final.ritmo");

    /** Caracteres que se meten en la prueba por carácter. */
    private static final String INSERTAR = "ax1@;._#-= ";

    private record Mutacion(int linea, String descripcion, String texto) { }

    private record Resultado(List<ErrorCompilacion> errores, List<ErrorCompilacion> advertencias) { }

    public static void main(String[] args) throws Exception {
        boolean detalle = false, letras = false;
        List<String> archivos = new ArrayList<>();
        for (String a : args) {
            if (a.equals("-v")) detalle = true;
            else if (a.equals("--letras")) letras = true;
            else archivos.add(a);
        }
        if (archivos.isEmpty()) archivos.addAll(PROGRAMAS);

        ExecutorService hilo = nuevoHilo();
        int total = 0, validas = 0, validasConAviso = 0, conError = 0, mensajes = 0, dosOMas = 0, tresOMas = 0;
        int otraLinea = 0, conSugerencia = 0, excepciones = 0;
        for (String ruta : archivos) {
            String fuente = Files.readString(Path.of(ruta)).replace("\r\n", "\n");
            if (!compilar(fuente).errores().isEmpty()) {
                System.out.println("AVISO: " + ruta + " ya tiene errores; se omite (debe ser un programa válido).");
                continue;
            }
            for (Mutacion m : letras ? mutacionesPorCaracter(fuente) : mutacionesPorToken(fuente)) {
                total++;
                Resultado r;
                try {
                    r = hilo.submit(() -> compilar(m.texto())).get(5, TimeUnit.SECONDS);
                } catch (TimeoutException ex) {
                    excepciones++;
                    System.out.println("CICLO INFINITO en " + ruta + ", " + m.descripcion());
                    hilo.shutdownNow();
                    hilo = nuevoHilo();
                    continue;
                } catch (Exception ex) {
                    excepciones++;
                    System.out.println("EXCEPCIÓN en " + ruta + ", " + m.descripcion() + ": " + ex.getCause());
                    continue;
                }
                int n = r.errores().size();
                if (n == 0) {          // sigue siendo un programa válido: no hay error que detectar
                    validas++;
                    if (!r.advertencias().isEmpty()) validasConAviso++;
                    continue;
                }
                conError++;
                mensajes += n;
                if (n >= 2) dosOMas++;
                if (n >= 3) tresOMas++;
                boolean lejos = r.errores().stream().noneMatch(e -> Math.abs(e.linea() - m.linea()) <= 1);
                if (lejos) otraLinea++;
                if (r.errores().stream().anyMatch(e -> e.mensaje().contains("quisiste"))) conSugerencia++;
                if (detalle && (n >= 2 || lejos)) {
                    System.out.println(n + " mensaje(s)  " + Path.of(ruta).getFileName() + "  " + m.descripcion());
                    for (ErrorCompilacion e : r.errores()) System.out.println("      " + e);
                }
            }
        }
        hilo.shutdownNow();

        System.out.println();
        System.out.println("=== Resultado de la prueba de mutación " + (letras ? "por carácter" : "por token"));
        System.out.println("Programas:                         " + archivos.size());
        System.out.println("Mutaciones generadas:              " + total);
        System.out.println("  siguen siendo programas válidos: " + validas + " (con advertencia: " + validasConAviso + ")");
        System.out.println("  con un error:                    " + conError);
        System.out.printf("Mensajes por error (promedio):     %.2f%n", conError == 0 ? 0.0 : (double) mensajes / conError);
        System.out.println("Con 2 o más mensajes:              " + dosOMas);
        System.out.println("Con 3 o más mensajes:              " + tresOMas);
        System.out.println("Error lejos de la línea cambiada:  " + otraLinea);
        System.out.println("Con sugerencia (¿quisiste...?):    " + conSugerencia);
        System.out.println("Excepciones o ciclos infinitos:    " + excepciones);
    }

    /** Las versiones con un solo error de un programa: borrar, recortar o duplicar cada token. */
    private static List<Mutacion> mutacionesPorToken(String fuente) {
        List<Integer> inicioLinea = iniciosDeLinea(fuente);
        List<Mutacion> salida = new ArrayList<>();
        for (Token t : new AnalizadorLexico(fuente).analizar().getTokens()) {
            if (t.tipo() == TipoToken.COMENTARIO) continue;
            String lex = t.lexema();
            int inicio = inicioLinea.get(t.linea() - 1) + t.columna() - 1;
            int fin = inicio + lex.length();
            String donde = "línea " + t.linea() + ": ";
            salida.add(new Mutacion(t.linea(), donde + "borrar '" + lex + "'", fuente.substring(0, inicio) + fuente.substring(fin)));
            if (lex.length() >= 3 && lex.chars().allMatch(Character::isLetter)) {
                salida.add(new Mutacion(t.linea(), donde + "'" + lex + "' → '" + lex.substring(0, lex.length() - 1) + "'",
                        fuente.substring(0, fin - 1) + fuente.substring(fin)));
            }
            salida.add(new Mutacion(t.linea(), donde + "duplicar '" + lex + "'", fuente.substring(0, fin) + " " + lex + fuente.substring(fin)));
        }
        return salida;
    }

    /** Las versiones con un carácter quitado, volteado o agregado en cada token. */
    private static List<Mutacion> mutacionesPorCaracter(String fuente) {
        List<Integer> inicioLinea = iniciosDeLinea(fuente);
        List<Mutacion> salida = new ArrayList<>();
        for (Token t : new AnalizadorLexico(fuente).analizar().getTokens()) {
            if (t.tipo() == TipoToken.COMENTARIO) continue;
            String lex = t.lexema();
            int ini = inicioLinea.get(t.linea() - 1) + t.columna() - 1, n = lex.length();
            String donde = "línea " + t.linea() + ": ";
            if (t.tipo() == TipoToken.CADENA) {      // en un texto solo cuentan las comillas
                salida.add(new Mutacion(t.linea(), donde + "quitar la comilla de apertura de " + lex,
                        fuente.substring(0, ini) + fuente.substring(ini + 1)));
                salida.add(new Mutacion(t.linea(), donde + "quitar la comilla de cierre de " + lex,
                        fuente.substring(0, ini + n - 1) + fuente.substring(ini + n)));
                continue;
            }
            if (n >= 2) {
                int[] lugares = n >= 3 ? new int[]{0, n / 2, n - 1} : new int[]{0, n - 1};
                for (int p : lugares) {
                    salida.add(new Mutacion(t.linea(), donde + "quitar '" + lex.charAt(p) + "' de '" + lex + "'",
                            fuente.substring(0, ini + p) + fuente.substring(ini + p + 1)));
                }
                for (int p = 0; p + 1 < n; p++) {
                    if (lex.charAt(p) == lex.charAt(p + 1)) continue;
                    String s = lex.substring(0, p) + lex.charAt(p + 1) + lex.charAt(p) + lex.substring(p + 2);
                    salida.add(new Mutacion(t.linea(), donde + "'" + lex + "' → '" + s + "'",
                            fuente.substring(0, ini) + s + fuente.substring(ini + n)));
                }
            }
            for (int p : new int[]{0, n / 2, n}) {
                for (char c : INSERTAR.toCharArray()) {
                    String s = lex.substring(0, p) + c + lex.substring(p);
                    salida.add(new Mutacion(t.linea(), donde + "'" + lex + "' → '" + s + "'",
                            fuente.substring(0, ini) + s + fuente.substring(ini + n)));
                }
            }
        }
        return salida;
    }

    private static List<Integer> iniciosDeLinea(String fuente) {
        List<Integer> inicioLinea = new ArrayList<>();
        inicioLinea.add(0);
        for (int i = 0; i < fuente.length(); i++) if (fuente.charAt(i) == '\n') inicioLinea.add(i + 1);
        return inicioLinea;
    }

    /** Compila el texto (léxico + sintáctico) y separa los errores de las advertencias. */
    private static Resultado compilar(String texto) {
        AnalizadorLexico lexico = new AnalizadorLexico(texto).analizar();
        AnalizadorSintactico sintactico = new AnalizadorSintactico(lexico.getTokens(), lexico.getErrores());
        sintactico.analizar();
        List<ErrorCompilacion> errores = new ArrayList<>(), avisos = new ArrayList<>();
        for (List<ErrorCompilacion> lista : List.of(lexico.getErrores(), sintactico.getErrores())) {
            for (ErrorCompilacion e : lista) {
                // Las líneas de un bloque inválido por el error de su encabezado son parte de ese
                // error (se marcan a propósito, como en Java): no cuentan como errores en cascada
                if (e.deBloque()) continue;
                (e.advertencia() ? avisos : errores).add(e);
            }
        }
        return new Resultado(errores, avisos);
    }

    private static ExecutorService nuevoHilo() {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "prueba-mutacion");
            t.setDaemon(true);
            return t;
        });
    }
}
