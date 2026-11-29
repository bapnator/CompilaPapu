package com.compilapapu.lexico;

/**
 * Unidad léxica reconocida en el código fuente.
 *
 * @param tipo    categoría del token
 * @param lexema  texto exacto tal como aparece en el código
 * @param linea   línea donde empieza (desde 1)
 * @param columna columna donde empieza (desde 1)
 */
public record Token(TipoToken tipo, String lexema, int linea, int columna) {
}
