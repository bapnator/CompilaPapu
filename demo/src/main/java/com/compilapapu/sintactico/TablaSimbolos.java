package com.compilapapu.sintactico;

import com.compilapapu.ast.Nodo;
import com.compilapapu.ast.Programa;
import com.compilapapu.ast.Sentencia;
import com.compilapapu.lexico.TipoToken;
import com.compilapapu.lexico.Token;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tabla de símbolos de las fases léxica y sintáctica.
 *
 * Registra cada identificador (token ID) del programa:
 *  - del LÉXICO toma el nombre y las líneas donde aparece;
 *  - del SINTÁCTICO (el AST) toma qué es: variable declarada con su tipo, o pista con su instrumento.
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
        private String categoria;
        private String tipo;
        private int linea;       // línea de la declaración (0 = no se declara)
        private int columna;
        private final List<Integer> apariciones = new ArrayList<>();

        Simbolo(String nombre) { this.nombre = nombre; }

        public String nombre() { return nombre; }
        public String categoria() { return categoria; }
        public String tipo() { return tipo; }
        public int linea() { return linea; }
        public int columna() { return columna; }
        /** Líneas donde aparece el identificador, sin repetir, en orden. */
        public List<Integer> apariciones() { return apariciones; }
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

        // 2. Léxico: cada ID, en orden de primera aparición, con sus líneas
        TablaSimbolos tabla = new TablaSimbolos();
        for (int i = 0; i < tokens.size(); i++) {
            Token t = tokens.get(i);
            if (t.tipo() != TipoToken.ID) continue;
            Simbolo s = tabla.simbolos.get(t.lexema());
            if (s == null) {
                s = new Simbolo(t.lexema());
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
                tabla.simbolos.put(t.lexema(), s);
            }
            List<Integer> lineas = s.apariciones;
            if (lineas.isEmpty() || lineas.get(lineas.size() - 1) != t.linea()) lineas.add(t.linea());
        }
        return tabla;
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

    public Collection<Simbolo> simbolos() { return simbolos.values(); }
}
