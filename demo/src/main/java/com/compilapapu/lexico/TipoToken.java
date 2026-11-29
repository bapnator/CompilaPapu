package com.compilapapu.lexico;

/** Tipos de token del lenguaje (sección 3.1 del documento). */
public enum TipoToken {
    // Palabras reservadas
    KW_TITULO,
    KW_TEMPO,
    KW_COMPAS,
    KW_ESCALA,
    KW_REPETIR,
    KW_TRANSPONER,
    INSTRUMENTO,
    TONICA,
    MODO,

    // Elementos musicales
    NOTA,
    SILENCIO,
    DURACION,
    CIFRA_COMPAS,

    // Elementos expresivos
    DINAMICA,

    // Literales
    ENTERO,
    REPETICION,
    DESPLAZAMIENTO,
    CADENA,

    // Identificadores
    ID,

    // Operadores
    OP_ASIG,
    LIGADURA,

    // Delimitadores
    BARRA_COMPAS,
    LLAVE_IZQ,
    LLAVE_DER,
    CORCHETE_IZQ,
    CORCHETE_DER,
    COMA,

    // Comentarios
    COMENTARIO
}
