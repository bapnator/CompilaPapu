package com.compilapapu.generador;

/**
 * Convierte el texto de una expresión regular en un árbol {@link NodoER}.
 *
 * Sintaxis aceptada (la misma de docs/especificacion.md):
 * <pre>
 *   r|s   alternativa          r*  cero o más        (r)   agrupación
 *   rs    concatenación        r+  uno o más         .     cualquier carácter menos \n
 *                              r?  opcional
 *   [abc] [a-z] [^"\n]   clases de caracteres (con rangos y negación)
 *   \n \t \r             salto de línea, tabulador, retorno
 *   \x                   el carácter x literal (para | * + ? ( ) [ ] \ . ^)
 * </pre>
 * Gramática del analizador (descendente recursivo):
 * <pre>
 *   alternativa   → concatenacion ( '|' concatenacion )*
 *   concatenacion → repeticion+
 *   repeticion    → atomo ( '*' | '+' | '?' )*
 *   atomo         → '(' alternativa ')' | '[' clase ']' | '.' | '\' c | c
 * </pre>
 */
public final class ParserER {

    private final String texto;
    private int pos;

    private ParserER(String texto) {
        this.texto = texto;
    }

    /** @throws IllegalArgumentException si la expresión está mal escrita */
    public static NodoER analizar(String expresion) {
        if (expresion == null || expresion.isEmpty()) throw new IllegalArgumentException("La expresión regular está vacía");
        ParserER p = new ParserER(expresion);
        NodoER n = p.alternativa();
        if (p.pos < expresion.length()) p.error("No se esperaba '" + expresion.charAt(p.pos) + "'");
        return n;
    }

    /** Analiza una clase como "[a-zA-Z0-9]" y devuelve su conjunto de caracteres. */
    public static ConjuntoCaracteres clase(String clase) {
        NodoER n = analizar(clase);
        if (n instanceof NodoER.Simbolo s) return s.conjunto();
        throw new IllegalArgumentException("'" + clase + "' no es una clase de caracteres");
    }

    private NodoER alternativa() {
        NodoER izq = concatenacion();
        while (hay('|')) {
            pos++;
            izq = new NodoER.Alternativa(izq, concatenacion());
        }
        return izq;
    }

    private NodoER concatenacion() {
        if (pos >= texto.length() || hay('|') || hay(')')) error("Falta una expresión (hay una alternativa o grupo vacío)");
        NodoER izq = repeticion();
        while (pos < texto.length() && !hay('|') && !hay(')')) {
            izq = new NodoER.Concatenacion(izq, repeticion());
        }
        return izq;
    }

    private NodoER repeticion() {
        NodoER n = atomo();
        while (pos < texto.length()) {
            char c = texto.charAt(pos);
            if (c == '*') n = new NodoER.Estrella(n);
            else if (c == '+') n = new NodoER.Mas(n);
            else if (c == '?') n = new NodoER.Opcional(n);
            else break;
            pos++;
        }
        return n;
    }

    private NodoER atomo() {
        char c = texto.charAt(pos++);
        switch (c) {
            case '(' -> {
                NodoER dentro = alternativa();
                if (!hay(')')) error("Falta ')'");
                pos++;
                return dentro;
            }
            case '[' -> { return new NodoER.Simbolo(claseInterior()); }
            case '.' -> { return new NodoER.Simbolo(ConjuntoCaracteres.de('\n').complemento()); }
            case '\\' -> { return new NodoER.Simbolo(ConjuntoCaracteres.de(escape())); }
            case '*', '+', '?' -> { pos--; error("'" + c + "' no tiene nada antes a qué aplicarse"); return null; }
            case ')', ']' -> { pos--; error("'" + c + "' sin abrir"); return null; }
            default -> { return new NodoER.Simbolo(ConjuntoCaracteres.de(c)); }
        }
    }

    /** Lee el interior de [ ... ] (el '[' ya se consumió). */
    private ConjuntoCaracteres claseInterior() {
        boolean negada = hay('^');
        if (negada) pos++;
        ConjuntoCaracteres conjunto = ConjuntoCaracteres.VACIO;
        boolean alguno = false;
        while (true) {
            if (pos >= texto.length()) error("Falta ']' para cerrar la clase");
            if (hay(']') && alguno) { pos++; break; }
            char desde = caracterDeClase();
            char hasta = desde;
            if (hay('-') && pos + 1 < texto.length() && texto.charAt(pos + 1) != ']') {
                pos++;
                hasta = caracterDeClase();
            }
            conjunto = conjunto.union(ConjuntoCaracteres.rango(desde, hasta));
            alguno = true;
        }
        return negada ? conjunto.complemento() : conjunto;
    }

    private char caracterDeClase() {
        char c = texto.charAt(pos++);
        return c == '\\' ? escape() : c;
    }

    /** Carácter después de '\' (ya consumido). */
    private char escape() {
        if (pos >= texto.length()) error("'\\' al final de la expresión");
        char c = texto.charAt(pos++);
        return switch (c) {
            case 'n' -> '\n';
            case 't' -> '\t';
            case 'r' -> '\r';
            default -> c;
        };
    }

    private boolean hay(char c) {
        return pos < texto.length() && texto.charAt(pos) == c;
    }

    private void error(String mensaje) {
        throw new IllegalArgumentException(mensaje + " (posición " + (pos + 1) + " de \"" + texto + "\")");
    }
}
