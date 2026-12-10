package com.compilapapu.turing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Máquina de Turing determinista de una cinta:  M = (Q, Σ, Γ, δ, q0, □, F)
 * <ul>
 *   <li>Q: estados</li>
 *   <li>Σ: alfabeto de entrada (Σ ⊆ Γ, sin □)</li>
 *   <li>Γ: alfabeto de la cinta</li>
 *   <li>δ: Q × Γ → Q × Γ × {L, R, S}  (función parcial)</li>
 *   <li>q0: estado inicial;  □: blanco;  F: estados de aceptación</li>
 * </ul>
 *
 * Se define con texto, una transición por línea:
 * <pre>
 *   inicial: q0
 *   finales: qa
 *   entrada: a b
 *   q0, a -> q1, X, R        # δ(q0, a) = (q1, X, R)
 * </pre>
 * El blanco se escribe □ o con la palabra "blanco".
 */
public final class MaquinaTuring {

    public static final char BLANCO = '□';

    public enum Movimiento {
        L("izquierda"), R("derecha"), S("no se mueve");

        private final String descripcion;

        Movimiento(String descripcion) { this.descripcion = descripcion; }

        public String descripcion() { return descripcion; }
    }

    /** δ(estado, lee) = (siguiente, escribe, mueve). */
    public record Transicion(String estado, char lee, String siguiente, char escribe, Movimiento mueve, int linea) {
        @Override
        public String toString() {
            return "δ(" + estado + ", " + lee + ") = (" + siguiente + ", " + escribe + ", " + mueve + ")";
        }
    }

    private final Map<String, Map<Character, Transicion>> delta = new LinkedHashMap<>();
    private final List<Transicion> transiciones = new ArrayList<>();
    private final Set<String> estados = new LinkedHashSet<>();
    private final Set<Character> alfabetoEntrada = new LinkedHashSet<>();
    private final Set<Character> alfabetoCinta = new LinkedHashSet<>();
    private final Set<String> finales = new LinkedHashSet<>();
    private String inicial;

    private MaquinaTuring() { }

    /** @throws IllegalArgumentException con el número de línea si la definición está mal escrita */
    public static MaquinaTuring desdeTexto(String texto) {
        MaquinaTuring m = new MaquinaTuring();
        String[] lineas = texto.split("\n");
        for (int i = 0; i < lineas.length; i++) {
            int n = i + 1;
            String l = lineas[i];
            int comentario = l.indexOf('#');
            if (comentario >= 0) l = l.substring(0, comentario);
            l = l.strip();
            if (l.isEmpty()) continue;

            String minus = l.toLowerCase();
            if (minus.startsWith("inicial:")) {
                m.inicial = l.substring(8).strip();
                if (m.inicial.isEmpty()) throw error(n, "falta el nombre del estado inicial");
                m.estados.add(m.inicial);
            } else if (minus.startsWith("finales:")) {
                for (String e : l.substring(8).split("[,\\s]+")) {
                    if (!e.isBlank()) { m.finales.add(e.strip()); m.estados.add(e.strip()); }
                }
            } else if (minus.startsWith("entrada:")) {
                for (String s : l.substring(8).split("[,\\s]+")) {
                    if (!s.isBlank()) m.alfabetoEntrada.add(simbolo(s.strip(), n));
                }
            } else {
                m.agregar(transicion(l, n), n);
            }
        }
        if (m.inicial == null) throw new IllegalArgumentException("Falta la línea 'inicial: <estado>'");
        if (m.finales.isEmpty()) throw new IllegalArgumentException("Falta la línea 'finales: <estados>'");
        m.alfabetoCinta.addAll(m.alfabetoEntrada);
        m.alfabetoCinta.add(BLANCO);
        return m;
    }

