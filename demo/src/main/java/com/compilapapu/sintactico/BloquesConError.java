package com.compilapapu.sintactico;

import com.compilapapu.errores.ErrorCompilacion;
import com.compilapapu.errores.ErrorCompilacion.Tramo;
import com.compilapapu.lexico.TipoToken;
import com.compilapapu.lexico.Token;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * El pedazo de código que un error deja inválido, marcado completo, como en Java.
 *
 * En Java, una palabra de más antes de los import ("import ...Token;su") no da un solo error:
 * cada línea que quedó rota por él sale en la lista de errores ("class, interface, enum, or
 * record expected"). Aquí es igual. Para cada error sintáctico se busca el pedazo que deja
 * inválido:
 *
 * - Falta '{' ("acompanamiento piano" sin '{', "repetir x3 1_:2 |}"): desde el encabezado hasta
 *   la '}' que quedó sin pareja (la que cerraba ese bloque).
 * - Falta '}' ("... abierto en la línea 42"): desde el encabezado del bloque (línea 42) hasta
 *   donde debía cerrarse.
 * - Falta ']' o '[' de un acorde, o ')' de un paréntesis: desde el que abre hasta donde falta
 *   el que cierra (o desde donde falta el que abre hasta el que cierra).
 * - Cualquier otro error en el encabezado de un bloque ("repetr vueltas {",
 *   "acompanamiento pino {", "si x == {"): la sentencia completa no es válida, con todo su bloque
 *   hasta su '}'.
 *
 * El error principal se queda como está (dice qué está mal y sugiere cómo arreglarlo) y lleva el
 * pedazo, que el editor subraya completo. Además, cada otra línea del pedazo sale en la tabla de
 * errores como parte de ese bloque, salvo las que ya tienen su propio error.
 */
final class BloquesConError {

    private BloquesConError() { }

    /**
     * Devuelve los errores con su pedazo inválido, más uno por cada otra línea de ese pedazo,
     * ordenados por línea y columna.
     *
     * @param tokens         tokens del programa, sin comentarios
     * @param errores        errores del sintáctico
     * @param erroresLexicos errores del léxico (una línea con uno ya está marcada)
     */
    static List<ErrorCompilacion> marcar(List<Token> tokens, List<ErrorCompilacion> errores,
                                         List<ErrorCompilacion> erroresLexicos) {
        Set<Integer> conError = new HashSet<>();
        for (List<ErrorCompilacion> lista : List.of(errores, erroresLexicos)) {
            for (ErrorCompilacion e : lista) if (!e.advertencia()) conError.add(e.linea());
        }
        Analisis a = new Analisis(tokens);
        List<ErrorCompilacion> resultado = new ArrayList<>();
        List<ErrorCompilacion> lineasDeBloque = new ArrayList<>();
        Set<Integer> marcadas = new HashSet<>();
        for (ErrorCompilacion e : errores) {
            Tramo t = e.advertencia() || e.deBloque() || !e.fase().equals("Sintáctico") ? null : a.tramo(e);
            if (t == null) {
                resultado.add(e);
                continue;
            }
            resultado.add(e.conTramo(t));
            String bloque = a.encabezado(t.linea());
            for (int l = t.linea(); l <= t.lineaFin(); l++) {
                if (conError.contains(l) || !marcadas.add(l)) continue;
                int[] linea = a.extension(l, t);
                if (linea == null) continue;
                lineasDeBloque.add(new ErrorCompilacion("Sintáctico", l, linea[0],
                        "Parte del bloque '" + bloque + "' de la línea " + t.linea() + ", que tiene un error de sintaxis"
                                + (e.linea() == t.linea() ? "" : " en la línea " + e.linea())
                                + ": el bloque completo no es válido hasta corregirlo",
                        false, true, new Tramo(l, linea[0], l, linea[1])));
            }
        }
        resultado.addAll(lineasDeBloque);
        resultado.sort(Comparator.comparingInt(ErrorCompilacion::linea).thenComparingInt(ErrorCompilacion::columna));
        return resultado;
    }

    /** Lo que se necesita de los tokens para encontrar los pedazos. */
    private static final class Analisis {
        private final List<Token> tokens;
        /** La '}' que cierra cada '{' (solo si las llaves de todo el archivo están completas). */
        private final Map<Integer, Integer> cierre = new HashMap<>();
        private final boolean llavesCompletas;

        Analisis(List<Token> tokens) {
            this.tokens = tokens;
            Deque<Integer> abiertas = new ArrayDeque<>();
            boolean completas = true;
            for (int i = 0; i < tokens.size(); i++) {
                TipoToken tipo = tokens.get(i).tipo();
                if (tipo == TipoToken.LLAVE_IZQ) abiertas.push(i);
                else if (tipo == TipoToken.LLAVE_DER) {
                    if (abiertas.isEmpty()) completas = false;
                    else cierre.put(abiertas.pop(), i);
                }
            }
            llavesCompletas = completas && abiertas.isEmpty();
        }

        /** El pedazo que el error deja inválido, o null si basta con marcar el lugar del error. */
        Tramo tramo(ErrorCompilacion e) {
            String m = e.mensaje();
            int desde = primeroDesde(e.linea(), e.columna()); // primer token en el lugar del error o después
            if (m.startsWith("Falta '{'")) {
                // La '}' que quedó sin pareja: la primera que cierra más de lo que se abrió desde aquí
                int fin = cierreSinPareja(desde, TipoToken.LLAVE_IZQ, TipoToken.LLAVE_DER);
                return fin < 0 ? null : tramo(primeroDeLinea(e.linea()), fin);
            }
            if (m.startsWith("Falta '}'")) {
                int linea = lineaCitada(m);
                if (linea <= 0 || linea > e.linea()) return null;
                return hasta(primeroDeLinea(linea), e);
            }
            if (m.startsWith("Falta ']'")) return hasta(ultimoAntes(TipoToken.CORCHETE_IZQ, e), e);
            if (m.startsWith("Falta ')'")) return hasta(ultimoAntes(TipoToken.PAR_IZQ, e), e);
            if (m.startsWith("Falta '['")) {
                int fin = cierreSinPareja(desde, TipoToken.CORCHETE_IZQ, TipoToken.CORCHETE_DER);
                return fin < 0 || tokens.get(fin).linea() != e.linea() ? null : tramo(desde, fin);
            }
            if (m.startsWith("Sobra")) return null; // la llave o coma de más: basta con marcarla
            // Error en el encabezado de un bloque: la '{' está en la misma línea, en el lugar del
            // error o después (un error después de la '{' es del contenido, no del encabezado)
            if (!llavesCompletas) return null; // con una llave de más o de menos, las parejas no son confiables
            for (int i = desde; i >= 0 && i < tokens.size() && tokens.get(i).linea() == e.linea(); i++) {
                if (tokens.get(i).tipo() == TipoToken.LLAVE_IZQ) {
                    Integer fin = cierre.get(i);
                    if (fin == null || tokens.get(fin).linea() == e.linea()) return null; // bloque de una línea
                    return tramo(primeroDeLinea(e.linea()), fin);
                }
            }
            return null;
        }

        /** Desde el token i hasta el lugar del error (sin incluir lo que está en ese lugar). */
        private Tramo hasta(int i, ErrorCompilacion e) {
            if (i < 0) return null;
            Token t = tokens.get(i);
            if (t.linea() > e.linea() || (t.linea() == e.linea() && t.columna() >= e.columna())) return null;
            return new Tramo(t.linea(), t.columna(), e.linea(), e.columna());
        }

        /** Del token i al token j, completos. */
        private Tramo tramo(int i, int j) {
            if (i < 0 || j < i) return null;
            Token a = tokens.get(i), b = tokens.get(j);
            return new Tramo(a.linea(), a.columna(), b.linea(), b.columna() + b.lexema().length());
        }

        /** Índice del primer token en (linea, columna) o después; -1 si no hay. */
        private int primeroDesde(int linea, int columna) {
            for (int i = 0; i < tokens.size(); i++) {
                Token t = tokens.get(i);
                if (t.linea() > linea || (t.linea() == linea && t.columna() >= columna)) return i;
            }
            return -1;
        }

        private int primeroDeLinea(int linea) {
            for (int i = 0; i < tokens.size(); i++) if (tokens.get(i).linea() == linea) return i;
            return -1;
        }

        /** El último token del tipo dado antes del lugar del error, en esa línea; -1 si no hay. */
        private int ultimoAntes(TipoToken tipo, ErrorCompilacion e) {
            int encontrado = -1;
            for (int i = 0; i < tokens.size(); i++) {
                Token t = tokens.get(i);
                if (t.linea() > e.linea() || (t.linea() == e.linea() && t.columna() >= e.columna())) break;
                if (t.linea() == e.linea() && t.tipo() == tipo) encontrado = i;
            }
            return encontrado;
        }

        /** Desde el token i, el primer cierre que no tiene su apertura después de i; -1 si no hay. */
        private int cierreSinPareja(int i, TipoToken abre, TipoToken cierra) {
            if (i < 0) return -1;
            int nivel = 0;
            for (int k = i; k < tokens.size(); k++) {
                TipoToken tipo = tokens.get(k).tipo();
                if (tipo == abre) nivel++;
                else if (tipo == cierra && --nivel < 0) return k;
            }
            return -1;
        }

        /** El número de "...en la línea N" del mensaje; 0 si no tiene. */
        private static int lineaCitada(String mensaje) {
            int k = mensaje.lastIndexOf("línea ");
            if (k < 0) return 0;
            int j = k + 6, n = 0;
            while (j < mensaje.length() && Character.isDigit(mensaje.charAt(j))) n = n * 10 + (mensaje.charAt(j++) - '0');
            return n;
        }

        /** El encabezado del bloque tal como se escribió: las palabras de su línea antes de la '{'. */
        String encabezado(int linea) {
            StringBuilder sb = new StringBuilder();
            int palabras = 0;
            for (Token t : tokens) {
                if (t.linea() != linea) continue;
                if (t.tipo() == TipoToken.LLAVE_IZQ || palabras == 6) break;
                if (sb.length() > 0) sb.append(' ');
                sb.append(t.lexema());
                palabras++;
            }
            return sb + " { ... }";
        }

        /** Columnas [inicio, fin) de lo que hay de la línea dentro del tramo; null si nada. */
        int[] extension(int linea, Tramo t) {
            int inicio = -1, fin = -1;
            for (Token k : tokens) {
                if (k.linea() != linea) continue;
                int a = k.columna(), b = k.columna() + k.lexema().length();
                if (linea == t.linea() && a < t.columna()) continue;
                if (linea == t.lineaFin() && a >= t.columnaFin()) continue;
                if (inicio < 0) inicio = a;
                fin = b;
            }
            return inicio < 0 ? null : new int[]{inicio, fin};
        }
    }
}
