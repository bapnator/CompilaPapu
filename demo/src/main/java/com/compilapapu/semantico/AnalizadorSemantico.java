package com.compilapapu.semantico;

import com.compilapapu.ast.BloqueMusical;
import com.compilapapu.ast.ElementoMusical;
import com.compilapapu.ast.Expresion;
import com.compilapapu.ast.Nodo;
import com.compilapapu.ast.Programa;
import com.compilapapu.ast.Sentencia;
import com.compilapapu.errores.ErrorCompilacion;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.IntBinaryOperator;

import static com.compilapapu.semantico.Simbolo.Categoria.FUNCION;
import static com.compilapapu.semantico.Simbolo.Categoria.PISTA;
import static com.compilapapu.semantico.Simbolo.Categoria.VARIABLE;

/**
 * Analizador semántico: recorre el árbol sintáctico y verifica que el programa
 * tenga sentido (reglas en docs/especificacion.md):
 *  - variables declaradas antes de usarse, sin duplicados, con tipos compatibles
 *  - operadores aplicados a tipos válidos
 *  - configuración (titulo, tempo, compas, escala) correcta y declarada una vez
 *  - cada compás suma exactamente lo que indica la cifra de compás
 *  - ligaduras entre notas iguales, notas dentro de rango, etc.
 */
public class AnalizadorSemantico {

    private static final String FASE = "Semántico";

    /** 1 unidad = 1/32 de redonda, así todas las figuras (con puntillo) son enteras. */
    private static final int UNIDADES_REDONDA = 32;
    private static final int UNIDADES_NEGRA = 8;
    private static final int TEMPO_MIN = 20;
    private static final int TEMPO_MAX = 300;
    private static final int MAX_OCTAVAS = 3;
    private static final int MAX_TRANSPOSICION = 24;

    private final List<ErrorCompilacion> errores = new ArrayList<>();
    private final TablaSimbolos tabla = new TablaSimbolos();

    // Configuración global (se guarda el nodo donde se declaró por primera vez)
    private Nodo declTitulo;
    private Nodo declTempo;
    private Nodo declCompas;
    private Nodo declEscala;
    private String cifraCompas = "4/4";
    private int unidadesCompas = UNIDADES_REDONDA;

    /** true en cuanto aparece la primera pista o frase: a partir de ahí ya no se puede configurar. */
    private boolean hayMusica = false;
    private int profundidadSi = 0;

    /** Pistas que terminan (con nombre, o listas de notas fuera de un bucle sin fin), con su duración. */
    private record PistaFinita(Nodo nodo, String nombre, Integer duracion) { }
    private final List<PistaFinita> pistas = new ArrayList<>();
    private int buclesSinFin = 0;
    /** Si alguna nota se escribió como grado (1-7): solo entonces importa la escala. */
    private boolean usaGrados = false;
    private static final java.util.regex.Pattern NOTA_LETRA = java.util.regex.Pattern.compile("[A-Ga-g](#|b)?[0-8]?");

    /** Resultado de analizar una expresión: su tipo y lo que se sabe de su valor al compilar. */
    private record Valor(Tipo tipo, Object constante, InfoMusica musica) {
        static final Valor ERROR = new Valor(Tipo.ERROR, null, null);

        boolean esError() { return tipo == Tipo.ERROR; }

        Integer entero() { return constante instanceof Integer i ? i : null; }
    }

    public AnalizadorSemantico() {
        declararFuncion("invertir", "invertir(frase) → frase");
        declararFuncion("subir", "subir(frase, entero) → frase");
        declararFuncion("bajar", "bajar(frase, entero) → frase");
        declararFuncion("longitud", "longitud(texto | frase) → entero");
    }

    private void declararFuncion(String nombre, String firma) {
        Simbolo s = new Simbolo(nombre, FUNCION, null, "global", 0, 0, 0, firma);
        s.marcarUsado();
        s.setInicializado(true);
        tabla.declarar(s);
    }

    public AnalizadorSemantico analizar(Programa programa) {
        for (Sentencia s : programa.sentencias()) sentencia(s);
        verificacionesFinales();
        errores.sort(Comparator.comparingInt(ErrorCompilacion::linea).thenComparingInt(ErrorCompilacion::columna));
        return this;
    }

    public List<ErrorCompilacion> getErrores() { return errores; }

    public TablaSimbolos getTabla() { return tabla; }

    // ================================================================== sentencias

