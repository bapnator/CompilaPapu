package com.compilapapu.ide;

import com.compilapapu.errores.ErrorCompilacion;
import com.compilapapu.generador.AFD;
import com.compilapapu.generador.AFND;
import com.compilapapu.generador.AnalizadorGenerado;
import com.compilapapu.generador.EspecificacionRitmo;
import com.compilapapu.generador.GeneradorLexico;
import com.compilapapu.generador.Regla;
import com.compilapapu.lexico.AnalizadorLexico;
import com.compilapapu.lexico.Token;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Ventana del generador de analizadores léxicos.
 *
 * A partir de una expresión regular (o de la especificación completa del lenguaje)
 * muestra paso por paso lo que hace el generador:
 * AFND de Thompson → AFD por subconjuntos → AFD mínimo, su diagrama, y permite
 * probar cadenas.
 */
public class VentanaAutomatas extends JFrame {

    private static final String LENGUAJE = "Lenguaje .ritmo completo (todas las reglas)";
    private static final String PROPIA = "Expresión regular propia...";

    private final List<Regla> reglasRitmo = EspecificacionRitmo.reglas();
    private final JComboBox<String> origen = new JComboBox<>();
    private final JTextField campoER = new JTextField(36);
    private final JLabel resumen = new JLabel(" ");

    private final DefaultTableModel modeloReglas = modelo("#", "Regla", "Expresión regular", "Acción", "Contexto");
    private final JTable tablaAFND = tabla();
    private final JTable tablaAFD = tabla();
    private final JTable tablaMinimo = tabla();
    private final DiagramaAFD diagrama = new DiagramaAFD();
    private final JTextField campoPrueba = new JTextField(30);
    private final JTextArea resultadoPrueba = new JTextArea();

    private GeneradorLexico.Resultado actual;
    private boolean esLenguaje;

    public VentanaAutomatas(JFrame padre) {
        super("Generador de analizadores léxicos — ER → AFND → AFD → AFD mínimo");
        setSize(1150, 720);
        setLocationRelativeTo(padre);

        origen.addItem(LENGUAJE);
        for (int i = 0; i < reglasRitmo.size(); i++) {
            Regla r = reglasRitmo.get(i);
            origen.addItem((i + 1) + ". " + r.nombre() + "   " + r.er());
        }
        origen.addItem(PROPIA);
        origen.addActionListener(e -> alCambiarOrigen());
        campoER.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        campoER.addActionListener(e -> generar());

        JButton generar = new JButton("Generar");
        generar.addActionListener(e -> generar());

        JPanel fila1 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        fila1.add(new JLabel("Origen:"));
        fila1.add(origen);
        JPanel fila2 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        fila2.add(new JLabel("Expresión regular:"));
        fila2.add(campoER);
        fila2.add(generar);
        fila2.add(new JLabel("  (sintaxis: | * + ? ( ) [a-z] [^...] \\n \\t . )"));
        JPanel arriba = new JPanel(new GridLayout(3, 1));
        arriba.add(fila1);
        arriba.add(fila2);
        resumen.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
        resumen.setFont(resumen.getFont().deriveFont(Font.BOLD));
        arriba.add(resumen);

        JTabbedPane pestanas = new JTabbedPane();
        pestanas.addTab("1. Especificación", new JScrollPane(new JTable(modeloReglas)));
        pestanas.addTab("2. AFND (Thompson)", new JScrollPane(tablaAFND));
        pestanas.addTab("3. AFD (subconjuntos)", new JScrollPane(tablaAFD));
        pestanas.addTab("4. AFD mínimo", new JScrollPane(tablaMinimo));
        pestanas.addTab("5. Diagrama", new JScrollPane(diagrama));
        pestanas.addTab("6. Probar cadena", panelPrueba());

        add(arriba, BorderLayout.NORTH);
        add(pestanas, BorderLayout.CENTER);

        // Por defecto se muestra DURACION, que es corta y se minimiza (buen ejemplo para clase)
        for (int i = 0; i < reglasRitmo.size(); i++) {
            if ("DURACION".equals(reglasRitmo.get(i).nombre())) origen.setSelectedIndex(i + 1);
        }
    }

