package com.compilapapu.lexico;

import com.compilapapu.errores.ErrorCompilacion;

import java.util.ArrayList;
import java.util.List;

/**
 * Regla 9 de desempate: un carácter inválido pegado a una palabra o número hace que todo
 * el pedazo sea UN solo error léxico.
 *
 * Sin esta regla, "ma@yor" se partía en el ID "ma", el error '@' y el ID "yor", y el
 * sintáctico reportaba además que "ma" no es un modo: dos errores por uno. Con la regla,
 * "ma@yor" es un solo lexema mal formado, y el sintáctico pone en su lugar el marcador de
 * error léxico (como con "140bpm"). Igual con "acompañamiento" (la ñ no es válida), "4@/4"
 * o "@autor".
 *
 * Un carácter inválido suelto (rodeado de espacios u operadores, como en "x + @ y") sigue
 * siendo un error de un solo carácter.
 *
 * La usan los dos analizadores léxicos (el escrito a mano y el generado), para que sigan
 * dando exactamente los mismos tokens y errores.
 */
public final class CaracteresInvalidos {

    /** Inicio de los mensajes de un carácter que no pertenece al lenguaje. */
    public static final String NO_RECONOCIDO = "Carácter no reconocido";

    private CaracteresInvalidos() { }

    /** Mensaje para un carácter que no pertenece al lenguaje. */
    public static String noReconocido(char c) {
        if (c == '!') return NO_RECONOCIDO + " '!' (¿quisiste escribir '!='?)";
        if (c == 'ñ' || c == 'Ñ') return NO_RECONOCIDO + " '" + c + "' (los nombres solo llevan letras sin acento y sin ñ)";
        if (esAcento(c)) return NO_RECONOCIDO + " '" + c + "' (los nombres solo llevan letras sin acento)";
        return NO_RECONOCIDO + " '" + c + "'";
    }

    /**
     * Une cada carácter inválido con lo que tenga pegado en un solo error léxico.
     * Modifica las listas que recibe.
     */
    public static void unir(String fuente, List<Token> tokens, List<ErrorCompilacion> errores) {
        List<Integer> inicioLinea = new ArrayList<>();
        inicioLinea.add(0);
        for (int i = 0; i < fuente.length(); i++) if (fuente.charAt(i) == '\n') inicioLinea.add(i + 1);

        int hasta = -1; // fin del último pedazo ya unido
        for (int k = 0; k < errores.size(); k++) {
            ErrorCompilacion e = errores.get(k);
            if (!e.mensaje().startsWith(NO_RECONOCIDO)) continue;
            int p = offset(inicioLinea, e.linea(), e.columna());
            if (p < hasta) continue;
            int ini = p, fin = p + 1;
            while (ini > 0 && esPegable(fuente, ini - 1)) ini--;
            while (fin < fuente.length() && esPegable(fuente, fin)) fin++;
            if (fin - ini <= 1) continue; // carácter suelto: se queda como está
            hasta = fin;

            // Posiciones de los caracteres inválidos del pedazo (para la sugerencia)
            final int a = ini, b = fin;
            List<Integer> malos = new ArrayList<>();
            for (ErrorCompilacion x : errores) {
                int q = offset(inicioLinea, x.linea(), x.columna());
                if (x.mensaje().startsWith(NO_RECONOCIDO) && dentro(q, a, b)) malos.add(q - a);
            }
            // Quitar los tokens y errores que caen dentro del pedazo
            tokens.removeIf(t -> dentro(offset(inicioLinea, t.linea(), t.columna()), a, b));
            int lugar = k;
            for (int j = errores.size() - 1; j >= 0; j--) {
                ErrorCompilacion x = errores.get(j);
                if (dentro(offset(inicioLinea, x.linea(), x.columna()), a, b)) {
                    errores.remove(j);
                    if (j < lugar) lugar = j;
                }
            }
            String pedazo = fuente.substring(ini, fin);
            int linea = lineaDe(inicioLinea, ini);
            errores.add(lugar, new ErrorCompilacion("Léxico", linea, ini - inicioLinea.get(linea - 1) + 1,
                    mensaje(pedazo, fuente.charAt(p), malos)));
            k = lugar;
        }
        unirDuracionVacia(fuente, inicioLinea, tokens, errores);
        comillaSinApertura(fuente, inicioLinea, errores);
        unErrorPorComilla(errores);
    }

