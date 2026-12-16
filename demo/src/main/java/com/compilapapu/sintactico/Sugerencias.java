package com.compilapapu.sintactico;

import com.compilapapu.errores.ErrorCompilacion;
import com.compilapapu.lexico.AnalizadorLexico;
import com.compilapapu.lexico.TipoToken;
import com.compilapapu.lexico.Token;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Sugerencias "¿quisiste decir...?" para los errores sintácticos, y advertencias para nombres
 * que se parecen a una palabra del lenguaje.
 *
 * Casi siempre que a una palabra reservada le falta o le sobra una letra ("scala", "frse",
 * "repetr", "cuadrad"), el léxico la toma como un nombre (ID), que es válido; el error sale en
 * el sintáctico, y a veces en un token que no es el culpable ("scala = do mayor" → "se esperaba
 * un valor, pero se encontró 'do'"). Aquí se busca el culpable:
 *
 * 1. Candidatos: las palabras de la línea del error, hasta el lugar del error, de derecha a
 *    izquierda (y dos palabras separadas por un espacio que juntas forman una palabra del
 *    lenguaje: "repet icion").
 * 2. Para cada candidato, las palabras del lenguaje a distancia 1 (una letra de más, de menos,
 *    cambiada o dos letras volteadas; distancia de Damerau-Levenshtein).
 * 3. Verificación (estricta): se cambia el candidato por la palabra, se vuelve a analizar y la
 *    sugerencia solo se da si así desaparece el error de esa línea sin aparecer otro. Si no, no
 *    se sugiere nada: mejor ninguna sugerencia que una equivocada.
 *
 * Las advertencias son para programas que SÍ son válidos pero sospechosos: "falso" escrito
 * "faso" es un nombre de variable válido (no hay error), pero no se declaró en ningún lado y se
 * parece a una palabra del lenguaje. No impiden compilar.
 */
final class Sugerencias {

    /** Palabras que se pueden sugerir: reservadas, tónicas y funciones predefinidas. */
    private static final Set<String> VOCABULARIO = new LinkedHashSet<>();

    static {
        VOCABULARIO.addAll(AnalizadorLexico.palabrasReservadas());
        VOCABULARIO.addAll(List.of("do", "re", "mi", "fa", "sol", "la", "si"));
        VOCABULARIO.addAll(TablaSimbolos.FUNCIONES);
    }

    /** Cuántos errores reciben sugerencia y cuántos reanálisis se prueban por error (para no tardar). */
    private static final int MAX_ERRORES = 8, MAX_INTENTOS = 12;

    private Sugerencias() { }

    /** Devuelve los errores con su sugerencia agregada al mensaje (cuando se encontró una segura). */
    static List<ErrorCompilacion> sugerir(List<Token> entrada, List<ErrorCompilacion> erroresLexicos,
                                          List<ErrorCompilacion> errores) {
        List<ErrorCompilacion> resultado = new ArrayList<>(errores);
        int base = contarErrores(errores);
        Set<Integer> lineasConSugerencia = new HashSet<>();
        int revisados = 0;
        for (int k = 0; k < resultado.size() && revisados < MAX_ERRORES; k++) {
            ErrorCompilacion e = resultado.get(k);
            if (e.advertencia() || !lineasConSugerencia.add(e.linea())) continue;
            revisados++;
            Arreglo a = buscar(entrada, erroresLexicos, e, base);
            if (a == null) continue;
            if (a.culpable().columna() == e.columna()) {
                resultado.set(k, new ErrorCompilacion(e.fase(), e.linea(), e.columna(), e.mensaje() + " " + a.pregunta()));
            } else {
                // El error se notó más adelante ("scala = do mayor" → en 'do'), pero el culpable es
                // la palabra mal escrita: el error se marca en ella, con el mensaje original como detalle
                String original = Character.toLowerCase(e.mensaje().charAt(0)) + e.mensaje().substring(1);
                resultado.set(k, new ErrorCompilacion(e.fase(), e.linea(), a.culpable().columna(),
                        "'" + a.escrito() + "' no es una palabra del lenguaje " + a.pregunta() + "; por eso: " + original));
            }
        }
        return resultado;
    }

    /** La palabra mal escrita, cómo se escribió y la pregunta "(¿quisiste escribir ...?)". */
    private record Arreglo(Token culpable, String escrito, String pregunta) { }

    private static Arreglo buscar(List<Token> entrada, List<ErrorCompilacion> erroresLexicos, ErrorCompilacion e, int base) {
        // Palabras de la línea del error, hasta el error (y la que sigue), de la más cercana a la más lejana
        List<Integer> candidatos = new ArrayList<>();
        for (int i = 0; i < entrada.size(); i++) {
            Token t = entrada.get(i);
            if (t.linea() == e.linea() && esPalabra(t) && t.columna() <= e.columna() + 1) candidatos.add(0, i);
        }
        int intentos = 0;
        for (int i : candidatos) {
            Token t = entrada.get(i);
            // "repet icion": dos palabras separadas por un espacio que juntas son una del lenguaje
            if (i + 1 < entrada.size()) {
                Token u = entrada.get(i + 1);
                String junta = t.lexema() + u.lexema();
                if (u.linea() == t.linea() && u.columna() == t.columna() + t.lexema().length() + 1 && esPalabra(u)
                        && VOCABULARIO.contains(junta) && intentos++ < MAX_INTENTOS
                        && arregla(entrada, erroresLexicos, i, 2, junta, e, base)) {
                    return new Arreglo(t, t.lexema() + " " + u.lexema(), "(¿quisiste escribir '" + junta + "', sin el espacio?)");
                }
            }
            for (String w : VOCABULARIO) {
                if (w.equals(t.lexema()) || distancia(t.lexema(), w) != 1) continue;
                if (w.length() <= 2 && t.lexema().length() <= 1) continue; // "s" → "si", "y", "o"...: muy ambiguo
                if (intentos++ >= MAX_INTENTOS) return null;
                if (arregla(entrada, erroresLexicos, i, 1, w, e, base)) {
                    return new Arreglo(t, t.lexema(), "(¿quisiste escribir '" + w + "'?)");
                }
            }
        }
        return null;
    }

    /** ¿Cambiar los tokens [i, i+n) por la palabra w quita el error de esa línea sin crear otros? */
    private static boolean arregla(List<Token> entrada, List<ErrorCompilacion> erroresLexicos, int i, int n,
                                   String w, ErrorCompilacion e, int base) {
        List<Token> nuevos = new AnalizadorLexico(w).analizar().getTokens();
        if (nuevos.size() != 1) return false;
        Token t = entrada.get(i);
        List<Token> prueba = new ArrayList<>(entrada.subList(0, i));
        prueba.add(new Token(nuevos.get(0).tipo(), w, t.linea(), t.columna()));
        prueba.addAll(entrada.subList(i + n, entrada.size()));
        AnalizadorSintactico otro = new AnalizadorSintactico(prueba, erroresLexicos, false);
        otro.analizar();
        List<ErrorCompilacion> despues = otro.getErrores();
        if (contarErrores(despues) >= base) return false;
        for (ErrorCompilacion d : despues) if (!d.advertencia() && d.linea() == e.linea()) return false;
        return true;
    }

    // ================================================================== advertencias

    /**
     * Nombres usados que no se declararon y están a una letra de una palabra del lenguaje:
     * "si faso { }", "eco = invertr(motivo)". El programa es válido, pero seguro es un error de dedo.
     */
    static List<ErrorCompilacion> advertencias(List<Token> entrada) {
        // Declarados: "entero n", "frase coro" y los nombres de pista ("melodia piano {").
        // Una asignación ("tmpo = 140") no declara: así "tmpo" sí se revisa.
        Map<String, Token> declarados = new HashMap<>();
        for (int i = 0; i < entrada.size(); i++) {
            Token t = entrada.get(i);
            if (t.tipo() != TipoToken.ID) continue;
            TipoToken antes = i > 0 ? entrada.get(i - 1).tipo() : null;
            TipoToken despues = i + 1 < entrada.size() ? entrada.get(i + 1).tipo() : null;
            if (antes == TipoToken.TIPO_DATO || despues == TipoToken.INSTRUMENTO) declarados.putIfAbsent(t.lexema(), t);
        }
        List<ErrorCompilacion> avisos = new ArrayList<>();
        for (int i = 0; i < entrada.size(); i++) {
            Token t = entrada.get(i);
            if (t.tipo() != TipoToken.ID || declarados.containsKey(t.lexema()) || t.lexema().length() < 3) continue;
            boolean llamada = i + 1 < entrada.size() && entrada.get(i + 1).tipo() == TipoToken.PAR_IZQ;
            String parecida = null;
            for (String w : VOCABULARIO) {
                if (w.length() >= 4 && distancia(t.lexema(), w) == 1) { parecida = w; break; }
            }
            if (parecida != null && !llamada) {
                // "fase" sin declarar, pero sí se declaró "fse": la culpable es esa declaración, no "frase"
                for (Token d : declarados.values()) {
                    if (distancia(t.lexema(), d.lexema()) == 1) {
                        avisos.add(new ErrorCompilacion("Sintáctico", t.linea(), t.columna(), "'" + t.lexema()
                                + "' no se declaró; se parece a '" + d.lexema() + "', declarada en la línea " + d.linea(), true));
                        parecida = null;
                        break;
                    }
                }
                if (parecida == null) continue;
            }
            if (llamada && !TablaSimbolos.FUNCIONES.contains(t.lexema())) {
                avisos.add(new ErrorCompilacion("Sintáctico", t.linea(), t.columna(), "'" + t.lexema()
                        + "' no es una función predefinida (invertir, subir, bajar, longitud)"
                        + (parecida != null ? "; ¿quisiste escribir '" + parecida + "'?" : ""), true));
            } else if (parecida != null) {
                avisos.add(new ErrorCompilacion("Sintáctico", t.linea(), t.columna(), "'" + t.lexema()
                        + "' no se declaró y se parece a '" + parecida + "': ¿quisiste escribir '" + parecida
                        + "'? (así como está, se toma como un nombre)", true));
            }
        }
        return avisos;
    }

    // ================================================================== utilidades

    private static boolean esPalabra(Token t) {
        if (t.lexema().isEmpty() || t.tipo() == TipoToken.CADENA || t.tipo() == TipoToken.COMENTARIO) return false;
        for (char c : t.lexema().toCharArray()) if (!Character.isLetter(c) && c != '_') return false;
        return true;
    }

    private static int contarErrores(List<ErrorCompilacion> lista) {
        int n = 0;
        for (ErrorCompilacion e : lista) if (!e.advertencia()) n++;
        return n;
    }

    /** Distancia de Damerau-Levenshtein (versión "alineación óptima"): letras de más, de menos, cambiadas o volteadas. */
    static int distancia(String a, String b) {
        if (Math.abs(a.length() - b.length()) > 1) return 2; // solo interesa saber si es 1
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int costo = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + costo);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[a.length()][b.length()];
    }
}
