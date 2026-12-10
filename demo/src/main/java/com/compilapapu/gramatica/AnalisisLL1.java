package com.compilapapu.gramatica;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.compilapapu.gramatica.Gramatica.EPSILON;
import static com.compilapapu.gramatica.Gramatica.FIN_ENTRADA;

/**
 * Cálculo de los conjuntos FIRST y FOLLOW y de la matriz predictiva LL(1).
 *
 * <pre>
 * FIRST(α)  = terminales con los que puede empezar algo derivado de α (incluye ε si α ⇒* ε)
 * FOLLOW(A) = terminales que pueden aparecer justo después de A en alguna forma sentencial
 *
 * Matriz M[A, a]: para cada producción A → α
 *   - para cada terminal a en FIRST(α):            M[A, a] = A → α
 *   - si ε está en FIRST(α), para cada b en FOLLOW(A): M[A, b] = A → α
 * La gramática es LL(1) si ninguna celda tiene más de una producción.
 * </pre>
 */
public final class AnalisisLL1 {

    private final Gramatica g;
    private final Map<String, Set<String>> first = new LinkedHashMap<>();
    private final Map<String, Set<String>> follow = new LinkedHashMap<>();
    /** no terminal → terminal → números de producción (más de uno = conflicto). */
    private final Map<String, Map<String, List<Integer>>> tabla = new LinkedHashMap<>();
    private final List<String> conflictos = new ArrayList<>();

    public AnalisisLL1(Gramatica g) {
        this.g = g;
        calcularFirst();
        calcularFollow();
        construirTabla();
    }

    // ------------------------------------------------------------------ FIRST

    private void calcularFirst() {
        for (String a : g.noTerminales()) first.put(a, new LinkedHashSet<>());
        boolean cambio = true;
        while (cambio) {
            cambio = false;
            for (Gramatica.Produccion p : g.producciones()) {
                Set<String> destino = first.get(p.izquierda());
                int antes = destino.size();
                destino.addAll(firstDe(p.derecha()));
                if (destino.size() != antes) cambio = true;
            }
        }
    }

    /** FIRST de una cadena de símbolos X1 X2 ... Xn. */
    public Set<String> firstDe(List<String> simbolos) {
        Set<String> r = new LinkedHashSet<>();
        for (String x : simbolos) {
            if (!g.esNoTerminal(x)) {
                r.add(x);
                return r;
            }
            Set<String> fx = first.get(x);
            for (String s : fx) if (!s.equals(EPSILON)) r.add(s);
            if (!fx.contains(EPSILON)) return r;
        }
        r.add(EPSILON); // todos los símbolos pueden ser ε (o la cadena es vacía)
        return r;
    }

    // ------------------------------------------------------------------ FOLLOW

    private void calcularFollow() {
        for (String a : g.noTerminales()) follow.put(a, new LinkedHashSet<>());
        follow.get(g.inicial()).add(FIN_ENTRADA);
        boolean cambio = true;
        while (cambio) {
            cambio = false;
            for (Gramatica.Produccion p : g.producciones()) {
                List<String> der = p.derecha();
                for (int i = 0; i < der.size(); i++) {
                    String b = der.get(i);
                    if (!g.esNoTerminal(b)) continue;
                    Set<String> destino = follow.get(b);
                    int antes = destino.size();
                    // A → α B β : FIRST(β) - {ε} ⊆ FOLLOW(B)
                    Set<String> fBeta = firstDe(der.subList(i + 1, der.size()));
                    for (String s : fBeta) if (!s.equals(EPSILON)) destino.add(s);
                    // si β ⇒* ε : FOLLOW(A) ⊆ FOLLOW(B)
                    if (fBeta.contains(EPSILON)) destino.addAll(follow.get(p.izquierda()));
                    if (destino.size() != antes) cambio = true;
                }
            }
        }
    }

    // ------------------------------------------------------------------ matriz predictiva

    private void construirTabla() {
        for (String a : g.noTerminales()) tabla.put(a, new LinkedHashMap<>());
        for (Gramatica.Produccion p : g.producciones()) {
            Set<String> f = firstDe(p.derecha());
            for (String a : f) {
                if (a.equals(EPSILON)) {
                    for (String b : follow.get(p.izquierda())) poner(p, b);
                } else {
                    poner(p, a);
                }
            }
        }
    }

    private void poner(Gramatica.Produccion p, String terminal) {
        List<Integer> celda = tabla.get(p.izquierda()).computeIfAbsent(terminal, k -> new ArrayList<>());
        if (celda.contains(p.numero())) return;
        celda.add(p.numero());
        if (celda.size() == 2) {
            conflictos.add("M[" + p.izquierda() + ", " + terminal + "] tiene las producciones " + celda);
        }
    }

    // ------------------------------------------------------------------ consultas

    public Gramatica gramatica() { return g; }

    public Set<String> first(String noTerminal) { return first.get(noTerminal); }

    public Set<String> follow(String noTerminal) { return follow.get(noTerminal); }

    /** Producciones en M[A, a] (vacía = error sintáctico). */
    public List<Integer> celda(String noTerminal, String terminal) {
        return tabla.get(noTerminal).getOrDefault(terminal, List.of());
    }

    /** Columnas de la matriz: terminales de la gramática más $. */
    public List<String> columnas() {
        List<String> c = new ArrayList<>(g.terminales());
        c.add(FIN_ENTRADA);
        return c;
    }

    public List<String> conflictos() { return conflictos; }

    public boolean esLL1() { return conflictos.isEmpty(); }

    /** Número de celdas ocupadas de la matriz. */
    public int celdasOcupadas() {
        int n = 0;
        for (Map<String, List<Integer>> fila : tabla.values()) n += fila.size();
        return n;
    }
}
