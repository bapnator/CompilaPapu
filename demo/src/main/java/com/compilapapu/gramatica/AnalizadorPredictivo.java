package com.compilapapu.gramatica;

import com.compilapapu.errores.ErrorCompilacion;
import com.compilapapu.lexico.TipoToken;
import com.compilapapu.lexico.Token;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;

import static com.compilapapu.gramatica.Gramatica.FIN_ENTRADA;

/**
 * Analizador sintáctico predictivo DIRIGIDO POR TABLA: el mismo análisis LL(1)
 * que hace {@link com.compilapapu.sintactico.AnalizadorSintactico}, pero con una
 * pila explícita y la matriz predictiva M[A, a] de {@link AnalisisLL1}.
 *
 * <pre>
 * pila = [programa, $]   (tope a la izquierda)
 * repetir:
 *     X = tope de la pila,  a = token actual
 *     si X = a = $          → aceptar
 *     si X es terminal:     si X = a, sacar X y avanzar; si no, error
 *     si X es no terminal:  si M[X, a] = X → Y1...Yk, sacar X y meter Yk ... Y1;
 *                           si la celda está vacía, error
 * </pre>
 *
 * Al mismo tiempo construye el ÁRBOL DE DERIVACIÓN (con todos los no terminales
 * y las ε) y la DERIVACIÓN POR LA IZQUIERDA.
 *
 * Recuperación de errores en modo pánico con FOLLOW como conjunto de sincronización:
 * si M[X, a] está vacía y a ∈ FOLLOW(X) se saca X de la pila; si no, se descarta a.
 * Si el terminal del tope no coincide, se saca (como si se hubiera insertado).
 */
public final class AnalizadorPredictivo {

    private static final String FASE = "Sintáctico";
    public static final int MAX_PASOS = 50_000;
    public static final int MAX_FORMAS = 400;
    private static final int MAX_ERRORES = 30;

    /** Un nodo del árbol de derivación. */
    public static final class Nodo {
        private final String simbolo;
        private final boolean terminal;
        private final List<Nodo> hijos = new ArrayList<>();
        private Token token;          // para terminales que sí se encontraron
        private int produccion = -1;  // para no terminales expandidos
        private boolean faltante;     // terminal que no estaba en la entrada

        Nodo(String simbolo, boolean terminal) {
            this.simbolo = simbolo;
            this.terminal = terminal;
        }

        public String simbolo() { return simbolo; }
        public boolean esTerminal() { return terminal; }
        public List<Nodo> hijos() { return hijos; }
        public Token token() { return token; }
        public int produccion() { return produccion; }
        /** Terminal que no estaba en la entrada (el analizador lo dio por insertado al recuperarse). */
        public boolean faltante() { return faltante; }

        @Override
        public String toString() {
            if (simbolo.equals(Gramatica.EPSILON)) return "ε";
            if (terminal) {
                if (faltante) return simbolo + "   ✗ faltante";
                if (token == null) return simbolo;
                String lexema = token.lexema().startsWith("\"") ? token.lexema() : "\"" + token.lexema() + "\"";
                return simbolo + "  " + lexema + "   [" + token.linea() + ":" + token.columna() + "]";
            }
            return produccion > 0 ? simbolo + "   (" + produccion + ")" : simbolo + "   ✗";
        }
    }

    /** Una fila de la traza: pila | entrada | acción. */
    public record Paso(int numero, String pila, String entrada, String accion, boolean error) { }

    public record Resultado(Nodo raiz, List<Paso> pasos, List<String> derivacion, int totalFormas,
                            List<ErrorCompilacion> errores, int suprimidos, boolean aceptado) { }

    private record Elemento(String simbolo, Nodo nodo) { }

    private final AnalisisLL1 ll1;
    private final Gramatica g;

    public AnalizadorPredictivo(AnalisisLL1 ll1) {
        this.ll1 = ll1;
        this.g = ll1.gramatica();
    }

    public Resultado analizar(List<Token> tokensLexico) {
        return analizar(tokensLexico, List.of());
    }

