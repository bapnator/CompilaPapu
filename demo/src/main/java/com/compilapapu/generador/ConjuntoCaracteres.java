package com.compilapapu.generador;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Conjunto de caracteres guardado como rangos ordenados [desde, hasta] sin traslape.
 * Es el "símbolo" que etiqueta las transiciones de los autómatas: un solo carácter
 * ('a') o una clase completa ([0-9], [^"\n], ...).
 */
public final class ConjuntoCaracteres {

    public static final int MAX = 0xFFFF;
    public static final ConjuntoCaracteres VACIO = new ConjuntoCaracteres(new int[0]);

    /** Pares desde/hasta: [d0, h0, d1, h1, ...] ordenados y sin traslape. */
    private final int[] rangos;

    private ConjuntoCaracteres(int[] rangos) {
        this.rangos = rangos;
    }

    public static ConjuntoCaracteres de(char c) {
        return new ConjuntoCaracteres(new int[]{c, c});
    }

    public static ConjuntoCaracteres rango(int desde, int hasta) {
        if (desde > hasta) throw new IllegalArgumentException("Rango inválido " + mostrar(desde) + "-" + mostrar(hasta));
        return new ConjuntoCaracteres(new int[]{desde, hasta});
    }

    public ConjuntoCaracteres union(ConjuntoCaracteres otro) {
        List<int[]> pares = new ArrayList<>();
        for (int i = 0; i < rangos.length; i += 2) pares.add(new int[]{rangos[i], rangos[i + 1]});
        for (int i = 0; i < otro.rangos.length; i += 2) pares.add(new int[]{otro.rangos[i], otro.rangos[i + 1]});
        pares.sort((a, b) -> Integer.compare(a[0], b[0]));
        List<int[]> unidos = new ArrayList<>();
        for (int[] p : pares) {
            int[] ultimo = unidos.isEmpty() ? null : unidos.get(unidos.size() - 1);
            if (ultimo != null && p[0] <= ultimo[1] + 1) ultimo[1] = Math.max(ultimo[1], p[1]);
            else unidos.add(new int[]{p[0], p[1]});
        }
        int[] r = new int[unidos.size() * 2];
        for (int i = 0; i < unidos.size(); i++) {
            r[2 * i] = unidos.get(i)[0];
            r[2 * i + 1] = unidos.get(i)[1];
        }
        return new ConjuntoCaracteres(r);
    }

    /** Todos los caracteres (0..MAX) que NO están en este conjunto. */
    public ConjuntoCaracteres complemento() {
        List<Integer> r = new ArrayList<>();
        int siguiente = 0;
        for (int i = 0; i < rangos.length; i += 2) {
            if (rangos[i] > siguiente) { r.add(siguiente); r.add(rangos[i] - 1); }
            siguiente = rangos[i + 1] + 1;
        }
        if (siguiente <= MAX) { r.add(siguiente); r.add(MAX); }
        return new ConjuntoCaracteres(r.stream().mapToInt(Integer::intValue).toArray());
    }

    public boolean contiene(int c) {
        for (int i = 0; i < rangos.length; i += 2) {
            if (c < rangos[i]) return false;
            if (c <= rangos[i + 1]) return true;
        }
        return false;
    }

    public boolean esVacio() { return rangos.length == 0; }

    public int tamano() {
        int n = 0;
        for (int i = 0; i < rangos.length; i += 2) n += rangos[i + 1] - rangos[i] + 1;
        return n;
    }

    /** Copia de los pares desde/hasta. */
    public int[] rangos() { return rangos.clone(); }

    /** Primer carácter del conjunto (sirve como representante de una clase). */
    public int primero() { return rangos[0]; }

    @Override
    public String toString() {
        if (esVacio()) return "∅";
        if (tamano() > MAX / 2) {
            ConjuntoCaracteres c = complemento();
            return c.esVacio() ? "cualquiera" : "[^" + c.interior() + "]";
        }
        if (rangos.length == 2 && rangos[0] == rangos[1]) return mostrar(rangos[0]);
        return "[" + interior() + "]";
    }

    private String interior() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rangos.length; i += 2) {
            int a = rangos[i], b = rangos[i + 1];
            sb.append(mostrar(a));
            if (b == a + 1) sb.append(mostrar(b));
            else if (b > a) sb.append('-').append(mostrar(b));
        }
        return sb.toString();
    }

    /** Forma legible de un carácter: los invisibles se escriben como \n, \t, \r o ␣. */
    public static String mostrar(int c) {
        return switch (c) {
            case '\n' -> "\\n";
            case '\t' -> "\\t";
            case '\r' -> "\\r";
            case ' ' -> "␣";
            default -> String.valueOf((char) c);
        };
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ConjuntoCaracteres c && Arrays.equals(rangos, c.rangos);
    }

    @Override
    public int hashCode() { return Arrays.hashCode(rangos); }
}
