package com.compilapapu.lexico;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Catálogo de TODOS los tipos de token del lenguaje: para cada uno, su patrón (expresión
 * regular), ejemplos de lexemas y qué significa. Es la "tabla de tokens" de la especificación
 * (docs/especificacion.md §2 y §3) dentro del código; el IDE la muestra en la pestaña
 * "Catálogo de tokens".
 *
 * Los patrones son los mismos que usa el generador léxico (generador/EspecificacionRitmo).
 */
public final class CatalogoTokens {

    /** Una fila del catálogo. */
    public record Entrada(TipoToken tipo, String patron, String ejemplos, String descripcion) { }

    private static final Map<TipoToken, Entrada> CATALOGO = new EnumMap<>(TipoToken.class);

    private static void e(TipoToken tipo, String patron, String ejemplos, String descripcion) {
        CATALOGO.put(tipo, new Entrada(tipo, patron, ejemplos, descripcion));
    }

    static {
        // ---- Palabras reservadas (1xx)
        e(TipoToken.KW_TITULO, "titulo", "titulo", "Nombre de la pieza: titulo = \"...\"");
        e(TipoToken.KW_TEMPO, "tempo", "tempo", "Velocidad en pulsos por minuto (BPM)");
        e(TipoToken.KW_COMPAS, "compas", "compas", "Métrica de la pieza: compas = 4/4");
        e(TipoToken.KW_ESCALA, "escala", "escala", "Tonalidad sobre la que se tocan los grados");
        e(TipoToken.KW_REPETIR, "repetir", "repetir", "Repite un bloque de notas: repetir x2 { ... }");
        e(TipoToken.KW_TRANSPONER, "transponer", "transponer", "Sube o baja un bloque n semitonos");
        e(TipoToken.KW_SI, "si", "si", "Inicio de una condición (después de 'escala =' es la nota si)");
        e(TipoToken.KW_SINO, "sino", "sino", "Alternativa de una condición");
        e(TipoToken.TIPO_DATO, "entero|texto|logico|frase", "entero, texto, logico, frase", "Tipo de una variable");
        e(TipoToken.INSTRUMENTO, "piano|guitarra|bajo|sintetizador|cuadrada|triangular|sierra|ruido",
                "piano, guitarra, bajo, sintetizador, cuadrada, triangular, sierra, ruido", "Timbre de una pista");
        e(TipoToken.TONICA, "(do|re|mi|fa|sol|la|si)(#|b)?", "do, re, fa#, sib", "Nota base de la escala");
        e(TipoToken.MODO, "mayor|menor", "mayor, menor", "Modo de la escala");
        e(TipoToken.KW_REPETICION, "repeticion", "repeticion", "Bucle de listas de notas: repeticion { piano = {C, D} }");

        // ---- Elementos musicales (2xx)
        e(TipoToken.NOTA, "[1-7](#|b)?(\\^+|_+)?", "1, 5^, 3_, 4#, 7b, 1^^", "Grado de la escala, con alteración y octava");
        e(TipoToken.SILENCIO, "0", "0", "Pausa");
        e(TipoToken.DURACION, ":(1|2|4|8|16)\\.?", ":1, :4, :8, :16, :2.", "Figura rítmica (el punto suma la mitad)");
        e(TipoToken.CIFRA_COMPAS, "[1-9][0-9]*/(1|2|4|8|16)", "4/4, 3/4, 6/8", "Pulsos por compás / unidad de tiempo");
        e(TipoToken.DINAMICA, "pp|p|mp|mf|f|ff", "pp, p, mp, mf, f, ff", "Intensidad (de muy suave a muy fuerte)");
        e(TipoToken.NOTA_LETRA, "[A-Ga-g](#|b)?[0-8]?", "C, d, F#, Bb, G3, c#5", "Nota con letra, para las listas de notas");

        // ---- Literales (3xx)
        e(TipoToken.ENTERO, "[89] | [0-9][0-9]+", "140, 90, 8", "Número entero");
        e(TipoToken.REPETICION, "x[1-9][0-9]*", "x2, x4", "Número de repeticiones");
        e(TipoToken.CADENA, "\"[^\"\\n]*\"", "\"Bosque Encantado\"", "Texto entre comillas (en una sola línea)");
        e(TipoToken.BOOLEANO, "verdadero|falso", "verdadero, falso", "Valor lógico");

        // ---- Identificadores (4xx)
        e(TipoToken.ID, "[a-zA-Z_][a-zA-Z0-9_]*", "melodia, bajo_1, vueltas", "Nombre de variable o de pista");

        // ---- Operadores (5xx)
        e(TipoToken.OP_ASIG, "=", "=", "Asignación");
        e(TipoToken.OP_SUMA, "\\+", "+", "Suma (o une frases)");
        e(TipoToken.OP_RESTA, "-", "-", "Resta o signo negativo");
        e(TipoToken.OP_MULT, "\\*", "*", "Multiplicación");
        e(TipoToken.OP_DIV, "/", "/", "División (con espacios: 8 / 2)");
        e(TipoToken.OP_IGUAL, "==", "==", "Igual a");
        e(TipoToken.OP_DIFERENTE, "!=", "!=", "Diferente de");
        e(TipoToken.OP_MENOR, "<", "<", "Menor que");
        e(TipoToken.OP_MAYOR, ">", ">", "Mayor que");
        e(TipoToken.OP_MENOR_IGUAL, "<=", "<=", "Menor o igual");
        e(TipoToken.OP_MAYOR_IGUAL, ">=", ">=", "Mayor o igual");
        e(TipoToken.OP_Y, "y", "y", "Y lógico");
        e(TipoToken.OP_O, "o", "o", "O lógico");
        e(TipoToken.OP_NO, "no", "no", "Negación lógica");
        e(TipoToken.LIGADURA, "~", "~", "Une dos notas iguales en una sola");

        // ---- Delimitadores (6xx)
        e(TipoToken.BARRA_COMPAS, "\\|", "|", "Cierre de compás");
        e(TipoToken.LLAVE_IZQ, "{", "{", "Abre un bloque o una lista de notas");
        e(TipoToken.LLAVE_DER, "}", "}", "Cierra un bloque o una lista de notas");
        e(TipoToken.CORCHETE_IZQ, "\\[", "[", "Abre un acorde");
        e(TipoToken.CORCHETE_DER, "\\]", "]", "Cierra un acorde");
        e(TipoToken.PAR_IZQ, "\\(", "(", "Abre una agrupación o los argumentos de una función");
        e(TipoToken.PAR_DER, "\\)", ")", "Cierra una agrupación o los argumentos de una función");
        e(TipoToken.COMA, ",", ",", "Separa notas, elementos de un acorde o argumentos");

        // ---- Comentarios (7xx)
        e(TipoToken.COMENTARIO, "//[^\\n]*", "// intro", "Se ignora (el sintáctico no lo recibe)");

        // ---- Los que no genera el léxico
        e(TipoToken.ERROR_LEXICO, "(ninguno)", "-",
                "Marcador que pone el sintáctico donde hubo un error léxico (para no dar errores en cascada)");
        e(TipoToken.FIN, "(fin del texto)", "-", "Fin del archivo; lo agrega el sintáctico");

        // Todos los tipos de token deben estar en el catálogo
        for (TipoToken t : TipoToken.values()) {
            if (!CATALOGO.containsKey(t)) throw new IllegalStateException("Falta " + t + " en el catálogo de tokens");
        }
    }

    private CatalogoTokens() { }

    /** Todas las entradas, ordenadas por código (FIN, que tiene el código 0, al final). */
    public static List<Entrada> entradas() {
        List<Entrada> lista = new ArrayList<>(CATALOGO.values());
        lista.sort((a, b) -> Integer.compare(orden(a.tipo()), orden(b.tipo())));
        return lista;
    }

    private static int orden(TipoToken t) {
        return t == TipoToken.FIN ? Integer.MAX_VALUE : t.codigo();
    }

    /** ¿Este tipo de token lo produce el analizador léxico? (ERROR_LEXICO y FIN los agrega el sintáctico) */
    public static boolean loGeneraElLexico(TipoToken t) {
        return t != TipoToken.ERROR_LEXICO && t != TipoToken.FIN;
    }
}
