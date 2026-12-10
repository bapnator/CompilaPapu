package com.compilapapu.gramatica;

import java.util.List;

/** Gramáticas de ejemplo para la ventana F10: ambiguas, no LL(1), y sus versiones corregidas. */
public final class EjemplosGramatica {

    /** Un ejemplo: nombre para el menú, texto BNF y una cadena de prueba (terminales separados por espacios). */
    public record Ejemplo(String nombre, String texto, String cadena) {
        @Override public String toString() { return nombre; }
    }

    public static final Ejemplo RITMO = new Ejemplo("Lenguaje .ritmo (LL(1))", GramaticaRitmo.TEXTO,
            "KW_TEMPO OP_ASIG ENTERO FIN");

    public static final Ejemplo EXPRESIONES_AMBIGUA = new Ejemplo("Expresiones ambigua: E → E + E | E * E", """
            # Ambigua: no dice qué operador va primero ni cómo se agrupan.
            # "id + id * id" tiene dos árboles: (id + id) * id  e  id + (id * id).
            E → E + E
              | E * E
              | ( E )
              | id
            """, "id + id * id");

    public static final Ejemplo EXPRESIONES_PRECEDENCIA = new Ejemplo("Expresiones con precedencia (no ambigua, no LL(1))", """
            # El mismo lenguaje sin ambigüedad: * se agrupa antes que + y ambos por la izquierda.
            # No es LL(1) porque tiene recursión por la izquierda (E → E + T).
            E → E + T | T
            T → T * F | F
            F → ( E ) | id
            """, "id + id * id");

    public static final Ejemplo EXPRESIONES_LL1 = new Ejemplo("Expresiones factorizadas (LL(1))", """
            # Sin recursión por la izquierda: ya es LL(1), y por lo tanto no ambigua.
            E  → T E'
            E' → + T E' | ε
            T  → F T'
            T' → * F T' | ε
            F  → ( E ) | id
            """, "id + id * id");

    public static final Ejemplo SINO_COLGANTE = new Ejemplo("si-sino colgante (ambigua)", """
            # ¿A qué "si" pertenece el "sino"?  si c si c a sino a  tiene dos árboles.
            S → si c S
              | si c S sino S
              | a
            """, "si c si c a sino a");

    public static final Ejemplo SINO_RESUELTO = new Ejemplo("si-sino con bloques { } (no ambigua)", """
            # Como en .ritmo: el cuerpo va entre llaves, así cada "sino" queda pegado a su "si".
            S     → si c { S } resto | a
            resto → sino { S } | ε
            """, "si c { si c { a } sino { a } }");

    public static final Ejemplo PARENTESIS = new Ejemplo("Paréntesis balanceados S → S S (infinitos árboles)", """
            # Ambigua de otra forma: S → S S con S → ε da infinitos árboles para la misma cadena.
            S → S S | ( S ) | ε
            """, "( ) ( )");

    public static final Ejemplo AN_BN = new Ejemplo("aⁿbⁿ (para CYK)", """
            # L = { aⁿbⁿ | n ≥ 0 }: libre de contexto pero no regular.
            S → a S b | ε
            """, "a a a b b b");

    public static List<Ejemplo> todos() {
        return List.of(RITMO, EXPRESIONES_AMBIGUA, EXPRESIONES_PRECEDENCIA, EXPRESIONES_LL1,
                SINO_COLGANTE, SINO_RESUELTO, PARENTESIS, AN_BN);
    }

    private EjemplosGramatica() { }
}
