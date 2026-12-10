package com.compilapapu.gramatica;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Convierte cualquier gramática libre de contexto a <b>forma normal de Chomsky</b>:
 * todas las producciones quedan como A → B C (dos no terminales) o A → a (un terminal),
 * y solo el símbolo inicial puede tener S → ε (si ε está en el lenguaje).
 *
 * Pasos (los mismos del libro de Hopcroft, Motwani y Ullman, más el paso START de Sipser):
 * <ol>
 *   <li>Nuevo símbolo inicial S0 → S, si S aparece del lado derecho.</li>
 *   <li>Eliminar producciones ε.</li>
 *   <li>Eliminar producciones unitarias A → B.</li>
 *   <li>Eliminar símbolos inútiles (no generadores y no alcanzables).</li>
 *   <li>Terminales en cuerpos largos: a ↦ T_a, con T_a → a.</li>
 *   <li>Cuerpos de más de dos símbolos: A → X1 X2 X3 ↦ A → X1 A_1, A_1 → X2 X3.</li>
 * </ol>
 * La gramática que resulta genera el mismo lenguaje que la original.
 */
public final class FormaNormalChomsky {

    /** Un paso de la conversión: qué se hizo y cómo quedó la gramática. */
    public record Paso(String titulo, String explicacion, String gramatica, int producciones) { }

    /**
     * @param fnc         la gramática en FNC, o {@code null} si el lenguaje es vacío
     * @param aceptaVacia si ε ∈ L(G) (entonces la FNC tiene S → ε)
     */
    public record Resultado(List<Paso> pasos, Gramatica fnc, boolean aceptaVacia) { }

    private static final int MAX_VARIANTES = 1 << 12;

    /** Reglas en construcción: no terminal → cuerpos (sin repetidos, en orden). */
    private Map<String, Set<List<String>>> reglas = new LinkedHashMap<>();
    private String inicial;
    private final Set<String> nombresUsados = new HashSet<>();
    private final List<Paso> pasos = new ArrayList<>();

    private FormaNormalChomsky(Gramatica g) {
        for (Gramatica.Produccion p : g.producciones()) {
            reglas.computeIfAbsent(p.izquierda(), k -> new LinkedHashSet<>()).add(p.derecha());
        }
        inicial = g.inicial();
        nombresUsados.addAll(g.noTerminales());
        nombresUsados.addAll(g.terminales());
    }

    public static Resultado convertir(Gramatica g) {
        return new FormaNormalChomsky(g).convertir();
    }