    /** ¿El mensaje es de una comilla sin pareja? (el sintáctico no reporta nada más en esa línea) */
    public static boolean esDeComilla(ErrorCompilacion e) {
        return e.mensaje().equals("Falta la comilla de cierre") || e.mensaje().startsWith("Comilla '\"' sin pareja");
    }

    /**
     * Si en una línea quedó una comilla sin pareja (se borró la de apertura o la de cierre de un
     * texto), todo lo demás de esa línea se lee al revés: lo que era texto se lee como código y lo
     * que era código queda dentro de un texto. Los demás errores de esa línea ("menú" con acento,
     * "Encantado" de más...) son consecuencia de la comilla: solo se deja el de la comilla.
     */
    private static void unErrorPorComilla(List<ErrorCompilacion> errores) {
        List<Integer> lineas = new ArrayList<>();
        for (ErrorCompilacion e : errores) if (esDeComilla(e)) lineas.add(e.linea());
        errores.removeIf(e -> lineas.contains(e.linea()) && !esDeComilla(e) && !e.advertencia());
    }

    /**
     * 'titulo = hola"': la comilla sin pareja está al final de la línea, pegada a una palabra.
     * No es que falte la de cierre: falta la de apertura (o sobra esta).
     */
    private static void comillaSinApertura(String fuente, List<Integer> inicioLinea, List<ErrorCompilacion> errores) {
        for (int k = 0; k < errores.size(); k++) {
            ErrorCompilacion e = errores.get(k);
            if (!e.mensaje().equals("Falta la comilla de cierre")) continue;
            int p = offset(inicioLinea, e.linea(), e.columna());
            int fin = p + 1;
            while (fin < fuente.length() && fuente.charAt(fin) != '\n' && Character.isWhitespace(fuente.charAt(fin))) fin++;
            boolean alFinal = fin >= fuente.length() || fuente.charAt(fin) == '\n' || fuente.startsWith("//", fin);
            int ini = p;
            while (ini > 0 && esDeNumeroOPalabra(fuente.charAt(ini - 1))) ini--;
            if (!alFinal || ini == p) continue;
            String palabra = fuente.substring(ini, p);
            errores.set(k, new ErrorCompilacion(e.fase(), e.linea(), e.columna(), "Comilla '\"' sin pareja: falta la "
                    + "comilla de apertura (\"" + palabra + "\") o sobra esta"));
        }
    }

    /** Inicio del mensaje de una ':' sin figura. */
    private static final String SIN_FIGURA = "Duración no válida: falta la figura";

    /**
     * "1:4" escrito "14:" (dos caracteres intercambiados): el léxico veía el entero "14" y una ':'
     * sin figura, y el sintáctico reportaba además que "14" no va en la música. Es UN error: lo
     * pegado antes de la ':' se une con ella en una sola duración mal escrita, con la sugerencia
     * de dónde va la ':' (si moviéndola queda una nota con su duración).
     */
    private static void unirDuracionVacia(String fuente, List<Integer> inicioLinea, List<Token> tokens,
                                          List<ErrorCompilacion> errores) {
        for (int k = 0; k < errores.size(); k++) {
            ErrorCompilacion e = errores.get(k);
            if (!e.mensaje().startsWith(SIN_FIGURA)) continue;
            int p = offset(inicioLinea, e.linea(), e.columna());
            int ini = p;
            while (ini > 0 && esDeNumeroOPalabra(fuente.charAt(ini - 1))) ini--;
            if (ini == p) continue; // ":" suelta: se queda como está
            final int a = ini, b = p + 1;
            tokens.removeIf(t -> dentro(offset(inicioLinea, t.linea(), t.columna()), a, b));
            int lugar = k;
            for (int j = errores.size() - 1; j >= 0; j--) {
                if (dentro(offset(inicioLinea, errores.get(j).linea(), errores.get(j).columna()), a, b)) {
                    errores.remove(j);
                    if (j < lugar) lugar = j;
                }
            }
            String pedazo = fuente.substring(a, b);
            int linea = lineaDe(inicioLinea, a);
            errores.add(lugar, new ErrorCompilacion("Léxico", linea, a - inicioLinea.get(linea - 1) + 1,
                    "Duración mal escrita '" + pedazo + "': después de ':' va la figura (1, 2, 4, 8 o 16)"
                            + sugerenciaDuracion(pedazo)));
            k = lugar;
        }
    }