    private void sentencia(Sentencia s) {
        if (s instanceof Sentencia.Titulo t) {
            if (verificarConfiguracion("titulo", declTitulo, t)) declTitulo = t;
            Valor v = expresion(t.valor());
            if (!v.esError() && v.tipo() != Tipo.TEXTO) {
                error(t.valor(), "El título debe ser texto entre comillas, no " + v.tipo());
            }
        } else if (s instanceof Sentencia.Tempo t) {
            if (verificarConfiguracion("tempo", declTempo, t)) declTempo = t;
            Valor v = expresion(t.valor());
            if (v.esError()) return;
            if (v.tipo() != Tipo.ENTERO) {
                error(t.valor(), "El tempo debe ser un número entero, no " + v.tipo());
            } else if (v.entero() != null && (v.entero() < TEMPO_MIN || v.entero() > TEMPO_MAX)) {
                error(t.valor(), "El tempo debe estar entre " + TEMPO_MIN + " y " + TEMPO_MAX
                        + " BPM (se escribió " + v.entero() + ")");
            }
        } else if (s instanceof Sentencia.Compas c) {
            if (verificarConfiguracion("compas", declCompas, c)) {
                declCompas = c;
                String[] partes = c.cifra().split("/");
                int numerador = Integer.parseInt(partes[0]);
                int denominador = Integer.parseInt(partes[1]);
                cifraCompas = c.cifra();
                unidadesCompas = numerador * (UNIDADES_REDONDA / denominador);
                if (numerador > 16) advertencia(c, "Un compás de " + numerador + " pulsos es poco común");
            }
        } else if (s instanceof Sentencia.Escala e) {
            if (verificarConfiguracion("escala", declEscala, e)) declEscala = e;
        } else if (s instanceof Sentencia.Declaracion d) {
            declaracion(d);
        } else if (s instanceof Sentencia.Asignacion a) {
            asignacion(a);
        } else if (s instanceof Sentencia.Pista p) {
            pista(p);
        } else if (s instanceof Sentencia.Secuencia sq) {
            Integer d = secuencia(sq, "lista de notas");
            pistas.add(new PistaFinita(sq, "'" + sq.instrumento() + "' de la línea " + sq.linea(), d));
        } else if (s instanceof Sentencia.Bucle b) {
            bucle(b);
        } else if (s instanceof Sentencia.Si si) {
            verificarCondicion(si.condicion());
            bloqueSentencias(si.entonces(), "si (línea " + si.linea() + ")");
            if (si.sino() != null) bloqueSentencias(si.sino(), "sino (línea " + si.linea() + ")");
        }
    }

    /** Reglas comunes de titulo/tempo/compas/escala. Devuelve true si la declaración es válida. */
    private boolean verificarConfiguracion(String nombre, Nodo anterior, Nodo actual) {
        if (anterior != null) {
            error(actual, "'" + nombre + "' ya se declaró en la línea " + anterior.linea());
            return false;
        }
        if (profundidadSi > 0) {
            error(actual, "La configuración '" + nombre + "' no puede ir dentro de un 'si'");
            return false;
        }
        if (hayMusica) {
            error(actual, "'" + nombre + "' debe declararse al inicio, antes de las pistas y frases");
            return false;
        }
        return true;
    }

    private void declaracion(Sentencia.Declaracion d) {
        Tipo tipo = Tipo.desde(d.tipo());
        Simbolo existente = tabla.buscar(d.nombre());
        if (existente != null) reportarDuplicado(existente, d, d.nombre());

        Valor v = null;
        if (d.valor() != null) {
            v = expresion(d.valor());
            verificarAsignable(tipo, v, d.nombre(), d.valor());
        }
        if (tipo == Tipo.FRASE) hayMusica = true;
        if (existente != null) return;

        Simbolo s = new Simbolo(d.nombre(), VARIABLE, tipo, tabla.nombreAmbitoActual(), tabla.nivelActual(),
                d.linea(), d.columna(), null);
        if (v != null) {
            s.setInicializado(true);
            if (v.tipo() == tipo) {
                s.setConstante(v.constante());
                s.setMusica(v.musica());
            }
        }
        if (tipo == Tipo.FRASE && s.getMusica() == null) s.setMusica(InfoMusica.DESCONOCIDA);
        tabla.declarar(s);
    }

    private void asignacion(Sentencia.Asignacion a) {
        Simbolo s = tabla.buscar(a.nombre());
        Valor v = expresion(a.valor());
        if (s == null) {
            error(a, "La variable '" + a.nombre() + "' no ha sido declarada (declárala antes, por ejemplo: entero "
                    + a.nombre() + " = ...)");
            return;
        }
        if (s.getCategoria() != VARIABLE) {
            error(a, "'" + a.nombre() + "' es una " + (s.getCategoria() == PISTA ? "pista" : "función")
                    + " y no se le puede asignar un valor");
            return;
        }
        verificarAsignable(s.getTipo(), v, a.nombre(), a.valor());
        s.setInicializado(true);

        // Si se asigna dentro de un 'si' a una variable de afuera, ya no se sabe su valor al compilar
        boolean seConoce = !(profundidadSi > 0 && s.getNivel() < tabla.nivelActual());
        if (seConoce && v.tipo() == s.getTipo()) {
            s.setConstante(v.constante());
            s.setMusica(v.musica());
        } else {
            s.setConstante(null);
            if (s.getTipo() == Tipo.FRASE) s.setMusica(InfoMusica.DESCONOCIDA);
        }
    }

