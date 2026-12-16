package com.compilapapu.errores;

/**
 * Error o advertencia detectado en cualquiera de las fases del compilador.
 *
 * @param fase        "Léxico", "Sintáctico" o "Semántico"
 * @param linea       línea (desde 1)
 * @param columna     columna (desde 1)
 * @param mensaje     descripción para el usuario
 * @param advertencia true si es solo una advertencia (no impide compilar)
 * @param deBloque    true si es una línea de un bloque que quedó inválido por otro error (como
 *                    Java, que marca todo lo que un error dejó roto); no es un error aparte
 * @param tramo       el pedazo de código que el error deja inválido (todo un bloque { }, un acorde
 *                    sin cerrar...), para subrayarlo completo en el editor; null si basta con
 *                    marcar el lugar del error
 */
public record ErrorCompilacion(String fase, int linea, int columna, String mensaje, boolean advertencia,
                               boolean deBloque, Tramo tramo) {

    /**
     * Pedazo del código, de (linea, columna) a (lineaFin, columnaFin). Las columnas empiezan en 1
     * y columnaFin es la primera columna que ya NO está en el tramo.
     */
    public record Tramo(int linea, int columna, int lineaFin, int columnaFin) { }

    /** Crea un error (no advertencia). */
    public ErrorCompilacion(String fase, int linea, int columna, String mensaje) {
        this(fase, linea, columna, mensaje, false, false, null);
    }

    /** Crea un error o una advertencia. */
    public ErrorCompilacion(String fase, int linea, int columna, String mensaje, boolean advertencia) {
        this(fase, linea, columna, mensaje, advertencia, false, null);
    }

    /** El mismo error, con el pedazo de código que deja inválido. */
    public ErrorCompilacion conTramo(Tramo t) {
        return new ErrorCompilacion(fase, linea, columna, mensaje, advertencia, deBloque, t);
    }

    @Override
    public String toString() {
        return (advertencia ? "Advertencia " : "Error ") + fase.toLowerCase()
                + " [" + linea + ":" + columna + "] " + mensaje;
    }
}