    /**
     * Igual que {@link #analizar(List)}, pero no reporta los errores sintácticos que son
     * consecuencia directa de un error léxico (la misma regla del analizador recursivo):
     * si el léxico descartó algo entre el token anterior y el actual, el error se cuenta
     * en {@code suprimidos} en lugar de en {@code errores}.
     */
    public Resultado analizar(List<Token> tokensLexico, List<ErrorCompilacion> erroresLexicos) {
        // ---- entrada: tokens sin comentarios + FIN + $
        List<Token> entrada = new ArrayList<>();
        for (Token t : tokensLexico) if (t.tipo() != TipoToken.COMENTARIO) entrada.add(t);
        Token ultimo = entrada.isEmpty() ? null : entrada.get(entrada.size() - 1);
        entrada.add(new Token(TipoToken.FIN, "fin del archivo", ultimo == null ? 1 : ultimo.linea(),
                ultimo == null ? 1 : ultimo.columna() + ultimo.lexema().length()));

        Nodo raiz = new Nodo(g.inicial(), false);
        Deque<Elemento> pila = new ArrayDeque<>();
        pila.push(new Elemento(FIN_ENTRADA, null));
        pila.push(new Elemento(g.inicial(), raiz));

        List<Paso> pasos = new ArrayList<>();
        List<String> derivacion = new ArrayList<>();
        List<ErrorCompilacion> errores = new ArrayList<>();
        List<String> consumidos = new ArrayList<>();
        derivacion.add(g.inicial());
        int totalFormas = 1;
        int[] suprimidos = {0};
        int i = 0;
        boolean aceptado = false;

        while (pasos.size() < MAX_PASOS) {
            String x = pila.peek().simbolo();
            String a = i < entrada.size() ? entrada.get(i).tipo().name() : FIN_ENTRADA;
            String textoPila = textoPila(pila);
            String textoEntrada = textoEntrada(entrada, i);

            if (x.equals(FIN_ENTRADA) && a.equals(FIN_ENTRADA)) {
                pasos.add(new Paso(pasos.size() + 1, textoPila, textoEntrada, "aceptar", false));
                aceptado = errores.isEmpty();
                break;
            }
            if (x.equals(FIN_ENTRADA)) {
                // la pila se vació pero sobra entrada
                Token t = entrada.get(i);
                error(errores, suprimidos, erroresLexicos, entrada, i, t, "Sobra " + describir(t) + " después del final del programa");
                pasos.add(new Paso(pasos.size() + 1, textoPila, textoEntrada, "error: se descarta " + a, true));
                i++;
                continue;
            }

            Elemento tope = pila.pop();
            if (!g.esNoTerminal(x)) {
                // ---- terminal en el tope
                if (x.equals(a)) {
                    tope.nodo().token = entrada.get(i);
                    consumidos.add(a);
                    i++;
                    pasos.add(new Paso(pasos.size() + 1, textoPila, textoEntrada, "coincide " + a + ", avanzar", false));
                } else {
                    tope.nodo().faltante = true;
                    Token t = tokenEn(entrada, i);
                    error(errores, suprimidos, erroresLexicos, entrada, i, t, "Se esperaba " + x + " pero se encontró " + describir(t));
                    pasos.add(new Paso(pasos.size() + 1, textoPila, textoEntrada, "error: falta " + x + ", se saca de la pila", true));
                }
                continue;
            }

            // ---- no terminal en el tope: consultar M[X, a]
            List<Integer> celda = ll1.celda(x, a);
            if (celda.isEmpty()) {
                Token t = tokenEn(entrada, i);
                boolean sincroniza = a.equals(FIN_ENTRADA) || ll1.follow(x).contains(a);
                error(errores, suprimidos, erroresLexicos, entrada, i, t, "M[" + x + ", " + a + "] está vacía: " + x + " no puede empezar con " + describir(t));
                if (sincroniza) {
                    pasos.add(new Paso(pasos.size() + 1, textoPila, textoEntrada,
                            "error: M[" + x + ", " + a + "] vacía, " + a + " ∈ FOLLOW(" + x + "): se saca " + x, true));
                } else {
                    pila.push(tope);
                    i++;
                    pasos.add(new Paso(pasos.size() + 1, textoPila, textoEntrada,
                            "error: M[" + x + ", " + a + "] vacía: se descarta " + a, true));
                }
                continue;
            }

            Gramatica.Produccion p = g.producciones().get(celda.get(0) - 1);
            Nodo nodo = tope.nodo();
            nodo.produccion = p.numero();
            if (p.derecha().isEmpty()) {
                nodo.hijos.add(new Nodo(Gramatica.EPSILON, true));
            } else {
                List<Elemento> nuevos = new ArrayList<>();
                for (String s : p.derecha()) {
                    Nodo hijo = new Nodo(s, !g.esNoTerminal(s));
                    nodo.hijos.add(hijo);
                    nuevos.add(new Elemento(s, hijo));
                }
                for (int k = nuevos.size() - 1; k >= 0; k--) pila.push(nuevos.get(k));
            }
            pasos.add(new Paso(pasos.size() + 1, textoPila, textoEntrada,
                    "M[" + x + ", " + a + "] = " + p.numero() + ":  " + p, false));

            // forma sentencial de la derivación por la izquierda
            totalFormas++;
            if (derivacion.size() < MAX_FORMAS) {
                derivacion.add("⇒(" + p.numero() + ")  " + formaSentencial(consumidos, pila));
            }
        }
        if (pasos.size() >= MAX_PASOS && !aceptado) {
            errores.add(new ErrorCompilacion(FASE, 1, 1, "Se detuvo después de " + MAX_PASOS + " pasos"));
        }
        return new Resultado(raiz, pasos, derivacion, totalFormas, errores, suprimidos[0], aceptado);
    }