    private Resultado convertir() {
        paso("0. Gramática original", "La gramática tal como se escribió.");

        // ---- 1. START
        String original = inicial;
        boolean enDerecha = reglas.values().stream().flatMap(Set::stream).anyMatch(c -> c.contains(original));
        if (enDerecha) {
            String s0 = nombreNuevo(original + "0");
            Map<String, Set<List<String>>> nuevas = new LinkedHashMap<>();
            nuevas.put(s0, new LinkedHashSet<>(List.of(List.of(original))));
            nuevas.putAll(reglas);
            reglas = nuevas;
            inicial = s0;
            paso("1. Nuevo símbolo inicial",
                    original + " aparece del lado derecho de alguna producción, así que se agrega " + s0 + " → " + original
                    + ". Así el símbolo inicial nunca aparece a la derecha y puede tener " + s0 + " → ε sin afectar a las demás.");
        } else {
            paso("1. Nuevo símbolo inicial",
                    original + " no aparece del lado derecho de ninguna producción: no hace falta un símbolo inicial nuevo.");
        }

        // ---- 2. DEL: producciones ε
        Set<String> anulables = anulables();
        boolean aceptaVacia = anulables.contains(inicial);
        Map<String, Set<List<String>>> sinEpsilon = new LinkedHashMap<>();
        for (Map.Entry<String, Set<List<String>>> e : reglas.entrySet()) {
            Set<List<String>> cuerpos = new LinkedHashSet<>();
            for (List<String> c : e.getValue()) {
                for (List<String> v : variantes(c, anulables)) if (!v.isEmpty()) cuerpos.add(v);
            }
            sinEpsilon.put(e.getKey(), cuerpos);
        }
        if (aceptaVacia) sinEpsilon.get(inicial).add(List.of());
        reglas = sinEpsilon;
        paso("2. Eliminar producciones ε",
                "Anulables (los que derivan ε): " + conjunto(anulables) + ". Cada producción se reemplaza por todas sus "
                + "versiones con y sin los anulables, y se quitan las producciones A → ε."
                + (aceptaVacia ? " Como " + inicial + " es anulable, ε ∈ L(G) y se conserva " + inicial + " → ε." : ""));

        // ---- 3. UNIT: producciones unitarias
        Map<String, Set<List<String>>> sinUnitarias = new LinkedHashMap<>();
        StringBuilder pares = new StringBuilder();
        for (String a : reglas.keySet()) {
            Set<String> alcanzados = paresUnitarios(a);
            Set<List<String>> cuerpos = new LinkedHashSet<>();
            for (String b : alcanzados) {
                for (List<String> c : reglas.get(b)) if (!esUnitaria(c)) cuerpos.add(c);
            }
            sinUnitarias.put(a, cuerpos);
            alcanzados.remove(a);
            if (!alcanzados.isEmpty()) pares.append("  ").append(a).append(" ⇒* ").append(String.join(", ", alcanzados)).append('\n');
        }
        reglas = sinUnitarias;
        paso("3. Eliminar producciones unitarias",
                "Una producción A → B (un solo no terminal) se reemplaza por las producciones no unitarias de B, "
                + "y de todo lo que B alcanza con producciones unitarias."
                + (pares.length() == 0 ? " No había producciones unitarias." : " Pares unitarios:\n" + pares));

        // ---- 4. símbolos inútiles
        Set<String> generadores = generadores();
        Set<String> noGeneradores = new LinkedHashSet<>(reglas.keySet());
        noGeneradores.removeAll(generadores);
        Map<String, Set<List<String>>> utiles = new LinkedHashMap<>();
        for (Map.Entry<String, Set<List<String>>> e : reglas.entrySet()) {
            if (!generadores.contains(e.getKey())) continue;
            Set<List<String>> cuerpos = new LinkedHashSet<>();
            for (List<String> c : e.getValue()) {
                if (c.stream().noneMatch(noGeneradores::contains)) cuerpos.add(c);
            }
            utiles.put(e.getKey(), cuerpos);
        }
        reglas = utiles;
        Set<String> alcanzables = alcanzables();
        Set<String> noAlcanzables = new LinkedHashSet<>(reglas.keySet());
        noAlcanzables.removeAll(alcanzables);
        reglas.keySet().retainAll(alcanzables);
        paso("4. Eliminar símbolos inútiles",
                "No generadores (no derivan ninguna cadena de terminales): " + conjunto(noGeneradores)
                + ". No alcanzables desde " + inicial + ": " + conjunto(noAlcanzables) + ".");
        if (!reglas.containsKey(inicial) || reglas.get(inicial).isEmpty()) {
            return new Resultado(pasos, null, false);
        }

        // ---- 5. TERM: terminales en cuerpos de dos o más símbolos
        Map<String, String> porTerminal = new LinkedHashMap<>();
        Map<String, Set<List<String>>> conTerminales = new LinkedHashMap<>();
        for (Map.Entry<String, Set<List<String>>> e : reglas.entrySet()) {
            Set<List<String>> cuerpos = new LinkedHashSet<>();
            for (List<String> c : e.getValue()) {
                if (c.size() < 2) { cuerpos.add(c); continue; }
                List<String> nuevo = new ArrayList<>();
                for (String x : c) {
                    if (esNoTerminal(x)) nuevo.add(x);
                    else nuevo.add(porTerminal.computeIfAbsent(x, t -> nombreNuevo("T_" + t)));
                }
                cuerpos.add(nuevo);
            }
            conTerminales.put(e.getKey(), cuerpos);
        }
        for (Map.Entry<String, String> e : porTerminal.entrySet()) {
            conTerminales.put(e.getValue(), new LinkedHashSet<>(List.of(List.of(e.getKey()))));
        }
        reglas = conTerminales;
        paso("5. Terminales en cuerpos largos",
                porTerminal.isEmpty() ? "No había terminales mezclados con otros símbolos."
                        : "Cada terminal a que aparece en un cuerpo de dos o más símbolos se cambia por un no terminal nuevo T_a, "
                        + "con T_a → a. Se crearon " + porTerminal.size() + ": " + String.join(", ", porTerminal.values()) + ".");

        // ---- 6. BIN: cuerpos de más de dos símbolos
        Map<List<String>, String> porCola = new HashMap<>();
        Map<String, String> raiz = new HashMap<>();   // A_2 viene de A: el nombre nuevo se basa en A
        Map<String, Set<List<String>>> binarias = new LinkedHashMap<>();
        Deque<String> pendientes = new ArrayDeque<>(reglas.keySet());
        int creados = 0;
        while (!pendientes.isEmpty()) {
            String a = pendientes.poll();
            Set<List<String>> cuerpos = binarias.computeIfAbsent(a, k -> new LinkedHashSet<>());
            for (List<String> c : reglas.getOrDefault(a, Set.of())) {
                if (c.size() <= 2) { cuerpos.add(c); continue; }
                List<String> cola = c.subList(1, c.size());
                String b = porCola.get(cola);
                if (b == null) {
                    String base = raiz.getOrDefault(a, a);
                    b = nombreNuevo(base + "_" + (++creados));
                    raiz.put(b, base);
                    porCola.put(List.copyOf(cola), b);
                    reglas.put(b, new LinkedHashSet<>(List.of(List.copyOf(cola))));
                    pendientes.add(b);
                }
                cuerpos.add(List.of(c.get(0), b));
            }
        }
        reglas = binarias;
        paso("6. Cuerpos de más de dos símbolos",
                creados == 0 ? "Todos los cuerpos ya tenían uno o dos símbolos."
                        : "A → X1 X2 … Xk se parte en A → X1 A_1, A_1 → X2 A_2, …, hasta que cada cuerpo tiene dos símbolos. "
                        + "Si dos producciones terminan igual, comparten el no terminal nuevo. Se crearon " + creados + ".");

        // ---- resultado
        List<Gramatica.Produccion> lista = new ArrayList<>();
        for (Map.Entry<String, Set<List<String>>> e : reglas.entrySet()) {
            for (List<String> c : e.getValue()) lista.add(new Gramatica.Produccion(0, e.getKey(), c));
        }
        Gramatica fnc = Gramatica.de(lista);
        return new Resultado(pasos, fnc, aceptaVacia);
    }

