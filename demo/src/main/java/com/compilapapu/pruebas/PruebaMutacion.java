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

/**
 * Prueba de mutación de la recuperación de errores.
 *
 * Toma programas válidos y, para cada token, genera versiones con UN solo error:
 *   - borrar el token,
 *   - quitarle la última letra (solo palabras de 3 o más letras: "cuadrada" → "cuadrad"),
 *   - duplicarlo.
 * Compila cada versión (léxico + sintáctico) y cuenta cuántos mensajes de error salen.
 * Algunas versiones siguen siendo programas válidos (borrar ":4" deja una nota que hereda la
 * duración anterior; "vueltas" → "vuelta" es otro nombre de variable): esas no tienen error
 * que detectar y se cuentan aparte. En las demás lo ideal es 1 mensaje: más de uno son
 * errores en cascada.
 *
 * Uso (desde la raíz del repositorio):
 *   java -cp demo/target/classes com.compilapapu.pruebas.PruebaMutacion [-v] [archivos.ritmo...]
 * Sin archivos usa los tres programas válidos de ejemplos/ y proyectos/.
 * Con -v imprime cada versión que dio 2 o más mensajes, con sus errores.
 */
public final class PruebaMutacion {

    private static final List<String> PROGRAMAS = List.of(
            "proyectos/bosque_encantado.ritmo",
            "ejemplos/notas_con_letra.ritmo",
            "ejemplos/todas_las_construcciones.ritmo");

    private record Mutacion(String descripcion, String texto) { }

    public static void main(String[] args) throws Exception {
        boolean detalle = false;
        List<String> archivos = new ArrayList<>();
        for (String a : args) {
            if (a.equals("-v")) detalle = true;
            else archivos.add(a);
        }
        if (archivos.isEmpty()) archivos.addAll(PROGRAMAS);

        int total = 0, validas = 0, conError = 0, mensajes = 0, dosOMas = 0, tresOMas = 0, excepciones = 0;
        for (String ruta : archivos) {
            String fuente = Files.readString(Path.of(ruta)).replace("\r\n", "\n");
            if (contar(fuente, null) != 0) {
                System.out.println("AVISO: " + ruta + " ya tiene errores; se omite (debe ser un programa válido).");
                continue;
            }
            for (Mutacion m : mutaciones(fuente)) {
                total++;
                List<ErrorCompilacion> errores = new ArrayList<>();
                int n;
                try {
                    n = contar(m.texto(), errores);
                } catch (RuntimeException ex) {
                    excepciones++;
                    System.out.println("EXCEPCIÓN en " + ruta + ", " + m.descripcion() + ": " + ex);
                    continue;
                }
                if (n == 0) {          // sigue siendo un programa válido: no hay error que detectar
                    validas++;
                    continue;
                }
                conError++;
                mensajes += n;
                if (n >= 2) dosOMas++;
                if (n >= 3) tresOMas++;
                if (detalle && n >= 2) {
                    System.out.println(n + " mensajes  " + Path.of(ruta).getFileName() + "  " + m.descripcion());
                    for (ErrorCompilacion e : errores) System.out.println("      " + e);
                }
            }
        }

        System.out.println();
        System.out.println("=== Resultado de la prueba de mutación");
        System.out.println("Programas:                         " + archivos.size());
        System.out.println("Mutaciones generadas:              " + total);
        System.out.println("  siguen siendo programas válidos: " + validas);
        System.out.println("  con un error:                    " + conError);
        System.out.printf("Mensajes por error (promedio):     %.2f%n", conError == 0 ? 0.0 : (double) mensajes / conError);
        System.out.println("Con 2 o más mensajes:              " + dosOMas);
        System.out.println("Con 3 o más mensajes:              " + tresOMas);
        System.out.println("Excepciones:                       " + excepciones);
    }

    /** Las versiones con un solo error de un programa: borrar, recortar o duplicar cada token. */
    private static List<Mutacion> mutaciones(String fuente) {
        List<Integer> inicioLinea = new ArrayList<>();
        inicioLinea.add(0);
        for (int i = 0; i < fuente.length(); i++) if (fuente.charAt(i) == '\n') inicioLinea.add(i + 1);

        List<Mutacion> salida = new ArrayList<>();
        for (Token t : new AnalizadorLexico(fuente).analizar().getTokens()) {
            if (t.tipo() == TipoToken.COMENTARIO) continue;
            String lex = t.lexema();
            int inicio = inicioLinea.get(t.linea() - 1) + t.columna() - 1;
            int fin = inicio + lex.length();
            String donde = "línea " + t.linea() + ": ";
            salida.add(new Mutacion(donde + "borrar '" + lex + "'", fuente.substring(0, inicio) + fuente.substring(fin)));
            if (lex.length() >= 3 && lex.chars().allMatch(Character::isLetter)) {
                salida.add(new Mutacion(donde + "'" + lex + "' → '" + lex.substring(0, lex.length() - 1) + "'",
                        fuente.substring(0, fin - 1) + fuente.substring(fin)));
            }
            salida.add(new Mutacion(donde + "duplicar '" + lex + "'", fuente.substring(0, fin) + " " + lex + fuente.substring(fin)));
        }
        return salida;
    }

    /** Compila el texto y devuelve cuántos errores (sin advertencias) reportan el léxico y el sintáctico. */
    private static int contar(String texto, List<ErrorCompilacion> salida) {
        AnalizadorLexico lexico = new AnalizadorLexico(texto).analizar();
        AnalizadorSintactico sintactico = new AnalizadorSintactico(lexico.getTokens(), lexico.getErrores());
        sintactico.analizar();
        List<ErrorCompilacion> errores = new ArrayList<>();
        for (ErrorCompilacion e : lexico.getErrores()) if (!e.advertencia()) errores.add(e);
        for (ErrorCompilacion e : sintactico.getErrores()) if (!e.advertencia()) errores.add(e);
        if (salida != null) salida.addAll(errores);
        return errores.size();
    }
}
