package com.compilapapu.sintactico;

import com.compilapapu.ast.BloqueMusical;
import com.compilapapu.ast.ElementoMusical;
import com.compilapapu.ast.Expresion;
import com.compilapapu.ast.Programa;
import com.compilapapu.ast.Sentencia;
import com.compilapapu.errores.ErrorCompilacion;
import com.compilapapu.lexico.TipoToken;
import com.compilapapu.lexico.Token;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static com.compilapapu.lexico.TipoToken.*;

/**
 * Analizador sintáctico descendente recursivo (gramática LL(1)).
 *
 * Cada regla de la gramática (ver docs/especificacion.md) es un método.
 * Construye el árbol sintáctico (AST) a partir de la lista de tokens.
 *
 * Recuperación de errores en "modo pánico": al encontrar un error se
 * registra, se descartan tokens hasta el inicio de la siguiente sentencia o
 * elemento musical, y se sigue analizando.
 */
public class AnalizadorSintactico {

    private static final String FASE = "Sintáctico";

    /** Tokens con los que puede empezar una sentencia de nivel superior. */
    private static final Set<TipoToken> INICIO_SENTENCIA =
            Set.of(KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_SI);

    /** Tokens con los que puede empezar un elemento musical. */
    private static final Set<TipoToken> INICIO_ELEMENTO = Set.of(NOTA, SILENCIO, CORCHETE_IZQ, DINAMICA,
            BARRA_COMPAS, LIGADURA, KW_REPETIR, KW_TRANSPONER, KW_SI, ID);

    /** Error interno usado para saltar al punto de recuperación. */
    private static class ErrorSintactico extends RuntimeException {
        ErrorSintactico() { super(null, null, false, false); }
    }

    private final List<Token> tokens = new ArrayList<>();
    private final List<ErrorCompilacion> errores = new ArrayList<>();
    private int pos = 0;

    public AnalizadorSintactico(List<Token> entrada) {
        // Los comentarios no participan en la gramática
        for (Token t : entrada) if (t.tipo() != COMENTARIO) tokens.add(t);
        Token ultimo = tokens.isEmpty() ? null : tokens.get(tokens.size() - 1);
        int linea = ultimo == null ? 1 : ultimo.linea();
        int columna = ultimo == null ? 1 : ultimo.columna() + ultimo.lexema().length();
        tokens.add(new Token(FIN, "fin del archivo", linea, columna));
    }

    public List<ErrorCompilacion> getErrores() { return errores; }

    // ================================================================== programa y sentencias

    /** programa → sentencia* FIN */
    public Programa analizar() {
        List<Sentencia> sentencias = new ArrayList<>();
        while (!es(FIN)) {
            Sentencia s = sentenciaConRecuperacion();
            if (s != null) sentencias.add(s);
        }
        return new Programa(sentencias, 1, 1);
    }

    private Sentencia sentenciaConRecuperacion() {
        int inicio = pos;
        try {
            return sentencia();
        } catch (ErrorSintactico e) {
            if (pos == inicio) avanzar(); // garantiza que siempre se avance
            while (!es(FIN) && !es(LLAVE_DER) && !INICIO_SENTENCIA.contains(actual().tipo())) avanzar();
            return null;
        }
    }