    private void pista(Sentencia.Pista p) {
        hayMusica = true;
        Simbolo existente = tabla.buscar(p.nombre());
        if (existente != null) {
            reportarDuplicado(existente, p, p.nombre());
        } else {
            Simbolo s = new Simbolo(p.nombre(), PISTA, null, tabla.nombreAmbitoActual(), tabla.nivelActual(),
                    p.linea(), p.columna(), "instrumento: " + p.instrumento());
            s.marcarUsado();
            s.setInicializado(true);
            tabla.declarar(s);
        }

        Medidor m = new Medidor();
        procesarBloque(p.cuerpo(), m);
        cerrarMedidor(m);

        if (p.cuerpo().elementos().isEmpty()) {
            advertencia(p, "La pista '" + p.nombre() + "' está vacía");
        } else if (m.acc != null && m.acc != 0) {
            advertencia(p, "El último compás de la pista '" + p.nombre() + "' suma " + formatearTiempos(m.acc)
                    + " tiempos y en " + cifraCompas + " debe sumar " + formatearTiempos(unidadesCompas));
        }
        pistas.add(new PistaFinita(p, "'" + p.nombre() + "'", m.total));
    }

    /**
     * piano = {C, D, E, F}: verifica las notas y devuelve cuánto dura la lista (en unidades),
     * o null si no se puede saber. Se registra en la tabla de símbolos como una pista sin nombre.
     */
    private Integer secuencia(Sentencia.Secuencia sq, String descripcion) {
        hayMusica = true;
        String nombre = sq.instrumento() + " (" + sq.linea() + ":" + sq.columna() + ")";
        if (tabla.buscar(nombre) == null) {
            Simbolo s = new Simbolo(nombre, PISTA, null, tabla.nombreAmbitoActual(), tabla.nivelActual(),
                    sq.linea(), sq.columna(), "instrumento: " + sq.instrumento() + ", " + descripcion);
            s.marcarUsado();
            s.setInicializado(true);
            tabla.declarar(s);
        }

        Medidor m = new Medidor();
        for (ElementoMusical.Evento ev : sq.notas()) {
            for (String nota : ev.notas()) {
                if (!ev.esSilencio() && !NOTA_LETRA.matcher(nota).matches()) {
                    error(ev, "'" + nota + "' es una dinámica, no una nota; en la lista usa C, D, E, F, G, A o B");
                }
            }
            evento(ev, m);
        }
        if (sq.notas().isEmpty()) {
            advertencia(sq, "La lista de notas de '" + sq.instrumento() + "' está vacía");
        } else if (m.total != null && m.total % unidadesCompas != 0) {
            advertencia(sq, "Las notas de '" + sq.instrumento() + "' suman " + formatearTiempos(m.total)
                    + " tiempos y en " + cifraCompas + " cada compás tiene " + formatearTiempos(unidadesCompas)
                    + ": el último compás queda incompleto");
        }
        return m.total;
    }

    /**
     * repeticion { ... } o repeticion x4 { ... }: las listas de adentro suenan juntas y cada una
     * se repite por su cuenta. Si una no dura un múltiplo de la otra, se van desfasando.
     */
    private void bucle(Sentencia.Bucle b) {
        hayMusica = true;
        if (b.secuencias().isEmpty()) {
            advertencia(b, "La repetición está vacía; agrega instrumentos, por ejemplo: piano = {C, D, E, F}");
        }
        String descripcion = b.veces() == null ? "se repite sin fin" : "se repite " + b.veces() + " veces";
        List<Integer> duraciones = new ArrayList<>();
        for (Sentencia.Secuencia sq : b.secuencias()) duraciones.add(secuencia(sq, descripcion));

        int iMax = -1;
        for (int i = 0; i < duraciones.size(); i++) {
            Integer d = duraciones.get(i);
            if (d != null && d > 0 && (iMax < 0 || d > duraciones.get(iMax))) iMax = i;
        }
        for (int i = 0; i < duraciones.size(); i++) {
            Integer d = duraciones.get(i);
            if (iMax < 0 || d == null || d == 0 || duraciones.get(iMax) % d == 0) continue;
            Sentencia.Secuencia sq = b.secuencias().get(i), larga = b.secuencias().get(iMax);
            advertencia(sq, "En la repetición, '" + sq.instrumento() + "' dura " + formatearTiempos(d) + " tiempos y '"
                    + larga.instrumento() + "' dura " + formatearTiempos(duraciones.get(iMax))
                    + "; como no es múltiplo, al repetirse se van desfasando");
        }

        if (b.veces() == null) {
            buclesSinFin++;
        } else {
            for (int i = 0; i < duraciones.size(); i++) {
                Integer d = duraciones.get(i);
                Sentencia.Secuencia sq = b.secuencias().get(i);
                pistas.add(new PistaFinita(sq, "'" + sq.instrumento() + "' de la línea " + sq.linea(),
                        d == null ? null : d * b.veces()));
            }
        }
    }

    private void bloqueSentencias(List<Sentencia> sentencias, String nombreAmbito) {
        tabla.abrirAmbito(nombreAmbito);
        profundidadSi++;
        for (Sentencia s : sentencias) sentencia(s);
        profundidadSi--;
        reportarNoUsados(tabla.cerrarAmbito());
    }

