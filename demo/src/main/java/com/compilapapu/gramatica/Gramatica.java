package com.compilapapu.gramatica;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Gramática libre de contexto G = (V, T, P, S).
 *
 * Se escribe como texto en notación BNF, una producción (o varias alternativas) por línea:
 * <pre>
 *   sentencias → sentencia sentencias | ε
 *              | otraAlternativa            (una línea que empieza con '|' continúa la anterior)
 * </pre>
 * Los no terminales son los símbolos que aparecen a la izquierda de alguna producción;
 * todos los demás son terminales (los nombres de los tokens). ε es la cadena vacía.
 */
public final class Gramatica {

    public static final String EPSILON = "ε";
    /** Marca de fin de entrada que se usa en FOLLOW del símbolo inicial. */
    public static final String FIN_ENTRADA = "$";

    /** Una producción A → X1 X2 ... Xn (lista vacía = ε). */
    public record Produccion(int numero, String izquierda, List<String> derecha) {
        public String cuerpo() { return derecha.isEmpty() ? EPSILON : String.join(" ", derecha); }

        @Override
        public String toString() { return izquierda + " → " + cuerpo(); }
    }

    private final List<Produccion> producciones;
    private final Set<String> noTerminales;
    private final Set<String> terminales;
    private final String inicial;

    private Gramatica(List<Produccion> producciones) {
        this.producciones = Collections.unmodifiableList(producciones);
        this.noTerminales = new LinkedHashSet<>();
        for (Produccion p : producciones) noTerminales.add(p.izquierda());
        this.terminales = new LinkedHashSet<>();
        for (Produccion p : producciones) {
            for (String s : p.derecha()) if (!noTerminales.contains(s)) terminales.add(s);
        }
        this.inicial = producciones.get(0).izquierda();
    }

    /** Lee la gramática desde texto BNF. Las líneas que empiezan con '#' son comentarios. */
    public static Gramatica desdeTexto(String texto) {
        List<Produccion> lista = new ArrayList<>();
        String izquierda = null;
        for (String linea : texto.split("\n")) {
            String l = linea.strip();
            if (l.isEmpty() || l.startsWith("#")) continue;
            String cuerpo;
            if (l.startsWith("|")) {
                if (izquierda == null) throw new IllegalArgumentException("'|' sin producción antes: " + l);
                cuerpo = l.substring(1);
            } else {
                int flecha = l.indexOf('→');
                int largo = 1;
                if (flecha < 0) { flecha = l.indexOf("->"); largo = 2; }
                if (flecha < 0) throw new IllegalArgumentException("Falta '→' en: " + l);
                izquierda = l.substring(0, flecha).strip();
                cuerpo = l.substring(flecha + largo);
            }
            for (String alternativa : cuerpo.split("\\|")) {
                List<String> simbolos = new ArrayList<>();
                for (String s : alternativa.strip().split("\\s+")) {
                    if (!s.isEmpty() && !s.equals(EPSILON)) simbolos.add(s);
                }
                lista.add(new Produccion(lista.size() + 1, izquierda, List.copyOf(simbolos)));
            }
        }
        if (lista.isEmpty()) throw new IllegalArgumentException("La gramática no tiene producciones");
        return new Gramatica(lista);
    }

    /**
     * Gramática con estas producciones (se renumeran 1, 2, 3...). El símbolo inicial es
     * el lado izquierdo de la primera.
     */
    public static Gramatica de(List<Produccion> producciones) {
        if (producciones.isEmpty()) throw new IllegalArgumentException("La gramática no tiene producciones");
        List<Produccion> lista = new ArrayList<>();
        for (Produccion p : producciones) {
            lista.add(new Produccion(lista.size() + 1, p.izquierda(), List.copyOf(p.derecha())));
        }
        return new Gramatica(lista);
    }

    public List<Produccion> producciones() { return producciones; }

    public Set<String> noTerminales() { return Collections.unmodifiableSet(noTerminales); }

    public Set<String> terminales() { return Collections.unmodifiableSet(terminales); }

    public String inicial() { return inicial; }

    public boolean esNoTerminal(String s) { return noTerminales.contains(s); }

    public List<Produccion> produccionesDe(String noTerminal) {
        return producciones.stream().filter(p -> p.izquierda().equals(noTerminal)).toList();
    }

    /** Texto BNF agrupado por no terminal (A → α | β), para mostrar. */
    public String comoTexto() {
        StringBuilder sb = new StringBuilder();
        int ancho = noTerminales.stream().mapToInt(String::length).max().orElse(0);
        for (String a : noTerminales) {
            List<Produccion> ps = produccionesDe(a);
            for (int i = 0; i < ps.size(); i++) {
                String cabeza = i == 0 ? a + " ".repeat(ancho - a.length()) + " → " : " ".repeat(ancho) + " | ";
                sb.append(cabeza).append(ps.get(i).cuerpo()).append('\n');
            }
        }
        return sb.toString();
    }

    /** Lista de símbolos separados, útil para pruebas. */
    public static List<String> simbolos(String cadena) {
        return Arrays.asList(cadena.strip().split("\\s+"));
    }
}
