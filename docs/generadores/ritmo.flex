/*
 * Especificación léxica del lenguaje .ritmo para JFlex (https://jflex.de).
 *
 * EJEMPLO DE REFERENCIA: no se ha compilado. El proyecto no depende de JFlex.
 * Es la misma especificación que generador/EspecificacionRitmo.java, escrita en
 * el formato de JFlex, para comparar el generador propio con uno real.
 *
 * Generar:  java -jar jflex-full-1.9.1.jar ritmo.flex -d <carpeta>
 */
package com.compilapapu.jflex;

import com.compilapapu.errores.ErrorCompilacion;
import com.compilapapu.lexico.TipoToken;
import com.compilapapu.lexico.Token;

import java.util.ArrayList;
import java.util.List;

%%

%class LexerRitmo
%public
%unicode
%line
%column
%type Token

%{
    /** Errores léxicos encontrados (el análisis continúa después de cada uno). */
    public final List<ErrorCompilacion> errores = new ArrayList<>();

    private Token token(TipoToken tipo) {
        return new Token(tipo, yytext(), yyline + 1, yycolumn + 1);
    }

    private void error(String mensaje) {
        errores.add(new ErrorCompilacion("Léxico", yyline + 1, yycolumn + 1, mensaje));
    }

    private void errorGrado() {
        if (yytext().charAt(0) == '0') {
            error("El silencio '0' no lleva alteración ni cambio de octava: '" + yytext() + "'");
        } else {
            error("Grado fuera de escala '" + yytext() + "' (usa 1 a 7)");
        }
    }
%}

/* ---------------------------------------------------------------- macros */
FIGURA      = 1|2|4|8|16
/* NOTA = [1-7](#|b)?(\^+|_+)? dividida según cómo termina (regla 7 de desempate) */
NOTA_A      = [1-7]((#|b)?\^+|#)?
NOTA_B      = [1-7](#|b)?_+|[1-7]b
GRADO_MAL_A = [089]((#|b)?\^+|#)
GRADO_MAL_B = [089]((#|b)?_+|b)
PALABRA     = [a-zA-Z0-9]

%%

/* ---------------------------------------------------------------- reglas
 * JFlex usa el lexema más largo; con empate, gana la regla que va primero. */

[ \t\n\r]+                  { /* se descarta */ }
"//"[^\n]*                  { return token(TipoToken.COMENTARIO); }

\"[^\"\n]*\"                { return token(TipoToken.CADENA); }
\"[^\"\n]*                  { error("Falta la comilla de cierre"); }

":"({FIGURA})"."?           { return token(TipoToken.DURACION); }
":"([0-9]+"."?)?            {
                              if (yylength() == 1) error("Duración no válida: falta la figura después de ':' (usa 1, 2, 4, 8 o 16)");
                              else error("Duración no válida '" + yytext() + "' (usa 1, 2, 4, 8 o 16)");
                            }

[1-9][0-9]*"/"({FIGURA})    { return token(TipoToken.CIFRA_COMPAS); }
[0-9]+"/"[0-9]+             {
                              if (yytext().startsWith("0")) error("Numerador de compás no válido '" + yytext() + "'");
                              else error("Denominador de compás no válido '" + yytext() + "' (usa 1, 2, 4, 8 o 16)");
                            }

/* Nota que termina en b o _ pegada a una letra o dígito: se regresa un carácter
 * ("7bajo" → NOTA 7 + ID bajo). La parte después de '/' es contexto posterior. */
{NOTA_B}/{PALABRA}          { yypushback(1); return token(TipoToken.NOTA); }
{NOTA_A}|{NOTA_B}           { return token(TipoToken.NOTA); }
"0"                         { return token(TipoToken.SILENCIO); }
[89]|[0-9][0-9]+            { return token(TipoToken.ENTERO); }
{GRADO_MAL_B}/{PALABRA}     {
                              yypushback(1);
                              if (yylength() == 1) return token(yytext().equals("0") ? TipoToken.SILENCIO : TipoToken.ENTERO);
                              errorGrado();
                            }
{GRADO_MAL_A}|{GRADO_MAL_B} { errorGrado(); }

/* palabras reservadas: antes que ID */
"titulo"                    { return token(TipoToken.KW_TITULO); }
"tempo"                     { return token(TipoToken.KW_TEMPO); }
"compas"                    { return token(TipoToken.KW_COMPAS); }
"escala"                    { return token(TipoToken.KW_ESCALA); }
"repetir"                   { return token(TipoToken.KW_REPETIR); }
"transponer"                { return token(TipoToken.KW_TRANSPONER); }
"si"                        { return token(TipoToken.KW_SI); }
"sino"                      { return token(TipoToken.KW_SINO); }
"repeticion"                { return token(TipoToken.KW_REPETICION); }
"entero"|"texto"|"logico"|"frase"   { return token(TipoToken.TIPO_DATO); }
"verdadero"|"falso"         { return token(TipoToken.BOOLEANO); }
"y"                         { return token(TipoToken.OP_Y); }
"o"                         { return token(TipoToken.OP_O); }
"no"                        { return token(TipoToken.OP_NO); }
"piano"|"guitarra"|"bajo"|"sintetizador"|"cuadrada"|"triangular"|"sierra"|"ruido"
                            { return token(TipoToken.INSTRUMENTO); }
"mayor"|"menor"             { return token(TipoToken.MODO); }
"pp"|"p"|"mp"|"mf"|"f"|"ff" { return token(TipoToken.DINAMICA); }

("do"|"re"|"mi"|"fa"|"sol"|"la"|"si")("#"|"b")?   { return token(TipoToken.TONICA); }
"x"[1-9][0-9]*              { return token(TipoToken.REPETICION); }
/* después de DINAMICA: "f" sola es forte; "F", "f#" y "fb" son notas */
[A-Ga-g]("#"|"b")?[0-8]?    { return token(TipoToken.NOTA_LETRA); }
[a-zA-Z_][a-zA-Z0-9_]*      { return token(TipoToken.ID); }

/* operadores */
"=="                        { return token(TipoToken.OP_IGUAL); }
"="                         { return token(TipoToken.OP_ASIG); }
"!="                        { return token(TipoToken.OP_DIFERENTE); }
"!"                         { error("Carácter no reconocido '!' (¿quisiste escribir '!='?)"); }
"<="                        { return token(TipoToken.OP_MENOR_IGUAL); }
">="                        { return token(TipoToken.OP_MAYOR_IGUAL); }
"<"                         { return token(TipoToken.OP_MENOR); }
">"                         { return token(TipoToken.OP_MAYOR); }
"+"                         { return token(TipoToken.OP_SUMA); }
"-"                         { return token(TipoToken.OP_RESTA); }
"*"                         { return token(TipoToken.OP_MULT); }
"/"                         { return token(TipoToken.OP_DIV); }
"~"                         { return token(TipoToken.LIGADURA); }

/* delimitadores */
"|"                         { return token(TipoToken.BARRA_COMPAS); }
"{"                         { return token(TipoToken.LLAVE_IZQ); }
"}"                         { return token(TipoToken.LLAVE_DER); }
"["                         { return token(TipoToken.CORCHETE_IZQ); }
"]"                         { return token(TipoToken.CORCHETE_DER); }
"("                         { return token(TipoToken.PAR_IZQ); }
")"                         { return token(TipoToken.PAR_DER); }
","                         { return token(TipoToken.COMA); }

/* cualquier otro carácter */
[^]                         { error("Carácter no reconocido '" + yytext() + "'"); }