    private JPanel panelPrueba() {
        JButton probar = new JButton("Probar");
        probar.addActionListener(e -> probar());
        campoPrueba.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        campoPrueba.addActionListener(e -> probar());
        JPanel fila = new JPanel(new FlowLayout(FlowLayout.LEFT));
        fila.add(new JLabel("Cadena:"));
        fila.add(campoPrueba);
        fila.add(probar);
        resultadoPrueba.setEditable(false);
        resultadoPrueba.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        JPanel p = new JPanel(new BorderLayout());
        p.add(fila, BorderLayout.NORTH);
        p.add(new JScrollPane(resultadoPrueba), BorderLayout.CENTER);
        return p;
    }

    private void alCambiarOrigen() {
        int i = origen.getSelectedIndex();
        String item = (String) origen.getSelectedItem();
        if (LENGUAJE.equals(item)) {
            campoER.setText("(" + reglasRitmo.size() + " reglas)");
            campoER.setEditable(false);
        } else if (PROPIA.equals(item)) {
            campoER.setEditable(true);
            campoER.setText("(a|b)*abb");
            campoER.requestFocusInWindow();
            campoER.selectAll();
        } else {
            campoER.setText(reglasRitmo.get(i - 1).er());
            campoER.setEditable(false);
        }
        generar();
    }

    // ------------------------------------------------------------------ generar

    private void generar() {
        String item = (String) origen.getSelectedItem();
        List<Regla> reglas;
        esLenguaje = LENGUAJE.equals(item);
        if (esLenguaje) {
            reglas = reglasRitmo;
        } else if (PROPIA.equals(item)) {
            reglas = List.of(Regla.de("ER", campoER.getText()));
        } else {
            reglas = List.of(reglasRitmo.get(origen.getSelectedIndex() - 1));
        }
        try {
            actual = esLenguaje ? EspecificacionRitmo.analizador().automatas() : GeneradorLexico.construir(reglas);
        } catch (IllegalArgumentException ex) {
            resumen.setText("Error en la expresión regular: " + ex.getMessage());
            resumen.setForeground(new java.awt.Color(0xC62828));
            return;
        }
        resumen.setForeground(new java.awt.Color(0x1B5E20));
        resumen.setText("AFND: " + actual.afnd().numEstados() + " estados   →   AFD: " + actual.afd().numEstados()
                + " estados   →   AFD mínimo: " + actual.minimo().numEstados() + " estados   ·   Alfabeto: "
                + actual.minimo().clases().size() + " clases de caracteres");

        llenarReglas();
        llenarAFND();
        llenarAFD(tablaAFD, actual.afd(), "D", "Estados del AFND");
        llenarAFD(tablaMinimo, actual.minimo(), "q", "Estados del AFD que agrupa");
        diagrama.mostrar(actual.minimo());
        resultadoPrueba.setText("");
    }

    private void llenarReglas() {
        modeloReglas.setRowCount(0);
        List<Regla> rs = actual.reglas();
        for (int i = 0; i < rs.size(); i++) {
            Regla r = rs.get(i);
            modeloReglas.addRow(new Object[]{i + 1, r.nombre(), r.er(), r.accion(),
                    r.noSeguidoDe() == null ? "" : "no seguida de " + r.noSeguidoDe()});
        }
    }

    private void llenarAFND() {
        AFND n = actual.afnd();
        DefaultTableModel m = modelo("Estado", "Transiciones", "Final");
        for (int e = 0; e < n.numEstados(); e++) {
            String trans = n.transiciones(e).stream()
                    .map(t -> (t.esEpsilon() ? "ε" : t.simbolo().toString()) + " → " + t.destino())
                    .collect(Collectors.joining(",   "));
            Integer r = n.aceptacion(e);
            m.addRow(new Object[]{e == 0 ? "→ " + e : String.valueOf(e), trans, r == null ? "" : nombreRegla(r)});
        }
        tablaAFND.setModel(m);
        ancho(tablaAFND, 0, 70);
        ancho(tablaAFND, 1, 700);
        ancho(tablaAFND, 2, 160);
    }

