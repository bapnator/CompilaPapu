package com.compilapapu.semantico;

/** Entrada de la tabla de símbolos: una variable, una pista o una función predefinida. */
public class Simbolo {

    public enum Categoria { VARIABLE, PISTA, FUNCION }

    private final String nombre;
    private final Categoria categoria;
    private final Tipo tipo;          // null para pistas
    private final String ambito;
    private final int nivel;          // profundidad del ámbito (0 = global)
    private final int linea;
    private final int columna;
    private final String detalle;     // instrumento de la pista o firma de la función

    private boolean usado;
    private boolean inicializado;
    private Object constante;         // valor conocido en compilación (Integer, String, Boolean) o null
    private InfoMusica musica;        // solo para frases

    public Simbolo(String nombre, Categoria categoria, Tipo tipo, String ambito, int nivel,
                   int linea, int columna, String detalle) {
        this.nombre = nombre;
        this.categoria = categoria;
        this.tipo = tipo;
        this.ambito = ambito;
        this.nivel = nivel;
        this.linea = linea;
        this.columna = columna;
        this.detalle = detalle;
    }

    public String getNombre() { return nombre; }
    public Categoria getCategoria() { return categoria; }
    public Tipo getTipo() { return tipo; }
    public String getAmbito() { return ambito; }
    public int getNivel() { return nivel; }
    public int getLinea() { return linea; }
    public int getColumna() { return columna; }
    public String getDetalle() { return detalle; }

    public boolean isUsado() { return usado; }
    public void marcarUsado() { usado = true; }

    public boolean isInicializado() { return inicializado; }
    public void setInicializado(boolean inicializado) { this.inicializado = inicializado; }

    public Object getConstante() { return constante; }
    public void setConstante(Object constante) { this.constante = constante; }

    public InfoMusica getMusica() { return musica; }
    public void setMusica(InfoMusica musica) { this.musica = musica; }

    /** Texto para la columna "Valor" de la tabla de símbolos del IDE. */
    public String descripcionValor() {
        if (categoria == Categoria.PISTA || categoria == Categoria.FUNCION) return detalle;
        if (!inicializado) return "(sin valor)";
        if (tipo == Tipo.FRASE) {
            if (musica == null || musica.duracion() == null) return "frase (duración variable)";
            return "frase de " + AnalizadorSemantico.formatearTiempos(musica.duracion()) + " tiempos";
        }
        if (constante == null) return "(se conoce al ejecutar)";
        if (constante instanceof String s) return "\"" + s + "\"";
        if (constante instanceof Boolean b) return b ? "verdadero" : "falso";
        return constante.toString();
    }
}
