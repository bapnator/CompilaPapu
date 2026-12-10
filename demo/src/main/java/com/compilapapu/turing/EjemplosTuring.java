package com.compilapapu.turing;

import java.util.List;

/** Máquinas de Turing de ejemplo para el simulador. */
public final class EjemplosTuring {

    /** Un ejemplo: nombre, qué hace, definición y una entrada para probar. */
    public record Ejemplo(String nombre, String descripcion, String definicion, String entrada) {
        @Override
        public String toString() { return nombre; }
    }

    private EjemplosTuring() { }

    public static final Ejemplo LLAVES = new Ejemplo(
            "Llaves { } balanceadas (programa .ritmo)",
            "Acepta si cada '{' tiene su '}'. Se puede cargar con las llaves del archivo abierto en el editor.",
            """
            # Llaves balanceadas.  Σ = { '{', '}' }
            # Idea: busca la primera '}' de izquierda a derecha, la marca con X,
            # regresa a la izquierda hasta su '{' y también la marca. Se repite.
            # Al final no debe quedar ninguna '{' sin marcar.
            inicial: q0
            finales: qa
            entrada: { }

            # q0: buscar la primera '}' sin marcar
            q0, {      -> q0, {, R
            q0, X      -> q0, X, R
            q0, }      -> q1, X, L      # marcar la '}' y buscar su pareja
            q0, blanco -> q2, blanco, L # ya no hay '}': revisar lo que queda

            # q1: buscar a la izquierda la '{' que le corresponde
            q1, X      -> q1, X, L
            q1, {      -> q3, X, L      # pareja encontrada
            # q1 con blanco: una '}' sin '{' → se detiene y rechaza

            # q3: regresar al inicio de la cinta
            q3, {      -> q3, {, L
            q3, X      -> q3, X, L
            q3, blanco -> q0, blanco, R

            # q2: comprobar que no sobró ninguna '{'
            q2, X      -> q2, X, L
            q2, blanco -> qa, blanco, S
            # q2 con '{': sobra una '{' → se detiene y rechaza
            """,
            "{{}{}}");

    public static final Ejemplo AN_BN = new Ejemplo(
            "aⁿbⁿ  (n ≥ 1)",
            "Lenguaje libre de contexto (no regular): tantas a como b. Marca una a con X y una b con Y en cada vuelta.",
            """
            # L = { aⁿbⁿ | n ≥ 1 }
            inicial: q0
            finales: qa
            entrada: a b

            q0, a      -> q1, X, R      # marcar una a
            q0, Y      -> q3, Y, R      # ya no hay a: verificar que no sobren b
            q1, a      -> q1, a, R
            q1, Y      -> q1, Y, R
            q1, b      -> q2, Y, L      # marcar la b que le corresponde
            q2, a      -> q2, a, L
            q2, Y      -> q2, Y, L
            q2, X      -> q0, X, R      # regresar a la siguiente a
            q3, Y      -> q3, Y, R
            q3, blanco -> qa, blanco, S
            """,
            "aaabbb");

    public static final Ejemplo AN_BN_CN = new Ejemplo(
            "aⁿbⁿcⁿ  (n ≥ 1)",
            "Lenguaje que NO es libre de contexto: ningún autómata de pila lo reconoce, pero una Máquina de Turing sí.",
            """
            # L = { aⁿbⁿcⁿ | n ≥ 1 }   (tipo 1 en la jerarquía de Chomsky)
            inicial: q0
            finales: qa
            entrada: a b c

            q0, a      -> q1, X, R      # marcar una a
            q0, Y      -> q4, Y, R      # ya no hay a: verificar el resto
            q1, a      -> q1, a, R
            q1, Y      -> q1, Y, R
            q1, b      -> q2, Y, R      # marcar una b
            q2, b      -> q2, b, R
            q2, Z      -> q2, Z, R
            q2, c      -> q3, Z, L      # marcar una c
            q3, a      -> q3, a, L
            q3, b      -> q3, b, L
            q3, Y      -> q3, Y, L
            q3, Z      -> q3, Z, L
            q3, X      -> q0, X, R      # regresar a la siguiente a
            q4, Y      -> q4, Y, R
            q4, Z      -> q4, Z, R
            q4, blanco -> qa, blanco, S
            """,
            "aabbcc");

    public static final Ejemplo INCREMENTO = new Ejemplo(
            "Sumar 1 a un número binario",
            "La MT como transductor: no solo acepta, también calcula. Al terminar, la cinta tiene el número + 1.",
            """
            # Incremento binario: w → w + 1
            inicial: q0
            finales: qa
            entrada: 0 1

            # q0: ir al último dígito
            q0, 0      -> q0, 0, R
            q0, 1      -> q0, 1, R
            q0, blanco -> q1, blanco, L

            # q1: sumar 1 con acarreo (de derecha a izquierda)
            q1, 1      -> q1, 0, L      # 1 + 1 = 0 y se lleva 1
            q1, 0      -> qa, 1, S      # 0 + 1 = 1, terminado
            q1, blanco -> qa, 1, S      # el acarreo crea un dígito nuevo
            # (la cadena vacía se toma como 0, así que el resultado es 1)
            """,
            "1011");

    public static List<Ejemplo> todos() {
        return List.of(LLAVES, AN_BN, AN_BN_CN, INCREMENTO);
    }
}
