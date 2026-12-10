package com.compilapapu.generador;

import com.compilapapu.lexico.TipoToken;

import java.util.function.UnaryOperator;

/**
 * Una regla de la especificación léxica: "si el texto coincide con esta ER, haz esto".
 * Equivale a una línea de un archivo de JFlex/Flex:  {@code ER  { acción }}.
 *
 * @param nombre      nombre para mostrar (normalmente el token)
 * @param er          expresión regular
 * @param tipo        token que produce; null si la regla descarta el texto o es de error
 * @param error       en una regla de error, arma el mensaje a partir del lexema. En una regla de token
 *                    puede ser una verificación del valor: devuelve null si el lexema está bien, o el
 *                    mensaje de error (ej. un ENTERO que no cabe en un int)
 * @param noSeguidoDe si no es null, la regla solo aplica cuando el siguiente carácter NO está en este conjunto
 *                    (contexto posterior, como r/s en JFlex; la especificación de .ritmo ya no lo usa)
 */
public record Regla(String nombre, String er, TipoToken tipo, UnaryOperator<String> error,
                    ConjuntoCaracteres noSeguidoDe) {

    /** Regla que produce un token. */
    public static Regla token(TipoToken tipo, String er) {
        return new Regla(tipo.name(), er, tipo, null, null);
    }

    /** Regla cuyo texto se reconoce y se descarta (espacios). */
    public static Regla descartar(String nombre, String er) {
        return new Regla(nombre, er, null, null, null);
    }

    /** Regla que reconoce un lexema mal formado y reporta un error léxico. */
    public static Regla error(String nombre, String er, UnaryOperator<String> mensaje) {
        return new Regla(nombre, er, null, mensaje, null);
    }

    /** Regla suelta (para el laboratorio de autómatas): solo reconoce. */
    public static Regla de(String nombre, String er) {
        return new Regla(nombre, er, null, null, null);
    }

    /** Copia de una regla de token que además verifica el valor del lexema (null = correcto). */
    public Regla verificando(UnaryOperator<String> verificacion) {
        return new Regla(nombre, er, tipo, verificacion, noSeguidoDe);
    }

    /** Copia de la regla con contexto posterior: no aplica si el siguiente carácter está en {@code clase}. */
    public Regla noSeguidaDe(String clase) {
        return new Regla(nombre, er, tipo, error, ParserER.clase(clase));
    }

    public boolean esError() { return error != null && tipo == null; }

    /** ¿Puede aceptarse este lexema si el carácter siguiente es {@code siguiente} (-1 = fin del texto)? */
    public boolean aceptaContexto(int siguiente) {
        return noSeguidoDe == null || siguiente < 0 || !noSeguidoDe.contiene(siguiente);
    }

    /** Qué hace la regla, para mostrarlo en tablas. */
    public String accion() {
        if (esError()) return "error léxico";
        if (tipo == null) return "se descarta";
        return error != null ? "token " + tipo.name() + " (verifica el valor)" : "token " + tipo.name();
    }
}