    /**
     * sentencia → KW_TITULO '=' expresion
     *           | KW_TEMPO '=' expresion
     *           | KW_COMPAS '=' CIFRA_COMPAS
     *           | KW_ESCALA '=' tonica MODO
     *           | TIPO_DATO ID ( '=' expresion )?
     *           | ID '=' expresion
     *           | ID INSTRUMENTO bloqueMusical
     *           | siGlobal
     */
    private Sentencia sentencia() {
        Token t = actual();
        switch (t.tipo()) {
            case KW_TITULO -> {
                avanzar();
                esperar(OP_ASIG, "Se esperaba '=' después de 'titulo'");
                return new Sentencia.Titulo(expresion(), t.linea(), t.columna());
            }
            case KW_TEMPO -> {
                avanzar();
                esperar(OP_ASIG, "Se esperaba '=' después de 'tempo'");
                return new Sentencia.Tempo(expresion(), t.linea(), t.columna());
            }
            case KW_COMPAS -> {
                avanzar();
                esperar(OP_ASIG, "Se esperaba '=' después de 'compas'");
                Token cifra = esperar(CIFRA_COMPAS, "Se esperaba una cifra de compás como 4/4 o 3/4");
                return new Sentencia.Compas(cifra.lexema(), t.linea(), t.columna());
            }
            case KW_ESCALA -> {
                avanzar();
                esperar(OP_ASIG, "Se esperaba '=' después de 'escala'");
                // "si" es palabra reservada (condicional) pero aquí funciona como la nota si
                if (!es(TONICA) && !es(KW_SI)) error("Se esperaba la nota base de la escala (do, re, mi, fa, sol, la, si)");
                Token tonica = avanzar();
                Token modo = esperar(MODO, "Se esperaba el modo de la escala: mayor o menor");
                return new Sentencia.Escala(tonica.lexema(), modo.lexema(), t.linea(), t.columna());
            }
            case TIPO_DATO -> {
                avanzar();
                Token nombre = esperar(ID, "Se esperaba el nombre de la variable después de '" + t.lexema() + "'");
                Expresion valor = null;
                if (es(OP_ASIG)) {
                    avanzar();
                    valor = expresion();
                }
                return new Sentencia.Declaracion(t.lexema(), nombre.lexema(), valor, t.linea(), t.columna());
            }
            case ID -> {
                avanzar();
                if (es(OP_ASIG)) {
                    avanzar();
                    return new Sentencia.Asignacion(t.lexema(), expresion(), t.linea(), t.columna());
                }
                if (es(INSTRUMENTO)) {
                    Token instrumento = avanzar();
                    BloqueMusical cuerpo = bloqueMusical();
                    return new Sentencia.Pista(t.lexema(), instrumento.lexema(), cuerpo, t.linea(), t.columna());
                }
                return error("Después de '" + t.lexema() + "' se esperaba '=' (asignación) o un instrumento (pista)");
            }
            case KW_SI -> {
                return siGlobal();
            }
            default -> {
                if (t.tipo() == NOTA || t.tipo() == SILENCIO || t.tipo() == CORCHETE_IZQ) {
                    return error("Las notas deben ir dentro de una pista: nombre instrumento { ... }");
                }
                return error("Sentencia no válida: no se esperaba " + describir(t));
            }
        }
    }

    /** siGlobal → KW_SI expresion '{' sentencia* '}' ( KW_SINO ( siGlobal | '{' sentencia* '}' ) )? */
    private Sentencia siGlobal() {
        Token si = esperar(KW_SI, "Se esperaba 'si'");
        Expresion condicion = expresion();
        List<Sentencia> entonces = bloqueSentencias();
        List<Sentencia> sino = null;
        if (es(KW_SINO)) {
            avanzar();
            sino = es(KW_SI) ? List.of(siGlobal()) : bloqueSentencias();
        }
        return new Sentencia.Si(condicion, entonces, sino, si.linea(), si.columna());
    }

    private List<Sentencia> bloqueSentencias() {
        Token abre = esperar(LLAVE_IZQ, "Se esperaba '{'");
        List<Sentencia> lista = new ArrayList<>();
        while (!es(LLAVE_DER) && !es(FIN)) {
            Sentencia s = sentenciaConRecuperacion();
            if (s != null) lista.add(s);
        }
        esperar(LLAVE_DER, "Falta '}' para cerrar el bloque abierto en la línea " + abre.linea());
        return lista;
    }

    // ================================================================== música

