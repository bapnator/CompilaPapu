package com.compilapapu.lexico;

import com.compilapapu.errores.ErrorCompilacion;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Analizador léxico escrito a mano.
 *
 * Funciona como un autómata finito determinista: según el primer carácter de
 * cada lexema se entra a un "estado" (un método leerXxx) que consume caracteres
 * mientras la transición sea válida. Se aplica la regla del lexema más largo y,
 * en caso de empate con ID, ganan las palabras reservadas.
 *
 * Al encontrar un error se registra y se continúa analizando el resto del
 * archivo, para reportar todos los errores de una sola vez.
 */
public class AnalizadorLexico {

    private static final String FASE = "Léxico";

    /** Palabras reservadas exactas → tipo de token. */
    private static final Map<String, TipoToken> RESERVADAS = Map.ofEntries(
            Map.entry("titulo", TipoToken.KW_TITULO),
            Map.entry("tempo", TipoToken.KW_TEMPO),
            Map.entry("compas", TipoToken.KW_COMPAS),
            Map.entry("escala", TipoToken.KW_ESCALA),
            Map.entry("repetir", TipoToken.KW_REPETIR),
            Map.entry("transponer", TipoToken.KW_TRANSPONER),
            Map.entry("si", TipoToken.KW_SI),          // "si#" y "sib" siguen siendo TONICA
            Map.entry("sino", TipoToken.KW_SINO),
            Map.entry("repeticion", TipoToken.KW_REPETICION),

            Map.entry("entero", TipoToken.TIPO_DATO),
            Map.entry("texto", TipoToken.TIPO_DATO),
            Map.entry("logico", TipoToken.TIPO_DATO),
            Map.entry("frase", TipoToken.TIPO_DATO),

            Map.entry("verdadero", TipoToken.BOOLEANO),
            Map.entry("falso", TipoToken.BOOLEANO),

            Map.entry("y", TipoToken.OP_Y),
            Map.entry("o", TipoToken.OP_O),
            Map.entry("no", TipoToken.OP_NO),

            Map.entry("piano", TipoToken.INSTRUMENTO),
            Map.entry("guitarra", TipoToken.INSTRUMENTO),
            Map.entry("bajo", TipoToken.INSTRUMENTO),
            Map.entry("sintetizador", TipoToken.INSTRUMENTO),
            Map.entry("cuadrada", TipoToken.INSTRUMENTO),
            Map.entry("triangular", TipoToken.INSTRUMENTO),
            Map.entry("sierra", TipoToken.INSTRUMENTO),
            Map.entry("ruido", TipoToken.INSTRUMENTO),

            Map.entry("mayor", TipoToken.MODO),
            Map.entry("menor", TipoToken.MODO),

            Map.entry("pp", TipoToken.DINAMICA),
            Map.entry("p", TipoToken.DINAMICA),
            Map.entry("mp", TipoToken.DINAMICA),
            Map.entry("mf", TipoToken.DINAMICA),
            Map.entry("f", TipoToken.DINAMICA),
            Map.entry("ff", TipoToken.DINAMICA)
    );

    /** Nombres de nota en solfeo para TONICA → (do|re|mi|fa|sol|la|si)(#|b)? */
    private static final Set<String> NOMBRES_TONICA = Set.of("do", "re", "mi", "fa", "sol", "la", "si");

    /** Figuras válidas para DURACION y para el denominador de CIFRA_COMPAS. */
    private static final Set<String> FIGURAS = Set.of("1", "2", "4", "8", "16");

    private final String fuente;
    private int pos = 0;
    private int linea = 1;
    private int columna = 1;

    // Posición donde empieza el lexema actual
    private int inicio;
    private int lineaInicio;
    private int columnaInicio;

    private final List<Token> tokens = new ArrayList<>();
    private final List<ErrorCompilacion> errores = new ArrayList<>();

    public AnalizadorLexico(String fuente) {
        this.fuente = fuente;
    }