    private void llenarAFD(JTable tabla, AFD afd, String prefijo, String columnaOrigen) {
        List<String> columnas = new ArrayList<>();
        columnas.add("Estado");
        columnas.add(columnaOrigen);
        for (var c : afd.clases()) columnas.add(c.toString());
        columnas.add("Acepta");
        DefaultTableModel m = modelo(columnas.toArray(new String[0]));
        String prefijoOrigen = prefijo.equals("q") ? "D" : "";
        for (int s = 0; s < afd.numEstados(); s++) {
            Object[] fila = new Object[columnas.size()];
            fila[0] = (s == 0 ? "→ " : "") + prefijo + s;
            fila[1] = afd.origen(s).stream().map(o -> prefijoOrigen + o).collect(Collectors.joining(", ", "{", "}"));
            for (int a = 0; a < afd.clases().size(); a++) {
                int d = afd.transicion(s, a);
                fila[2 + a] = d < 0 ? "" : prefijo + d;
            }
            int r = afd.aceptacion(s);
            fila[columnas.size() - 1] = r < 0 ? "" : nombreRegla(r);
            m.addRow(fila);
        }
        tabla.setModel(m);
        ancho(tabla, 0, 60);
        ancho(tabla, 1, prefijo.equals("q") ? 160 : 260);
        for (int a = 0; a < afd.clases().size(); a++) ancho(tabla, 2 + a, 62);
        ancho(tabla, columnas.size() - 1, 150);
    }

    private String nombreRegla(int r) {
        if (!esLenguaje && actual.reglas().size() == 1) return "sí (" + actual.reglas().get(0).nombre() + ")";
        return (r + 1) + ". " + actual.reglas().get(r).nombre();
    }

    // ------------------------------------------------------------------ probar

    private void probar() {
        if (actual == null) return;
        String cadena = campoPrueba.getText();
        StringBuilder sb = new StringBuilder();
        if (esLenguaje) {
            AnalizadorGenerado.Salida s = EspecificacionRitmo.analizador().analizar(cadena);
            sb.append("Tokens que produce el analizador GENERADO:\n");
            for (Token t : s.tokens()) {
                sb.append(String.format("  %-14s '%s'   [%d:%d]%n", t.tipo(), t.lexema(), t.linea(), t.columna()));
            }
            for (ErrorCompilacion e : s.errores()) sb.append("  ").append(e).append('\n');
            AnalizadorLexico mano = new AnalizadorLexico(cadena).analizar();
            boolean iguales = mano.getTokens().equals(s.tokens()) && mano.getErrores().equals(s.errores());
            sb.append('\n').append(iguales
                    ? "✓ El analizador escrito a mano produce exactamente los mismos tokens y errores."
                    : "✗ El analizador escrito a mano produce un resultado distinto.");
        } else {
            AFD afd = actual.minimo();
            List<Integer> camino = afd.recorrer(cadena);
            sb.append("Recorrido en el AFD mínimo:\n  q0");
            for (int i = 1; i < camino.size(); i++) {
                int e = camino.get(i);
                sb.append("  --'").append(com.compilapapu.generador.ConjuntoCaracteres.mostrar(cadena.charAt(i - 1)))
                  .append("'-->  ").append(e < 0 ? "✗ (no hay transición)" : "q" + e);
            }
            int ultimo = camino.get(camino.size() - 1);
            sb.append("\n\n");
            if (ultimo < 0) {
                sb.append("RECHAZADA: desde q").append(camino.get(camino.size() - 2)).append(" no hay transición con '")
                  .append(com.compilapapu.generador.ConjuntoCaracteres.mostrar(cadena.charAt(camino.size() - 2))).append("'.");
            } else if (afd.aceptacion(ultimo) >= 0) {
                sb.append("ACEPTADA: termina en q").append(ultimo).append(", que es un estado final.");
            } else {
                sb.append("RECHAZADA: termina en q").append(ultimo).append(", que no es un estado final.");
            }
        }
        resultadoPrueba.setText(sb.toString());
    }

    // ------------------------------------------------------------------ utilidades

    private static DefaultTableModel modelo(String... columnas) {
        return new DefaultTableModel(columnas, 0) {
            @Override public boolean isCellEditable(int f, int c) { return false; }
        };
    }

    private static JTable tabla() {
        JTable t = new JTable();
        t.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        t.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        t.getTableHeader().setReorderingAllowed(false);
        return t;
    }

    private static void ancho(JTable t, int columna, int ancho) {
        t.getColumnModel().getColumn(columna).setPreferredWidth(ancho);
    }
}