    /** bloqueMusical → '{' elemento* '}' */
    private BloqueMusical bloqueMusical() {
        Token abre = esperar(LLAVE_IZQ, "Se esperaba '{' para abrir el bloque musical");
        List<ElementoMusical> elementos = new ArrayList<>();
        while (!es(LLAVE_DER) && !es(FIN) && !pareceSentenciaGlobal()) {
            int inicio = pos;
            try {
                elementos.add(elemento());
            } catch (ErrorSintactico e) {
                if (pos == inicio) avanzar();
                while (!es(FIN) && !es(LLAVE_DER) && !INICIO_ELEMENTO.contains(actual().tipo())) avanzar();
            }
        }
        esperar(LLAVE_DER, "Falta '}' para cerrar el bloque abierto en la línea " + abre.linea());
        return new BloqueMusical(elementos, abre.linea(), abre.columna());
    }

    /**
     * Detecta cuando, dentro de una pista, aparece algo que solo puede ser una
     * sentencia global (señal de que falta una '}'). Así el error es más claro.
     */
    private boolean pareceSentenciaGlobal() {
        TipoToken t = actual().tipo();
        if (t == KW_TITULO || t == KW_TEMPO || t == KW_COMPAS || t == KW_ESCALA || t == TIPO_DATO) return true;
        return t == ID && (siguiente().tipo() == INSTRUMENTO || siguiente().tipo() == OP_ASIG);
    }

    /**
     * elemento → evento
     *          | DINAMICA | BARRA_COMPAS | LIGADURA
     *          | KW_REPETIR ( REPETICION | expresion ) bloqueMusical
     *          | KW_TRANSPONER expresion bloqueMusical
     *          | KW_SI expresion bloqueMusical ( KW_SINO ( siMusical | bloqueMusical ) )?
     *          | ID
     */
    private ElementoMusical elemento() {
        Token t = actual();
        switch (t.tipo()) {
            case NOTA, SILENCIO, CORCHETE_IZQ -> { return evento(); }
            case DINAMICA -> {
                avanzar();
                return new ElementoMusical.Dinamica(t.lexema(), t.linea(), t.columna());
            }
            case BARRA_COMPAS -> {
                avanzar();
                return new ElementoMusical.Barra(t.linea(), t.columna());
            }
            case LIGADURA -> {
                avanzar();
                return new ElementoMusical.Ligadura(t.linea(), t.columna());
            }
            case KW_REPETIR -> {
                avanzar();
                Expresion veces;
                if (es(REPETICION)) {
                    Token r = avanzar();
                    veces = new Expresion.Entero(aEntero(r, r.lexema().substring(1)), r.linea(), r.columna());
                } else {
                    veces = expresion();
                }
                return new ElementoMusical.Repetir(veces, bloqueMusical(), t.linea(), t.columna());
            }
            case KW_TRANSPONER -> {
                avanzar();
                Expresion semitonos = expresion();
                return new ElementoMusical.Transponer(semitonos, bloqueMusical(), t.linea(), t.columna());
            }
            case KW_SI -> { return siMusical(); }
            case ID -> {
                if (siguiente().tipo() == PAR_IZQ) {
                    // subir(coro, 2) → se toca la frase que devuelve la función
                    Expresion.Llamada llamada = (Expresion.Llamada) primario();
                    return new ElementoMusical.TocarLlamada(llamada, t.linea(), t.columna());
                }
                avanzar();
                return new ElementoMusical.Referencia(t.lexema(), t.linea(), t.columna());
            }
            case DURACION -> {
                return error("La duración '" + t.lexema() + "' debe ir pegada a una nota, acorde o silencio (ej. 5" + t.lexema() + ")");
            }
            default -> {
                return error("No se esperaba " + describir(t) + " dentro de la música");
            }
        }
    }

    private ElementoMusical siMusical() {
        Token si = esperar(KW_SI, "Se esperaba 'si'");
        Expresion condicion = expresion();
        BloqueMusical entonces = bloqueMusical();
        BloqueMusical sino = null;
        if (es(KW_SINO)) {
            Token tSino = avanzar();
            if (es(KW_SI)) {
                // sino si ... → se guarda como un bloque con un único "si" adentro
                ElementoMusical anidado = siMusical();
                sino = new BloqueMusical(List.of(anidado), tSino.linea(), tSino.columna());
            } else {
                sino = bloqueMusical();
            }
        }
        return new ElementoMusical.Si(condicion, entonces, sino, si.linea(), si.columna());
    }