    /** Analiza todo el código fuente. Después se consultan {@link #getTokens()} y {@link #getErrores()}. */
    public AnalizadorLexico analizar() {
        while (!fin()) {
            char c = actual();

            // ESPACIO → [ \t\n\r]+  (se descarta)
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                avanzar();
                continue;
            }

            marcarInicio();

            if (c == '/') leerBarraDiagonal();
            else if (c == '"') leerCadena();
            else if (c == ':') leerDuracion();
            else if (esDigito(c)) leerNumero();
            else if (esLetra(c) || c == '_') leerPalabra();
            else leerSimbolo(c);
        }
        return this;
    }

    public List<Token> getTokens() { return tokens; }
    public List<ErrorCompilacion> getErrores() { return errores; }

    // ================================================================== estados del autómata

    /** COMENTARIO → //[^\n]*    o bien    OP_DIV → / */
    private void leerBarraDiagonal() {
        avanzar(); // primera '/'
        if (actual() != '/') {
            agregar(TipoToken.OP_DIV);
            return;
        }
        while (!fin() && actual() != '\n') avanzar();
        agregar(TipoToken.COMENTARIO);
    }

    /** CADENA → "[^"\n]*" */
    private void leerCadena() {
        avanzar(); // comilla de apertura
        while (!fin() && actual() != '"' && actual() != '\n') avanzar();
        if (actual() == '"') {
            avanzar();
            agregar(TipoToken.CADENA);
        } else {
            error("Falta la comilla de cierre");
        }
    }

    /** DURACION → :(1|2|4|8|16)\.? */
    private void leerDuracion() {
        avanzar(); // ':'
        String figura = leerDigitos();
        if (figura.isEmpty()) {
            error("Duración no válida: falta la figura después de ':' (usa 1, 2, 4, 8 o 16)");
            return;
        }
        if (actual() == '.') avanzar(); // puntillo opcional
        if (FIGURAS.contains(figura)) agregar(TipoToken.DURACION);
        else error("Duración no válida '" + lexemaActual() + "' (usa 1, 2, 4, 8 o 16)");
    }

    /**
     * Estado de dígitos. Desde aquí se puede llegar a:
     * CIFRA_COMPAS → [1-9][0-9]* / (1|2|4|8|16)     (dígitos pegados a ambos lados de '/')
     * NOTA         → [1-7](#|b)?(\^+|_+)?
     * SILENCIO     → 0
     * ENTERO       → [89] | [0-9][0-9]+
     */
    private void leerNumero() {
        String numero = leerDigitos();

        // Cifra de compás: dígitos, '/' y más dígitos, todo pegado (ej. 4/4).
        // Si después de '/' no hay un dígito, la '/' es una división o un comentario.
        if (actual() == '/' && esDigito(siguiente())) {
            avanzar(); // '/'
            String denominador = leerDigitos();
            if (numero.startsWith("0")) {
                error("Numerador de compás no válido '" + lexemaActual() + "'");
            } else if (!FIGURAS.contains(denominador)) {
                error("Denominador de compás no válido '" + lexemaActual() + "' (usa 1, 2, 4, 8 o 16)");
            } else {
                agregar(TipoToken.CIFRA_COMPAS);
            }
            return;
        }

        // Varios dígitos: siempre es un entero (ej. tempo 140)
        if (numero.length() > 1) {
            agregar(TipoToken.ENTERO);
            return;
        }

        // Un solo dígito: puede ser nota, silencio o entero (8, 9)
        char grado = numero.charAt(0);
        boolean conModificadores = leerModificadoresNota();

        if (grado >= '1' && grado <= '7') {
            agregar(TipoToken.NOTA);
        } else if (grado == '0') {
            if (conModificadores) error("El silencio '0' no lleva alteración ni cambio de octava: '" + lexemaActual() + "'");
            else agregar(TipoToken.SILENCIO);
        } else { // 8 o 9
            if (conModificadores) error("Grado fuera de escala '" + lexemaActual() + "' (usa 1 a 7)");
            else agregar(TipoToken.ENTERO);
        }
    }

    /**
     * Consume la parte (#|b)?(\^+|_+)? de una nota.
     *
     * Regla 7 de desempate: una nota que termina en 'b' o '_' no puede ir pegada a
     * una letra o dígito ("7bajo" es la nota 7 y el ID bajo). Si pasa, se regresa un
     * carácter a la vez hasta que la nota quede bien separada.
     *
     * @return true si leyó al menos un modificador.
     */
    private boolean leerModificadoresNota() {
        int antes = pos;
        if (actual() == '#' || actual() == 'b') avanzar();
        if (actual() == '^') {
            while (actual() == '^') avanzar();
        } else if (actual() == '_') {
            while (actual() == '_') avanzar();
        }
        while (pos > antes && esLetraODigito(actual())
                && (fuente.charAt(pos - 1) == 'b' || fuente.charAt(pos - 1) == '_')) {
            retroceder();
        }
        return pos > antes;
    }

    /**
     * Estado de letras: ID → [a-zA-Z_][a-zA-Z0-9_]*
     * Al terminar se revisa si el lexema es una palabra reservada, una tónica
     * o una repetición, que tienen prioridad sobre ID.
     */
    private void leerPalabra() {
        while (esLetraODigito(actual()) || actual() == '_') avanzar();
        String palabra = lexemaActual();

        // TONICA con sostenido: el '#' no forma parte de ID, se agrega aquí (ej. "fa#", "si#")
        if (NOMBRES_TONICA.contains(palabra) && actual() == '#') {
            avanzar();
            agregar(TipoToken.TONICA);
            return;
        }

        // NOTA_LETRA con sostenido: C#, f#, G#5 (octava opcional de 0 a 8)
        if (palabra.length() == 1 && esLetraDeNota(palabra.charAt(0)) && actual() == '#') {
            avanzar();
            if (actual() >= '0' && actual() <= '8') avanzar();
            agregar(TipoToken.NOTA_LETRA);
            return;
        }

        TipoToken reservada = RESERVADAS.get(palabra);
        if (reservada != null) {
            agregar(reservada);
        } else if (esTonica(palabra)) {
            agregar(TipoToken.TONICA);
        } else if (esRepeticion(palabra)) {
            agregar(TipoToken.REPETICION);
        } else if (esNotaLetra(palabra)) {
            agregar(TipoToken.NOTA_LETRA);
        } else {
            agregar(TipoToken.ID);
        }
    }

    /** Operadores y delimitadores de uno o dos caracteres. */
    private void leerSimbolo(char c) {
        avanzar();
        switch (c) {
            // Operadores de dos caracteres: se revisa si sigue '='
            case '=' -> agregar(consumirSi('=') ? TipoToken.OP_IGUAL : TipoToken.OP_ASIG);
            case '<' -> agregar(consumirSi('=') ? TipoToken.OP_MENOR_IGUAL : TipoToken.OP_MENOR);
            case '>' -> agregar(consumirSi('=') ? TipoToken.OP_MAYOR_IGUAL : TipoToken.OP_MAYOR);
            case '!' -> {
                if (consumirSi('=')) agregar(TipoToken.OP_DIFERENTE);
                else error("Carácter no reconocido '!' (¿quisiste escribir '!='?)");
            }
            case '+' -> agregar(TipoToken.OP_SUMA);
            case '-' -> agregar(TipoToken.OP_RESTA);
            case '*' -> agregar(TipoToken.OP_MULT);
            case '~' -> agregar(TipoToken.LIGADURA);
            case '|' -> agregar(TipoToken.BARRA_COMPAS);
            case '{' -> agregar(TipoToken.LLAVE_IZQ);
            case '}' -> agregar(TipoToken.LLAVE_DER);
            case '[' -> agregar(TipoToken.CORCHETE_IZQ);
            case ']' -> agregar(TipoToken.CORCHETE_DER);
            case '(' -> agregar(TipoToken.PAR_IZQ);
            case ')' -> agregar(TipoToken.PAR_DER);
            case ',' -> agregar(TipoToken.COMA);
            default -> error("Carácter no reconocido '" + c + "'");
        }
    }

    // ================================================================== reglas de clasificación

    /** (do|re|mi|fa|sol|la|si)b?  — el caso con '#' se resuelve en leerPalabra. */
    private static boolean esTonica(String palabra) {
        if (NOMBRES_TONICA.contains(palabra)) return true;
        return palabra.endsWith("b") && NOMBRES_TONICA.contains(palabra.substring(0, palabra.length() - 1));
    }

    /**
     * NOTA_LETRA → [A-Ga-g](#|b)?[0-8]?   — el caso con '#' se resuelve en leerPalabra.
     * "f" sola es la dinámica forte (palabra reservada); en una lista de notas el
     * sintáctico la acepta como la nota F.
     */
    private static boolean esNotaLetra(String palabra) {
        if (palabra.isEmpty() || palabra.length() > 3 || !esLetraDeNota(palabra.charAt(0))) return false;
        int i = 1;
        if (i < palabra.length() && palabra.charAt(i) == 'b') i++;
        if (i < palabra.length() && palabra.charAt(i) >= '0' && palabra.charAt(i) <= '8') i++;
        return i == palabra.length();
    }

    private static boolean esLetraDeNota(char c) {
        return (c >= 'A' && c <= 'G') || (c >= 'a' && c <= 'g');
    }

    /** REPETICION → x[1-9][0-9]* */
    private static boolean esRepeticion(String palabra) {
        if (palabra.length() < 2 || palabra.charAt(0) != 'x' || palabra.charAt(1) == '0') return false;
        for (int i = 1; i < palabra.length(); i++) {
            if (!esDigito(palabra.charAt(i))) return false;
        }
        return true;
    }

    // ================================================================== utilidades

    private String leerDigitos() {
        int desde = pos;
        while (esDigito(actual())) avanzar();
        return fuente.substring(desde, pos);
    }

    /** Si el carácter actual es {@code c}, lo consume y devuelve true. */
    private boolean consumirSi(char c) {
        if (actual() != c) return false;
        avanzar();
        return true;
    }

    private boolean fin() { return pos >= fuente.length(); }

    private char actual() { return pos < fuente.length() ? fuente.charAt(pos) : '\0'; }

    private char siguiente() { return pos + 1 < fuente.length() ? fuente.charAt(pos + 1) : '\0'; }

    private void avanzar() {
        if (fuente.charAt(pos) == '\n') {
            linea++;
            columna = 1;
        } else {
            columna++;
        }
        pos++;
    }

    /** Regresa un carácter (solo se usa dentro de una línea, nunca sobre un salto de línea). */
    private void retroceder() {
        pos--;
        columna--;
    }

    private void marcarInicio() {
        inicio = pos;
        lineaInicio = linea;
        columnaInicio = columna;
    }

    private String lexemaActual() { return fuente.substring(inicio, pos); }

    private void agregar(TipoToken tipo) {
        tokens.add(new Token(tipo, lexemaActual(), lineaInicio, columnaInicio));
    }

    private void error(String mensaje) {
        errores.add(new ErrorCompilacion(FASE, lineaInicio, columnaInicio, mensaje));
    }

    private static boolean esDigito(char c) { return c >= '0' && c <= '9'; }

    /** Solo letras ASCII, como indica la expresión regular de ID (no acepta ñ ni acentos). */
    private static boolean esLetra(char c) { return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z'); }

    private static boolean esLetraODigito(char c) { return esLetra(c) || esDigito(c); }
}
