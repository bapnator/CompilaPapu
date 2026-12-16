package com.compilapapu.generador;

import com.compilapapu.lexico.AnalizadorLexico;
import com.compilapapu.lexico.CaracteresInvalidos;

import java.util.List;

import static com.compilapapu.lexico.TipoToken.*;

/**
 * Especificación léxica del lenguaje .ritmo para el {@link GeneradorLexico}.
 * Es el equivalente a un archivo .flex: cada regla es "expresión regular → acción".
 *
 * El ORDEN importa: si dos reglas reconocen el mismo lexema (mismo largo),
 * gana la que está primero. Por eso las palabras reservadas van antes que ID.
 * Las reglas de error van después de la regla correcta, para que solo se usen
 * cuando el lexema bien formado no aplica.
 *
 * El analizador que se genera produce exactamente los mismos tokens y errores
 * que el analizador escrito a mano ({@link com.compilapapu.lexico.AnalizadorLexico}).
 */
public final class EspecificacionRitmo {

    private static final String FIGURAS = "(1|2|4|8|16)";
    /** Regla 7: lo que no puede ir pegado después de un número, nota, duración o cifra de compás. */
    private static final String PEGADO = "[a-zA-Z0-9_#\\^]*";
    private static final String INICIO_PEGADO = "[a-zA-Z_#\\^]";

    private static AnalizadorGenerado analizador;

    private EspecificacionRitmo() { }

