package com.compilapapu.ast;

import java.util.List;

/** Raíz del árbol: la lista de sentencias del archivo. */
public record Programa(List<Sentencia> sentencias, int linea, int columna) implements Nodo {

    @Override public String etiqueta() { return "programa"; }

    @Override public List<Nodo> hijos() { return Nodo.lista(sentencias); }
}
