package com.compilapapu.generador;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Autómata finito determinista M = (Q, Σ, δ, q0, F) con δ: Q × Σ → Q.
 *
 * El alfabeto Σ no se maneja carácter por carácter sino como una partición en
 * "clases": caracteres que se comportan igual en todas las transiciones
 * (por ejemplo, todas las letras que no aparecen en ninguna palabra reservada).
 *
 * Se obtiene con {@link #porSubconjuntos(AFND)} y se reduce con {@link #minimizar()}.
 * Una transición que no existe (-1) equivale a ir a un estado de error.
 */
public final class AFD {

    private final List<ConjuntoCaracteres> clases;
    private final int[] cortes;              // inicio de cada intervalo del alfabeto, ordenados
    private final int[] claseDeIntervalo;    // clase de cada intervalo (-1 si ningún símbolo lo usa)
    private final int[][] transiciones;      // [estado][clase] → estado o -1
    private final int[] aceptacion;          // regla aceptada por el estado o -1
    private final List<List<Integer>> origen; // subconjunto del AFND (o grupo de estados del AFD)

    private AFD(List<ConjuntoCaracteres> clases, int[] cortes, int[] claseDeIntervalo,
                int[][] transiciones, int[] aceptacion, List<List<Integer>> origen) {
        this.clases = clases;
        this.cortes = cortes;
        this.claseDeIntervalo = claseDeIntervalo;
        this.transiciones = transiciones;
        this.aceptacion = aceptacion;
        this.origen = origen;
    }

    // ------------------------------------------------------------------ construcción por subconjuntos

    /**
     * Algoritmo de construcción de subconjuntos:
     * <pre>
     *   D0 = cerradura-ε({q0})
     *   para cada estado T sin marcar y cada clase a:
     *       U = cerradura-ε(mover(T, a))
     *       si U no existe, se agrega como estado nuevo
     *       δ(T, a) = U
     * </pre>
     * Un estado del AFD es final si contiene algún estado final del AFND; si contiene
     * varios, gana la regla con menor número (mayor prioridad).
     */
    public static AFD porSubconjuntos(AFND n) {
        Particion p = particionar(n.simbolos());
        int numClases = p.clases.size();

        Map<BitSet, Integer> indice = new LinkedHashMap<>();
        List<BitSet> estados = new ArrayList<>();
        List<int[]> filas = new ArrayList<>();
        Deque<Integer> pendientes = new ArrayDeque<>();

        BitSet inicio = new BitSet();
        inicio.set(n.inicial());
        inicio = n.cerraduraEpsilon(inicio);
        indice.put(inicio, 0);
        estados.add(inicio);
        pendientes.add(0);

        while (!pendientes.isEmpty()) {
            int t = pendientes.poll();
            int[] fila = new int[numClases];
            for (int a = 0; a < numClases; a++) {
                BitSet u = n.cerraduraEpsilon(n.mover(estados.get(t), p.clases.get(a).primero()));
                if (u.isEmpty()) {
                    fila[a] = -1;
                    continue;
                }
                Integer destino = indice.get(u);
                if (destino == null) {
                    destino = estados.size();
                    indice.put(u, destino);
                    estados.add(u);
                    pendientes.add(destino);
                }
                fila[a] = destino;
            }
            while (filas.size() <= t) filas.add(null);
            filas.set(t, fila);
        }

        int[][] trans = filas.toArray(new int[0][]);
        int[] acepta = new int[estados.size()];
        List<List<Integer>> origen = new ArrayList<>();
        for (int i = 0; i < estados.size(); i++) {
            int mejor = -1;
            List<Integer> miembros = new ArrayList<>();
            for (int e = estados.get(i).nextSetBit(0); e >= 0; e = estados.get(i).nextSetBit(e + 1)) {
                miembros.add(e);
                Integer r = n.aceptacion(e);
                if (r != null && (mejor < 0 || r < mejor)) mejor = r;
            }
            acepta[i] = mejor;
            origen.add(miembros);
        }
        return new AFD(p.clases, p.cortes, p.claseDeIntervalo, trans, acepta, origen);
    }

    // ------------------------------------------------------------------ minimización

    /**
     * Minimización por refinamiento de particiones (algoritmo de Moore):
     * <pre>
     *   Π0 = { estados no finales } ∪ { finales de la regla r, para cada r }
     *   repetir:
     *       dos estados siguen juntos solo si están en el mismo grupo y, para cada
     *       clase a, sus transiciones van al mismo grupo
     *   hasta que la partición ya no cambie
     * </pre>
     * Cada grupo final es un estado del AFD mínimo. El grupo del estado inicial queda como 0.
     */
    public AFD minimizar() {
        int n = transiciones.length;
        int[] grupo = new int[n];
        // Partición inicial: por la regla que acepta (-1 = no final)
        Map<Integer, Integer> inicial = new LinkedHashMap<>();
        for (int s = 0; s < n; s++) grupo[s] = inicial.computeIfAbsent(aceptacion[s], k -> inicial.size());
        int numGrupos = inicial.size();

        while (true) {
            Map<List<Integer>, Integer> firmas = new HashMap<>();
            int[] nuevo = new int[n];
            for (int s = 0; s < n; s++) {
                List<Integer> firma = new ArrayList<>(clases.size() + 1);
                firma.add(grupo[s]);
                for (int a = 0; a < clases.size(); a++) {
                    int d = transiciones[s][a];
                    firma.add(d < 0 ? -1 : grupo[d]);
                }
                nuevo[s] = firmas.computeIfAbsent(firma, k -> firmas.size());
            }
            boolean cambio = firmas.size() != numGrupos;
            grupo = nuevo;
            numGrupos = firmas.size();
            if (!cambio) break;
        }

        int[][] trans = new int[numGrupos][];
        int[] acepta = new int[numGrupos];
        List<List<Integer>> miembros = new ArrayList<>();
        for (int g = 0; g < numGrupos; g++) miembros.add(new ArrayList<>());
        for (int s = 0; s < n; s++) {
            int g = grupo[s];
            miembros.get(g).add(s);
            if (trans[g] == null) {
                trans[g] = new int[clases.size()];
                for (int a = 0; a < clases.size(); a++) {
                    int d = transiciones[s][a];
                    trans[g][a] = d < 0 ? -1 : grupo[d];
                }
                acepta[g] = aceptacion[s];
            }
        }
        return new AFD(clases, cortes, claseDeIntervalo, trans, acepta, miembros);
    }

    // ------------------------------------------------------------------ alfabeto como partición

    private record Particion(List<ConjuntoCaracteres> clases, int[] cortes, int[] claseDeIntervalo) { }

    /**
     * Divide los caracteres en clases que se comportan igual en todas las transiciones:
     * dos caracteres van a la misma clase si pertenecen exactamente a los mismos símbolos.
     */
    private static Particion particionar(List<ConjuntoCaracteres> simbolos) {
        TreeSet<Integer> puntos = new TreeSet<>();
        puntos.add(0);
        for (ConjuntoCaracteres s : simbolos) {
            int[] r = s.rangos();
            for (int i = 0; i < r.length; i += 2) {
                puntos.add(r[i]);
                if (r[i + 1] + 1 <= ConjuntoCaracteres.MAX) puntos.add(r[i + 1] + 1);
            }
        }
        int[] cortes = puntos.stream().mapToInt(Integer::intValue).toArray();
        int[] claseDeIntervalo = new int[cortes.length];
        Map<BitSet, Integer> porFirma = new LinkedHashMap<>();
        List<ConjuntoCaracteres> clases = new ArrayList<>();
        for (int i = 0; i < cortes.length; i++) {
            int desde = cortes[i];
            int hasta = i + 1 < cortes.length ? cortes[i + 1] - 1 : ConjuntoCaracteres.MAX;
            BitSet firma = new BitSet();
            for (int k = 0; k < simbolos.size(); k++) if (simbolos.get(k).contiene(desde)) firma.set(k);
            if (firma.isEmpty()) {
                claseDeIntervalo[i] = -1;
                continue;
            }
            Integer c = porFirma.get(firma);
            ConjuntoCaracteres intervalo = ConjuntoCaracteres.rango(desde, hasta);
            if (c == null) {
                c = clases.size();
                porFirma.put(firma, c);
                clases.add(intervalo);
            } else {
                clases.set(c, clases.get(c).union(intervalo));
            }
            claseDeIntervalo[i] = c;
        }
        return new Particion(clases, cortes, claseDeIntervalo);
    }

    // ------------------------------------------------------------------ consultas

    /** Clase del alfabeto a la que pertenece el carácter, o -1 si ningún símbolo lo usa. */
    public int clase(int c) {
        int i = Arrays.binarySearch(cortes, c);
        if (i < 0) i = -i - 2;
        return claseDeIntervalo[i];
    }

    /** δ(estado, c), o -1 si no hay transición. */
    public int mover(int estado, int c) {
        int k = clase(c);
        return k < 0 ? -1 : transiciones[estado][k];
    }

    public int numEstados() { return transiciones.length; }

    public int inicial() { return 0; }

    public List<ConjuntoCaracteres> clases() { return clases; }

    public int transicion(int estado, int clase) { return transiciones[estado][clase]; }

    /** Regla que acepta el estado, o -1 si no es final. */
    public int aceptacion(int estado) { return aceptacion[estado]; }

    /** Estados del AFND (en un AFD por subconjuntos) o del AFD (en uno minimizado) que forman este estado. */
    public List<Integer> origen(int estado) { return origen.get(estado); }

    /** Número total de transiciones definidas. */
    public int numTransiciones() {
        int n = 0;
        for (int[] fila : transiciones) for (int d : fila) if (d >= 0) n++;
        return n;
    }

    /**
     * Acepta la cadena completa? Devuelve la secuencia de estados recorridos;
     * el último es -1 si se atoró.
     */
    public List<Integer> recorrer(String cadena) {
        List<Integer> camino = new ArrayList<>();
        int e = 0;
        camino.add(e);
        for (int i = 0; i < cadena.length(); i++) {
            e = mover(e, cadena.charAt(i));
            camino.add(e);
            if (e < 0) break;
        }
        return camino;
    }

    /** Agrupa las transiciones de un estado por destino: destino → clases (para dibujar). */
    public Map<Integer, List<ConjuntoCaracteres>> transicionesPorDestino(int estado) {
        Map<Integer, List<ConjuntoCaracteres>> r = new LinkedHashMap<>();
        for (int a = 0; a < clases.size(); a++) {
            int d = transiciones[estado][a];
            if (d >= 0) r.computeIfAbsent(d, k -> new ArrayList<>()).add(clases.get(a));
        }
        return r;
    }

    /** Une varias clases en un solo conjunto (para mostrar una etiqueta corta). */
    public static ConjuntoCaracteres unir(List<ConjuntoCaracteres> lista) {
        ConjuntoCaracteres r = ConjuntoCaracteres.VACIO;
        for (ConjuntoCaracteres c : lista) r = r.union(c);
        return r;
    }

    /** Diagrama del autómata en sintaxis Mermaid (para la documentación). */
    public String aMermaid(java.util.function.IntFunction<String> nombreRegla) {
        StringBuilder sb = new StringBuilder("flowchart LR\n");
        sb.append("    ini([inicio]) --> q0\n");
        for (int s = 0; s < numEstados(); s++) {
            String forma = aceptacion[s] >= 0 ? "(((q" + s + ")))" : "((q" + s + "))";
            sb.append("    q").append(s).append(forma).append('\n');
        }
        for (int s = 0; s < numEstados(); s++) {
            for (Map.Entry<Integer, List<ConjuntoCaracteres>> e : transicionesPorDestino(s).entrySet()) {
                sb.append("    q").append(s).append(" -->|\"").append(escaparMermaid(unir(e.getValue()).toString()))
                  .append("\"| q").append(e.getKey()).append('\n');
            }
        }
        return sb.toString();
    }

    private static String escaparMermaid(String s) {
        return s.replace("#", "#35;").replace("\"", "#quot;").replace("|", "#124;")
                .replace("<", "#lt;").replace(">", "#gt;");
    }
}