    public static List<Regla> reglas() {
        return List.of(
                // ---- se descartan
                Regla.descartar("ESPACIO", "[ \\t\\n\\r]+"),
                Regla.token(COMENTARIO, "//[^\\n]*"),

                // ---- literales de texto
                Regla.token(CADENA, "\"[^\"\\n]*\""),
                Regla.error("ERROR_CADENA", "\"[^\"\\n]*", lex -> "Falta la comilla de cierre"),

                // ---- elementos musicales
                Regla.token(DURACION, ":" + FIGURAS + "\\.?"),
                Regla.error("ERROR_DURACION", ":([0-9]+\\.?)?", lex -> lex.equals(":")
                        ? "Duración no válida: falta la figura después de ':' (usa 1, 2, 4, 8 o 16)"
                        : "Duración no válida '" + lex + "' (usa 1, 2, 4, 8 o 16)"),
                Regla.error("ERROR_PEGADO", ":[0-9]+\\.?" + INICIO_PEGADO + PEGADO, AnalizadorLexico::malFormado),
                // ":a16": algo pegado a ':' en lugar de la figura → una sola duración mal escrita
                Regla.error("ERROR_DURACION", ":" + INICIO_PEGADO + PEGADO,
                        lex -> "Duración no válida '" + lex + "' (usa 1, 2, 4, 8 o 16)"),

                Regla.token(CIFRA_COMPAS, "[1-9][0-9]*/" + FIGURAS).verificando(EspecificacionRitmo::numeradorGrande),
                Regla.error("ERROR_COMPAS", "[0-9]+/[0-9]+", lex -> lex.startsWith("0")
                        ? "Numerador de compás no válido '" + lex + "'"
                        : "Denominador de compás no válido '" + lex + "' (usa 1, 2, 4, 8 o 16)"),
                Regla.error("ERROR_PEGADO", "[0-9]+/[0-9]+" + INICIO_PEGADO + PEGADO, AnalizadorLexico::malFormado),

                Regla.token(NOTA, "[1-7](#|b)?(\\^+|_+)?"),
                Regla.token(SILENCIO, "0"),
                Regla.token(ENTERO, "[89]|[0-9][0-9]+").verificando(EspecificacionRitmo::enteroGrande),
                Regla.error("ERROR_GRADO", "[089]((#|b)(\\^+|_+)?|\\^+|_+)", EspecificacionRitmo::errorGrado),
                // Regla 7: va después de las reglas de dígitos, así solo gana cuando el lexema
                // es más largo que el bien formado ("12abc", "140bpm", "1#b", "1^_", "7bajo")
                Regla.error("ERROR_PEGADO", "[0-9]" + PEGADO, AnalizadorLexico::malFormado),

                // ---- palabras reservadas (antes que ID)
                Regla.token(KW_TITULO, "titulo"),
                Regla.token(KW_TEMPO, "tempo"),
                Regla.token(KW_COMPAS, "compas"),
                Regla.token(KW_ESCALA, "escala"),
                Regla.token(KW_REPETIR, "repetir"),
                Regla.token(KW_TRANSPONER, "transponer"),
                Regla.token(KW_SI, "si"),
                Regla.token(KW_SINO, "sino"),
                Regla.token(KW_REPETICION, "repeticion"),
                Regla.token(TIPO_DATO, "entero|texto|logico|frase"),
                Regla.token(BOOLEANO, "verdadero|falso"),
                Regla.token(OP_Y, "y"),
                Regla.token(OP_O, "o"),
                Regla.token(OP_NO, "no"),
                Regla.token(INSTRUMENTO, "piano|guitarra|bajo|sintetizador|cuadrada|triangular|sierra|ruido"),
                Regla.token(MODO, "mayor|menor"),
                Regla.token(DINAMICA, "pp|p|mp|mf|f|ff"),

                Regla.token(TONICA, "(do|re|mi|fa|sol|la|si)(#|b)?"),
                Regla.token(REPETICION, "x[1-9][0-9]*").verificando(lex -> enteroGrande(lex.substring(1)) == null
                        ? null : AnalizadorLexico.numeroGrande(lex)),
                // después de DINAMICA: "f" sola es forte; "f#", "fb" y "F" son notas
                Regla.token(NOTA_LETRA, "[A-Ga-g](#|b)?[0-8]?"),
                // antes de ID: "C9" o "Bb12" parecen notas, pero la octava no es de 0 a 8
                Regla.error("ERROR_OCTAVA", "[A-Ga-g](#|b)?(9|[0-9][0-9]+)", AnalizadorLexico::octavaFuera),
                // antes de ID: "fff", "fffffffff" son dinámicas mal escritas, no nombres
                Regla.error("ERROR_DINAMICA", "[pmf][pmf][pmf]+", AnalizadorLexico::dinamicaNoValida),
                Regla.token(ID, "[a-zA-Z_][a-zA-Z0-9_]*"),

                // ---- operadores
                Regla.token(OP_IGUAL, "=="),
                Regla.token(OP_ASIG, "="),
                Regla.token(OP_DIFERENTE, "!="),
                Regla.error("ERROR_EXCLAMACION", "!", lex -> CaracteresInvalidos.noReconocido('!')),
                Regla.token(OP_MENOR_IGUAL, "<="),
                Regla.token(OP_MAYOR_IGUAL, ">="),
                Regla.token(OP_MENOR, "<"),
                Regla.token(OP_MAYOR, ">"),
                Regla.token(OP_SUMA, "\\+"),
                Regla.token(OP_RESTA, "-"),
                Regla.token(OP_MULT, "\\*"),
                Regla.token(OP_DIV, "/"),
                Regla.token(LIGADURA, "~"),

                // ---- delimitadores
                Regla.token(BARRA_COMPAS, "\\|"),
                Regla.token(LLAVE_IZQ, "{"),
                Regla.token(LLAVE_DER, "}"),
                Regla.token(CORCHETE_IZQ, "\\["),
                Regla.token(CORCHETE_DER, "\\]"),
                Regla.token(PAR_IZQ, "\\("),
                Regla.token(PAR_DER, "\\)"),
                Regla.token(COMA, ",")
        );
    }

    private static String enteroGrande(String lex) {
        return AnalizadorLexico.cabeEnEntero(lex) ? null : AnalizadorLexico.numeroGrande(lex);
    }

    private static String numeradorGrande(String lex) {
        String numerador = lex.substring(0, lex.indexOf('/'));
        return AnalizadorLexico.cabeEnEntero(numerador) ? null : AnalizadorLexico.numeroGrande(numerador);
    }

    private static String errorGrado(String lex) {
        return lex.charAt(0) == '0'
                ? "El silencio '0' no lleva alteración ni cambio de octava: '" + lex + "'"
                : "Grado fuera de escala '" + lex + "' (usa 1 a 7)";
    }

    /** Analizador generado para .ritmo (se construye una sola vez). */
    public static synchronized AnalizadorGenerado analizador() {
        if (analizador == null) analizador = GeneradorLexico.generar(reglas());
        return analizador;
    }
}