    private static Transicion transicion(String l, int n) {
        int flecha = l.indexOf("->");
        int largo = 2;
        if (flecha < 0) { flecha = l.indexOf('→'); largo = 1; }
        if (flecha < 0) throw error(n, "se esperaba 'estado, símbolo -> estado, símbolo, L|R|S'");
        String[] izq = l.substring(0, flecha).split(",");
        String[] der = l.substring(flecha + largo).split(",");
        if (izq.length != 2) throw error(n, "a la izquierda de '->' va: estado, símbolo que se lee");
        if (der.length != 3) throw error(n, "a la derecha de '->' va: estado nuevo, símbolo que se escribe, movimiento");
        String mov = der[2].strip().toUpperCase();
        Movimiento m;
        switch (mov) {
            case "L", "I" -> m = Movimiento.L;
            case "R", "D" -> m = Movimiento.R;
            case "S", "N" -> m = Movimiento.S;
            default -> throw error(n, "el movimiento debe ser L (izquierda), R (derecha) o S (no se mueve), no '" + der[2].strip() + "'");
        }
        String estado = izq[0].strip(), siguiente = der[0].strip();
        if (estado.isEmpty() || siguiente.isEmpty()) throw error(n, "falta un nombre de estado");
        return new Transicion(estado, simbolo(izq[1].strip(), n), siguiente, simbolo(der[1].strip(), n), m, n);
    }

    private static char simbolo(String s, int n) {
        if (s.equalsIgnoreCase("blanco")) return BLANCO;
        if (s.length() != 1) throw error(n, "un símbolo de la cinta es un solo carácter (o la palabra 'blanco'), no '" + s + "'");
        return s.charAt(0);
    }

    private void agregar(Transicion t, int n) {
        Map<Character, Transicion> fila = delta.computeIfAbsent(t.estado(), k -> new LinkedHashMap<>());
        Transicion previa = fila.get(t.lee());
        if (previa != null) {
            throw error(n, "ya hay una transición para δ(" + t.estado() + ", " + t.lee() + ") en la línea "
                    + previa.linea() + " (la máquina debe ser determinista)");
        }
        fila.put(t.lee(), t);
        transiciones.add(t);
        estados.add(t.estado());
        estados.add(t.siguiente());
        alfabetoCinta.add(t.lee());
        alfabetoCinta.add(t.escribe());
    }

    private static IllegalArgumentException error(int linea, String mensaje) {
        return new IllegalArgumentException("Línea " + linea + ": " + mensaje);
    }

    // ------------------------------------------------------------------ consultas

    /** δ(estado, simbolo), o null si no está definida (la máquina se detiene). */
    public Transicion delta(String estado, char simbolo) {
        Map<Character, Transicion> fila = delta.get(estado);
        return fila == null ? null : fila.get(simbolo);
    }

    public List<Transicion> transiciones() { return Collections.unmodifiableList(transiciones); }

    public Set<String> estados() { return Collections.unmodifiableSet(estados); }

    public Set<Character> alfabetoEntrada() { return Collections.unmodifiableSet(alfabetoEntrada); }

    public Set<Character> alfabetoCinta() { return Collections.unmodifiableSet(alfabetoCinta); }

    public Set<String> finales() { return Collections.unmodifiableSet(finales); }

    public String inicial() { return inicial; }

    public boolean esFinal(String estado) { return finales.contains(estado); }

    /** La definición formal M = (Q, Σ, Γ, δ, q0, □, F) en texto. */
    public String definicionFormal() {
        return "M = (Q, Σ, Γ, δ, q0, □, F)\n"
                + "Q  = " + conjunto(estados) + "\n"
                + "Σ  = " + conjunto(alfabetoEntrada) + "\n"
                + "Γ  = " + conjunto(alfabetoCinta) + "\n"
                + "q0 = " + inicial + "\n"
                + "□  = blanco\n"
                + "F  = " + conjunto(finales) + "\n"
                + "δ  = " + transiciones.size() + " transiciones (ver la tabla)";
    }

    private static String conjunto(Set<?> s) {
        StringBuilder sb = new StringBuilder("{");
        for (Object o : s) sb.append(sb.length() > 1 ? ", " : "").append(o);
        return sb.append('}').toString();
    }
}