    private void verificacionesFinales() {
        reportarNoUsados(tabla.cerrarAmbito()); // ámbito global

        if (declTitulo == null) advertencia(1, 1, "La pieza no tiene título (titulo = \"...\")");
        if (pistas.isEmpty() && buclesSinFin == 0) {
            advertencia(1, 1, "El programa no tiene pistas, así que no sonará nada");
            return;
        }
        if (declTempo == null) advertencia(1, 1, "No se declaró el tempo; se usará 120 BPM");
        if (declCompas == null) advertencia(1, 1, "No se declaró el compás; se usará 4/4");
        if (declEscala == null && usaGrados) advertencia(1, 1, "No se declaró la escala; se usará do mayor");

        // Las pistas que terminan deberían durar lo mismo (las de un bucle sin fin no terminan)
        Integer maxima = null;
        for (PistaFinita p : pistas) if (p.duracion() != null && (maxima == null || p.duracion() > maxima)) maxima = p.duracion();
        for (PistaFinita p : pistas) {
            Integer d = p.duracion();
            if (d != null && maxima != null && d < maxima) {
                advertencia(p.nodo(), "La pista " + p.nombre() + " dura " + formatearTiempos(d)
                        + " tiempos y la más larga dura " + formatearTiempos(maxima) + "; se quedará en silencio al final");
            }
        }
    }

    // ================================================================== expresiones

    private Valor expresion(Expresion e) {
        if (e instanceof Expresion.Entero n) return new Valor(Tipo.ENTERO, n.valor(), null);
        if (e instanceof Expresion.Texto t) return new Valor(Tipo.TEXTO, t.valor(), null);
        if (e instanceof Expresion.Logico b) return new Valor(Tipo.LOGICO, b.valor(), null);
        if (e instanceof Expresion.Frase f) {
            hayMusica = true;
            return new Valor(Tipo.FRASE, null, analizarFrase(f.musica()));
        }
        if (e instanceof Expresion.Variable v) return variable(v);
        if (e instanceof Expresion.Unaria u) return unaria(u);
        if (e instanceof Expresion.Binaria b) return binaria(b);
        if (e instanceof Expresion.Llamada l) return llamada(l);
        return Valor.ERROR;
    }

    private Valor variable(Expresion.Variable v) {
        Simbolo s = tabla.buscar(v.nombre());
        if (s == null) {
            error(v, "La variable '" + v.nombre() + "' no ha sido declarada");
            return Valor.ERROR;
        }
        if (s.getCategoria() == PISTA) {
            error(v, "'" + v.nombre() + "' es una pista; las pistas no se pueden usar como valor");
            return Valor.ERROR;
        }
        if (s.getCategoria() == FUNCION) {
            error(v, "'" + v.nombre() + "' es una función; úsala con paréntesis: " + v.nombre() + "(...)");
            return Valor.ERROR;
        }
        s.marcarUsado();
        if (!s.isInicializado()) advertencia(v, "La variable '" + v.nombre() + "' se usa sin haberle asignado un valor");
        InfoMusica musica = s.getTipo() == Tipo.FRASE ? s.getMusica() : null;
        return new Valor(s.getTipo(), s.getConstante(), musica);
    }

    private Valor unaria(Expresion.Unaria u) {
        Valor v = expresion(u.operando());
        if (v.esError()) return Valor.ERROR;
        if (u.operador().equals("no")) {
            if (v.tipo() != Tipo.LOGICO) {
                error(u, "El operador 'no' solo funciona con valores logicos, no con " + v.tipo());
                return Valor.ERROR;
            }
            Object c = v.constante() instanceof Boolean b ? !b : null;
            return new Valor(Tipo.LOGICO, c, null);
        }
        // '-' o '+'
        if (v.tipo() != Tipo.ENTERO) {
            error(u, "El signo '" + u.operador() + "' solo funciona con enteros, no con " + v.tipo());
            return Valor.ERROR;
        }
        Integer c = v.entero();
        return new Valor(Tipo.ENTERO, c == null ? null : (u.operador().equals("-") ? -c : c), null);
    }

