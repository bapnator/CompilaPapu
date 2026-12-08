package com.compilapapu.ast;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Nodo del árbol sintáctico abstracto (AST).
 * Cada nodo sabe en qué línea/columna empieza, qué texto mostrar en el IDE
 * y cuáles son sus hijos.
 */
public interface Nodo {

    int linea();

    int columna();

    /** Texto que se muestra en el árbol del IDE. */
    String etiqueta();

    default List<Nodo> hijos() {
        return List.of();
    }

    /** Une nodos y listas de nodos en una sola lista, ignorando los null. */
    static List<Nodo> lista(Object... partes) {
        List<Nodo> resultado = new ArrayList<>();
        for (Object parte : partes) {
            if (parte instanceof Nodo n) resultado.add(n);
            else if (parte instanceof Collection<?> c) {
                for (Object o : c) if (o instanceof Nodo n) resultado.add(n);
            }
        }
        return resultado;
    }
}
