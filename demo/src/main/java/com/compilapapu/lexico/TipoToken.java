package com.compilapapu.lexico;

/**
 * Tipos de token del lenguaje (sección 2 de docs/especificacion.md), cada uno con
 * su código numérico. Los códigos se agrupan por categoría léxica:
 * <pre>
 *   100–199  palabras reservadas         500–599  operadores
 *   200–299  elementos musicales         600–699  delimitadores
 *   300–399  literales                   700–799  comentarios
 *   400–499  identificadores             900      marcador de error léxico
 *                                          0      fin de archivo
 * </pre>
 */
public enum TipoToken {
    // Palabras reservadas: configuración y estructuras
    KW_TITULO(101),
    KW_TEMPO(102),
    KW_COMPAS(103),
    KW_ESCALA(104),
    KW_REPETIR(105),
    KW_TRANSPONER(106),
    KW_SI(107),
    KW_SINO(108),
    TIPO_DATO(109),      // entero, texto, logico, frase
    INSTRUMENTO(110),
    TONICA(111),
    MODO(112),
    KW_REPETICION(113),  // repeticion { piano = {C, D, E} }  (bucle sin fin)

    // Elementos musicales y expresivos
    NOTA(201),
    SILENCIO(202),
    DURACION(203),
    CIFRA_COMPAS(204),
    DINAMICA(205),
    NOTA_LETRA(206),     // C, D, E, F, G, A, B (también en minúscula), con # o b y octava 0-8

    // Literales
    ENTERO(301),
    REPETICION(302),
    CADENA(303),
    BOOLEANO(304),       // verdadero, falso

    // Identificadores
    ID(401),

    // Operadores
    OP_ASIG(501),        // =
    OP_SUMA(502),        // +
    OP_RESTA(503),       // -
    OP_MULT(504),        // *
    OP_DIV(505),         // /
    OP_IGUAL(506),       // ==
    OP_DIFERENTE(507),   // !=
    OP_MENOR(508),       // <
    OP_MAYOR(509),       // >
    OP_MENOR_IGUAL(510), // <=
    OP_MAYOR_IGUAL(511), // >=
    OP_Y(512),           // y
    OP_O(513),           // o
    OP_NO(514),          // no
    LIGADURA(515),       // ~

    // Delimitadores
    BARRA_COMPAS(601),
    LLAVE_IZQ(602),
    LLAVE_DER(603),
    CORCHETE_IZQ(604),
    CORCHETE_DER(605),
    PAR_IZQ(606),
    PAR_DER(607),
    COMA(608),

    // Comentarios
    COMENTARIO(701),

    /**
     * Marcador de un lexema que el léxico rechazó. No lo genera el léxico; lo agrega el
     * sintáctico donde hubo un error léxico, para no reportar errores en cascada.
     */
    ERROR_LEXICO(900),

    /** Marca de fin de archivo. No la genera el léxico; la agrega el sintáctico. */
    FIN(0);

    private final int codigo;

    TipoToken(int codigo) {
        this.codigo = codigo;
    }

    /** Código numérico del token (ver la tabla en la documentación de la clase). */
    public int codigo() { return codigo; }

    /** Categoría léxica según el rango del código. */
    public String categoria() {
        return switch (codigo / 100) {
            case 1 -> "Palabra reservada";
            case 2 -> "Elemento musical";
            case 3 -> "Literal";
            case 4 -> "Identificador";
            case 5 -> "Operador";
            case 6 -> "Delimitador";
            case 7 -> "Comentario";
            case 9 -> "Error léxico";
            default -> "Fin de archivo";
        };
    }
}
