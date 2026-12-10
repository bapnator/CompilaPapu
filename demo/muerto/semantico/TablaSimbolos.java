package com.compilapapu.semantico;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tabla de símbolos con ámbitos anidados (pila de ámbitos).
 * El ámbito global se abre al crear la tabla; cada bloque "si" abre uno nuevo.
 */
public class TablaSimbolos {

    private final Deque<Map<String, Simbolo>> ambitos = new ArrayDeque<>();
    private final Deque<String> nombresAmbito = new ArrayDeque<>();
    /** Todos los símbolos declarados, en orden, para mostrarlos en el IDE. */
    private final List<Simbolo> historial = new ArrayList<>();

    public TablaSimbolos() {
        abrirAmbito("global");
    }

    public void abrirAmbito(String nombre) {
        ambitos.push(new LinkedHashMap<>());
        nombresAmbito.push(nombre);
    }

    /** Cierra el ámbito actual y devuelve los símbolos que tenía. */
    public List<Simbolo> cerrarAmbito() {
        nombresAmbito.pop();
        return new ArrayList<>(ambitos.pop().values());
    }

    public int nivelActual() { return ambitos.size() - 1; }

    public String nombreAmbitoActual() { return nombresAmbito.peek(); }

    /** Busca desde el ámbito más interno hacia el global. */
    public Simbolo buscar(String nombre) {
        for (Map<String, Simbolo> ambito : ambitos) {
            Simbolo s = ambito.get(nombre);
            if (s != null) return s;
        }
        return null;
    }

    public void declarar(Simbolo simbolo) {
        ambitos.peek().put(simbolo.getNombre(), simbolo);
        historial.add(simbolo);
    }

    public List<Simbolo> getHistorial() { return historial; }
}