    private Valor binaria(Expresion.Binaria b) {
        Valor a = expresion(b.izquierda());
        Valor c = expresion(b.derecha());
        if (a.esError() || c.esError()) return Valor.ERROR;
        Tipo ta = a.tipo();
        Tipo tc = c.tipo();
        String op = b.operador();

        switch (op) {
            case "+" -> {
                if (ta == Tipo.ENTERO && tc == Tipo.ENTERO) return operarEnteros(a, c, Math::addExact);
                if (ta == Tipo.FRASE && tc == Tipo.FRASE) {
                    return new Valor(Tipo.FRASE, null, unirFrases(a.musica(), c.musica(), b));
                }
                if ((ta == Tipo.TEXTO || tc == Tipo.TEXTO) && ta != Tipo.FRASE && tc != Tipo.FRASE) {
                    Object texto = a.constante() != null && c.constante() != null
                            ? comoTexto(a.constante()) + comoTexto(c.constante()) : null;
                    return new Valor(Tipo.TEXTO, texto, null);
                }
            }
            case "-" -> {
                if (ta == Tipo.ENTERO && tc == Tipo.ENTERO) return operarEnteros(a, c, Math::subtractExact);
            }
            case "*" -> {
                if (ta == Tipo.ENTERO && tc == Tipo.ENTERO) return operarEnteros(a, c, Math::multiplyExact);
                if (ta == Tipo.FRASE && tc == Tipo.ENTERO) return repetirFrase(a.musica(), c, b);
                if (ta == Tipo.ENTERO && tc == Tipo.FRASE) return repetirFrase(c.musica(), a, b);
            }
            case "/" -> {
                if (ta == Tipo.ENTERO && tc == Tipo.ENTERO) {
                    if (Integer.valueOf(0).equals(c.entero())) {
                        error(b, "División entre cero");
                        return Valor.ERROR;
                    }
                    return operarEnteros(a, c, (x, y) -> x / y);
                }
            }
            case "==", "!=" -> {
                if (ta == Tipo.FRASE || tc == Tipo.FRASE) {
                    error(b, "Las frases no se pueden comparar con '" + op + "'");
                    return Valor.ERROR;
                }
                if (ta == tc) {
                    Object r = null;
                    if (a.constante() != null && c.constante() != null) {
                        boolean iguales = a.constante().equals(c.constante());
                        r = op.equals("==") == iguales;
                    }
                    return new Valor(Tipo.LOGICO, r, null);
                }
            }
            case "<", ">", "<=", ">=" -> {
                if (ta == Tipo.ENTERO && tc == Tipo.ENTERO) {
                    Object r = null;
                    if (a.entero() != null && c.entero() != null) {
                        int x = a.entero();
                        int y = c.entero();
                        r = switch (op) {
                            case "<" -> x < y;
                            case ">" -> x > y;
                            case "<=" -> x <= y;
                            default -> x >= y;
                        };
                    }
                    return new Valor(Tipo.LOGICO, r, null);
                }
            }
            case "y", "o" -> {
                if (ta == Tipo.LOGICO && tc == Tipo.LOGICO) {
                    Object r = null;
                    if (a.constante() instanceof Boolean x && c.constante() instanceof Boolean y) {
                        r = op.equals("y") ? x && y : x || y;
                    }
                    return new Valor(Tipo.LOGICO, r, null);
                }
            }
            default -> { }
        }
        error(b, "No se puede aplicar '" + op + "' entre " + ta + " y " + tc);
        return Valor.ERROR;
    }

    private Valor llamada(Expresion.Llamada l) {
        List<Valor> args = new ArrayList<>();
        for (Expresion e : l.argumentos()) args.add(expresion(e));

        Simbolo s = tabla.buscar(l.funcion());
        if (s == null || s.getCategoria() != FUNCION) {
            error(l, "'" + l.funcion() + "' no es una función. Funciones disponibles: invertir, subir, bajar, longitud");
            return Valor.ERROR;
        }
        for (Valor v : args) if (v.esError()) return Valor.ERROR;

        switch (l.funcion()) {
            case "invertir" -> {
                if (!verificarArgumentos(l, args, Tipo.FRASE)) return Valor.ERROR;
                InfoMusica f = args.get(0).musica();
                // Al invertir, lo que queda después de la última barra cambia; solo se sabe si no hay barras
                Integer resto = f.tieneBarras() ? null : f.duracion();
                return new Valor(Tipo.FRASE, null, new InfoMusica(f.duracion(), f.tieneBarras(), resto));
            }
            case "subir", "bajar" -> {
                if (!verificarArgumentos(l, args, Tipo.FRASE, Tipo.ENTERO)) return Valor.ERROR;
                Integer n = args.get(1).entero();
                if (n != null && n < 0) {
                    error(l.argumentos().get(1), l.funcion() + " necesita una cantidad positiva de semitonos");
                } else if (n != null && n > MAX_TRANSPOSICION) {
                    advertencia(l, "Mover " + n + " semitonos es más de dos octavas");
                }
                return new Valor(Tipo.FRASE, null, args.get(0).musica());
            }
            case "longitud" -> {
                if (args.size() != 1) {
                    error(l, "'longitud' recibe 1 argumento pero se le pasaron " + args.size());
                    return Valor.ERROR;
                }
                Valor x = args.get(0);
                if (x.tipo() == Tipo.TEXTO) {
                    Object c = x.constante() instanceof String t ? t.length() : null;
                    return new Valor(Tipo.ENTERO, c, null);
                }
                if (x.tipo() == Tipo.FRASE) return new Valor(Tipo.ENTERO, null, null);
                error(l.argumentos().get(0), "'longitud' recibe un texto o una frase, no " + x.tipo());
                return Valor.ERROR;
            }
            default -> {
                return Valor.ERROR;
            }
        }
    }