    /**
     * evento → ( NOTA | SILENCIO | acorde ) DURACION?
     * acorde → '[' NOTA ( ',' NOTA )* ']'
     */
    private ElementoMusical evento() {
        Token t = actual();
        List<String> notas = new ArrayList<>();
        boolean acorde = false;
        if (es(CORCHETE_IZQ)) {
            acorde = true;
            avanzar();
            do {
                if (es(SILENCIO)) {
                    // Se reporta pero se sigue leyendo el acorde para no generar errores en cascada
                    registrar("Un acorde solo puede contener notas, no silencios");
                    avanzar();
                } else {
                    notas.add(esperar(NOTA, "Se esperaba una nota dentro del acorde").lexema());
                }
            } while (aceptar(COMA));
            if (notas.isEmpty()) notas.add("1");
            esperar(CORCHETE_DER, "Falta ']' para cerrar el acorde");
        } else {
            notas.add(avanzar().lexema()); // NOTA o SILENCIO
        }
        String duracion = es(DURACION) ? avanzar().lexema() : null;
        return new ElementoMusical.Evento(notas, acorde, duracion, t.linea(), t.columna());
    }

    // ================================================================== expresiones (de menor a mayor precedencia)

    /** expresion → disyuncion */
    private Expresion expresion() {
        return disyuncion();
    }

    /** disyuncion → conjuncion ( 'o' conjuncion )* */
    private Expresion disyuncion() {
        Expresion izq = conjuncion();
        while (es(OP_O)) {
            Token op = avanzar();
            izq = new Expresion.Binaria(op.lexema(), izq, conjuncion(), op.linea(), op.columna());
        }
        return izq;
    }

    /** conjuncion → negacion ( 'y' negacion )* */
    private Expresion conjuncion() {
        Expresion izq = negacion();
        while (es(OP_Y)) {
            Token op = avanzar();
            izq = new Expresion.Binaria(op.lexema(), izq, negacion(), op.linea(), op.columna());
        }
        return izq;
    }

    /** negacion → 'no' negacion | comparacion */
    private Expresion negacion() {
        if (es(OP_NO)) {
            Token op = avanzar();
            return new Expresion.Unaria(op.lexema(), negacion(), op.linea(), op.columna());
        }
        return comparacion();
    }

    /** comparacion → suma ( ( '==' | '!=' | '<' | '>' | '<=' | '>=' ) suma )? */
    private Expresion comparacion() {
        Expresion izq = suma();
        if (es(OP_IGUAL) || es(OP_DIFERENTE) || es(OP_MENOR) || es(OP_MAYOR)
                || es(OP_MENOR_IGUAL) || es(OP_MAYOR_IGUAL)) {
            Token op = avanzar();
            izq = new Expresion.Binaria(op.lexema(), izq, suma(), op.linea(), op.columna());
        }
        return izq;
    }

    /** suma → producto ( ( '+' | '-' ) producto )* */
    private Expresion suma() {
        Expresion izq = producto();
        while (es(OP_SUMA) || es(OP_RESTA)) {
            Token op = avanzar();
            izq = new Expresion.Binaria(op.lexema(), izq, producto(), op.linea(), op.columna());
        }
        return izq;
    }

    /** producto → unario ( ( '*' | '/' ) unario )* */
    private Expresion producto() {
        Expresion izq = unario();
        while (es(OP_MULT) || es(OP_DIV)) {
            Token op = avanzar();
            izq = new Expresion.Binaria(op.lexema(), izq, unario(), op.linea(), op.columna());
        }
        return izq;
    }

    /** unario → ( '-' | '+' ) unario | primario */
    private Expresion unario() {
        if (es(OP_RESTA) || es(OP_SUMA)) {
            Token op = avanzar();
            return new Expresion.Unaria(op.lexema(), unario(), op.linea(), op.columna());
        }
        return primario();
    }