    /** ¿Cumple la forma normal de Chomsky? (A → B C, A → a, o S → ε con S inicial). */
    public static boolean estaEnFNC(Gramatica g) {
        for (Gramatica.Produccion p : g.producciones()) {
            List<String> d = p.derecha();
            boolean ok = switch (d.size()) {
                case 0 -> p.izquierda().equals(g.inicial())
                        && g.producciones().stream().noneMatch(q -> q.derecha().contains(g.inicial()));
                case 1 -> !g.esNoTerminal(d.get(0));
                case 2 -> g.esNoTerminal(d.get(0)) && g.esNoTerminal(d.get(1));
                default -> false;
            };
            if (!ok) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ utilidades

    private boolean esNoTerminal(String s) { return reglas.containsKey(s); }

    private boolean esUnitaria(List<String> c) { return c.size() == 1 && esNoTerminal(c.get(0)); }

    private Set<String> anulables() {
        Set<String> r = new LinkedHashSet<>();
        boolean cambio = true;
        while (cambio) {
            cambio = false;
            for (Map.Entry<String, Set<List<String>>> e : reglas.entrySet()) {
                if (r.contains(e.getKey())) continue;
                for (List<String> c : e.getValue()) {
                    if (r.containsAll(c)) { r.add(e.getKey()); cambio = true; break; }
                }
            }
        }
        return r;
    }

    /** Todas las versiones del cuerpo quitando o dejando cada símbolo anulable. */
    private static List<List<String>> variantes(List<String> c, Set<String> anulables) {
        List<List<String>> r = new ArrayList<>();
        r.add(new ArrayList<>());
        for (String x : c) {
            int n = r.size();
            for (int i = 0; i < n; i++) {
                if (anulables.contains(x) && r.size() < MAX_VARIANTES) r.add(new ArrayList<>(r.get(i)));
                r.get(i).add(x);
            }
        }
        return r;
    }

    /** Los no terminales B con A ⇒* B usando solo producciones unitarias (incluye a A). */
    private Set<String> paresUnitarios(String a) {
        Set<String> r = new LinkedHashSet<>(List.of(a));
        Deque<String> cola = new ArrayDeque<>(r);
        while (!cola.isEmpty()) {
            for (List<String> c : reglas.get(cola.poll())) {
                if (esUnitaria(c) && r.add(c.get(0))) cola.add(c.get(0));
            }
        }
        return r;
    }

    private Set<String> generadores() {
        Set<String> r = new LinkedHashSet<>();
        boolean cambio = true;
        while (cambio) {
            cambio = false;
            for (Map.Entry<String, Set<List<String>>> e : reglas.entrySet()) {
                if (r.contains(e.getKey())) continue;
                for (List<String> c : e.getValue()) {
                    if (c.stream().allMatch(x -> !esNoTerminal(x) || r.contains(x))) { r.add(e.getKey()); cambio = true; break; }
                }
            }
        }
        return r;
    }

    private Set<String> alcanzables() {
        Set<String> r = new LinkedHashSet<>();
        if (!reglas.containsKey(inicial)) return r;
        r.add(inicial);
        Deque<String> cola = new ArrayDeque<>(r);
        while (!cola.isEmpty()) {
            for (List<String> c : reglas.get(cola.poll())) {
                for (String x : c) if (esNoTerminal(x) && r.add(x)) cola.add(x);
            }
        }
        return r;
    }

    private String nombreNuevo(String base) {
        String n = base;
        for (int i = 2; nombresUsados.contains(n); i++) n = base + "'".repeat(i - 1);
        nombresUsados.add(n);
        return n;
    }

    private void paso(String titulo, String explicacion) {
        StringBuilder sb = new StringBuilder();
        int ancho = reglas.keySet().stream().mapToInt(String::length).max().orElse(0);
        int n = 0;
        for (Map.Entry<String, Set<List<String>>> e : reglas.entrySet()) {
            if (e.getValue().isEmpty()) continue;
            List<String> alternativas = new ArrayList<>();
            for (List<String> c : e.getValue()) alternativas.add(c.isEmpty() ? Gramatica.EPSILON : String.join(" ", c));
            n += alternativas.size();
            sb.append(e.getKey()).append(" ".repeat(ancho - e.getKey().length())).append(" → ")
              .append(String.join(" | ", alternativas)).append('\n');
        }
        pasos.add(new Paso(titulo, explicacion, sb.toString(), n));
    }

    private static String conjunto(Set<String> s) {
        return s.isEmpty() ? "ninguno" : "{ " + String.join(", ", s) + " }";
    }
}