    private boolean verificarArgumentos(Expresion.Llamada l, List<Valor> args, Tipo... esperados) {
        if (args.size() != esperados.length) {
            error(l, "'" + l.funcion() + "' recibe " + esperados.length + " argumento(s) pero se le pasaron " + args.size());
            return false;
        }
        for (int i = 0; i < esperados.length; i++) {
            if (args.get(i).tipo() != esperados[i]) {
                error(l.argumentos().get(i), "El argumento " + (i + 1) + " de '" + l.funcion() + "' debe ser "
                        + esperados[i] + ", no " + args.get(i).tipo());
                return false;
            }
        }
        return true;
    }

    private Valor operarEnteros(Valor a, Valor c, IntBinaryOperator operacion) {
        Integer r = null;
        if (a.entero() != null && c.entero() != null) {
            try {
                r = operacion.applyAsInt(a.entero(), c.entero());
            } catch (ArithmeticException desbordamiento) {
                r = null;
            }
        }
        return new Valor(Tipo.ENTERO, r, null);
    }

    /** frase + frase */
    private InfoMusica unirFrases(InfoMusica x, InfoMusica y, Nodo nodo) {
        if (y.tieneBarras() && x.resto() != null && x.resto() != 0) {
            error(nodo, "Al unir frases, la primera debe terminar con un compás completo (|) porque la segunda tiene compases");
        }
        Integer duracion = x.duracion() != null && y.duracion() != null ? x.duracion() + y.duracion() : null;
        Integer resto = y.tieneBarras() ? y.resto()
                : (x.resto() != null && y.duracion() != null ? x.resto() + y.duracion() : null);
        return new InfoMusica(duracion, x.tieneBarras() || y.tieneBarras(), resto);
    }

    /** frase * entero */
    private Valor repetirFrase(InfoMusica f, Valor veces, Nodo nodo) {
        Integer n = veces.entero();
        if (n != null && n <= 0) {
            error(nodo, "Una frase solo se puede repetir un número positivo de veces (se escribió " + n + ")");
            n = null;
        }
        if (f.tieneBarras() && f.resto() != null && f.resto() != 0 && (n == null || n > 1)) {
            error(nodo, "Para repetir una frase que tiene compases, la frase debe terminar con |");
        }
        Integer duracion = n != null && f.duracion() != null ? f.duracion() * n : null;
        Integer resto = f.tieneBarras() ? f.resto() : duracion;
        return new Valor(Tipo.FRASE, null, new InfoMusica(duracion, f.tieneBarras(), resto));
    }

    private void verificarCondicion(Expresion condicion) {
        Valor v = expresion(condicion);
        if (v.esError()) return;
        if (v.tipo() != Tipo.LOGICO) {
            error(condicion, "La condición del 'si' debe ser logico (verdadero/falso), no " + v.tipo());
        }
    }

    // ================================================================== música y compases

    /** Lleva la cuenta de la duración mientras se recorre la música. */
    private static final class Medidor {
        Integer acc = 0;            // unidades desde la última barra (null = no se puede saber)
        Integer total = 0;          // unidades totales (null = no se puede saber)
        int previa = UNIDADES_NEGRA; // duración que heredan las notas sin duración escrita
        List<String> ultimo;        // notas del último evento sonoro (null si fue silencio o se desconoce)
        Nodo ligaduraPendiente;     // ligadura esperando la siguiente nota
        int barras;

        Medidor copia() {
            Medidor m = new Medidor();
            m.acc = acc;
            m.total = total;
            m.previa = previa;
            m.ultimo = ultimo;
            m.ligaduraPendiente = ligaduraPendiente;
            m.barras = barras;
            return m;
        }

        void avanzar(int unidades) {
            if (acc != null) acc += unidades;
            if (total != null) total += unidades;
        }

        void desconocer() {
            acc = null;
            total = null;
        }
    }

    private InfoMusica analizarFrase(BloqueMusical musica) {
        Medidor m = new Medidor();
        procesarBloque(musica, m);
        cerrarMedidor(m);
        return new InfoMusica(m.total, m.barras > 0, m.acc);
    }

    private void cerrarMedidor(Medidor m) {
        if (m.ligaduraPendiente != null) {
            error(m.ligaduraPendiente, "La ligadura (~) no tiene una nota después para unirse");
        }
    }

    private void procesarBloque(BloqueMusical bloque, Medidor m) {
        for (ElementoMusical e : bloque.elementos()) elemento(e, m);
    }

