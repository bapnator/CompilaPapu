package com.compilapapu.generador;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Autómata finito no determinista con transiciones ε, construido con el
 * método de Thompson a partir de expresiones regulares.
 *
 * M = (Q, Σ, δ, q0, F) donde δ: Q × (Σ ∪ {ε}) → P(Q).
 * Cada estado final guarda el número de la regla (token) que reconoce.
 */
public final class AFND {

    /** Transición etiquetada con un conjunto de caracteres, o ε si {@code simbolo} es null. */
    public record Transicion(ConjuntoCaracteres simbolo, int destino) {
        public boolean esEpsilon() { return simbolo == null; }
    }

    private record Fragmento(int inicio, int fin) { }

    private final List<List<Transicion>> transiciones = new ArrayList<>();
    private final Map<Integer, Integer> aceptacion = new HashMap<>();
    private int inicial;

    private AFND() { }

    /**
     * Construye el AFND de un conjunto de reglas: un estado inicial nuevo con
     * transiciones ε hacia el AFND de cada regla (si hay una sola regla, se usa directo).
     */
    public static AFND deReglas(List<NodoER> arboles) {
        AFND a = new AFND();
        if (arboles.size() == 1) {
            Fragmento f = a.construir(arboles.get(0));
            a.inicial = f.inicio();
            a.aceptacion.put(f.fin(), 0);
        } else {
            a.inicial = a.nuevoEstado();
            for (int i = 0; i < arboles.size(); i++) {
                Fragmento f = a.construir(arboles.get(i));
                a.agregar(a.inicial, null, f.inicio());
                a.aceptacion.put(f.fin(), i);
            }
        }
        return a.renumerado();
    }

    // ------------------------------------------------------------------ método de Thompson

    private Fragmento construir(NodoER n) {
        if (n instanceof NodoER.Simbolo s) {
            int i = nuevoEstado(), f = nuevoEstado();
            agregar(i, s.conjunto(), f);
            return new Fragmento(i, f);
        }
        if (n instanceof NodoER.Concatenacion c) {
            Fragmento a = construir(c.izquierda());
            Fragmento b = construir(c.derecha());
            agregar(a.fin(), null, b.inicio());
            return new Fragmento(a.inicio(), b.fin());
        }
        if (n instanceof NodoER.Alternativa alt) {
            int i = nuevoEstado();
            Fragmento a = construir(alt.izquierda());
            Fragmento b = construir(alt.derecha());
            int f = nuevoEstado();
            agregar(i, null, a.inicio());
            agregar(i, null, b.inicio());
            agregar(a.fin(), null, f);
            agregar(b.fin(), null, f);
            return new Fragmento(i, f);
        }
        if (n instanceof NodoER.Estrella e) return cerradura(e.interior(), true, true);
        if (n instanceof NodoER.Mas m) return cerradura(m.interior(), false, true);
        if (n instanceof NodoER.Opcional o) return cerradura(o.interior(), true, false);
        throw new IllegalStateException("Nodo desconocido " + n);
    }

    /**
     * r* (puedeSaltar y repite), r+ (solo repite) o r? (solo puede saltar).
     */
    private Fragmento cerradura(NodoER interior, boolean puedeSaltar, boolean repite) {
        int i = nuevoEstado();
        Fragmento a = construir(interior);
        int f = nuevoEstado();
        agregar(i, null, a.inicio());
        if (puedeSaltar) agregar(i, null, f);
        if (repite) agregar(a.fin(), null, a.inicio());
        agregar(a.fin(), null, f);
        return new Fragmento(i, f);
    }

    private int nuevoEstado() {
        transiciones.add(new ArrayList<>());
        return transiciones.size() - 1;
    }

    private void agregar(int desde, ConjuntoCaracteres simbolo, int hasta) {
        transiciones.get(desde).add(new Transicion(simbolo, hasta));
    }

    /** Renumera los estados en el orden en que se visitan desde el inicial (el inicial queda como 0). */
    private AFND renumerado() {
        int[] nuevo = new int[transiciones.size()];
        java.util.Arrays.fill(nuevo, -1);
        List<Integer> orden = new ArrayList<>();
        Deque<Integer> cola = new ArrayDeque<>();
        cola.add(inicial);
        nuevo[inicial] = 0;
        orden.add(inicial);
        while (!cola.isEmpty()) {
            int e = cola.poll();
            for (Transicion t : transiciones.get(e)) {
                if (nuevo[t.destino()] < 0) {
                    nuevo[t.destino()] = orden.size();
                    orden.add(t.destino());
                    cola.add(t.destino());
                }
            }
        }
        AFND r = new AFND();
        for (int viejo : orden) {
            int e = r.nuevoEstado();
            for (Transicion t : transiciones.get(viejo)) r.agregar(e, t.simbolo(), nuevo[t.destino()]);
            Integer regla = aceptacion.get(viejo);
            if (regla != null) r.aceptacion.put(e, regla);
        }
        r.inicial = 0;
        return r;
    }

    // ------------------------------------------------------------------ consultas

    public int numEstados() { return transiciones.size(); }

    public int inicial() { return inicial; }

    public List<Transicion> transiciones(int estado) { return transiciones.get(estado); }

    /** Regla que acepta el estado, o null si no es final. */
    public Integer aceptacion(int estado) { return aceptacion.get(estado); }

    /** Cerradura-ε: todos los estados alcanzables desde {@code estados} usando solo transiciones ε. */
    public BitSet cerraduraEpsilon(BitSet estados) {
        BitSet r = (BitSet) estados.clone();
        Deque<Integer> pila = new ArrayDeque<>();
        estados.stream().forEach(pila::push);
        while (!pila.isEmpty()) {
            int e = pila.pop();
            for (Transicion t : transiciones.get(e)) {
                if (t.esEpsilon() && !r.get(t.destino())) {
                    r.set(t.destino());
                    pila.push(t.destino());
                }
            }
        }
        return r;
    }

    /** mover(T, c): estados a los que se llega desde T leyendo el carácter c. */
    public BitSet mover(BitSet estados, int c) {
        BitSet r = new BitSet();
        estados.stream().forEach(e -> {
            for (Transicion t : transiciones.get(e)) {
                if (!t.esEpsilon() && t.simbolo().contiene(c)) r.set(t.destino());
            }
        });
        return r;
    }

    /** Todos los conjuntos de caracteres que aparecen en las transiciones. */
    public List<ConjuntoCaracteres> simbolos() {
        List<ConjuntoCaracteres> r = new ArrayList<>();
        for (List<Transicion> lista : transiciones) {
            for (Transicion t : lista) if (!t.esEpsilon() && !r.contains(t.simbolo())) r.add(t.simbolo());
        }
        return r;
    }
}
