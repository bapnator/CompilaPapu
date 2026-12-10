package com.compilapapu.ide;

import com.compilapapu.ast.BloqueMusical;
import com.compilapapu.ast.ElementoMusical;
import com.compilapapu.ast.Expresion;
import com.compilapapu.ast.Nodo;
import com.compilapapu.ast.Programa;
import com.compilapapu.ast.Sentencia;
import com.compilapapu.gramatica.AnalizadorPredictivo;
import com.compilapapu.gramatica.Gramatica;
import com.compilapapu.lexico.TipoToken;
import com.compilapapu.lexico.Token;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Convierte el árbol de derivación y el AST al formato de {@link ArbolGrafico}. */
final class ConvertirArbol {

    private static final int MAX_ETIQUETA = 60;

    private ConvertirArbol() { }

    // ================================================================== árbol de derivación

    /** El programa completo y, después, el subárbol de cada sentencia de nivel superior. */
    static List<VistaArbol.Parte> derivacion(AnalizadorPredictivo.Resultado r, Gramatica g) {
        Map<Integer, Gramatica.Produccion> producciones = new HashMap<>();
        for (Gramatica.Produccion p : g.producciones()) producciones.put(p.numero(), p);
        Map<AnalizadorPredictivo.Nodo, ArbolGrafico.Nodo> convertidos = new IdentityHashMap<>();
        ArbolGrafico.Nodo raiz = derivacion(r.raiz(), producciones, convertidos);

        List<VistaArbol.Parte> partes = new ArrayList<>();
        partes.add(new VistaArbol.Parte("Programa completo", raiz));
        List<AnalizadorPredictivo.Nodo> sentencias = new ArrayList<>();
        juntarSentencias(r.raiz(), sentencias);
        for (AnalizadorPredictivo.Nodo s : sentencias) {
            ArbolGrafico.Nodo n = convertidos.get(s);
            List<String> hojas = new ArrayList<>();
            frontera(n, hojas);
            String etiqueta = (n.linea() > 0 ? "Línea " + n.linea() + ": " : "") + String.join(" ", hojas);
            partes.add(new VistaArbol.Parte(abreviar(etiqueta, MAX_ETIQUETA), n));
        }
        return partes;
    }

    /** programa → sentencias FIN ;  sentencias → sentencia sentencias | ε */
    private static void juntarSentencias(AnalizadorPredictivo.Nodo n, List<AnalizadorPredictivo.Nodo> salida) {
        for (AnalizadorPredictivo.Nodo h : n.hijos()) {
            if (h.simbolo().equals("sentencia")) salida.add(h);
            else if (h.simbolo().equals("sentencias")) juntarSentencias(h, salida);
        }
    }

    private static ArbolGrafico.Nodo derivacion(AnalizadorPredictivo.Nodo n, Map<Integer, Gramatica.Produccion> producciones,
                                                Map<AnalizadorPredictivo.Nodo, ArbolGrafico.Nodo> convertidos) {
        List<ArbolGrafico.Nodo> hijos = new ArrayList<>();
        for (AnalizadorPredictivo.Nodo h : n.hijos()) hijos.add(derivacion(h, producciones, convertidos));
        ArbolGrafico.Nodo r;

        if (n.simbolo().equals(Gramatica.EPSILON)) {
            r = new ArbolGrafico.Nodo("ε", null, ArbolGrafico.Tipo.EPSILON,
                    "ε: la producción vacía; este no terminal no generó ningún token", 0, 0, List.of());
        } else if (n.esTerminal()) {
            Token t = n.token();
            if (n.faltante() || t == null) {
                r = new ArbolGrafico.Nodo(n.simbolo(), "faltante", ArbolGrafico.Tipo.ERROR,
                        "Faltaba el token " + n.simbolo() + "; el analizador lo dio por insertado para seguir", 0, 0, List.of());
            } else {
                String lexema = t.tipo() == TipoToken.FIN ? "fin" : t.lexema();
                r = new ArbolGrafico.Nodo(abreviar(lexema, 28), n.simbolo(), ArbolGrafico.Tipo.TERMINAL,
                        "Terminal " + n.simbolo() + " (código " + t.tipo().codigo() + ")\nLexema: " + t.lexema()
                                + "\nLínea " + t.linea() + ", columna " + t.columna(),
                        t.linea(), t.columna(), List.of());
            }
        } else {
            Token primero = primerToken(n);
            int linea = primero == null ? 0 : primero.linea();
            int columna = primero == null ? 0 : primero.columna();
            Gramatica.Produccion p = producciones.get(n.produccion());
            if (n.produccion() <= 0 || p == null) {
                r = new ArbolGrafico.Nodo(n.simbolo(), "error", ArbolGrafico.Tipo.ERROR,
                        "Error sintáctico: la matriz predictiva no tenía producción para " + n.simbolo()
                                + " con el token que seguía, y el analizador se recuperó aquí", linea, columna, hijos);
            } else {
                r = new ArbolGrafico.Nodo(n.simbolo(), "(" + p.numero() + ")", ArbolGrafico.Tipo.NO_TERMINAL,
                        "No terminal " + n.simbolo() + "\nSe aplicó la producción (" + p.numero() + "):  " + p,
                        linea, columna, hijos);
            }
        }
        convertidos.put(n, r);
        return r;
    }