    private void elemento(ElementoMusical e, Medidor m) {
        if (e instanceof ElementoMusical.Evento ev) {
            evento(ev, m);
        } else if (e instanceof ElementoMusical.Barra b) {
            if (m.acc != null && m.acc != 0 && m.acc != unidadesCompas) {
                error(b, "El compás suma " + formatearTiempos(m.acc) + " tiempos, pero en " + cifraCompas
                        + " debe sumar " + formatearTiempos(unidadesCompas));
            }
            m.acc = 0;
            m.barras++;
        } else if (e instanceof ElementoMusical.Ligadura lg) {
            if (m.ultimo == null) error(lg, "La ligadura (~) debe ir justo después de una nota o acorde");
            else if (m.ligaduraPendiente != null) error(lg, "No puede haber dos ligaduras seguidas");
            else m.ligaduraPendiente = lg;
        } else if (e instanceof ElementoMusical.Repetir r) {
            repetir(r, m);
        } else if (e instanceof ElementoMusical.Transponer t) {
            Valor v = expresion(t.semitonos());
            if (!v.esError() && v.tipo() != Tipo.ENTERO) {
                error(t, "transponer necesita un número entero de semitonos, no " + v.tipo());
            } else if (v.entero() != null && Math.abs(v.entero()) > MAX_TRANSPOSICION) {
                advertencia(t, "Transponer " + v.entero() + " semitonos es más de dos octavas");
            }
            procesarBloque(t.cuerpo(), m);
            m.ultimo = null; // no se puede ligar una nota transpuesta con una que no lo está
        } else if (e instanceof ElementoMusical.Si si) {
            siMusical(si, m);
        } else if (e instanceof ElementoMusical.Referencia r) {
            referencia(r, m);
        } else if (e instanceof ElementoMusical.TocarLlamada t) {
            Valor v = expresion(t.llamada());
            if (v.esError()) {
                insertarFrase(null, t, "", m);
            } else if (v.tipo() != Tipo.FRASE) {
                error(t, "'" + t.llamada().funcion() + "' devuelve " + v.tipo() + "; dentro de la música solo se pueden tocar frases");
                insertarFrase(null, t, "", m);
            } else {
                insertarFrase(v.musica(), t, "que devuelve '" + t.llamada().funcion() + "'", m);
            }
        }
        // Las dinámicas no afectan duración ni compás
    }

    private void evento(ElementoMusical.Evento ev, Medidor m) {
        int unidades = ev.duracion() != null ? unidades(ev.duracion()) : m.previa;
        m.previa = unidades;

        for (String nota : ev.notas()) {
            if (nota.charAt(0) >= '1' && nota.charAt(0) <= '7') usaGrados = true;
            long octavas = nota.chars().filter(ch -> ch == '^' || ch == '_').count();
            if (octavas > MAX_OCTAVAS) {
                error(ev, "La nota '" + nota + "' está fuera de rango: máximo " + MAX_OCTAVAS
                        + " octavas arriba (^^^) o abajo (___)");
            }
        }
        if (ev.acorde()) {
            Set<String> vistas = new HashSet<>();
            for (String nota : ev.notas()) {
                if (!vistas.add(nota)) advertencia(ev, "El acorde repite la nota '" + nota + "'");
            }
            if (ev.notas().size() == 1) advertencia(ev, "Acorde de una sola nota; puedes escribirla sin [ ]");
        }

        if (m.ligaduraPendiente != null) {
            if (ev.esSilencio() || m.ultimo == null || !new HashSet<>(m.ultimo).equals(new HashSet<>(ev.notas()))) {
                error(m.ligaduraPendiente, "La ligadura (~) solo puede unir dos notas iguales");
            }
            m.ligaduraPendiente = null;
        }
        m.ultimo = ev.esSilencio() ? null : ev.notas();
        m.avanzar(unidades);
    }

    private void repetir(ElementoMusical.Repetir r, Medidor m) {
        Valor v = expresion(r.veces());
        Integer n = null;
        if (!v.esError()) {
            if (v.tipo() != Tipo.ENTERO) {
                error(r, "repetir necesita un número entero de veces, no " + v.tipo());
            } else {
                n = v.entero();
                if (n != null && n <= 0) {
                    error(r.veces(), "repetir necesita un número mayor que 0 (se escribió " + n + ")");
                    n = null;
                }
            }
        }

        Integer accAntes = m.acc;
        Integer totalAntes = m.total;
        int barrasAntes = m.barras;
        procesarBloque(r.cuerpo(), m);
        boolean conBarras = m.barras > barrasAntes;
        Integer duracionCuerpo = totalAntes != null && m.total != null ? m.total - totalAntes : null;

        if (conBarras) {
            if (accAntes != null && accAntes != 0) {
                error(r, "Un 'repetir' que contiene compases (|) debe empezar al inicio de un compás");
            }
            if ((n == null || n > 1) && m.acc != null && m.acc != 0) {
                error(r, "Un 'repetir' que contiene compases (|) debe terminar con |");
            }
        } else if (n != null && duracionCuerpo != null) {
            if (m.acc != null) m.acc += duracionCuerpo * (n - 1);
        } else {
            m.acc = null;
        }
        m.total = n != null && duracionCuerpo != null ? totalAntes + duracionCuerpo * n : null;
    }

    private void siMusical(ElementoMusical.Si si, Medidor m) {
        verificarCondicion(si.condicion());
        Medidor a = m.copia();
        procesarBloque(si.entonces(), a);
        Medidor b = m.copia();
        if (si.sino() != null) procesarBloque(si.sino(), b);

        if (si.sino() != null && a.total != null && b.total != null && !a.total.equals(b.total)) {
            advertencia(si, "Las ramas del 'si' duran distinto (" + formatearTiempos(a.total - m.total) + " y "
                    + formatearTiempos(b.total - m.total) + " tiempos); no se puede verificar el compás que sigue");
        }
        m.acc = Objects.equals(a.acc, b.acc) ? a.acc : null;
        m.total = Objects.equals(a.total, b.total) ? a.total : null;
        m.barras = Math.max(a.barras, b.barras);
        m.previa = a.previa;
        m.ultimo = Objects.equals(a.ultimo, b.ultimo) ? a.ultimo : null;
        m.ligaduraPendiente = a.ligaduraPendiente != null ? a.ligaduraPendiente : b.ligaduraPendiente;
    }

