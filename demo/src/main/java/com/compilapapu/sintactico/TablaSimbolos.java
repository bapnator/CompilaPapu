package com.compilapapu.sintactico;

import com.compilapapu.ast.Nodo;
import com.compilapapu.ast.Programa;
import com.compilapapu.ast.Sentencia;
import com.compilapapu.lexico.TipoToken;
import com.compilapapu.lexico.Token;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tabla de símbolos de las fases léxica y sintáctica.
 *
 * Registra TODOS los símbolos del programa que se compila: cada lexema distinto una sola vez
 * (palabras reservadas, nombres, números, notas, operadores, delimitadores...), sin los
 * comentarios, que no se compilan.
 *  - Del LÉXICO toma el lexema, su token, su categoría y las líneas donde aparece.
 *  - Del SINTÁCTICO (el AST) toma qué es cada nombre: variable declarada con su tipo, o pista
 *    con su instrumento, y dónde se declaró.
 *  - Para los literales y elementos musicales dice su tipo o su valor (entero, texto, negra...).
 *
 * Se ordena igual que la tabla de tokens: por código de token (palabras reservadas, elementos
 * musicales, literales, identificadores, operadores, delimitadores) y, con el mismo código, en
 * el orden en que aparecen en el programa.
 *
 * Solo informa: no revisa tipos, duplicados ni variables sin declarar, porque eso sería
 * análisis semántico, que no forma parte del compilador (ver demo/muerto/).
 */
public final class TablaSimbolos {

    /** Funciones predefinidas del lenguaje (especificacion.md §5). */
    public static final Set<String> FUNCIONES = Set.of("invertir", "subir", "bajar", "longitud");

    /** Una fila de la tabla. */
    public static final class Simbolo {
        private final String nombre;
        private final TipoToken token;
        private String categoria;
        private String tipo;
        private int linea;       // línea de la declaración (0 = no se declara)
        private int columna;
        private int veces;
        private final List<Integer> apariciones = new ArrayList<>();

        Simbolo(String nombre, TipoToken token) {
            this.nombre = nombre;
            this.token = token;
        }

        /** El lexema (el nombre, para los identificadores). */
        public String nombre() { return nombre; }
        public TipoToken token() { return token; }
        /** Para un identificador, qué es (variable, pista, función...); para lo demás, la categoría del token. */
        public String categoria() { return categoria; }
        /** Tipo de dato o valor (entero, texto, "instrumento: piano", negra...), o "-". */
        public String tipo() { return tipo; }
        public int linea() { return linea; }
        public int columna() { return columna; }
        /** Cuántas veces aparece en el programa. */
        public int veces() { return veces; }
        /** Líneas donde aparece, sin repetir, en orden. */
        public List<Integer> apariciones() { return apariciones; }
        public boolean esIdentificador() { return token == TipoToken.ID; }
    }

    /** Lo que dice el AST de un nombre declarado. */
    private record Declaracion(String categoria, String tipo, int linea, int columna) { }

    private final Map<String, Simbolo> simbolos = new LinkedHashMap<>();

    private TablaSimbolos() { }

    /**
     * @param programa el AST que armó el analizador sintáctico
     * @param tokens   los tokens del analizador léxico
     */
    public static TablaSimbolos construir(Programa programa, List<Token> tokens) {
        // 1. Sintáctico: qué nombres se declaran y cómo (la primera declaración de cada uno)
        Map<String, Declaracion> declaraciones = new LinkedHashMap<>();
        juntarDeclaraciones(programa, declaraciones);

        // 2. Léxico: cada lexema distinto, en orden de primera aparición, con sus líneas
        TablaSimbolos tabla = new TablaSimbolos();
        for (int i = 0; i < tokens.size(); i++) {
            Token t = tokens.get(i);
            if (t.tipo() == TipoToken.COMENTARIO) continue;   // los comentarios no se compilan
            String clave = t.tipo().name() + " " + t.lexema();
            Simbolo s = tabla.simbolos.get(clave);
            if (s == null) {
                s = new Simbolo(t.lexema(), t.tipo());
                if (t.tipo() == TipoToken.ID) {
                    Declaracion d = declaraciones.get(t.lexema());
                    if (d != null) {
                        s.categoria = d.categoria();
                        s.tipo = d.tipo();
                        s.linea = d.linea();
                        s.columna = d.columna();
                    } else if (FUNCIONES.contains(t.lexema())) {
                        s.categoria = "función predefinida";
                        s.tipo = "-";
                    } else {
                        boolean llamada = i + 1 < tokens.size() && tokens.get(i + 1).tipo() == TipoToken.PAR_IZQ;
                        s.categoria = llamada ? "función" : "identificador";
                        s.tipo = "-";
                    }
                } else {
                    s.categoria = t.tipo().categoria();
                    s.tipo = tipoOValor(t);
                }
                tabla.simbolos.put(clave, s);
            }
            s.veces++;
            List<Integer> lineas = s.apariciones;
            if (lineas.isEmpty() || lineas.get(lineas.size() - 1) != t.linea()) lineas.add(t.linea());
        }
        return tabla;
    }

