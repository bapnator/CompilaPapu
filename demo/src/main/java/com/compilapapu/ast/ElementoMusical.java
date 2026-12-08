package com.compilapapu.ast;

import java.util.List;

/** Elementos que pueden aparecer dentro de un bloque musical { ... }. */
public sealed interface ElementoMusical extends Nodo {

    /**
     * Nota, acorde o silencio, con duración opcional.
     * Un silencio es un evento con la única "nota" "0".
     *
     * @param duracion por ejemplo ":4" o ":8."; null si no se escribió
     */
    record Evento(List<String> notas, boolean acorde, String duracion, int linea, int columna)
            implements ElementoMusical {

        public boolean esSilencio() { return !acorde && notas.get(0).equals("0"); }

        @Override
        public String etiqueta() {
            String dur = duracion != null ? duracion : "";
            if (acorde) return "acorde [" + String.join(", ", notas) + "]" + dur;
            if (esSilencio()) return "silencio 0" + dur;
            return "nota " + notas.get(0) + dur;
        }
    }

    /** pp, p, mp, mf, f, ff */
    record Dinamica(String valor, int linea, int columna) implements ElementoMusical {
        @Override public String etiqueta() { return "dinámica " + valor; }
    }

    /** | */
    record Barra(int linea, int columna) implements ElementoMusical {
        @Override public String etiqueta() { return "| fin de compás"; }
    }

    /** ~ */
    record Ligadura(int linea, int columna) implements ElementoMusical {
        @Override public String etiqueta() { return "~ ligadura"; }
    }

    /** repetir x2 { ... }   o   repetir vueltas { ... } */
    record Repetir(Expresion veces, BloqueMusical cuerpo, int linea, int columna) implements ElementoMusical {
        @Override public String etiqueta() { return "repetir"; }
        @Override public List<Nodo> hijos() { return Nodo.lista(veces, cuerpo); }
    }

    /** transponer 2 { ... }   o   transponer -3 { ... } */
    record Transponer(Expresion semitonos, BloqueMusical cuerpo, int linea, int columna) implements ElementoMusical {
        @Override public String etiqueta() { return "transponer"; }
        @Override public List<Nodo> hijos() { return Nodo.lista(semitonos, cuerpo); }
    }

    /** si condicion { ... } sino { ... }   dentro de una pista o frase (sino puede ser null) */
    record Si(Expresion condicion, BloqueMusical entonces, BloqueMusical sino, int linea, int columna)
            implements ElementoMusical {
        @Override public String etiqueta() { return "si"; }
        @Override public List<Nodo> hijos() { return Nodo.lista(condicion, entonces, sino); }
    }

    /** Uso de una variable de tipo frase dentro de la música: coro */
    record Referencia(String nombre, int linea, int columna) implements ElementoMusical {
        @Override public String etiqueta() { return "tocar frase " + nombre; }
    }

    /** Llamada a función que devuelve una frase, tocada dentro de la música: subir(coro, 2) */
    record TocarLlamada(Expresion.Llamada llamada, int linea, int columna) implements ElementoMusical {
        @Override public String etiqueta() { return "tocar resultado de"; }
        @Override public List<Nodo> hijos() { return Nodo.lista(llamada); }
    }
}
