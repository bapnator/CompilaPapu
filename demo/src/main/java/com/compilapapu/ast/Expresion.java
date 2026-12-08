package com.compilapapu.ast;

import java.util.List;

/** Expresiones: valores, variables, operaciones y llamadas a funciones. */
public sealed interface Expresion extends Nodo {

    record Entero(int valor, int linea, int columna) implements Expresion {
        @Override public String etiqueta() { return "entero " + valor; }
    }

    record Texto(String valor, int linea, int columna) implements Expresion {
        @Override public String etiqueta() { return "texto \"" + valor + "\""; }
    }

    record Logico(boolean valor, int linea, int columna) implements Expresion {
        @Override public String etiqueta() { return "logico " + (valor ? "verdadero" : "falso"); }
    }

    /** Frase escrita directamente: { 1:4 3:4 5:2 } */
    record Frase(BloqueMusical musica, int linea, int columna) implements Expresion {
        @Override public String etiqueta() { return "frase"; }
        @Override public List<Nodo> hijos() { return musica.hijos(); }
    }

    record Variable(String nombre, int linea, int columna) implements Expresion {
        @Override public String etiqueta() { return "variable " + nombre; }
    }

    /** Operación de dos operandos: + - * / == != < > <= >= y o */
    record Binaria(String operador, Expresion izquierda, Expresion derecha, int linea, int columna)
            implements Expresion {
        @Override public String etiqueta() { return "operación " + operador; }
        @Override public List<Nodo> hijos() { return Nodo.lista(izquierda, derecha); }
    }

    /** Operación de un operando: -x, +x, no x */
    record Unaria(String operador, Expresion operando, int linea, int columna) implements Expresion {
        @Override public String etiqueta() { return "operación " + operador + " (unaria)"; }
        @Override public List<Nodo> hijos() { return Nodo.lista(operando); }
    }

    /** Llamada a función predefinida: invertir(coro), subir(coro, 2) */
    record Llamada(String funcion, List<Expresion> argumentos, int linea, int columna) implements Expresion {
        @Override public String etiqueta() { return "llamada " + funcion + "()"; }
        @Override public List<Nodo> hijos() { return Nodo.lista(argumentos); }
    }
}
