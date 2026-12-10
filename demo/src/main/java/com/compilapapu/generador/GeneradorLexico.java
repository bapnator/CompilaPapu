package com.compilapapu.generador;

import java.util.ArrayList;
import java.util.List;

/**
 * Generador de analizadores léxicos (como JFlex o Flex, pero hecho por nosotros).
 *
 * Recibe una especificación (lista de reglas ER → acción) y construye:
 * <ol>
 *   <li>el árbol de cada expresión regular ({@link ParserER}),</li>
 *   <li>un AFND con el método de Thompson ({@link AFND}),</li>
 *   <li>un AFD con la construcción de subconjuntos ({@link AFD#porSubconjuntos}),</li>
 *   <li>el AFD mínimo ({@link AFD#minimizar}),</li>
 * </ol>
 * y con la tabla del AFD mínimo arma un analizador léxico listo para usar
 * ({@link AnalizadorGenerado}).
 */
public final class GeneradorLexico {

    /** Todo lo que se construyó a partir de la especificación. */
    public record Resultado(List<Regla> reglas, AFND afnd, AFD afd, AFD minimo) { }

    private GeneradorLexico() { }

    /** Construye los autómatas de la especificación. */
    public static Resultado construir(List<Regla> reglas) {
        List<NodoER> arboles = new ArrayList<>();
        for (Regla r : reglas) {
            try {
                arboles.add(ParserER.analizar(r.er()));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Regla " + r.nombre() + ": " + e.getMessage(), e);
            }
        }
        AFND afnd = AFND.deReglas(arboles);
        AFD afd = AFD.porSubconjuntos(afnd);
        return new Resultado(List.copyOf(reglas), afnd, afd, afd.minimizar());
    }

    /** Construye los autómatas y devuelve el analizador léxico generado. */
    public static AnalizadorGenerado generar(List<Regla> reglas) {
        return new AnalizadorGenerado(construir(reglas));
    }
}
