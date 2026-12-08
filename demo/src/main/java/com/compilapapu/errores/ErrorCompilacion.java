package com.compilapapu.errores;

/**
 * Error o advertencia detectado en cualquiera de las fases del compilador.
 *
 * @param fase        "Léxico", "Sintáctico" o "Semántico"
 * @param linea       línea (desde 1)
 * @param columna     columna (desde 1)
 * @param mensaje     descripción para el usuario
 * @param advertencia true si es solo una advertencia (no impide compilar)
 */
public record ErrorCompilacion(String fase, int linea, int columna, String mensaje, boolean advertencia) {

    /** Crea un error (no advertencia). */
    public ErrorCompilacion(String fase, int linea, int columna, String mensaje) {
        this(fase, linea, columna, mensaje, false);
    }

    @Override
    public String toString() {
        return (advertencia ? "Advertencia " : "Error ") + fase.toLowerCase()
                + " [" + linea + ":" + columna + "] " + mensaje;
    }
}
