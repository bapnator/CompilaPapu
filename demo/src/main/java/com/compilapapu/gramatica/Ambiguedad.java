package com.compilapapu.gramatica;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Herramientas para estudiar la ambigüedad de una gramática.
 *
 * Que una gramática sea ambigua es <b>indecidible</b> en general: no existe un algoritmo que
 * lo responda para toda GLC. Lo que sí se puede hacer:
 * <ul>
 *   <li>{@link #contarArboles}: para una cadena concreta, contar cuántos árboles de derivación
 *       tiene (dos o más = la gramática es ambigua).</li>
 *   <li>{@link #buscar}: buscar una cadena ambigua entre las cadenas cortas, recorriendo las
 *       derivaciones por la izquierda. Si la encuentra, la gramática <i>es</i> ambigua; si no, solo
 *       se sabe que no hay cadenas ambiguas de esa longitud.</li>
 *   <li>Si la gramática es LL(1), está demostrado que <i>no</i> es ambigua.</li>
 * </ul>
 */
public final class Ambiguedad {

    /** Tope para el conteo de árboles; más que esto se reporta como "más de". */
    public static final long TOPE = 1_000_000_000_000L;
    /** Máximo de símbolos de entrada para contar árboles. */
    public static final int MAX_ENTRADA = 30;

    /** Árbol de derivación: produccion = 0 en las hojas. */
    public record Arbol(String simbolo, int produccion, List<Arbol> hijos) {
        @Override
        public String toString() { return produccion > 0 ? simbolo + "   (" + produccion + ")" : simbolo; }

        /** El árbol en una línea, con paréntesis: E(E(id) + E(id)). */
        public String comoTexto() {
            if (hijos.isEmpty()) return produccion > 0 ? simbolo + "(ε)" : simbolo;
            StringBuilder sb = new StringBuilder(simbolo).append('(');
            for (int i = 0; i < hijos.size(); i++) sb.append(i > 0 ? " " : "").append(hijos.get(i).comoTexto());
            return sb.append(')').toString();
        }
    }

    /**
     * @param arboles  número de árboles (saturado en {@link #TOPE})
     * @param infinitos si hay infinitos árboles (un ciclo A ⇒+ A en la derivación)
     * @param ejemplos hasta dos árboles distintos (vacío si la cadena no está en el lenguaje
     *                 o si hay infinitos)
     */
    public record Conteo(long arboles, boolean infinitos, List<Arbol> ejemplos) {
        public boolean ambigua() { return infinitos || arboles >= 2; }

        public String descripcion() {
            if (infinitos) return "infinitos árboles de derivación";
            if (arboles >= TOPE) return "más de " + TOPE + " árboles de derivación";
            return arboles + (arboles == 1 ? " árbol de derivación" : " árboles de derivación");
        }
    }

    /** Una cadena con dos derivaciones por la izquierda distintas. */
    public record Testigo(List<String> cadena, List<String> derivacion1, List<String> derivacion2) { }

    /**
     * @param testigo  la cadena ambigua encontrada, o {@code null}
     * @param formas   formas sentenciales exploradas
     * @param completa si se exploraron todas las derivaciones de cadenas de hasta esa longitud
     *                 (sin cortar por el límite de formas)
     */
    public record Busqueda(Testigo testigo, int formas, boolean completa) { }

    private Ambiguedad() { }

    // ================================================================== contar árboles

    private static final class Infinito extends RuntimeException {
        Infinito() { super(null, null, false, false); }
    }

    public static Conteo contarArboles(Gramatica g, List<String> w) {
        return new Contador(g, w).contar();
    }

    private static final class Contador {
        private final Gramatica g;
        private final List<String> w;
        private final int n;
        private final Map<String, boolean[][]> posible = new HashMap<>();
        private final Map<String, long[][]> cuenta = new HashMap<>();
        private final Map<String, List<Arbol>[][]> arboles = new HashMap<>();
        private final Map<String, Integer> minimo = new HashMap<>();
        private static final long EN_CURSO = -2, SIN_CALCULAR = -1;

        Contador(Gramatica g, List<String> w) {
            this.g = g;
            this.w = w;
            this.n = w.size();
            longitudesMinimas(g, minimo, new HashMap<>());
            for (String a : g.noTerminales()) {
                posible.put(a, new boolean[n + 1][n + 1]);
                long[][] c = new long[n + 1][n + 1];
                for (long[] fila : c) java.util.Arrays.fill(fila, SIN_CALCULAR);
                cuenta.put(a, c);
            }
        }

        Conteo contar() {
            calcularPosibles();
            String s = g.inicial();
            if (!posible.get(s)[0][n]) return new Conteo(0, false, List.of());
            long total;
            try {
                total = cuenta(s, 0, n);
            } catch (Infinito e) {
                return new Conteo(TOPE, true, List.of());
            }
            return new Conteo(total, false, arboles(s, 0, n));
        }

        /** posible[A][i][j] = A ⇒* w[i..j), por longitud creciente y punto fijo en cada tramo. */
        private void calcularPosibles() {
            for (int l = 0; l <= n; l++) {
                for (int i = 0; i + l <= n; i++) {
                    int j = i + l;
                    boolean cambio = true;
                    while (cambio) {
                        cambio = false;
                        for (Gramatica.Produccion p : g.producciones()) {
                            boolean[][] m = posible.get(p.izquierda());
                            if (m[i][j] || largoMinimo(p.derecha()) > l) continue;
                            if (secuenciaPosible(p.derecha(), 0, i, j)) { m[i][j] = true; cambio = true; }
                        }
                    }
                }
            }
        }

        private int largoMinimo(List<String> cuerpo) {
            int r = 0;
            for (String x : cuerpo) {
                if (!g.esNoTerminal(x)) r++;
                else {
                    Integer m = minimo.get(x);
                    if (m == null) return Integer.MAX_VALUE;
                    r += m;
                }
            }
            return r;
        }

        private boolean deriva(String x, int i, int j) {
            if (g.esNoTerminal(x)) return posible.get(x)[i][j];
            return j == i + 1 && w.get(i).equals(x);
        }

        /** ¿X_desde … X_k ⇒* w[i..j)? */
        private boolean secuenciaPosible(List<String> cuerpo, int desde, int i, int j) {
            boolean[] llega = new boolean[n + 1];
            llega[i] = true;
            for (int m = desde; m < cuerpo.size(); m++) {
                boolean[] sig = new boolean[n + 1];
                boolean alguno = false;
                for (int p = i; p <= j; p++) {
                    if (!llega[p]) continue;
                    for (int q = p; q <= j; q++) if (deriva(cuerpo.get(m), p, q)) { sig[q] = true; alguno = true; }
                }
                if (!alguno) return false;
                llega = sig;
            }
            return llega[j];
        }

        private long cuenta(String a, int i, int j) {
            long[][] memo = cuenta.get(a);
            if (memo[i][j] == EN_CURSO) throw new Infinito();   // A(i,j) ⇒+ A(i,j): ciclo
            if (memo[i][j] != SIN_CALCULAR) return memo[i][j];
            memo[i][j] = EN_CURSO;
            long total = 0;
            for (Gramatica.Produccion p : g.produccionesDe(a)) {
                total = suma(total, cuentaSecuencia(p.derecha(), 0, i, j));
            }
            memo[i][j] = total;
            return total;
        }

        private final Map<List<Object>, Long> memoSecuencia = new HashMap<>();

        private long cuentaSecuencia(List<String> cuerpo, int m, int p, int j) {
            if (m == cuerpo.size()) return p == j ? 1 : 0;
            List<Object> clave = List.of(cuerpo, m, p, j);
            Long guardado = memoSecuencia.get(clave);
            if (guardado != null) return guardado;
            long total = 0;
            String x = cuerpo.get(m);
            for (int q = p; q <= j; q++) {
                // solo se cuenta un nodo si el resto de la producción puede completar el tramo:
                // así cada nodo visitado es parte de un árbol completo y un ciclo significa infinitos
                if (!deriva(x, p, q) || !secuenciaPosible(cuerpo, m + 1, q, j)) continue;
                long c = g.esNoTerminal(x) ? cuenta(x, p, q) : 1;
                if (c == 0) continue;
                total = suma(total, producto(c, cuentaSecuencia(cuerpo, m + 1, q, j)));
            }
            memoSecuencia.put(clave, total);
            return total;
        }

        // ---- hasta dos árboles de ejemplo (solo se llama si no hay ciclos)

        @SuppressWarnings("unchecked")
        private List<Arbol> arboles(String a, int i, int j) {
            List<Arbol>[][] memo = arboles.computeIfAbsent(a, k -> new List[n + 1][n + 1]);
            if (memo[i][j] != null) return memo[i][j];
            List<Arbol> r = new ArrayList<>();
            for (Gramatica.Produccion p : g.produccionesDe(a)) {
                for (List<Arbol> hijos : arbolesSecuencia(p.derecha(), 0, i, j)) {
                    if (r.size() < 2) r.add(new Arbol(a, p.numero(), hijos));
                }
                if (r.size() >= 2) break;
            }
            memo[i][j] = r;
            return r;
        }

        private List<List<Arbol>> arbolesSecuencia(List<String> cuerpo, int m, int p, int j) {
            List<List<Arbol>> r = new ArrayList<>();
            if (m == cuerpo.size()) {
                if (p == j) r.add(List.of());
                return r;
            }
            String x = cuerpo.get(m);
            for (int q = p; q <= j && r.size() < 2; q++) {
                if (!deriva(x, p, q) || !secuenciaPosible(cuerpo, m + 1, q, j)) continue;
                List<Arbol> primeros = g.esNoTerminal(x) ? arboles(x, p, q) : List.of(new Arbol(x, 0, List.of()));
                for (Arbol primero : primeros) {
                    for (List<Arbol> resto : arbolesSecuencia(cuerpo, m + 1, q, j)) {
                        if (r.size() >= 2) break;
                        List<Arbol> l = new ArrayList<>();
                        l.add(primero);
                        l.addAll(resto);
                        r.add(l);
                    }
                }
            }
            return r;
        }

        private static long suma(long a, long b) { return Math.min(TOPE, a + b); }

        private static long producto(long a, long b) {
            if (a == 0 || b == 0) return 0;
            return a > TOPE / b ? TOPE : Math.min(TOPE, a * b);
        }
    }

    // ================================================================== buscar una cadena ambigua

    /**
     * Recorre a lo ancho las derivaciones por la izquierda desde S. Cada derivación por la
     * izquierda corresponde a un árbol distinto, así que si la misma forma sentencial se alcanza
     * por dos caminos, al completarla igual en ambos se obtiene una cadena con dos árboles.
     *
     * @param maxLongitud longitud máxima (en terminales) de las cadenas que se consideran
     * @param maxFormas   límite de formas sentenciales a explorar
     */
    public static Busqueda buscar(Gramatica g, int maxLongitud, int maxFormas) {
        Map<String, Integer> minimo = new HashMap<>();
        Map<String, Gramatica.Produccion> mejor = new HashMap<>();
        longitudesMinimas(g, minimo, mejor);
        if (!minimo.containsKey(g.inicial())) return new Busqueda(null, 0, true);

        record Origen(List<String> padre, int produccion) { }
        Map<List<String>, Origen> visitadas = new HashMap<>();
        Deque<List<String>> cola = new ArrayDeque<>();
        List<String> inicio = List.of(g.inicial());
        visitadas.put(inicio, null);
        cola.add(inicio);
        boolean completa = true;
        int limiteSimbolos = maxLongitud + 6;

        while (!cola.isEmpty()) {
            if (visitadas.size() >= maxFormas) { completa = false; break; }
            List<String> forma = cola.poll();
            int k = 0;
            while (k < forma.size() && !g.esNoTerminal(forma.get(k))) k++;
            if (k == forma.size()) continue; // ya es una cadena de terminales
            for (Gramatica.Produccion p : g.produccionesDe(forma.get(k))) {
                List<String> hija = new ArrayList<>(forma.subList(0, k));
                hija.addAll(p.derecha());
                hija.addAll(forma.subList(k + 1, forma.size()));
                if (!hija.stream().allMatch(x -> !g.esNoTerminal(x) || minimo.containsKey(x))) continue; // no genera nada
                int largoMinimo = 0;
                for (String x : hija) largoMinimo += g.esNoTerminal(x) ? minimo.get(x) : 1;
                if (largoMinimo > maxLongitud) continue;
                if (hija.size() > limiteSimbolos) { completa = false; continue; }
                if (visitadas.containsKey(hija)) {
                    // segunda derivación de la misma forma sentencial: ¡ambigua!
                    List<String> d1 = camino(hija, visitadas, Origen::padre, Origen::produccion);
                    List<String> d2 = camino(forma, visitadas, Origen::padre, Origen::produccion);
                    d2.add("⇒(" + p.numero() + ")  " + texto(hija));
                    List<String> cadena = completar(g, hija, mejor, d1);
                    completar(g, hija, mejor, d2);
                    return new Busqueda(new Testigo(cadena, d1, d2), visitadas.size(), false);
                }
                visitadas.put(List.copyOf(hija), new Origen(forma, p.numero()));
                cola.add(List.copyOf(hija));
            }
        }
        return new Busqueda(null, visitadas.size(), completa);
    }

    /** La derivación (lista de formas) desde S hasta la forma dada. */
    private static <O> List<String> camino(List<String> forma, Map<List<String>, O> visitadas,
                                           java.util.function.Function<O, List<String>> padre,
                                           java.util.function.Function<O, Integer> produccion) {
        List<String> r = new ArrayList<>();
        List<String> actual = forma;
        while (true) {
            O o = visitadas.get(actual);
            if (o == null) { r.add("    " + texto(actual)); break; }
            r.add("⇒(" + produccion.apply(o) + ")  " + texto(actual));
            actual = padre.apply(o);
        }
        Collections.reverse(r);
        return r;
    }

    /** Completa la forma con la derivación más corta de cada no terminal, anotando los pasos. */
    private static List<String> completar(Gramatica g, List<String> forma, Map<String, Gramatica.Produccion> mejor,
                                          List<String> pasos) {
        List<String> actual = new ArrayList<>(forma);
        for (int guarda = 0; guarda < 10_000; guarda++) {
            int k = 0;
            while (k < actual.size() && !g.esNoTerminal(actual.get(k))) k++;
            if (k == actual.size()) break;
            Gramatica.Produccion p = mejor.get(actual.get(k));
            List<String> sig = new ArrayList<>(actual.subList(0, k));
            sig.addAll(p.derecha());
            sig.addAll(actual.subList(k + 1, actual.size()));
            actual = sig;
            pasos.add("⇒(" + p.numero() + ")  " + texto(actual));
        }
        return actual;
    }

    /** Longitud mínima de una cadena de terminales que deriva cada no terminal (los que no generan nada no aparecen). */
    private static void longitudesMinimas(Gramatica g, Map<String, Integer> minimo, Map<String, Gramatica.Produccion> mejor) {
        boolean cambio = true;
        while (cambio) {
            cambio = false;
            for (Gramatica.Produccion p : g.producciones()) {
                int largo = 0;
                boolean ok = true;
                for (String x : p.derecha()) {
                    if (!g.esNoTerminal(x)) largo++;
                    else if (minimo.containsKey(x)) largo += minimo.get(x);
                    else { ok = false; break; }
                }
                if (!ok) continue;
                Integer antes = minimo.get(p.izquierda());
                if (antes == null || largo < antes) {
                    minimo.put(p.izquierda(), largo);
                    mejor.put(p.izquierda(), p);
                    cambio = true;
                }
            }
        }
    }

    private static String texto(List<String> forma) {
        return forma.isEmpty() ? Gramatica.EPSILON : String.join(" ", forma);
    }

    // ================================================================== causas de conflictos LL(1)

    /** No terminales con recursión por la izquierda (A ⇒+ A α), directa o indirecta. */
    public static Set<String> recursivosPorLaIzquierda(Gramatica g) {
        Set<String> anulables = new LinkedHashSet<>();
        boolean cambio = true;
        while (cambio) {
            cambio = false;
            for (Gramatica.Produccion p : g.producciones()) {
                if (!anulables.contains(p.izquierda()) && anulables.containsAll(p.derecha())) {
                    anulables.add(p.izquierda());
                    cambio = true;
                }
            }
        }
        // A → B si B puede quedar al principio de lo que deriva A
        Map<String, Set<String>> inicio = new HashMap<>();
        for (Gramatica.Produccion p : g.producciones()) {
            Set<String> s = inicio.computeIfAbsent(p.izquierda(), k -> new LinkedHashSet<>());
            for (String x : p.derecha()) {
                if (g.esNoTerminal(x)) s.add(x);
                if (!anulables.contains(x)) break;
            }
        }
        Set<String> r = new LinkedHashSet<>();
        for (String a : g.noTerminales()) {
            Deque<String> cola = new ArrayDeque<>(inicio.getOrDefault(a, Set.of()));
            Set<String> vistos = new LinkedHashSet<>(cola);
            while (!cola.isEmpty()) {
                String b = cola.poll();
                if (b.equals(a)) { r.add(a); break; }
                for (String c : inicio.getOrDefault(b, Set.of())) if (vistos.add(c)) cola.add(c);
            }
        }
        return r;
    }

    /** No terminales con dos producciones que empiezan con el mismo símbolo (falta factorizar). */
    public static Map<String, String> sinFactorizar(Gramatica g) {
        Map<String, String> r = new java.util.LinkedHashMap<>();
        for (String a : g.noTerminales()) {
            Set<String> vistos = new LinkedHashSet<>();
            for (Gramatica.Produccion p : g.produccionesDe(a)) {
                if (p.derecha().isEmpty()) continue;
                String x = p.derecha().get(0);
                if (!vistos.add(x) && !r.containsKey(a)) r.put(a, x);
            }
        }
        return r;
    }
}