    /** "14:" → " (¿quisiste escribir '1:4'?)": la ':' movida uno o dos lugares a la izquierda. */
    private static String sugerenciaDuracion(String pedazo) {
        String sinDosPuntos = pedazo.substring(0, pedazo.length() - 1);
        for (int k = 1; k <= 2 && k < sinDosPuntos.length(); k++) {
            int corte = sinDosPuntos.length() - k;
            String intento = sinDosPuntos.substring(0, corte) + ":" + sinDosPuntos.substring(corte);
            AnalizadorLexico lx = new AnalizadorLexico(intento).analizar();
            List<Token> t = lx.getTokens();
            if (lx.getErrores().isEmpty() && t.size() == 2 && t.get(1).tipo() == TipoToken.DURACION) {
                return " (¿quisiste escribir '" + intento + "'?)";
            }
        }
        return "";
    }

    private static boolean esDeNumeroOPalabra(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '#' || c == '^';
    }

    /** "Lexema mal formado 'ma@yor': ..." con una sugerencia si al quitar lo inválido queda un token. */
    private static String mensaje(String pedazo, char malo, List<Integer> malos) {
        // Sugerencia: el pedazo sin los caracteres inválidos (la ñ y los acentos se cambian por su letra)
        StringBuilder limpio = new StringBuilder();
        for (int i = 0; i < pedazo.length(); i++) {
            char c = pedazo.charAt(i);
            if (!malos.contains(i)) limpio.append(c);
            else if (sinAcento(c) != 0) limpio.append(sinAcento(c));
        }
        String detalle = malo == 'ñ' || malo == 'Ñ' ? "la '" + malo + "' no es válida (los nombres no llevan ñ)"
                : esAcento(malo) ? "la '" + malo + "' no es válida (los nombres no llevan acentos)"
                : "el carácter '" + malo + "' no es válido";
        String sugerencia = "";
        String l = limpio.toString();
        if (!l.isEmpty() && !l.equals(pedazo)) {
            AnalizadorLexico lx = new AnalizadorLexico(l).analizar();
            if (lx.getErrores().isEmpty() && lx.getTokens().size() == 1) sugerencia = " (¿quisiste escribir '" + l + "'?)";
        }
        return "Lexema mal formado '" + pedazo + "': " + detalle + sugerencia;
    }

    /**
     * ¿El carácter va pegado al pedazo? Todo lo que no es espacio, delimitador, operador,
     * comilla ni el inicio de un comentario "//".
     */
    private static boolean esPegable(String fuente, int i) {
        char c = fuente.charAt(i);
        if (Character.isWhitespace(c)) return false;
        if ("{}[](),|~\"=<>+-*".indexOf(c) >= 0) return false;
        if (c == '/' && ((i + 1 < fuente.length() && fuente.charAt(i + 1) == '/') || (i > 0 && fuente.charAt(i - 1) == '/'))) return false;
        return true;
    }

    /** La letra sin acento (o la n de la ñ); 0 si no es una letra con acento. */
    private static char sinAcento(char c) {
        int i = "áéíóúüñÁÉÍÓÚÜÑ".indexOf(c);
        return i < 0 ? 0 : "aeiouunAEIOUUN".charAt(i);
    }

    private static boolean esAcento(char c) {
        return "áéíóúÁÉÍÓÚüÜ".indexOf(c) >= 0;
    }

    private static boolean dentro(int p, int a, int b) { return p >= a && p < b; }

    private static int offset(List<Integer> inicioLinea, int linea, int columna) {
        return inicioLinea.get(linea - 1) + columna - 1;
    }

    private static int lineaDe(List<Integer> inicioLinea, int offset) {
        int l = 0;
        while (l + 1 < inicioLinea.size() && inicioLinea.get(l + 1) <= offset) l++;
        return l + 1;
    }
}
