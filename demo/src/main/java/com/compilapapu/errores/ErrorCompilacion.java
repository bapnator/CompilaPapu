package com.compilapapu.errores;

/**
 * Error detectado en cualquiera de las fases del compilador.
 *
 * @param fase    "Léxico", "Sintáctico" o "Semántico"
 * @param linea   línea del error (desde 1)
 * @param columna columna del error (desde 1)
 * @param mensaje descripción para el usuario
 */
public record ErrorCompilacion(String fase, int linea, int columna, String mensaje) {

    @Override
    public String toString() {
        return "Error " + fase.toLowerCase() + " [" + linea + ":" + columna + "] " + mensaje;
    }
}