    /**
     * primario → ENTERO | NOTA (un solo dígito) | SILENCIO | CADENA | BOOLEANO
     *          | ID | ID '(' argumentos? ')'
     *          | '(' expresion ')'
     *          | bloqueMusical                      (frase literal)
     */
    private Expresion primario() {
        Token t = actual();
        switch (t.tipo()) {
            case ENTERO, SILENCIO -> {
                avanzar();
                return new Expresion.Entero(aEntero(t, t.lexema()), t.linea(), t.columna());
            }
            case NOTA -> {
                // Un dígito solo (1..7) dentro de una expresión es un número entero
                if (t.lexema().length() == 1) {
                    avanzar();
                    return new Expresion.Entero(t.lexema().charAt(0) - '0', t.linea(), t.columna());
                }
                return error("La nota '" + t.lexema() + "' solo puede usarse dentro de una frase { ... } o una pista");
            }
            case CADENA -> {
                avanzar();
                String sinComillas = t.lexema().substring(1, t.lexema().length() - 1);
                return new Expresion.Texto(sinComillas, t.linea(), t.columna());
            }
            case BOOLEANO -> {
                avanzar();
                return new Expresion.Logico(t.lexema().equals("verdadero"), t.linea(), t.columna());
            }
            case ID -> {
                avanzar();
                if (!es(PAR_IZQ)) return new Expresion.Variable(t.lexema(), t.linea(), t.columna());
                avanzar(); // '('
                List<Expresion> args = new ArrayList<>();
                if (!es(PAR_DER)) {
                    do {
                        args.add(expresion());
                    } while (aceptar(COMA));
                }
                esperar(PAR_DER, "Falta ')' para cerrar la llamada a '" + t.lexema() + "'");
                return new Expresion.Llamada(t.lexema(), args, t.linea(), t.columna());
            }
            case PAR_IZQ -> {
                avanzar();
                Expresion dentro = expresion();
                esperar(PAR_DER, "Falta ')' para cerrar el paréntesis");
                return dentro;
            }
            case LLAVE_IZQ -> {
                BloqueMusical musica = bloqueMusical();
                return new Expresion.Frase(musica, t.linea(), t.columna());
            }
            case CIFRA_COMPAS -> {
                return error("'" + t.lexema() + "' es una cifra de compás; para dividir deja espacios: "
                        + t.lexema().replace("/", " / "));
            }
            default -> {
                return error("Se esperaba un valor (número, texto, verdadero/falso, variable o frase) pero se encontró "
                        + describir(t));
            }
        }
    }

    // ================================================================== utilidades

    private Token actual() { return tokens.get(pos); }

    private Token siguiente() { return tokens.get(Math.min(pos + 1, tokens.size() - 1)); }

    private boolean es(TipoToken tipo) { return actual().tipo() == tipo; }

    private Token avanzar() {
        Token t = actual();
        if (t.tipo() != FIN) pos++;
        return t;
    }

    private boolean aceptar(TipoToken tipo) {
        if (!es(tipo)) return false;
        avanzar();
        return true;
    }

    private Token esperar(TipoToken tipo, String mensaje) {
        if (es(tipo)) return avanzar();
        return error(mensaje + ", pero se encontró " + describir(actual()));
    }

    /** Registra el error en la posición del token actual y salta al punto de recuperación. */
    private <T> T error(String mensaje) {
        registrar(mensaje);
        throw new ErrorSintactico();
    }

    /** Registra el error en la posición del token actual sin interrumpir el análisis. */
    private void registrar(String mensaje) {
        Token t = actual();
        errores.add(new ErrorCompilacion(FASE, t.linea(), t.columna(), mensaje));
    }

    private int aEntero(Token t, String texto) {
        try {
            return Integer.parseInt(texto);
        } catch (NumberFormatException e) {
            errores.add(new ErrorCompilacion(FASE, t.linea(), t.columna(), "El número '" + t.lexema() + "' es demasiado grande"));
            return 0;
        }
    }

    private static String describir(Token t) {
        return t.tipo() == FIN ? "el fin del archivo" : "'" + t.lexema() + "'";
    }
}