    private static Token primerToken(AnalizadorPredictivo.Nodo n) {
        if (n.esTerminal()) return n.token() != null && n.token().tipo() != TipoToken.FIN ? n.token() : null;
        for (AnalizadorPredictivo.Nodo h : n.hijos()) {
            Token t = primerToken(h);
            if (t != null) return t;
        }
        return null;
    }

    private static void frontera(ArbolGrafico.Nodo n, List<String> salida) {
        if (n.esHoja()) {
            if (n.tipo() == ArbolGrafico.Tipo.TERMINAL) salida.add(n.titulo());
            return;
        }
        for (ArbolGrafico.Nodo h : n.hijos()) frontera(h, salida);
    }

    // ================================================================== AST

    static List<VistaArbol.Parte> ast(Programa programa) {
        ArbolGrafico.Nodo raiz = ast((Nodo) programa);
        List<VistaArbol.Parte> partes = new ArrayList<>();
        partes.add(new VistaArbol.Parte("Programa completo", raiz));
        for (ArbolGrafico.Nodo s : raiz.hijos()) {
            partes.add(new VistaArbol.Parte(abreviar("Línea " + s.linea() + ": " + s.titulo(), MAX_ETIQUETA), s));
        }
        return partes;
    }

    private static ArbolGrafico.Nodo ast(Nodo n) {
        List<ArbolGrafico.Nodo> hijos = new ArrayList<>();
        for (Nodo h : n.hijos()) hijos.add(ast(h));
        String clase = n.getClass().getSimpleName();
        String ayuda = n.etiqueta() + "\nNodo " + clase + (n.linea() > 0 ? " · línea " + n.linea() + ", columna " + n.columna() : "");
        return new ArbolGrafico.Nodo(abreviar(n.etiqueta(), 40), clase, tipo(n), ayuda, n.linea(), n.columna(), hijos);
    }

    private static ArbolGrafico.Tipo tipo(Nodo n) {
        if (n instanceof Programa) return ArbolGrafico.Tipo.PROGRAMA;
        if (n instanceof Sentencia) return ArbolGrafico.Tipo.SENTENCIA;
        if (n instanceof Expresion.Entero || n instanceof Expresion.Texto || n instanceof Expresion.Logico
                || n instanceof Expresion.Variable) return ArbolGrafico.Tipo.VALOR;
        if (n instanceof Expresion) return ArbolGrafico.Tipo.EXPRESION;
        if (n instanceof ElementoMusical || n instanceof BloqueMusical) return ArbolGrafico.Tipo.MUSICA;
        return ArbolGrafico.Tipo.NO_TERMINAL;
    }

    private static String abreviar(String s, int max) {
        s = s.replace('\n', ' ');
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