    private void referencia(ElementoMusical.Referencia r, Medidor m) {
        Simbolo s = tabla.buscar(r.nombre());
        if (s == null) {
            error(r, "La frase '" + r.nombre() + "' no ha sido declarada");
            insertarFrase(null, r, "", m);
        } else if (s.getCategoria() != VARIABLE || s.getTipo() != Tipo.FRASE) {
            error(r, "'" + r.nombre() + "' no es una frase; dentro de la música solo se pueden usar variables de tipo frase");
            insertarFrase(null, r, "", m);
        } else {
            s.marcarUsado();
            if (!s.isInicializado()) advertencia(r, "La frase '" + r.nombre() + "' se usa sin haberle asignado música");
            insertarFrase(s.getMusica(), r, "'" + r.nombre() + "'", m);
        }
    }

    /**
     * Agrega la duración de una frase al compás actual.
     * Una frase que contiene barras (compases completos) debe empezar al inicio de un compás.
     *
     * @param info   lo que se sabe de la frase (null si hubo un error)
     * @param nombre cómo nombrar la frase en los mensajes
     */
    private void insertarFrase(InfoMusica info, Nodo nodo, String nombre, Medidor m) {
        if (info == null || info.duracion() == null) {
            m.desconocer();
        } else {
            if (info.tieneBarras()) {
                if (m.acc != null && m.acc != 0) {
                    error(nodo, "La frase " + nombre + " contiene compases completos; debe tocarse al inicio de un compás");
                }
                m.acc = info.resto();
                m.barras++;
            } else if (m.acc != null) {
                m.acc += info.duracion();
            }
            if (m.total != null) m.total += info.duracion();
        }
        if (m.ligaduraPendiente != null) {
            error(m.ligaduraPendiente, "La ligadura (~) debe unir dos notas, no una nota y una frase");
            m.ligaduraPendiente = null;
        }
        m.ultimo = null;
    }

    // ================================================================== utilidades

    /** ":4" → 8 unidades, ":8." → 6 unidades, etc. */
    private static int unidades(String duracion) {
        boolean puntillo = duracion.endsWith(".");
        String figura = duracion.substring(1, puntillo ? duracion.length() - 1 : duracion.length());
        int u = UNIDADES_REDONDA / Integer.parseInt(figura);
        return puntillo ? u * 3 / 2 : u;
    }

    /** Convierte unidades a tiempos de negra: 8 → "1", 36 → "4.5". */
    public static String formatearTiempos(int unidades) {
        if (unidades % UNIDADES_NEGRA == 0) return String.valueOf(unidades / UNIDADES_NEGRA);
        return String.valueOf(unidades / (double) UNIDADES_NEGRA);
    }

    private static String comoTexto(Object valor) {
        if (valor instanceof Boolean b) return b ? "verdadero" : "falso";
        return String.valueOf(valor);
    }

    private void verificarAsignable(Tipo destino, Valor v, String nombre, Nodo nodo) {
        if (v.esError() || destino == Tipo.ERROR) return;
        if (v.tipo() != destino) {
            error(nodo, "No se puede guardar un valor " + v.tipo() + " en '" + nombre + "', que es de tipo " + destino);
        }
    }

    private void reportarDuplicado(Simbolo existente, Nodo nodo, String nombre) {
        switch (existente.getCategoria()) {
            case FUNCION -> error(nodo, "'" + nombre + "' es una función del lenguaje y no puede usarse como nombre");
            case PISTA -> error(nodo, "Ya existe una pista llamada '" + nombre + "' (línea " + existente.getLinea() + ")");
            case VARIABLE -> error(nodo, "'" + nombre + "' ya fue declarada en la línea " + existente.getLinea());
        }
    }

    private void reportarNoUsados(List<Simbolo> simbolos) {
        for (Simbolo s : simbolos) {
            if (s.getCategoria() == VARIABLE && !s.isUsado()) {
                advertencia(s.getLinea(), s.getColumna(), "La variable '" + s.getNombre() + "' se declaró pero nunca se usa");
            }
        }
    }

    private void error(Nodo nodo, String mensaje) {
        errores.add(new ErrorCompilacion(FASE, nodo.linea(), nodo.columna(), mensaje, false));
    }

    private void advertencia(Nodo nodo, String mensaje) {
        advertencia(nodo.linea(), nodo.columna(), mensaje);
    }

    private void advertencia(int linea, int columna, String mensaje) {
        errores.add(new ErrorCompilacion(FASE, linea, columna, mensaje, true));
    }
}
