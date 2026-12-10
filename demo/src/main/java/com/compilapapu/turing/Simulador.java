package com.compilapapu.turing;

import java.util.HashMap;
import java.util.Map;

/**
 * Ejecuta una {@link MaquinaTuring} paso a paso sobre una cinta infinita en ambas direcciones.
 *
 * Una configuración (descripción instantánea) se escribe  α q β : la cinta es αβ,
 * la máquina está en el estado q y el cabezal lee el primer símbolo de β.
 * Un paso es  α q β ⊢ α' q' β'.
 *
 * La máquina se detiene cuando:
 *  - entra a un estado final → ACEPTA,
 *  - no hay transición para (estado, símbolo) → RECHAZA (si no está en un estado final),
 *  - llega al límite de pasos (para no colgarse si la máquina nunca se detiene).
 */
public final class Simulador {

    public static final int LIMITE_PASOS = 100_000;

    public enum Resultado { EJECUTANDO, ACEPTADA, RECHAZADA, LIMITE }

    private final MaquinaTuring maquina;
    private final Map<Integer, Character> cinta = new HashMap<>();
    private int cabezal;
    private String estado;
    private int pasos;
    private Resultado resultado = Resultado.EJECUTANDO;
    private MaquinaTuring.Transicion ultima;

    public Simulador(MaquinaTuring maquina, String entrada) {
        this.maquina = maquina;
        for (int i = 0; i < entrada.length(); i++) {
            char c = entrada.charAt(i);
            if (c != MaquinaTuring.BLANCO) cinta.put(i, c);
        }
        estado = maquina.inicial();
        if (maquina.esFinal(estado)) resultado = Resultado.ACEPTADA;
    }

    /** Ejecuta un paso. Devuelve false si la máquina ya se detuvo. */
    public boolean paso() {
        if (resultado != Resultado.EJECUTANDO) return false;
        MaquinaTuring.Transicion t = maquina.delta(estado, leer(cabezal));
        if (t == null) {
            resultado = maquina.esFinal(estado) ? Resultado.ACEPTADA : Resultado.RECHAZADA;
            ultima = null;
            return false;
        }
        escribir(cabezal, t.escribe());
        switch (t.mueve()) {
            case L -> cabezal--;
            case R -> cabezal++;
            case S -> { }
        }
        estado = t.siguiente();
        ultima = t;
        pasos++;
        if (maquina.esFinal(estado)) resultado = Resultado.ACEPTADA;
        else if (pasos >= LIMITE_PASOS) resultado = Resultado.LIMITE;
        return true;
    }

    /** Ejecuta hasta que la máquina se detenga. */
    public Resultado ejecutar() {
        while (paso()) { /* sigue */ }
        return resultado;
    }

    public char leer(int posicion) {
        return cinta.getOrDefault(posicion, MaquinaTuring.BLANCO);
    }

    private void escribir(int posicion, char c) {
        if (c == MaquinaTuring.BLANCO) cinta.remove(posicion);
        else cinta.put(posicion, c);
    }

    /** Primera y última celda no blanca (incluyendo la del cabezal). */
    public int[] rangoUsado() {
        int min = cabezal, max = cabezal;
        for (int p : cinta.keySet()) {
            min = Math.min(min, p);
            max = Math.max(max, p);
        }
        return new int[]{min, max};
    }

    /** Contenido de la cinta sin los blancos de los extremos. */
    public String contenido() {
        if (cinta.isEmpty()) return "";
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (int p : cinta.keySet()) { min = Math.min(min, p); max = Math.max(max, p); }
        StringBuilder sb = new StringBuilder();
        for (int i = min; i <= max; i++) sb.append(leer(i));
        return sb.toString();
    }

    /** Descripción instantánea α q β, por ejemplo  X a [q1] b Y. */
    public String descripcionInstantanea() {
        int[] r = rangoUsado();
        StringBuilder sb = new StringBuilder();
        for (int i = r[0]; i <= r[1]; i++) {
            if (i == cabezal) sb.append('[').append(estado).append("] ");
            sb.append(leer(i)).append(' ');
        }
        return sb.toString().strip();
    }

    public MaquinaTuring maquina() { return maquina; }

    public int cabezal() { return cabezal; }

    public String estado() { return estado; }

    public int pasos() { return pasos; }

    public Resultado resultado() { return resultado; }

    /** Transición que se aplicó en el último paso (null al inicio o al detenerse). */
    public MaquinaTuring.Transicion ultima() { return ultima; }
}
