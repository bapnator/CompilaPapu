package com.compilapapu.generador;

/**
 * Árbol de una expresión regular, ya analizada por {@link ParserER}.
 *
 * Definición formal usada (sobre un alfabeto Σ):
 *  - a          un símbolo (aquí, un conjunto de caracteres)
 *  - r s        concatenación
 *  - r | s      unión (alternativa)
 *  - r*         cerradura de Kleene
 *  - r+ = r r*  y   r? = r | ε   (operadores derivados)
 */
public sealed interface NodoER {

    record Simbolo(ConjuntoCaracteres conjunto) implements NodoER { }

    record Concatenacion(NodoER izquierda, NodoER derecha) implements NodoER { }

    record Alternativa(NodoER izquierda, NodoER derecha) implements NodoER { }

    record Estrella(NodoER interior) implements NodoER { }

    record Mas(NodoER interior) implements NodoER { }

    record Opcional(NodoER interior) implements NodoER { }
}
