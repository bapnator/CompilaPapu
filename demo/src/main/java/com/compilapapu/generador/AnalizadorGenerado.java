package com.compilapapu.generador;

import com.compilapapu.errores.ErrorCompilacion;
import com.compilapapu.lexico.CaracteresInvalidos;
import com.compilapapu.lexico.Token;

import java.util.ArrayList;
import java.util.List;

/**
 * Analizador léxico producido por {@link GeneradorLexico}: recorre el texto con
 * la tabla de transiciones del AFD mínimo.
 *
 * Usa la regla del lexema más largo: avanza por el AFD mientras haya transición,
 * recordando el último estado final por el que pasó. Si dos reglas reconocen el
 * mismo lexema, gana la que aparece primero en la especificación.
 */
public final class AnalizadorGenerado {

    private static final String FASE = "Léxico";

    /** Tokens y errores encontrados. */
    public record Salida(List<Token> tokens, List<ErrorCompilacion> errores) { }

    private final GeneradorLexico.Resultado automatas;

    AnalizadorGenerado(GeneradorLexico.Resultado automatas) {
        this.automatas = automatas;
    }

    public GeneradorLexico.Resultado automatas() { return automatas; }

    public Salida analizar(String fuente) {
        AFD afd = automatas.minimo();
        List<Regla> reglas = automatas.reglas();
        List<Token> tokens = new ArrayList<>();
        List<ErrorCompilacion> errores = new ArrayList<>();

        int pos = 0, linea = 1, columna = 1;
        int n = fuente.length();
        while (pos < n) {
            // ---- avanzar por el AFD recordando el último estado final válido
            int estado = afd.inicial();
            int largo = -1, regla = -1;
            for (int i = pos; i < n; i++) {
                estado = afd.mover(estado, fuente.charAt(i));
                if (estado < 0) break;
                int r = afd.aceptacion(estado);
                int siguiente = i + 1 < n ? fuente.charAt(i + 1) : -1;
                if (r >= 0 && reglas.get(r).aceptaContexto(siguiente)) {
                    largo = i + 1 - pos;
                    regla = r;
                }
            }

            if (regla < 0) {
                // Ninguna regla reconoce nada aquí: carácter inválido
                errores.add(new ErrorCompilacion(FASE, linea, columna, CaracteresInvalidos.noReconocido(fuente.charAt(pos))));
                largo = 1;
            } else {
                String lexema = fuente.substring(pos, pos + largo);
                Regla r = reglas.get(regla);
                // regla de error, o regla de token cuya verificación del valor falla
                String mensaje = r.error() == null ? null : r.error().apply(lexema);
                if (mensaje != null) errores.add(new ErrorCompilacion(FASE, linea, columna, mensaje));
                else if (r.tipo() != null) tokens.add(new Token(r.tipo(), lexema, linea, columna));
            }

            // ---- avanzar línea y columna
            for (int i = pos; i < pos + largo; i++) {
                if (fuente.charAt(i) == '\n') {
                    linea++;
                    columna = 1;
                } else {
                    columna++;
                }
            }
            pos += largo;
        }
        CaracteresInvalidos.unir(fuente, tokens, errores);   // regla 9, igual que el escrito a mano
        return new Salida(tokens, errores);
    }
}
