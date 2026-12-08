package com.compilapapu.lexico;

/** Tipos de token del lenguaje (sección 3.1 del documento). */
public enum TipoToken {
    // Palabras reservadas: configuración y estructuras
    KW_TITULO,
    KW_TEMPO,
    KW_COMPAS,
    KW_ESCALA,
    KW_REPETIR,
    KW_TRANSPONER,
    KW_SI,
    KW_SINO,
    TIPO_DATO,      // entero, texto, logico, frase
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
    CADENA,
    BOOLEANO,       // verdadero, falso

    // Identificadores
    ID,

    // Operadores
    OP_ASIG,        // =
    OP_SUMA,        // +
    OP_RESTA,       // -
    OP_MULT,        // *
    OP_DIV,         // /
    OP_IGUAL,       // ==
    OP_DIFERENTE,   // !=
    OP_MENOR,       // <
    OP_MAYOR,       // >
    OP_MENOR_IGUAL, // <=
    OP_MAYOR_IGUAL, // >=
    OP_Y,           // y
    OP_O,           // o
    OP_NO,          // no
    LIGADURA,       // ~

    // Delimitadores
    BARRA_COMPAS,
    LLAVE_IZQ,
    LLAVE_DER,
    CORCHETE_IZQ,
    CORCHETE_DER,
    PAR_IZQ,
    PAR_DER,
    COMA,

    // Comentarios
    COMENTARIO,

    /** Marca de fin de archivo. No la genera el léxico; la agrega el sintáctico. */
    FIN
}
