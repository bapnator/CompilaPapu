package com.compilapapu.semantico;

/** Tipos de datos del lenguaje. */
public enum Tipo {
    ENTERO("entero"),
    TEXTO("texto"),
    LOGICO("logico"),
    FRASE("frase"),
    /** Tipo interno: resultado de una expresión con error (evita errores en cascada). */
    ERROR("error");

    private final String nombre;

    Tipo(String nombre) { this.nombre = nombre; }

    public static Tipo desde(String palabra) {
        for (Tipo t : values()) if (t.nombre.equals(palabra)) return t;
        return ERROR;
    }

    @Override
    public String toString() { return nombre; }
}
