package com.compilapapu.gramatica;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Algoritmo CYK (Cocke–Younger–Kasami): decide si una cadena w = a1 … an pertenece a L(G),
 * con G en forma normal de Chomsky, llenando la tabla triangular
 * <pre>
 *   V[i, l] = { A | A ⇒* ai … a(i+l-1) }      (la subcadena de largo l que empieza en i)
 *   V[i, 1] = { A | A → ai }
 *   V[i, l] = { A | A → B C,  B ∈ V[i, k],  C ∈ V[i+k, l-k],  1 ≤ k < l }
 * </pre>
 * w ∈ L(G) si el símbolo inicial está en V[1, n]. Tarda O(n³ · |P|).
 */
public final class CYK {

    /**
     * @param tabla tabla.get(l - 1).get(i) = V[i + 1, l] (largo l, posición i desde 0)
     */
    public record Resultado(List<String> entrada, List<List<Set<String>>> tabla, boolean acepta) { }

    private CYK() { }

    public static Resultado analizar(Gramatica fnc, List<String> w) {
        if (!FormaNormalChomsky.estaEnFNC(fnc)) throw new IllegalArgumentException("La gramática no está en FNC");
        int n = w.size();
        if (n == 0) {
            boolean vacia = fnc.produccionesDe(fnc.inicial()).stream().anyMatch(p -> p.derecha().isEmpty());
            return new Resultado(w, List.of(), vacia);
        }

        // índices de no terminales y producciones agrupadas
        List<String> nts = new ArrayList<>(fnc.noTerminales());
        Map<String, Integer> id = new HashMap<>();
        for (int i = 0; i < nts.size(); i++) id.put(nts.get(i), i);
        Map<String, BitSet> porTerminal = new HashMap<>();
        List<int[]> binarias = new ArrayList<>();
        for (Gramatica.Produccion p : fnc.producciones()) {
            List<String> d = p.derecha();
            if (d.size() == 1) porTerminal.computeIfAbsent(d.get(0), k -> new BitSet()).set(id.get(p.izquierda()));
            else if (d.size() == 2) binarias.add(new int[]{id.get(p.izquierda()), id.get(d.get(0)), id.get(d.get(1))});
        }

        BitSet[][] v = new BitSet[n + 1][];
        v[1] = new BitSet[n];
        for (int i = 0; i < n; i++) v[1][i] = (BitSet) porTerminal.getOrDefault(w.get(i), new BitSet()).clone();
        for (int l = 2; l <= n; l++) {
            v[l] = new BitSet[n - l + 1];
            for (int i = 0; i + l <= n; i++) {
                BitSet celda = new BitSet();
                for (int k = 1; k < l; k++) {
                    BitSet izq = v[k][i], der = v[l - k][i + k];
                    if (izq.isEmpty() || der.isEmpty()) continue;
                    for (int[] b : binarias) {
                        if (izq.get(b[1]) && der.get(b[2])) celda.set(b[0]);
                    }
                }
                v[l][i] = celda;
            }
        }

        List<List<Set<String>>> tabla = new ArrayList<>();
        for (int l = 1; l <= n; l++) {
            List<Set<String>> fila = new ArrayList<>();
            for (int i = 0; i + l <= n; i++) {
                Set<String> s = new LinkedHashSet<>();
                for (int a = v[l][i].nextSetBit(0); a >= 0; a = v[l][i].nextSetBit(a + 1)) s.add(nts.get(a));
                fila.add(s);
            }
            tabla.add(fila);
        }
        return new Resultado(w, tabla, v[n][0].get(id.get(fnc.inicial())));
    }
}
