package com.compilapapu.ast;

import java.util.List;

/** Secuencia de elementos musicales entre llaves: { 1:4 3:4 5:2 | } */
public record BloqueMusical(List<ElementoMusical> elementos, int linea, int columna) implements Nodo {

    @Override public String etiqueta() { return "bloque musical"; }

    @Override public List<Nodo> hijos() { return Nodo.lista(elementos); }
}
