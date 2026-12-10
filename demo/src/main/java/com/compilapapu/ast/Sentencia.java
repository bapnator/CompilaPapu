package com.compilapapu.ast;

import java.util.List;

/** Sentencias de nivel superior del programa. */
public sealed interface Sentencia extends Nodo {

    /** titulo = expresion */
    record Titulo(Expresion valor, int linea, int columna) implements Sentencia {
        @Override public String etiqueta() { return "titulo ="; }
        @Override public List<Nodo> hijos() { return Nodo.lista(valor); }
    }

    /** tempo = expresion */
    record Tempo(Expresion valor, int linea, int columna) implements Sentencia {
        @Override public String etiqueta() { return "tempo ="; }
        @Override public List<Nodo> hijos() { return Nodo.lista(valor); }
    }

    /** compas = 4/4 */
    record Compas(String cifra, int linea, int columna) implements Sentencia {
        @Override public String etiqueta() { return "compas = " + cifra; }
    }

    /** escala = do mayor */
    record Escala(String tonica, String modo, int linea, int columna) implements Sentencia {
        @Override public String etiqueta() { return "escala = " + tonica + " " + modo; }
    }

    /** entero vueltas = 2   (el valor es opcional) */
    record Declaracion(String tipo, String nombre, Expresion valor, int linea, int columna) implements Sentencia {
        @Override public String etiqueta() { return "declarar " + tipo + " " + nombre; }
        @Override public List<Nodo> hijos() { return Nodo.lista(valor); }
    }

    /** vueltas = vueltas + 1 */
    record Asignacion(String nombre, Expresion valor, int linea, int columna) implements Sentencia {
        @Override public String etiqueta() { return "asignar " + nombre + " ="; }
        @Override public List<Nodo> hijos() { return Nodo.lista(valor); }
    }

    /** melodia cuadrada { ... } */
    record Pista(String nombre, String instrumento, BloqueMusical cuerpo, int linea, int columna) implements Sentencia {
        @Override public String etiqueta() { return "pista " + nombre + " (" + instrumento + ")"; }
        @Override public List<Nodo> hijos() { return cuerpo.hijos(); }
    }

    /**
     * piano = {C, D:8, E:8, F}   — lista de notas con letra, tocada por un instrumento.
     * Cada nota es un {@link ElementoMusical.Evento} cuyas notas son letras (C, D#, Bb5...).
     */
    record Secuencia(String instrumento, List<ElementoMusical.Evento> notas, int linea, int columna)
            implements Sentencia {
        @Override public String etiqueta() { return instrumento + " = lista de " + notas.size() + " nota(s)"; }
        @Override public List<Nodo> hijos() { return Nodo.lista(notas); }
    }

    /**
     * repeticion { piano = {...}  bajo = {...} }   — las secuencias de adentro suenan juntas y se
     * repiten sin fin; con repeticion x4 { ... } se repiten 4 veces.
     *
     * @param veces número de repeticiones, o null si es un bucle sin fin
     */
    record Bucle(Integer veces, List<Secuencia> secuencias, int linea, int columna) implements Sentencia {
        @Override public String etiqueta() {
            return veces == null ? "repeticion (sin fin)" : "repeticion x" + veces;
        }
        @Override public List<Nodo> hijos() { return Nodo.lista(secuencias); }
    }

    /** si condicion { sentencias } sino { sentencias }   (sino es opcional, puede ser null) */
    record Si(Expresion condicion, List<Sentencia> entonces, List<Sentencia> sino, int linea, int columna)
            implements Sentencia {
        @Override public String etiqueta() { return "si"; }

        @Override
        public List<Nodo> hijos() {
            Grupo cond = new Grupo("condición", Nodo.lista(condicion), linea, columna);
            Grupo ent = new Grupo("entonces", Nodo.lista(entonces), linea, columna);
            if (sino == null) return Nodo.lista(cond, ent);
            return Nodo.lista(cond, ent, new Grupo("sino", Nodo.lista(sino), linea, columna));
        }
    }

    /** Nodo auxiliar solo para agrupar hijos al mostrar el árbol. */
    record Grupo(String nombre, List<Nodo> contenido, int linea, int columna) implements Nodo {
        @Override public String etiqueta() { return nombre; }
        @Override public List<Nodo> hijos() { return contenido; }
    }
}
