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
 * Analizador sintáctico descendente recursivo predictivo, LL(1).
 *
 * Cada no terminal de la gramática (ver {@link com.compilapapu.gramatica.GramaticaRitmo}
 * y docs/teoria.md) es un método, y la producción a usar se elige viendo
 * UN solo token (el actual). La gramática está factorizada por la izquierda,
 * así que no hay conflictos en la matriz predictiva.
 * Construye el árbol sintáctico (AST) a partir de la lista de tokens.
 *
 * Manejo de errores:
 *  - Modo pánico: se registra el error, se descartan tokens hasta el inicio de
 *    la siguiente sentencia o elemento musical, y se sigue analizando.
 *  - Si falta un token al final de una línea, el error se marca justo después del
 *    token anterior (donde iba lo que falta), no en la línea siguiente.
 *  - Si el error está justo donde el léxico ya reportó un error, no se repite
 *    (el error sintáctico solo sería consecuencia del léxico).
 *  - Única excepción a LL(1): {@link #pareceSentenciaGlobal()} mira un token más,
 *    pero solo para dar un mejor mensaje cuando falta una '}', no para elegir producción.
 */
public class AnalizadorSintactico {

    private static final String FASE = "Sintáctico";

    /** Tokens con los que puede empezar una sentencia de nivel superior. */
    private static final Set<TipoToken> INICIO_SENTENCIA =
            Set.of(KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, TIPO_DATO, ID, KW_SI, KW_REPETICION, INSTRUMENTO);

    /** Tokens con los que puede empezar un elemento musical. */
    private static final Set<TipoToken> INICIO_ELEMENTO = Set.of(NOTA, SILENCIO, CORCHETE_IZQ, DINAMICA,
            BARRA_COMPAS, LIGADURA, KW_REPETIR, KW_TRANSPONER, KW_SI, ID);

    /** Error interno usado para saltar al punto de recuperación. */
    private static class ErrorSintactico extends RuntimeException {
        ErrorSintactico() { super(null, null, false, false); }
    }

    private final List<Token> tokens = new ArrayList<>();
    private final List<ErrorCompilacion> errores = new ArrayList<>();
    private final List<ErrorCompilacion> erroresLexicos;
    private int pos = 0;

    public AnalizadorSintactico(List<Token> entrada) {
        this(entrada, List.of());
    }

    /**
     * @param erroresLexicos errores del análisis léxico, para no reportar errores
     *                       sintácticos que solo son consecuencia de ellos
     */
    public AnalizadorSintactico(List<Token> entrada, List<ErrorCompilacion> erroresLexicos) {
        this.erroresLexicos = erroresLexicos;
        // Los comentarios no participan en la gramática
        for (Token t : entrada) if (t.tipo() != COMENTARIO) tokens.add(t);
        insertarMarcadoresDeError();
        Token ultimo = tokens.isEmpty() ? null : tokens.get(tokens.size() - 1);
        int linea = ultimo == null ? 1 : ultimo.linea();
        int columna = ultimo == null ? 1 : ultimo.columna() + ultimo.lexema().length();
        tokens.add(new Token(FIN, "fin del archivo", linea, columna));
    }

    public List<ErrorCompilacion> getErrores() { return errores; }

    /**
     * Token de error. Donde el léxico rechazó un lexema (y lo descartó) se pone un
     * ERROR_LEXICO en su lugar. El sintáctico lo acepta como el valor, nombre, nota o
     * cifra que se esperaba ahí, o lo salta sin reportar nada: ese error ya es del léxico.
     * Sin esto, en "entero vueltas = 99999999999" el número desaparece y el sintáctico
     * tomaría como valor lo que hay en la línea siguiente, con errores en cascada.
     */
    private void insertarMarcadoresDeError() {
        for (ErrorCompilacion e : erroresLexicos) {
            if (e.advertencia()) continue;
            int i = 0;
            while (i < tokens.size() && comparar(tokens.get(i).linea(), tokens.get(i).columna(), e.linea(), e.columna()) < 0) i++;
            tokens.add(i, new Token(ERROR_LEXICO, "", e.linea(), e.columna()));
        }
    }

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
     *           | KW_REPETICION REPETICION? '{' secuencia* '}'
     *           | secuencia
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
                if (!es(TONICA) && !es(KW_SI) && !es(ERROR_LEXICO)) {
                    errorFaltante("Se esperaba la nota base de la escala (do, re, mi, fa, sol, la, si), pero se encontró "
                            + describir(actual()));
                }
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
            case KW_REPETICION -> {
                return bucle();
            }
            case INSTRUMENTO -> {
                return secuencia();
            }
            default -> {
                if (t.tipo() == NOTA_LETRA) {
                    return error("Las notas deben ir en la lista de un instrumento, por ejemplo: piano = {"
                            + t.lexema() + ", D, E}");
                }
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
        Expresion condicion = condicion(si);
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

    // ================================================================== repeticion y listas de notas

    /** KW_REPETICION REPETICION? '{' secuencia* '}' */
    private Sentencia bucle() {
        Token t = esperar(KW_REPETICION, "Se esperaba 'repeticion'");
        Integer veces = null;
        if (es(REPETICION)) {
            Token r = avanzar();
            veces = aEntero(r.lexema().substring(1));
        }
        Token abre = esperar(LLAVE_IZQ, "Se esperaba '{' después de 'repeticion' (ej. repeticion { piano = {C, D, E, F} })");
        List<Sentencia.Secuencia> secuencias = new ArrayList<>();
        // un instrumento aquí es una secuencia del bucle, no el inicio de otra sentencia
        while (!es(LLAVE_DER) && !es(FIN) && (es(INSTRUMENTO) || !comienzaOtraSentencia())) {
            int inicio = pos;
            try {
                if (!es(INSTRUMENTO)) {
                    error("Dentro de 'repeticion' van instrumentos con su lista de notas (ej. piano = {C, D, E, F}), "
                            + "pero se encontró " + describir(actual()));
                }
                secuencias.add(secuencia());
            } catch (ErrorSintactico e) {
                if (pos == inicio) avanzar();
                saltarHastaSecuencia();
            }
        }
        esperar(LLAVE_DER, "Falta '}' para cerrar la repetición abierta en la línea " + abre.linea());
        return new Sentencia.Bucle(veces, secuencias, t.linea(), t.columna());
    }

    /** secuencia → INSTRUMENTO '=' '{' ( notaDeLista ( ',' notaDeLista )* )? '}' */
    private Sentencia.Secuencia secuencia() {
        Token inst = esperar(INSTRUMENTO, "Se esperaba un instrumento (piano, guitarra, bajo...)");
        if (es(LLAVE_IZQ)) {
            // "piano {C, D}": se reporta el '=' que falta y se sigue leyendo la lista
            registrarEn(actual(), "Falta '=' entre '" + inst.lexema() + "' y la lista de notas (ej. "
                    + inst.lexema() + " = {C, D, E})");
        } else {
            esperar(OP_ASIG, "Se esperaba '=' después de '" + inst.lexema() + "' (ej. " + inst.lexema() + " = {C, D, E})");
        }
        Token abre = esperar(LLAVE_IZQ, "Se esperaba '{' con la lista de notas (ej. " + inst.lexema() + " = {C, D, E, F})");
        List<ElementoMusical.Evento> notas = new ArrayList<>();
        while (!es(LLAVE_DER) && !es(FIN) && !comienzaOtraSentencia()) {
            int inicio = pos;
            try {
                notas.add(notaDeLista());
            } catch (ErrorSintactico e) {
                if (pos == inicio) avanzar();
                while (!es(COMA) && !es(LLAVE_DER) && !es(FIN) && !comienzaOtraSentencia()) avanzar();
            }
            if (es(COMA)) {
                avanzar();
                if (es(LLAVE_DER)) registrar("Sobra la ',' antes de '}'");
            } else if (!es(LLAVE_DER) && !es(FIN) && !comienzaOtraSentencia()) {
                // "{C D E}": falta la coma; se reporta y se sigue con la siguiente nota
                registrar("Falta ',' entre las notas de la lista");
            }
        }
        esperar(LLAVE_DER, "Falta '}' para cerrar la lista de notas abierta en la línea " + abre.linea());
        return new Sentencia.Secuencia(inst.lexema(), notas, inst.linea(), inst.columna());
    }

    /**
     * notaDeLista → sonidoLetra DURACION?
     * sonidoLetra → notaLetra | SILENCIO | '[' notaLetra ( ',' notaLetra )* ']'
     * notaLetra   → NOTA_LETRA | DINAMICA      ("f" es forte, pero en una lista es la nota F)
     */
    private ElementoMusical.Evento notaDeLista() {
        Token t = actual();
        List<String> notas = new ArrayList<>();
        boolean acorde = false;
        if (es(CORCHETE_IZQ)) {
            acorde = true;
            avanzar();
            do {
                notas.add(notaLetra("Se esperaba una nota (C, D, E, F, G, A, B) dentro del acorde").lexema());
            } while (aceptar(COMA));
            esperar(CORCHETE_DER, "Falta ']' para cerrar el acorde");
        } else if (es(SILENCIO)) {
            notas.add(avanzar().lexema());
        } else {
            notas.add(notaLetra("Se esperaba una nota (C, D, E, F, G, A, B) o un silencio (0)").lexema());
        }
        String duracion = es(DURACION) ? avanzar().lexema() : null;
        return new ElementoMusical.Evento(notas, acorde, duracion, t.linea(), t.columna());
    }

    private Token notaLetra(String mensaje) {
        if (es(NOTA_LETRA) || es(DINAMICA) || es(ERROR_LEXICO)) return avanzar();
        if (es(NOTA)) {
            return error("En una lista las notas se escriben con letra (C, D, E, F, G, A, B), no con grados como '"
                    + actual().lexema() + "'");
        }
        return errorFaltante(mensaje + ", pero se encontró " + describir(actual()));
    }

    /** ¿El token actual solo puede ser el inicio de otra sentencia? (señal de que falta una '}') */
    private boolean comienzaOtraSentencia() {
        TipoToken t = actual().tipo();
        if (t == KW_REPETICION || t == KW_SI) return true;
        if (t == INSTRUMENTO) return siguiente().tipo() == OP_ASIG || siguiente().tipo() == LLAVE_IZQ;
        return pareceSentenciaGlobal();
    }

    /** Recuperación dentro de un 'repeticion': salta hasta el siguiente instrumento o la '}' que lo cierra. */
    private void saltarHastaSecuencia() {
        while (!es(FIN) && !es(LLAVE_DER) && !es(INSTRUMENTO) && !comienzaOtraSentencia()) {
            if (es(LLAVE_IZQ)) {
                int nivel = 0;
                do {
                    if (es(LLAVE_IZQ)) nivel++;
                    else if (es(LLAVE_DER)) nivel--;
                    avanzar();
                } while (nivel > 0 && !es(FIN));
            } else {
                avanzar();
            }
        }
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
        if (t == KW_TITULO || t == KW_TEMPO || t == KW_COMPAS || t == KW_ESCALA || t == TIPO_DATO
                || t == KW_REPETICION) return true;
        if (t == INSTRUMENTO) return siguiente().tipo() == OP_ASIG;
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
                if (es(LLAVE_IZQ)) {
                    // "repetir { ... }": falta cuántas veces. El '{' se toma como el inicio del bloque
                    // (no como una frase literal) para no producir errores en cascada.
                    registrarEn(t, "Falta el número de repeticiones después de 'repetir' "
                            + "(ej. repetir x2 { ... } o repetir vueltas { ... })");
                    veces = new Expresion.Entero(1, t.linea(), t.columna());
                } else if (es(REPETICION)) {
                    Token r = avanzar();
                    veces = new Expresion.Entero(aEntero(r.lexema().substring(1)), r.linea(), r.columna());
                } else {
                    veces = expresion();
                }
                return new ElementoMusical.Repetir(veces, bloqueMusical(), t.linea(), t.columna());
            }
            case KW_TRANSPONER -> {
                avanzar();
                Expresion semitonos;
                if (es(LLAVE_IZQ)) {
                    registrarEn(t, "Falta la cantidad de semitonos después de 'transponer' (ej. transponer 2 { ... })");
                    semitonos = new Expresion.Entero(0, t.linea(), t.columna());
                } else {
                    semitonos = expresion();
                }
                return new ElementoMusical.Transponer(semitonos, bloqueMusical(), t.linea(), t.columna());
            }
            case KW_SI -> { return siMusical(); }
            case ID -> {
                // elemento → ID llamadaOpcional
                avanzar();
                if (es(PAR_IZQ)) {
                    // subir(coro, 2) → se toca la frase que devuelve la función
                    return new ElementoMusical.TocarLlamada(llamada(t), t.linea(), t.columna());
                }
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
        Expresion condicion = condicion(si);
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
                return new Expresion.Entero(aEntero(t.lexema()), t.linea(), t.columna());
            }
            case NOTA -> {
                // Un dígito solo (1..7) dentro de una expresión es un número entero
                if (t.lexema().length() == 1) {
                    avanzar();
                    return new Expresion.Entero(t.lexema().charAt(0) - '0', t.linea(), t.columna());
                }
                return error("La nota '" + t.lexema() + "' solo puede usarse dentro de una frase { ... } o una pista");
            }
            case ERROR_LEXICO -> {
                // el léxico ya reportó este valor; se usa 0 para seguir analizando
                avanzar();
                return new Expresion.Entero(0, t.linea(), t.columna());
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
                // primario → ID llamadaOpcional
                avanzar();
                if (!es(PAR_IZQ)) return new Expresion.Variable(t.lexema(), t.linea(), t.columna());
                return llamada(t);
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
                // "tempo = 120 +" al final de la línea: el valor que falta se marca ahí, no en la línea siguiente
                return errorFaltante("Se esperaba un valor (número, texto, verdadero/falso, variable o frase) pero se encontró "
                        + describir(t));
            }
        }
    }

    /**
     * llamadaOpcional → '(' argumentosOpc ')'   (el ID ya se consumió y el token actual es '(')
     * argumentos      → expresion ( ',' expresion )*
     */
    private Expresion.Llamada llamada(Token id) {
        esperar(PAR_IZQ, "Se esperaba '('");
        List<Expresion> args = new ArrayList<>();
        if (!es(PAR_DER)) {
            do {
                args.add(expresion());
            } while (aceptar(COMA));
        }
        esperar(PAR_DER, "Falta ')' para cerrar la llamada a '" + id.lexema() + "'");
        return new Expresion.Llamada(id.lexema(), args, id.linea(), id.columna());
    }

    /** Condición de un 'si'. Si falta (aparece directo el '{'), se reporta y se supone verdadero. */
    private Expresion condicion(Token si) {
        if (es(LLAVE_IZQ)) {
            registrarEn(si, "Falta la condición del 'si' (ej. si modoJefe { ... })");
            return new Expresion.Logico(true, si.linea(), si.columna());
        }
        return expresion();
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

    /** Si el token actual es del tipo esperado lo consume; si no, es un error de "falta X". */
    private Token esperar(TipoToken tipo, String mensaje) {
        if (es(tipo)) return avanzar();
        // El marcador de error léxico ocupa el lugar de un valor (nombre, cifra, nota, modo...),
        // pero no el de un operador o delimitador: un ')' o '}' que falta sigue siendo un error
        // (aunque no se reporta si cae justo en el marcador).
        if (es(ERROR_LEXICO) && tipo.codigo() < 500) return avanzar();
        return errorFaltante(mensaje + ", pero se encontró " + describir(actual()));
    }

    /** Registra el error en la posición del token actual y salta al punto de recuperación. */
    private <T> T error(String mensaje) {
        registrar(mensaje);
        throw new ErrorSintactico();
    }

    /**
     * Error de "falta algo". Si el token actual ya está en otra línea (o es el fin del archivo),
     * lo que falta iba al final del token anterior: el error se marca ahí.
     */
    private <T> T errorFaltante(String mensaje) {
        Token t = actual();
        Token previo = pos > 0 ? tokens.get(pos - 1) : null;
        if (previo != null && (t.tipo() == FIN || t.linea() > previo.linea())) {
            agregar(new ErrorCompilacion(FASE, previo.linea(), previo.columna() + previo.lexema().length(), mensaje));
        } else {
            registrar(mensaje);
        }
        throw new ErrorSintactico();
    }

    /** Registra el error en la posición del token actual sin interrumpir el análisis. */
    private void registrar(String mensaje) {
        Token t = actual();
        agregar(new ErrorCompilacion(FASE, t.linea(), t.columna(), mensaje));
    }

    /** Registra el error en la posición de un token dado, sin interrumpir el análisis. */
    private void registrarEn(Token t, String mensaje) {
        agregar(new ErrorCompilacion(FASE, t.linea(), t.columna(), mensaje));
    }

    /** Agrega el error, salvo que sea consecuencia de un error léxico. */
    private void agregar(ErrorCompilacion e) {
        if (!causadoPorErrorLexico()) errores.add(e);
    }

    /**
     * ¿Hay un error léxico entre el token anterior y el actual? Si lo hay, el léxico
     * descartó algo justo ahí, y el error sintáctico actual es solo una consecuencia.
     * Ej.: en "compas = 4/3" el léxico rechaza "4/3"; sin esto, el sintáctico diría
     * además "se esperaba una cifra de compás" en la línea siguiente.
     */
    private boolean causadoPorErrorLexico() {
        Token t = actual();
        Token previo = pos > 0 ? tokens.get(pos - 1) : null;
        if (t.tipo() == ERROR_LEXICO || (previo != null && previo.tipo() == ERROR_LEXICO)) return true;
        for (ErrorCompilacion e : erroresLexicos) {
            boolean despuesDelPrevio = previo == null || comparar(e.linea(), e.columna(), previo.linea(), previo.columna()) > 0;
            boolean antesDelActual = t.tipo() == FIN || comparar(e.linea(), e.columna(), t.linea(), t.columna()) <= 0;
            if (despuesDelPrevio && antesDelActual) return true;
        }
        return false;
    }

    private static int comparar(int l1, int c1, int l2, int c2) {
        return l1 != l2 ? Integer.compare(l1, l2) : Integer.compare(c1, c2);
    }

    /**
     * Convierte el lexema de un ENTERO o REPETICION. Un número que no cabe en un int es
     * un error LÉXICO: el analizador léxico ya lo rechazó y nunca llega aquí como token.
     */
    private static int aEntero(String texto) {
        return Integer.parseInt(texto);
    }

    private static String describir(Token t) {
        return t.tipo() == FIN ? "el fin del archivo" : "'" + t.lexema() + "'";
    }
}
