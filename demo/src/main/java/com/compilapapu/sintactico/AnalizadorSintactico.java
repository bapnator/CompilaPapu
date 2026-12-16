package com.compilapapu.sintactico;

import com.compilapapu.ast.BloqueMusical;
import com.compilapapu.ast.ElementoMusical;
import com.compilapapu.ast.Expresion;
import com.compilapapu.ast.Programa;
import com.compilapapu.ast.Sentencia;
import com.compilapapu.errores.ErrorCompilacion;
import com.compilapapu.lexico.CaracteresInvalidos;
import com.compilapapu.lexico.TipoToken;
import com.compilapapu.lexico.Token;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

    /** Tokens con los que puede empezar una expresión (para detectar una ',' que falta). */
    private static final Set<TipoToken> INICIO_EXPRESION = Set.of(ID, ENTERO, NOTA, SILENCIO, CADENA, BOOLEANO,
            PAR_IZQ, OP_NO, OP_SUMA, OP_RESTA);

    /** Lista de instrumentos para los mensajes de error. */
    private static final String INSTRUMENTOS =
            "piano, guitarra, bajo, sintetizador, cuadrada, triangular, sierra o ruido";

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
        this(entrada, erroresLexicos, true);
    }

    /** @param conSugerencias false para los reanálisis de prueba que hace {@link Sugerencias} */
    AnalizadorSintactico(List<Token> entrada, List<ErrorCompilacion> erroresLexicos, boolean conSugerencias) {
        this.erroresLexicos = erroresLexicos;
        this.conSugerencias = conSugerencias;
        // Los comentarios no participan en la gramática
        for (Token t : entrada) if (t.tipo() != COMENTARIO) tokens.add(t);
        this.entrada = new ArrayList<>(tokens);
        insertarMarcadoresDeError();
        for (Token t : tokens) {
            if (t.tipo() == LLAVE_DER) llavesDeMas++;
            else if (t.tipo() == LLAVE_IZQ) llavesDeMas--;
        }
        Token ultimo = tokens.isEmpty() ? null : tokens.get(tokens.size() - 1);
        int linea = ultimo == null ? 1 : ultimo.linea();
        int columna = ultimo == null ? 1 : ultimo.columna() + ultimo.lexema().length();
        tokens.add(new Token(FIN, "fin del archivo", linea, columna));
    }

    public List<ErrorCompilacion> getErrores() { return errores; }

    /** Los tokens tal como llegaron del léxico (sin comentarios ni marcadores), para las sugerencias. */
    private final List<Token> entrada;
    private final boolean conSugerencias;

    /**
     * Cuántas '}' hay de más en todo el archivo (negativo: cuántas '{' hay de más). Si es distinto
     * de 0, se borró o se duplicó una llave: con eso se decide si una llave rara es la que sobra
     * (y se reporta solo ella) o es parte de un bloque bien formado.
     */
    private int llavesDeMas = 0;

    /**
     * '{' que faltaban y ya se reportaron sin recuperarse (el bloque no se abrió). Su '}' va a
     * aparecer sola más adelante: no es otro error, es el mismo.
     */
    private int cierresHuerfanos = 0;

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
            // Un carácter inválido suelto ("x + @ y") sobra: no ocupa el lugar de ningún valor,
            // así que no lleva marcador (si lo llevara, "y" quedaría de más y saldría otro error).
            // Si iba pegado a algo, el léxico ya lo unió en un lexema mal formado, que sí lleva marcador.
            if (e.mensaje().startsWith(CaracteresInvalidos.NO_RECONOCIDO)) continue;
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
        if (conSugerencias) {
            // Palabras del lenguaje mal escritas que rompieron la sintaxis ("text autor = ...",
            // "scala = do mayor"): el error se marca en la palabra, con "¿quisiste escribir...?"
            // (solo si se comprobó que con eso se quita el error)
            List<ErrorCompilacion> conSugerencia = Sugerencias.sugerir(entrada, erroresLexicos, errores);
            errores.clear();
            errores.addAll(conSugerencia);
            // Palabras mal escritas que NO rompen la sintaxis ("tmpo = 140", "si faso { }"): se
            // buscan siempre, aunque haya otros errores, para reportarlos todos de una vez. En una
            // línea que ya tiene un error solo se revisan las palabras que van DESPUÉS del último
            // error: las de antes pueden ser la causa de ese error (sería el mismo problema dos
            // veces), pero las de después el sintáctico se las saltó al recuperarse y nadie las revisó.
            Map<Integer, Integer> ultimoErrorDeLinea = new HashMap<>();
            for (ErrorCompilacion e : errores) if (!e.advertencia()) ultimoErrorDeLinea.merge(e.linea(), e.columna(), Math::max);
            for (ErrorCompilacion e : erroresLexicos) if (!e.advertencia()) ultimoErrorDeLinea.merge(e.linea(), e.columna(), Math::max);
            for (ErrorCompilacion e : Sugerencias.nombresSospechosos(entrada)) {
                Integer ultimo = ultimoErrorDeLinea.get(e.linea());
                if (ultimo == null || e.columna() > ultimo) errores.add(e);
            }
            // Un error en el encabezado de un bloque ("repetr vueltas {") deja inválido todo el
            // bloque: cada una de sus líneas se reporta y se marca, como en Java
            List<ErrorCompilacion> conBloques = BloquesConError.marcar(entrada, errores, erroresLexicos);
            errores.clear();
            errores.addAll(conBloques);
        }
        return new Programa(sentencias, 1, 1);
    }

    private Sentencia sentenciaConRecuperacion() {
        int inicio = pos;
        try {
            Sentencia s = sentencia();
            sobranteEnLaLinea();
            return s;
        } catch (ErrorSintactico e) {
            // Línea donde se cortó la sentencia: un nombre en esa misma línea es parte de la
            // sentencia rota (ej. "logico listo = ... o n == 1"), no el inicio de otra.
            int lineaError = pos > inicio ? tokens.get(pos - 1).linea() : actual().linea();
            if (pos == inicio) avanzar(); // garantiza que siempre se avance
            while (!es(FIN) && !es(LLAVE_DER)) {
                if (es(LLAVE_IZQ)) { saltarLlaves(); continue; } // un bloque { } se salta entero
                TipoToken tipo = actual().tipo();
                if (INICIO_SENTENCIA.contains(tipo) && (tipo != ID || actual().linea() > lineaError
                        || siguiente().tipo() == INSTRUMENTO)) break; // "voz melodia piano {": ahí empieza la pista
                avanzar();
            }
            return null;
        }
    }

    /**
     * Después de una sentencia completa, en la misma línea solo puede empezar otra sentencia
     * (o cerrarse un bloque). Si hay otra cosa ("entero n = 1 2", "x = n 1 o n != 2": falta un
     * operador), se reporta UNA vez y se salta el resto de la línea; si no, cada pedazo
     * sobrante se leería como una sentencia aparte (errores en cascada).
     */
    private void sobranteEnLaLinea() {
        if (pos == 0 || es(FIN) || es(LLAVE_DER)) return;
        int linea = tokens.get(pos - 1).linea();
        if (actual().linea() != linea) return;
        if (hayErrorLexicoAntesEnLaLinea(actual()) && !pareceSentenciaGlobal()) {
            // "listo = n >= 2 y @no modoJefe": el léxico ya marcó el error de esta línea; lo que
            // sobra después ("modoJefe") es consecuencia suya, no otro error
            saltarRestoDeLinea(linea);
            return;
        }
        if (INICIO_SENTENCIA.contains(actual().tipo()) && !idSobrante()) return;
        if (llavesDeMas > 0 && cierraEnLaMismaLinea()) {
            // "frase motivo = 1:8 3:8 5:4 }": la frase perdió su '{'
            Token valor = valorDeLaAsignacion(linea);
            registrarEn(valor, "Falta '{' para abrir la frase antes de " + describir(valor) + " (ej. frase f = { 1 2 3 })");
            while (!es(LLAVE_DER)) avanzar();
            avanzar();
            llavesDeMas--;
            return;
        }
        registrar("No se esperaba " + describir(actual()) + " después de la sentencia (¿falta un operador o un salto de línea?)");
        saltarRestoDeLinea(linea);
    }

    /** El primer token después del '=' de la sentencia de esta línea (o el actual si no hay '='). */
    private Token valorDeLaAsignacion(int linea) {
        for (int i = pos - 1; i > 0 && tokens.get(i).linea() == linea; i--) {
            if (tokens.get(i).tipo() == OP_ASIG) return tokens.get(i + 1);
        }
        return actual();
    }

    /**
     * "rapido = vueltas >= 2 y nao modoJefe", "eco = invertir(motivo)x": un nombre después de una
     * sentencia completa, en la misma línea, que no empieza otra sentencia (no le sigue '=', un
     * instrumento, '{' ni otro nombre en su línea). Sobra; si no, el error saldría en la línea de abajo.
     */
    private boolean idSobrante() {
        if (!es(ID)) return false;
        Token sig = siguiente();
        if (sig.linea() != actual().linea()) return true;
        return sig.tipo() != OP_ASIG && sig.tipo() != INSTRUMENTO && sig.tipo() != LLAVE_IZQ && sig.tipo() != ID;
    }

    private void saltarRestoDeLinea(int linea) {
        while (!es(FIN) && !es(LLAVE_DER) && actual().linea() == linea) {
            if (es(LLAVE_IZQ)) saltarLlaves();
            else avanzar();
        }
    }

    private boolean hayErrorLexicoAntesEnLaLinea(Token t) {
        for (ErrorCompilacion e : erroresLexicos) {
            if (!e.advertencia() && e.linea() == t.linea() && e.columna() < t.columna()) return true;
        }
        return false;
    }

    /** Salta un bloque '{ ... }' completo, con los bloques que tenga adentro. */
    private void saltarLlaves() {
        int nivel = 0;
        do {
            if (es(LLAVE_IZQ)) nivel++;
            else if (es(LLAVE_DER)) nivel--;
            avanzar();
        } while (nivel > 0 && !es(FIN));
    }

    /** El token que está k lugares adelante del actual (0 = el actual). */
    private Token adelante(int k) { return tokens.get(Math.min(pos + k, tokens.size() - 1)); }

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
                // solo si de verdad ocupa el lugar del nombre: le sigue '=' o termina la línea
                String reservada = actual().linea() == t.linea()
                        && (siguiente().tipo() == OP_ASIG && asignacionesEnLaLinea() == 1
                            || siguiente().linea() > actual().linea() || siguiente().tipo() == FIN)
                        ? palabraDelLenguaje(actual()) : null;
                if (reservada != null) {
                    // "entero si = 3", "frase b = {...}": la palabra es del lenguaje; se reporta y se usa como nombre
                    registrar("'" + actual().lexema() + "' no puede ser nombre de variable: es " + reservada
                            + " del lenguaje (usa otro nombre)");
                }
                Token nombre = reservada != null ? avanzar()
                        : esperar(ID, "Se esperaba el nombre de la variable después de '" + t.lexema() + "'");
                Expresion valor = null;
                if (es(OP_ASIG)) {
                    avanzar();
                    valor = expresion();
                }
                return new Sentencia.Declaracion(t.lexema(), nombre.lexema(), valor, t.linea(), t.columna());
            }
            case ID -> {
                // "ruid = {C, D}": una lista de notas con letra, pero con el instrumento mal escrito.
                // Se reporta UN error y se lee la lista; si no, cada nota daría su propio error.
                if (secuenciaMalEscrita()) {
                    leerSecuenciaMalEscrita();
                    return null;
                }
                avanzar();
                if (es(OP_ASIG)) {
                    avanzar();
                    return new Sentencia.Asignacion(t.lexema(), expresion(), t.linea(), t.columna());
                }
                if (!es(INSTRUMENTO) && !es(FIN) && siguiente().tipo() == INSTRUMENTO && adelante(2).tipo() == LLAVE_IZQ
                        && siguiente().linea() == t.linea()) {
                    // "melodia- cuadrada {": sobra algo entre el nombre de la pista y el instrumento
                    registrar("No se esperaba " + describir(actual()) + " entre el nombre de la pista '" + t.lexema()
                            + "' y su instrumento");
                    avanzar();
                }
                if (es(INSTRUMENTO)) {
                    Token instrumento = avanzar();
                    BloqueMusical cuerpo = bloqueMusical(true);
                    return new Sentencia.Pista(t.lexema(), instrumento.lexema(), cuerpo, t.linea(), t.columna());
                }
                // "acompanamiento pi@no {": el instrumento tiene un error léxico (ya reportado). Se
                // analiza el bloque de la pista igual, para encontrar los errores de adentro.
                if (es(ERROR_LEXICO) && siguiente().tipo() == LLAVE_IZQ && siguiente().linea() == t.linea()) {
                    avanzar();
                    bloqueMusical();
                    return null;
                }
                // "melodia cuadrad { ... }" o "melodia { ... }": es una pista con el instrumento mal
                // escrito o sin instrumento. Se reporta UN error y se analiza el bloque como pista;
                // si no, todo lo de adentro se leería como sentencias sueltas (errores en cascada).
                if (es(ID) && siguiente().tipo() == LLAVE_IZQ && actual().linea() == t.linea()
                        && adelante(2).tipo() == INSTRUMENTO && adelante(3).tipo() == OP_ASIG) {
                    // "repet icion { piano = {C, D} }": adentro hay listas de notas → debía ser 'repeticion'
                    Token malo = avanzar();
                    registrarEn(t, "Se esperaba 'repeticion' antes de '{', pero se encontró '" + t.lexema() + " "
                            + malo.lexema() + "'");
                    return restoBucle(t);
                }
                // "bajo_1 trianguldds cuadrad {": dos palabras donde va el instrumento. Si una se
                // parece a un instrumento, es el instrumento mal escrito y la otra es la que sobra:
                // son dos errores distintos y se reportan los dos.
                if (es(ID) && siguiente().tipo() == ID && adelante(2).tipo() == LLAVE_IZQ
                        && actual().linea() == t.linea() && siguiente().linea() == t.linea()) {
                    Token a = avanzar(), b = avanzar();
                    String comoA = instrumentoParecido(a.lexema()), comoB = instrumentoParecido(b.lexema());
                    if (comoB != null) {
                        registrarEn(a, "No se esperaba '" + a.lexema() + "' entre el nombre de la pista '" + t.lexema()
                                + "' y su instrumento");
                        instrumentoMalEscrito(b, comoB);
                    } else if (comoA != null) {
                        instrumentoMalEscrito(a, comoA);
                        registrarEn(b, "No se esperaba '" + b.lexema() + "' entre el instrumento '" + a.lexema() + "' y '{'");
                    } else {
                        registrarEn(a, "'" + a.lexema() + " " + b.lexema() + "' no es un instrumento. La pista '" + t.lexema()
                                + "' necesita uno de estos: " + INSTRUMENTOS);
                    }
                    bloqueMusical();
                    return null;
                }
                if (es(ID) && siguiente().tipo() == LLAVE_IZQ && actual().linea() == t.linea()) {
                    Token malo = avanzar();
                    registrarEn(malo, "'" + malo.lexema() + "' no es un instrumento. La pista '" + t.lexema()
                            + "' necesita uno de estos: " + INSTRUMENTOS);
                    bloqueMusical();
                    return null;
                }
                // "repeticio { piano = {C, D} }": adentro hay listas de notas → debía ser 'repeticion'
                if (es(LLAVE_IZQ) && siguiente().tipo() == INSTRUMENTO && adelante(2).tipo() == OP_ASIG) {
                    registrarEn(t, "Se esperaba 'repeticion' antes de '{', pero se encontró '" + t.lexema() + "'");
                    return restoBucle(t);
                }
                if (es(LLAVE_IZQ)) {
                    registrar("Falta el instrumento de la pista '" + t.lexema() + "' antes de '{'. Puede ser: "
                            + INSTRUMENTOS);
                    bloqueMusical();
                    return null;
                }
                return error("Después de '" + t.lexema() + "' se esperaba '=' (asignación) o un instrumento (pista)");
            }
            case ERROR_LEXICO -> {
                // "acompa@namiento piao {": el nombre de la pista tiene un error léxico (ya reportado).
                // Ese lexema ocupa el lugar del nombre: se toma como tal y se analiza la pista. Si no,
                // la recuperación se saltaría el bloque entero y los errores de adentro ("[13, 3, 5]",
                // una '}' que falta) solo saldrían después de corregir el nombre.
                Token sigue = siguiente();
                if (sigue.linea() == t.linea() && (sigue.tipo() == INSTRUMENTO || sigue.tipo() == ID)
                        && adelante(2).tipo() == LLAVE_IZQ && adelante(2).linea() == t.linea()) {
                    avanzar();
                    Token instrumento = avanzar();
                    if (instrumento.tipo() == ID) {
                        String como = instrumentoParecido(instrumento.lexema());
                        if (como != null) {
                            instrumentoMalEscrito(instrumento, como);
                        } else {
                            registrarEn(instrumento, "'" + instrumento.lexema() + "' no es un instrumento. La pista"
                                    + " necesita uno de estos: " + INSTRUMENTOS);
                        }
                    }
                    bloqueMusical();
                    return null;
                }
                return error("Sentencia no válida: no se esperaba " + describir(t));
            }
            case KW_SI -> {
                return siGlobal();
            }
            case KW_REPETICION -> {
                return bucle();
            }
            case INSTRUMENTO -> {
                // "cuadrada { mf 1:4 ... }": una pista a la que le falta el nombre (el contenido es de
                // pista, no una lista de letras). Se reporta UN error y se analiza el bloque.
                if (siguiente().tipo() == LLAVE_IZQ && empiezaContenidoDePista(adelante(2), adelante(3))) {
                    registrar("Falta el nombre de la pista antes de '" + t.lexema() + "' (ej. melodia "
                            + t.lexema() + " { ... })");
                    avanzar();
                    bloqueMusical();
                    return null;
                }
                return secuencia();
            }
            default -> {
                if (t.tipo() == NOTA_LETRA) {
                    return error("Las notas deben ir en la lista de un instrumento, por ejemplo: piano = {"
                            + t.lexema() + ", D, E}");
                }
                if (t.tipo() == NOTA || t.tipo() == SILENCIO || t.tipo() == CORCHETE_IZQ) {
                    registrar("Las notas deben ir dentro de una pista: nombre instrumento { ... }");
                    musicaSuelta();
                    return null;
                }
                if (t.tipo() == KW_REPETIR || t.tipo() == KW_TRANSPONER || t.tipo() == DINAMICA
                        || t.tipo() == BARRA_COMPAS || t.tipo() == LIGADURA) {
                    registrar(describir(t) + " debe ir dentro de una pista: nombre instrumento { ... }");
                    musicaSuelta();
                    return null;
                }
                if (t.tipo() == LLAVE_DER && cierresHuerfanos > 0) {
                    // la '}' de un bloque al que le faltó la '{' (ya se reportó)
                    cierresHuerfanos--;
                    llavesDeMas--;
                    avanzar();
                    return null;
                }
                if (t.tipo() == LLAVE_IZQ) {
                    if (siguiente().tipo() == INSTRUMENTO && adelante(2).tipo() == OP_ASIG) {
                        // "{ bajo = {C, D} }": se borró 'repeticion'
                        registrar("Falta 'repeticion' antes de '{' (ej. repeticion { piano = {C, D, E, F} })");
                        return restoBucle(t);
                    }
                    registrar("Sentencia no válida: no se esperaba '{'");
                    saltarLlaves();
                    return null;
                }
                return error("Sentencia no válida: no se esperaba " + describir(t));
            }
        }
    }

    /**
     * Música fuera de una pista (casi siempre porque sobra una '}' que cerró la pista antes
     * de tiempo). Ya se reportó un error; aquí se lee como música hasta la siguiente sentencia,
     * para no dar un error por cada nota. En el nivel de arriba, la '}' que sigue era la
     * de la pista: se consume sin otro error.
     */
    private void musicaSuelta() {
        leerElementos(new ArrayList<>(), null);
        if (es(LLAVE_DER) && nivelBloques == 0) avanzar();
    }

    /** Cuántos bloques de sentencias ({ } de un 'si' global) están abiertos. */
    private int nivelBloques = 0;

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
        Token abre = abrirLlave( "Se esperaba '{'");
        List<Sentencia> lista = new ArrayList<>();
        nivelBloques++;
        try {
            while (!es(LLAVE_DER) && !es(FIN)) {
                Sentencia s = sentenciaConRecuperacion();
                if (s != null) lista.add(s);
            }
        } finally {
            nivelBloques--;
        }
        esperar(LLAVE_DER, "Falta '}' para cerrar el bloque abierto en la línea " + abre.linea());
        return lista;
    }

    // ================================================================== repeticion y listas de notas

    /** KW_REPETICION REPETICION? '{' secuencia* '}' */
    private Sentencia bucle() {
        return restoBucle(esperar(KW_REPETICION, "Se esperaba 'repeticion'"));
    }

    /** Lo que sigue a 'repeticion' (o a la palabra que debía serlo): REPETICION? '{' secuencia* '}' */
    private Sentencia restoBucle(Token t) {
        Integer veces = null;
        if (es(REPETICION)) {
            Token r = avanzar();
            veces = aEntero(r.lexema().substring(1));
        }
        Token abre;
        if (!es(LLAVE_IZQ) && llavesDeMas > 0 && (es(INSTRUMENTO) && siguiente().tipo() == OP_ASIG || secuenciaMalEscrita())) {
            // "repeticion bajo = {C, D} }": falta la '{' pero las secuencias ya empiezan; se sigue como si estuviera
            errorEnElFinalDelAnterior("Falta '{' después de '" + tokens.get(pos - 1).lexema()
                    + "' (ej. repeticion { piano = {C, D, E, F} })");
            llavesDeMas--;
            abre = tokens.get(pos - 1);
        } else {
            abre = abrirLlave("Se esperaba '{' después de 'repeticion' (ej. repeticion { piano = {C, D, E, F} })");
        }
        List<Sentencia.Secuencia> secuencias = new ArrayList<>();
        // un instrumento aquí es una secuencia del bucle, no el inicio de otra sentencia
        while (!es(LLAVE_DER) && !es(FIN) && (es(INSTRUMENTO) || secuenciaMalEscrita() || sobraAntesDeSecuencia()
                || !comienzaOtraSentencia())) {
            int inicio = pos;
            try {
                if (sobraAntesDeSecuencia()) {
                    // "repeticion {x / piano = {C, D}": sobra un nombre antes de la secuencia
                    registrar("No se esperaba " + describir(actual()) + " dentro de 'repeticion'");
                    avanzar();
                    continue;
                }
                if (secuenciaMalEscrita()) {
                    leerSecuenciaMalEscrita();
                    continue;
                }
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

    /** "x piano = {": un nombre suelto justo antes de una secuencia de 'repeticion'. */
    private boolean sobraAntesDeSecuencia() {
        return es(ID) && siguiente().tipo() == INSTRUMENTO && adelante(2).tipo() == OP_ASIG;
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
        List<ElementoMusical.Evento> notas = listaDeNotas(inst.lexema());
        return new Sentencia.Secuencia(inst.lexema(), notas, inst.linea(), inst.columna());
    }

    /** '{' ( notaDeLista ( ',' notaDeLista )* )? '}'  — la lista de notas con letra de una secuencia. */
    private List<ElementoMusical.Evento> listaDeNotas(String instrumento) {
        Token abre = abrirLlave( "Se esperaba '{' con la lista de notas (ej. " + instrumento + " = {C, D, E, F})");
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
        Token cierre = esperar(LLAVE_DER, "Falta '}' para cerrar la lista de notas abierta en la línea " + abre.linea());
        if (llavesDeMas > 0 && es(LLAVE_DER) && actual().linea() == cierre.linea()) {
            if (cierresHuerfanos > 0) cierresHuerfanos--;   // es la de una '{' que faltaba (ya reportada)
            else registrar("Sobra '}' (no tiene su '{')");
            llavesDeMas--;
            avanzar();
        }
        return notas;
    }

    /**
     * ¿Lo que empieza k lugares adelante (justo después de una '{') es una lista de notas con
     * letra? C, ...   [C, ...   0, ...   0:8, ...   f, ...
     */
    private boolean empiezaListaDeLetras(int k) {
        TipoToken a = adelante(k).tipo(), b = adelante(k + 1).tipo(), c = adelante(k + 2).tipo();
        return a == NOTA_LETRA
                || (a == CORCHETE_IZQ && b == NOTA_LETRA)
                || ((a == SILENCIO || a == DINAMICA) && (b == COMA || (b == DURACION && c == COMA)));
    }

    /** "baj = {C, D}": una secuencia con el instrumento mal escrito (un nombre en su lugar). */
    private boolean secuenciaMalEscrita() {
        return es(ID) && siguiente().tipo() == OP_ASIG && adelante(2).tipo() == LLAVE_IZQ && empiezaListaDeLetras(3);
    }

    /** Reporta el instrumento mal escrito de una secuencia y lee su lista de notas. */
    private void leerSecuenciaMalEscrita() {
        Token malo = avanzar();
        registrarEn(malo, "'" + malo.lexema() + "' no es un instrumento. Una lista de notas con letra "
                + "necesita uno de estos: " + INSTRUMENTOS);
        avanzar(); // '='
        listaDeNotas(malo.lexema());
    }

    /** ¿Lo que sigue a una '{' es contenido de pista (grados, repetir, si...) y no una lista de letras? */
    private static boolean empiezaContenidoDePista(Token a, Token b) {
        return switch (a.tipo()) {
            case NOTA, KW_REPETIR, KW_TRANSPONER, KW_SI, BARRA_COMPAS, LIGADURA, ID -> true;
            case CORCHETE_IZQ -> b.tipo() == NOTA;
            // "f" sola en una lista es la nota F ({f, g}); en una pista va seguida de notas
            case DINAMICA -> b.tipo() != COMA && b.tipo() != LLAVE_DER && b.tipo() != DURACION;
            default -> false;
        };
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
            while (true) {
                if (!esNotaLetra() && !es(COMA) && !es(CORCHETE_DER) && cierraEnLaLinea(CORCHETE_DER)) {
                    // "[C, X, E]": el elemento no es una nota, pero el acorde se cierra en esta línea
                    registrar(es(NOTA) ? letraNoGrado() : "Se esperaba una nota (C, D, E, F, G, A, B) dentro del acorde, pero se encontró "
                            + describir(actual()));
                    saltarElementoDelAcorde();
                } else {
                    notas.add(notaLetra("Se esperaba una nota (C, D, E, F, G, A, B) dentro del acorde").lexema());
                }
                if (aceptar(COMA)) continue;
                if (!es(CORCHETE_DER) && cierraEnLaLinea(CORCHETE_DER)) {
                    registrar("No se esperaba " + describir(actual()) + " dentro del acorde");
                    saltarElementoDelAcorde();
                    if (aceptar(COMA)) continue;
                }
                break;
            }
            esperar(CORCHETE_DER, "Falta ']' para cerrar el acorde");
        } else if (es(SILENCIO)) {
            notas.add(avanzar().lexema());
        } else {
            notas.add(notaLetra("Se esperaba una nota (C, D, E, F, G, A, B) o un silencio (0)").lexema());
        }
        String duracion = es(DURACION) ? avanzar().lexema() : null;
        return new ElementoMusical.Evento(notas, acorde, duracion, t.linea(), t.columna());
    }

    private String letraNoGrado() {
        return "En una lista las notas se escriben con letra (C, D, E, F, G, A, B), no con grados como '"
                + actual().lexema() + "'";
    }

    private boolean esNotaLetra() {
        return es(NOTA_LETRA) || es(DINAMICA) || es(ERROR_LEXICO);
    }

    /**
     * ¿El token dado aparece más adelante en la misma línea, antes de que se abra o cierre otro
     * bloque? Sirve para saber si un acorde con un elemento malo sí se cierra en su línea.
     */
    private boolean cierraEnLaLinea(TipoToken tipo) {
        int linea = actual().linea();
        for (int i = pos; i < tokens.size(); i++) {
            Token k = tokens.get(i);
            if (k.tipo() == FIN || k.linea() != linea) return false;
            if (k.tipo() == tipo) return true;
            if (k.tipo() == LLAVE_IZQ || k.tipo() == LLAVE_DER || k.tipo() == CORCHETE_IZQ && i > pos) return false;
        }
        return false;
    }

    /** Salta lo que queda del elemento malo de un acorde, hasta la siguiente ',' o el ']'. */
    private void saltarElementoDelAcorde() {
        while (!es(COMA) && !es(CORCHETE_DER) && !es(FIN)) avanzar();
    }

    private Token notaLetra(String mensaje) {
        if (es(NOTA_LETRA) || es(DINAMICA) || es(ERROR_LEXICO)) return avanzar();
        if (es(NOTA)) return error(letraNoGrado());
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
            if (es(LLAVE_IZQ)) saltarLlaves();
            else avanzar();
        }
    }

    /**
     * Espera la '{' que abre un bloque. Si sobra un token justo antes en la misma línea
     * ("piano piano {", "repetir vueltas vueltas {"), lo reporta, lo salta y abre el bloque:
     * sin esto, todo el contenido del bloque daría errores en cascada.
     */
    private Token abrirLlave(String mensaje) {
        if (!es(LLAVE_IZQ) && !es(FIN) && !es(LLAVE_DER) && siguiente().tipo() == LLAVE_IZQ
                && siguiente().linea() == actual().linea()) {
            registrar("Sobra " + describir(actual()) + " antes de '{'");
            avanzar();
        }
        if (!es(LLAVE_IZQ) && !es(ERROR_LEXICO) && llavesDeMas > 0) cierresHuerfanos++;
        return esperar(LLAVE_IZQ, mensaje);
    }

    // ================================================================== música

    private BloqueMusical bloqueMusical() { return bloqueMusical(false); }

    /** ¿En lo que queda de esta línea hay una '}' antes que una '{'? ("transponer 2 coro }": falta la '{') */
    private boolean cierraEnLaMismaLinea() {
        int linea = actual().linea();
        for (int k = 0; adelante(k).tipo() != FIN && adelante(k).linea() == linea; k++) {
            if (adelante(k).tipo() == LLAVE_IZQ) return false;
            if (adelante(k).tipo() == LLAVE_DER) return true;
        }
        return false;
    }

    /**
     * elemento* hasta la '}' (o hasta algo que solo puede ser una sentencia global), con
     * recuperación: un error en un elemento se salta hasta el siguiente elemento.
     */
    private void leerElementos(List<ElementoMusical> elementos, Token abre) {
        while (!es(LLAVE_DER) && !es(FIN) && !pareceSentenciaGlobal() && !(es(KW_SINO) && llavesDeMas < 0)
                && !terminaPorSangria(abre)) {
            if (es(LLAVE_IZQ)) {
                // "{ ... }" suelto (se borró o se escribió mal repetir, transponer o si): se reporta una
                // vez y se salta entero, con su 'sino'; si no, su '}' cerraría la pista antes de tiempo
                // (si antes en la misma línea ya hay un error, ese error es la causa: "@transponer 2 { }")
                if (llavesDeMas < 0) {
                    // en el archivo hay una '{' de más: es esta ("{ { 1 2 }")
                    registrar("Sobra '{' (no tiene su '}')");
                    llavesDeMas++;
                    avanzar();
                    continue;
                }
                if (!hayErrorAntesEnLaLinea(actual())) {
                    registrar("Este bloque '{ }' necesita 'repetir', 'transponer' o 'si' antes");
                }
                saltarLlaves();
                if (es(KW_SINO)) {
                    avanzar();
                    if (es(LLAVE_IZQ)) saltarLlaves();
                }
                continue;
            }
            if (es(PAR_IZQ)) {
                registrar("Este '(' necesita el nombre de una función antes (ej. subir(motivo, 2))");
                saltarParentesis();
                continue;
            }
            int inicio = pos;
            try {
                ElementoMusical el = elemento();
                if (el != null) elementos.add(el);
            } catch (ErrorSintactico e) {
                if (pos == inicio) avanzar();
                // un bloque { } o un ( ) que quedó suelto se salta entero, para no leer su contenido aparte
                while (!es(FIN) && !es(LLAVE_DER) && !INICIO_ELEMENTO.contains(actual().tipo())) {
                    if (es(LLAVE_IZQ)) saltarLlaves();
                    else if (es(PAR_IZQ)) saltarParentesis();
                    else avanzar();
                }
            }
        }
    }

    /** Salta un '( ... )' completo, sin pasar de la '}' que cierra el bloque. */
    private void saltarParentesis() {
        int nivel = 0;
        do {
            if (es(PAR_IZQ)) nivel++;
            else if (es(PAR_DER)) nivel--;
            avanzar();
        } while (nivel > 0 && !es(FIN) && !es(LLAVE_DER));
    }

    /**
     * bloqueMusical → '{' elemento* '}'
     * @param puedeFaltarLlave para la pista, repetir, transponer y si: si falta la '{' pero la
     *                música ya empieza en la línea siguiente, se reporta la '{' que falta y se
     *                sigue como si estuviera (si no, todo el contenido daría errores en cascada).
     *                En 'sino' no se usa: ahí "sino eco }" se recupera mejor sin esto.
     */
    private BloqueMusical bloqueMusical(boolean puedeFaltarLlave) {
        Token abre;
        Token previo = tokens.get(Math.max(pos - 1, 0));
        if (puedeFaltarLlave && !es(LLAVE_IZQ) && (actual().linea() > previo.linea() || cierraEnLaMismaLinea())
                && INICIO_ELEMENTO.contains(actual().tipo()) && !pareceSentenciaGlobal()) {
            agregar(new ErrorCompilacion(FASE, previo.linea(), previo.columna() + previo.lexema().length(),
                    "Falta '{' para abrir el bloque, después de '" + previo.lexema() + "'"));
            if (llavesDeMas > 0) llavesDeMas--;
            abre = previo;
        } else {
            abre = abrirLlave("Se esperaba '{' para abrir el bloque musical");
        }
        List<ElementoMusical> elementos = new ArrayList<>();
        leerElementos(elementos, abre);
        if (terminaPorSangria(abre)) {
            // "repetir vueltas {" sin su '}': la línea de abajo ya regresó a la sangría de 'repetir'.
            // El error se marca donde terminaba el bloque, no al final del archivo.
            errorEnElFinalDelAnterior("Falta '}' para cerrar el bloque abierto en la línea " + abre.linea());
            llavesDeMas++;
            return new BloqueMusical(elementos, abre.linea(), abre.columna());
        }
        if (es(KW_SINO) && llavesDeMas < 0) {
            // "si x { eco sino { ... }": falta la '}' antes de 'sino'; el bloque se da por cerrado
            errorEnElFinalDelAnterior("Falta '}' antes de 'sino' para cerrar el bloque abierto en la línea " + abre.linea());
            llavesDeMas++;
            return new BloqueMusical(elementos, abre.linea(), abre.columna());
        }
        Token cierre = esperar(LLAVE_DER, "Falta '}' para cerrar el bloque abierto en la línea " + abre.linea());
        if (llavesDeMas > 0 && es(LLAVE_DER) && actual().linea() == cierre.linea()) {
            // "transponer 2 { coro } }": en el archivo hay una '}' de más y es esta
            if (cierresHuerfanos > 0) cierresHuerfanos--;   // es la de una '{' que faltaba (ya reportada)
            else registrar("Sobra '}' (no tiene su '{')");
            llavesDeMas--;
            avanzar();
        }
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
        if (t == ID && siguiente().tipo() == INSTRUMENTO) return true;
        // "coro = ..." dentro de un bloque: es una sentencia global (falta la '}') solo si empieza
        // la línea y más adelante no hay una '}' que cierre este bloque. Si no, es un error dentro
        // del bloque ("{ co=ro }", "{ coro= }") y se reporta ahí, sin cerrar el bloque.
        return t == ID && siguiente().tipo() == OP_ASIG && empiezaLinea() && !hayLlaveQueCierra();
    }

    /** Cuántos '=' quedan en la línea a partir del token actual ("e=co = ..." tiene dos: ahí 'e' no es el nombre). */
    private int asignacionesEnLaLinea() {
        int n = 0, linea = actual().linea();
        for (int i = pos; i < tokens.size() && tokens.get(i).linea() == linea; i++) if (tokens.get(i).tipo() == OP_ASIG) n++;
        return n;
    }

    /** Si el token es una palabra del lenguaje (no un nombre), qué es; si no, null. */
    private static String palabraDelLenguaje(Token t) {
        return switch (t.tipo()) {
            case KW_TITULO, KW_TEMPO, KW_COMPAS, KW_ESCALA, KW_REPETIR, KW_TRANSPONER, KW_SI, KW_SINO,
                 KW_REPETICION, TIPO_DATO, OP_Y, OP_O, OP_NO -> "una palabra reservada";
            case BOOLEANO -> "un valor lógico";
            case INSTRUMENTO -> "un instrumento";
            case MODO -> "un modo de escala";
            case TONICA -> "una nota de la escala (tónica)";
            case NOTA_LETRA -> "una nota con letra";
            case DINAMICA -> "una dinámica";
            default -> null;
        };
    }

    /**
     * ¿El bloque abierto por 'abre' ya terminó, a juzgar por la sangría? Solo se usa si en el
     * archivo falta una '}' y el contenido del bloque sí está sangrado: el token actual empieza
     * una línea con la misma sangría (o menos) que la línea donde se abrió el bloque.
     */
    private boolean terminaPorSangria(Token abre) {
        if (abre == null || llavesDeMas >= 0 || !empiezaLinea() || es(LLAVE_DER) || es(FIN)) return false;
        if (actual().linea() <= abre.linea()) return false;
        int sangriaBloque = sangria(abre.linea());
        // el contenido debe estar más sangrado que la línea que abre (si todo va pegado a la izquierda, no se sabe)
        Token primero = null;
        for (int i = pos - 1; i >= 0 && tokens.get(i).linea() > abre.linea(); i--) primero = tokens.get(i);
        if (primero == null) {
            // bloque de una línea ("repetir x3 { 1 2 |"): la música iba en la misma línea de la '{'
            int i = tokens.indexOf(abre);
            boolean contenidoEnLaLinea = i >= 0 && i + 1 < tokens.size() && tokens.get(i + 1).linea() == abre.linea();
            return contenidoEnLaLinea && actual().columna() <= sangriaBloque;
        }
        if (sangria(primero.linea()) <= sangriaBloque) return false;
        return actual().columna() <= sangriaBloque;
    }

    /** Columna del primer token de la línea. */
    private int sangria(int linea) {
        for (Token t : tokens) if (t.linea() == linea) return t.columna();
        return 1;
    }

    /** ¿El token actual es el primero de su línea? */
    private boolean empiezaLinea() {
        return pos == 0 || tokens.get(pos - 1).linea() < actual().linea();
    }

    /** ¿Más adelante hay una '}' de más (que cierra el bloque abierto en el que estamos)? */
    private boolean hayLlaveQueCierra() {
        int nivel = 0;
        for (int i = pos; i < tokens.size(); i++) {
            TipoToken k = tokens.get(i).tipo();
            if (k == LLAVE_IZQ) nivel++;
            else if (k == LLAVE_DER && --nivel < -nivelBloques) return true;
        }
        return false;
    }

    /** ¿Ya hay un error (léxico o sintáctico) antes del token dado, en su misma línea? */
    private boolean hayErrorAntesEnLaLinea(Token t) {
        for (List<ErrorCompilacion> lista : List.of(errores, erroresLexicos)) {
            for (ErrorCompilacion e : lista) {
                if (!e.advertencia() && e.linea() == t.linea() && e.columna() < t.columna()) return true;
            }
        }
        return false;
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
                    veces = expresionDeCabecera();
                }
                return new ElementoMusical.Repetir(veces, bloqueMusical(true), t.linea(), t.columna());
            }
            case KW_TRANSPONER -> {
                avanzar();
                Expresion semitonos;
                if (es(LLAVE_IZQ)) {
                    registrarEn(t, "Falta la cantidad de semitonos después de 'transponer' (ej. transponer 2 { ... })");
                    semitonos = new Expresion.Entero(0, t.linea(), t.columna());
                } else {
                    semitonos = expresionDeCabecera();
                }
                return new ElementoMusical.Transponer(semitonos, bloqueMusical(true), t.linea(), t.columna());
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
                // "1-_:4": la duración quedó suelta por un error anterior pegado a ella; ese error basta
                Token previo = tokens.get(Math.max(pos - 1, 0));
                if (pos > 0 && previo.linea() == t.linea() && previo.columna() + previo.lexema().length() == t.columna()
                        && hayErrorAntesEnLaLinea(t)) {
                    avanzar();
                    return null; // no se agrega nada al bloque
                }
                return error("La duración '" + t.lexema() + "' debe ir pegada a una nota, acorde o silencio (ej. 5" + t.lexema() + ")");
            }
            default -> {
                if (errorReciente()) {
                    // "rep=etir x5 { }": ya se reportó el '=' hace uno o dos tokens; "x5" es parte del mismo error
                    avanzar();
                    return null;
                }
                return error("No se esperaba " + describir(t) + " dentro de la música");
            }
        }
    }

    private ElementoMusical siMusical() {
        Token si = esperar(KW_SI, "Se esperaba 'si'");
        Expresion condicion = condicion(si);
        BloqueMusical entonces = bloqueMusical(true);
        BloqueMusical sino = null;
        if (es(KW_SINO)) {
            Token tSino = avanzar();
            if (es(KW_SI)) {
                // sino si ... → se guarda como un bloque con un único "si" adentro
                ElementoMusical anidado = siMusical();
                sino = new BloqueMusical(List.of(anidado), tSino.linea(), tSino.columna());
            } else {
                // "sino coro }": si en el archivo sobra una '}', es que falta esta '{'
                sino = bloqueMusical(llavesDeMas > 0);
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
        // "1, 3, 5]": notas separadas por comas sin '[' → es un acorde al que le falta el corchete
        boolean faltaCorchete = es(NOTA) && siguiente().tipo() == COMA;
        if (faltaCorchete) registrar("Falta '[' para abrir el acorde (ej. [1, 3, 5])");
        if (es(CORCHETE_IZQ) || faltaCorchete) {
            acorde = true;
            if (!faltaCorchete) avanzar();
            boolean primera = true;
            while (true) {
                // Los errores dentro del acorde se reportan y se sigue leyendo el acorde, para no
                // generar errores en cascada con el resto de sus notas
                if (es(SILENCIO)) {
                    registrar("Un acorde solo puede contener notas, no silencios");
                    avanzar();
                } else if (es(CORCHETE_DER)) {
                    registrar(primera ? "El acorde está vacío" : "Sobra la ',' antes de ']'");
                } else if (es(COMA)) {
                    registrar("Falta una nota antes de ',' en el acorde");
                } else if (!es(NOTA) && !es(ERROR_LEXICO) && cierraEnLaLinea(CORCHETE_DER)) {
                    // "[-1, 3, 5]", "[x3, 5]", "[11, 3]": el elemento no es una nota, pero el acorde
                    // sí se cierra en esta línea → un solo error y se sigue con el siguiente elemento
                    registrar("Se esperaba una nota (grado del 1 al 7, ej. 1, 3b, 5#) dentro del acorde, pero se encontró "
                            + describir(actual()));
                    saltarElementoDelAcorde();
                } else {
                    notas.add(esperar(NOTA, "Se esperaba una nota dentro del acorde").lexema());
                }
                primera = false;
                if (aceptar(COMA)) continue;
                if (es(NOTA) && actual().linea() == t.linea()) {
                    registrar("Falta ',' entre las notas del acorde");
                    continue;
                }
                if (!es(CORCHETE_DER) && cierraEnLaLinea(CORCHETE_DER)) {
                    // "[1@, 3]" o "[1 x, 3]": algo sobra después de la nota
                    registrar("No se esperaba " + describir(actual()) + " dentro del acorde");
                    saltarElementoDelAcorde();
                    if (aceptar(COMA)) continue;
                }
                break;
            }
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
            Token op = operador();
            izq = new Expresion.Binaria(op.lexema(), izq, conjuncion(), op.linea(), op.columna());
        }
        return izq;
    }

    /** conjuncion → negacion ( 'y' negacion )* */
    private Expresion conjuncion() {
        Expresion izq = negacion();
        while (es(OP_Y)) {
            Token op = operador();
            izq = new Expresion.Binaria(op.lexema(), izq, negacion(), op.linea(), op.columna());
        }
        return izq;
    }

    /** negacion → 'no' negacion | comparacion */
    private Expresion negacion() {
        if (es(OP_NO)) {
            Token op = operador();
            return new Expresion.Unaria(op.lexema(), negacion(), op.linea(), op.columna());
        }
        return comparacion();
    }

    /** comparacion → suma ( ( '==' | '!=' | '<' | '>' | '<=' | '>=' ) suma )? */
    private Expresion comparacion() {
        Expresion izq = suma();
        if (es(OP_IGUAL) || es(OP_DIFERENTE) || es(OP_MENOR) || es(OP_MAYOR)
                || es(OP_MENOR_IGUAL) || es(OP_MAYOR_IGUAL)) {
            Token op = operador();
            izq = new Expresion.Binaria(op.lexema(), izq, suma(), op.linea(), op.columna());
        }
        return izq;
    }

    /** suma → producto ( ( '+' | '-' ) producto )* */
    private Expresion suma() {
        Expresion izq = producto();
        while (es(OP_SUMA) || es(OP_RESTA)) {
            Token op = operador();
            izq = new Expresion.Binaria(op.lexema(), izq, producto(), op.linea(), op.columna());
        }
        return izq;
    }

    /** producto → unario ( ( '*' | '/' ) unario )* */
    private Expresion producto() {
        Expresion izq = unario();
        while (es(OP_MULT) || es(OP_DIV)) {
            Token op = operador();
            izq = new Expresion.Binaria(op.lexema(), izq, unario(), op.linea(), op.columna());
        }
        return izq;
    }

    /**
     * Consume un operador. Su operando debe empezar en la misma línea: "frase batalla = ataque + golpe-"
     * al final de la línea es un valor que falta, no una expresión que sigue en la línea de abajo
     * (si no, la sentencia de abajo se tomaría como el operando y el error saldría ahí).
     */
    private Token operador() {
        Token op = avanzar();
        if (es(FIN) || actual().linea() > op.linea()) {
            errorFaltante("Se esperaba un valor (número, texto, verdadero/falso, variable o frase) después de '"
                    + op.lexema() + "'");
        }
        return op;
    }

    /** unario → ( '-' | '+' ) unario | primario */
    private Expresion unario() {
        if (es(OP_RESTA) || es(OP_SUMA)) {
            Token op = operador();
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
                boolean antes = enCabecera;
                enCabecera = false; // dentro de ( ) una '{' sí puede ser una frase
                Expresion dentro;
                try {
                    dentro = expresion();
                } finally {
                    enCabecera = antes;
                }
                esperar(PAR_DER, "Falta ')' para cerrar el paréntesis");
                return dentro;
            }
            case LLAVE_IZQ -> {
                if (enCabecera) {
                    // "transponer 2 - { coro }": falta el valor; la '{' se deja para el bloque
                    registrar("Se esperaba un valor (número, variable o verdadero/falso) antes de '{'");
                    return new Expresion.Entero(0, t.linea(), t.columna());
                }
                BloqueMusical musica = bloqueMusical();
                return new Expresion.Frase(musica, t.linea(), t.columna());
            }
            case CIFRA_COMPAS -> {
                return error("'" + t.lexema() + "' es una cifra de compás; para dividir deja espacios: "
                        + t.lexema().replace("/", " / "));
            }
            default -> {
                if (llavesDeMas > 0 && INICIO_ELEMENTO.contains(t.tipo()) && t.tipo() != ID && cierraEnLaMismaLinea()) {
                    // "frase golpe = [1, 3, 5]:4 0:4 }": la frase perdió su '{'
                    registrar("Falta '{' para abrir la frase antes de " + describir(t) + " (ej. frase f = { 1 2 3 })");
                    while (!es(LLAVE_DER)) avanzar();
                    avanzar();
                    llavesDeMas--;
                    return new Expresion.Entero(0, t.linea(), t.columna());
                }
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
        boolean antes = enCabecera;
        enCabecera = false; // un argumento sí puede ser una frase: subir({1 2 3}, 2)
        int abre = pos - 1;
        try {
            leerArgumentos(id, args);
        } catch (ErrorSintactico e) {
            // "subir(ata=que, 3)": el error ya se reportó. Si la ')' de la llamada está en esta
            // línea, se salta hasta ella y se sigue; si no, lo que queda daría errores en cascada.
            int cierre = parentesisQueCierra(abre);
            if (cierre < 0) throw e;
            pos = cierre;
        } finally {
            enCabecera = antes;
        }
        if (!es(PAR_DER) && parentesisQueCierra(abre) > pos) {
            // "subir(ataque = 3)": sobra algo antes de la ')'
            registrar("No se esperaba " + describir(actual()) + " en la llamada a '" + id.lexema() + "'");
            pos = parentesisQueCierra(abre);
        }
        esperar(PAR_DER, "Falta ')' para cerrar la llamada a '" + id.lexema() + "'");
        return new Expresion.Llamada(id.lexema(), args, id.linea(), id.columna());
    }

    /** Índice de la ')' que cierra el '(' del índice dado, si está en la misma línea; si no, -1. */
    private int parentesisQueCierra(int abre) {
        int nivel = 0, linea = tokens.get(abre).linea();
        for (int i = abre; i < tokens.size() && tokens.get(i).linea() == linea; i++) {
            TipoToken k = tokens.get(i).tipo();
            if (k == PAR_IZQ) nivel++;
            else if (k == PAR_DER && --nivel == 0) return i;
        }
        return -1;
    }

    private void leerArgumentos(Token id, List<Expresion> args) {
        if (!es(PAR_DER)) {
            while (true) {
                args.add(expresion());
                if (aceptar(COMA)) continue;
                // "subir(motivo semitonos)": falta la coma; se reporta y se sigue con el argumento
                if (INICIO_EXPRESION.contains(actual().tipo()) && actual().linea() == id.linea()) {
                    registrar("Falta ',' entre los argumentos de '" + id.lexema() + "'");
                    continue;
                }
                break;
            }
        }
    }

    /** Condición de un 'si'. Si falta (aparece directo el '{'), se reporta y se supone verdadero. */
    private Expresion condicion(Token si) {
        if (es(LLAVE_IZQ)) {
            registrarEn(si, "Falta la condición del 'si' (ej. si modoJefe { ... })");
            return new Expresion.Logico(true, si.linea(), si.columna());
        }
        return expresionDeCabecera();
    }

    /** true mientras se lee la expresión de un repetir, transponer o si (antes de su '{'). */
    private boolean enCabecera = false;

    /**
     * Expresión antes de un bloque: "transponer 2 - { coro }". Ahí la '{' es el bloque, no una
     * frase literal; si no, la expresión se comería el bloque y faltaría la '{' (errores en cascada).
     */
    private Expresion expresionDeCabecera() {
        boolean antes = enCabecera;
        enCabecera = true;
        try {
            return expresion();
        } finally {
            enCabecera = antes;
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

    /** Registra el error al final del token anterior (lo que falta iba ahí), sin interrumpir. */
    private void errorEnElFinalDelAnterior(String mensaje) {
        Token previo = pos > 0 ? tokens.get(pos - 1) : actual();
        agregar(new ErrorCompilacion(FASE, previo.linea(), previo.columna() + previo.lexema().length(), mensaje));
    }

    /** Registra el error en la posición del token actual sin interrumpir el análisis. */
    private void registrar(String mensaje) {
        Token t = actual();
        agregar(new ErrorCompilacion(FASE, t.linea(), t.columna(), mensaje));
    }

    /** Lista de instrumentos, para reconocer uno mal escrito. */
    private static final List<String> NOMBRES_INSTRUMENTO =
            List.of("piano", "guitarra", "bajo", "sintetizador", "cuadrada", "triangular", "sierra", "ruido");

    /** El instrumento que está a una letra de la palabra ("cuadrad" → "cuadrada"), o null. */
    private static String instrumentoParecido(String palabra) {
        for (String i : NOMBRES_INSTRUMENTO) if (Sugerencias.distancia(palabra, i) == 1) return i;
        return null;
    }

    /** Un instrumento mal escrito: el léxico lo aceptó como nombre, pero ahí va un instrumento. */
    private void instrumentoMalEscrito(Token t, String instrumento) {
        agregar(new ErrorCompilacion(FASE, t.linea(), t.columna(), "'" + t.lexema()
                + "' no es una palabra del lenguaje (¿quisiste escribir '" + instrumento + "'?)"));
    }

    /** Registra el error en la posición de un token dado, sin interrumpir el análisis. */
    private void registrarEn(Token t, String mensaje) {
        agregar(new ErrorCompilacion(FASE, t.linea(), t.columna(), mensaje));
    }

    /** Posición (índice de token) donde se registró el último error sintáctico. */
    private int posUltimoError = -10;

    /** ¿Hubo un error en esta misma línea uno o dos tokens antes? */
    private boolean errorReciente() {
        return pos - posUltimoError <= 2 && pos > 0 && posUltimoError >= 0
                && tokens.get(Math.min(posUltimoError, tokens.size() - 1)).linea() == actual().linea();
    }

    /** Agrega el error, salvo que sea consecuencia de un error léxico. */
    private void agregar(ErrorCompilacion e) {
        if (causadoPorErrorLexico()) return;
        // Una comilla sin pareja voltea toda la línea (texto ↔ código): ese error léxico basta
        for (ErrorCompilacion x : erroresLexicos) if (x.linea() == e.linea() && CaracteresInvalidos.esDeComilla(x)) return;
        // Dos errores en el mismo lugar son el mismo problema visto dos veces: basta el primero
        if (!errores.isEmpty()) {
            ErrorCompilacion ultimo = errores.get(errores.size() - 1);
            if (ultimo.linea() == e.linea() && ultimo.columna() == e.columna()) return;
        }
        errores.add(e);
        posUltimoError = pos;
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
        // "x !-= y": un carácter inválido pegado al inicio de los tokens pegados que terminan en el actual
        Token inicioPegado = t;
        for (int i = pos; i > 0; i--) {
            Token p = tokens.get(i - 1);
            if (p.linea() != inicioPegado.linea() || p.columna() + p.lexema().length() != inicioPegado.columna()) break;
            inicioPegado = p;
        }
        for (ErrorCompilacion e : erroresLexicos) {
            if (e.mensaje().startsWith(CaracteresInvalidos.NO_RECONOCIDO) && e.linea() == inicioPegado.linea()
                    && e.columna() + 1 == inicioPegado.columna() && t.tipo() != FIN) return true;
        }
        // "1=^:4", "C-#5": el error léxico va pegado justo después del token actual; el problema
        // de este token es parte de ese mismo error (se escribió un carácter de más)
        int finActual = t.columna() + t.lexema().length();
        for (ErrorCompilacion e : erroresLexicos) {
            if (!e.advertencia() && e.linea() == t.linea() && e.columna() == finActual && t.tipo() != FIN) return true;
        }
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