    /** Tipo de dato o significado de un símbolo que no es identificador. */
    private static String tipoOValor(Token t) {
        String lex = t.lexema();
        return switch (t.tipo()) {
            case ENTERO -> "entero";
            case CADENA -> "texto";
            case BOOLEANO -> "logico";
            case REPETICION -> "entero: " + lex.substring(1) + " veces";
            case SILENCIO -> "silencio";
            case NOTA -> "grado " + lex.charAt(0) + (lex.contains("#") ? ", sostenido" : lex.indexOf('b') > 0 ? ", bemol" : "")
                    + (lex.contains("^") ? ", " + contar(lex, '^') + " octava(s) arriba" : "")
                    + (lex.contains("_") ? ", " + contar(lex, '_') + " octava(s) abajo" : "");
            case NOTA_LETRA -> "nota " + Character.toUpperCase(lex.charAt(0)) + lex.substring(1);
            case DURACION -> figura(lex);
            case CIFRA_COMPAS -> lex.substring(0, lex.indexOf('/')) + " pulsos por compás";
            case DINAMICA -> switch (lex) {
                case "pp" -> "pianissimo (muy suave)";
                case "p" -> "piano (suave)";
                case "mp" -> "mezzo piano";
                case "mf" -> "mezzo forte";
                case "f" -> "forte (fuerte)";
                default -> "fortissimo (muy fuerte)";
            };
            case TONICA -> "nota base de la escala";
            case MODO -> "modo de la escala";
            case INSTRUMENTO -> "instrumento";
            case TIPO_DATO -> "tipo de dato";
            default -> "-";
        };
    }

    private static String figura(String duracion) {
        String sinPunto = duracion.endsWith(".") ? duracion.substring(1, duracion.length() - 1) : duracion.substring(1);
        String nombre = switch (sinPunto) {
            case "1" -> "redonda";
            case "2" -> "blanca";
            case "4" -> "negra";
            case "8" -> "corchea";
            default -> "semicorchea";
        };
        return duracion.endsWith(".") ? nombre + " con puntillo" : nombre;
    }

    private static int contar(String s, char c) {
        return (int) s.chars().filter(x -> x == c).count();
    }

    /** Recorre todo el AST buscando declaraciones de variables y pistas. */
    private static void juntarDeclaraciones(Nodo n, Map<String, Declaracion> salida) {
        if (n instanceof Sentencia.Declaracion d) {
            salida.putIfAbsent(d.nombre(), new Declaracion("variable", d.tipo(), d.linea(), d.columna()));
        } else if (n instanceof Sentencia.Pista p) {
            salida.putIfAbsent(p.nombre(), new Declaracion("pista", "instrumento: " + p.instrumento(), p.linea(), p.columna()));
        }
        for (Nodo h : n.hijos()) juntarDeclaraciones(h, salida);
    }

    /** Todos los símbolos, ordenados por código de token y, con el mismo código, por primera aparición. */
    public Collection<Simbolo> simbolos() {
        List<Simbolo> lista = new ArrayList<>(simbolos.values());
        lista.sort(Comparator.comparingInt(s -> s.token().codigo()));
        return lista;
    }

    /** Cuántos de los símbolos son identificadores. */
    public long identificadores() {
        return simbolos.values().stream().filter(Simbolo::esIdentificador).count();
    }
}
