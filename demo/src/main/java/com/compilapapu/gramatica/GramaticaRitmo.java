package com.compilapapu.gramatica;

/**
 * Gramática del lenguaje .ritmo en BNF pura (sin *, + ni ?), factorizada por la
 * izquierda y sin recursión por la izquierda, para que sea LL(1).
 *
 * Es la misma gramática que implementa a mano
 * {@link com.compilapapu.sintactico.AnalizadorSintactico}: cada no terminal es un
 * método (los "resto..." y "...Opcional" son los ciclos while / if de cada método).
 * Los terminales son los nombres de los tokens ({@link com.compilapapu.lexico.TipoToken}).
 */
public final class GramaticaRitmo {

    public static final String TEXTO = """
            # ---------------------------------------------------------- programa
            programa          → sentencias FIN
            sentencias        → sentencia sentencias | ε
            sentencia         → KW_TITULO OP_ASIG expresion
                              | KW_TEMPO OP_ASIG expresion
                              | KW_COMPAS OP_ASIG CIFRA_COMPAS
                              | KW_ESCALA OP_ASIG tonica MODO
                              | TIPO_DATO ID inicializacion
                              | ID restoId
                              | siGlobal
            inicializacion    → OP_ASIG expresion | ε
            restoId           → OP_ASIG expresion | INSTRUMENTO bloqueMusical
            tonica            → TONICA | KW_SI
            siGlobal          → KW_SI expresion LLAVE_IZQ sentencias LLAVE_DER sinoGlobal
            sinoGlobal        → KW_SINO restoSinoGlobal | ε
            restoSinoGlobal   → siGlobal | LLAVE_IZQ sentencias LLAVE_DER

            # ---------------------------------------------------------- música
            bloqueMusical     → LLAVE_IZQ elementos LLAVE_DER
            elementos         → elemento elementos | ε
            elemento          → evento
                              | DINAMICA
                              | BARRA_COMPAS
                              | LIGADURA
                              | KW_REPETIR veces bloqueMusical
                              | KW_TRANSPONER expresion bloqueMusical
                              | siMusical
                              | ID llamadaOpcional
            veces             → REPETICION | expresion
            siMusical         → KW_SI expresion bloqueMusical sinoMusical
            sinoMusical       → KW_SINO restoSinoMusical | ε
            restoSinoMusical  → siMusical | bloqueMusical
            evento            → sonido duracionOpcional
            sonido            → NOTA | SILENCIO | acorde
            duracionOpcional  → DURACION | ε
            acorde            → CORCHETE_IZQ NOTA masNotas CORCHETE_DER
            masNotas          → COMA NOTA masNotas | ε
            llamadaOpcional   → PAR_IZQ argumentosOpcional PAR_DER | ε
            argumentosOpcional → argumentos | ε
            argumentos        → expresion masArgumentos
            masArgumentos     → COMA expresion masArgumentos | ε

            # ---------------------------------------------------------- expresiones (de menor a mayor precedencia)
            expresion         → disyuncion
            disyuncion        → conjuncion restoDisyuncion
            restoDisyuncion   → OP_O conjuncion restoDisyuncion | ε
            conjuncion        → negacion restoConjuncion
            restoConjuncion   → OP_Y negacion restoConjuncion | ε
            negacion          → OP_NO negacion | comparacion
            comparacion       → suma restoComparacion
            restoComparacion  → opComparacion suma | ε
            opComparacion     → OP_IGUAL | OP_DIFERENTE | OP_MENOR | OP_MAYOR | OP_MENOR_IGUAL | OP_MAYOR_IGUAL
            suma              → producto restoSuma
            restoSuma         → opSuma producto restoSuma | ε
            opSuma            → OP_SUMA | OP_RESTA
            producto          → unario restoProducto
            restoProducto     → opProducto unario restoProducto | ε
            opProducto        → OP_MULT | OP_DIV
            unario            → opSuma unario | primario
            primario          → ENTERO | NOTA | SILENCIO | CADENA | BOOLEANO
                              | ID llamadaOpcional
                              | PAR_IZQ expresion PAR_DER
                              | bloqueMusical

            # ---------------------------------------------------------- repeticion y listas de notas con letra
            # (van al final para no cambiar la numeración de las producciones anteriores)
            sentencia         → KW_REPETICION vecesBucle LLAVE_IZQ secuenciasBucle LLAVE_DER
                              | secuencia
            vecesBucle        → REPETICION | ε
            secuenciasBucle   → secuencia secuenciasBucle | ε
            secuencia         → INSTRUMENTO OP_ASIG LLAVE_IZQ listaNotas LLAVE_DER
            listaNotas        → notaDeLista masNotasLista | ε
            masNotasLista     → COMA notaDeLista masNotasLista | ε
            notaDeLista       → sonidoLetra duracionOpcional
            sonidoLetra       → notaLetra | SILENCIO | CORCHETE_IZQ notaLetra masNotasLetra CORCHETE_DER
            notaLetra         → NOTA_LETRA | DINAMICA
            masNotasLetra     → COMA notaLetra masNotasLetra | ε
            """;

    private static Gramatica gramatica;

    private GramaticaRitmo() { }

    public static synchronized Gramatica gramatica() {
        if (gramatica == null) gramatica = Gramatica.desdeTexto(TEXTO);
        return gramatica;
    }
}