    // ------------------------------------------------------------------ utilidades

    private static void error(List<ErrorCompilacion> errores, int[] suprimidos, List<ErrorCompilacion> erroresLexicos,
                              List<Token> entrada, int i, Token t, String mensaje) {
        Token previo = i > 0 ? entrada.get(Math.min(i, entrada.size()) - 1) : null;
        for (ErrorCompilacion e : erroresLexicos) {
            boolean despuesDelPrevio = previo == null || comparar(e.linea(), e.columna(), previo.linea(), previo.columna()) > 0;
            boolean antesDelActual = t.tipo() == TipoToken.FIN || comparar(e.linea(), e.columna(), t.linea(), t.columna()) <= 0;
            if (despuesDelPrevio && antesDelActual) { suprimidos[0]++; return; }
        }
        if (errores.size() < MAX_ERRORES) errores.add(new ErrorCompilacion(FASE, t.linea(), t.columna(), mensaje));
    }

    private static int comparar(int l1, int c1, int l2, int c2) {
        return l1 != l2 ? Integer.compare(l1, l2) : Integer.compare(c1, c2);
    }

    private static Token tokenEn(List<Token> entrada, int i) {
        return entrada.get(Math.min(i, entrada.size() - 1));
    }

    private static String describir(Token t) {
        return t.tipo() == TipoToken.FIN ? "el fin del archivo" : t.tipo().name() + " '" + t.lexema() + "'";
    }

    /** Pila con el tope a la izquierda. */
    private static String textoPila(Deque<Elemento> pila) {
        StringBuilder sb = new StringBuilder();
        for (Elemento e : pila) sb.append(sb.length() > 0 ? " " : "").append(e.simbolo());
        return sb.toString();
    }

    /** Los siguientes tokens de la entrada (abreviado). */
    private static String textoEntrada(List<Token> entrada, int i) {
        StringBuilder sb = new StringBuilder();
        int mostrados = 0;
        for (int k = i; k < entrada.size() && mostrados < 6; k++, mostrados++) {
            sb.append(entrada.get(k).tipo().name()).append(' ');
        }
        if (i + mostrados < entrada.size()) sb.append("… ");
        return sb.append(FIN_ENTRADA).toString();
    }

    /** Terminales ya reconocidos + contenido de la pila (sin $): la forma sentencial actual. */
    private static String formaSentencial(List<String> consumidos, Deque<Elemento> pila) {
        StringBuilder sb = new StringBuilder();
        int desde = Math.max(0, consumidos.size() - 12);
        if (desde > 0) sb.append("… ");
        for (int k = desde; k < consumidos.size(); k++) sb.append(consumidos.get(k)).append(' ');
        Iterator<Elemento> it = pila.iterator();
        while (it.hasNext()) {
            String s = it.next().simbolo();
            if (!s.equals(FIN_ENTRADA)) sb.append(s).append(' ');
        }
        return sb.toString().strip();
    }
}
