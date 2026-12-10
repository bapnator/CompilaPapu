package com.compilapapu.ide;

import com.compilapapu.gramatica.AnalisisLL1;
import com.compilapapu.gramatica.Gramatica;
import com.compilapapu.gramatica.GramaticaRitmo;

import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Muestra la gramática LL(1) del lenguaje y lo que se calcula de ella:
 * producciones numeradas, conjuntos FIRST y FOLLOW, y la matriz predictiva.
 */
public class VentanaGramatica extends JFrame {

    private static final Color COLOR_CONFLICTO = new Color(0xFFCDD2);
    private static final Color COLOR_CELDA = new Color(0xE8F5E9);

    public VentanaGramatica(JFrame padre) {
        super("Gramática LL(1) del lenguaje .ritmo");
        setSize(1150, 720);
        setLocationRelativeTo(padre);

        Gramatica g = GramaticaRitmo.gramatica();
        AnalisisLL1 ll1 = new AnalisisLL1(g);

        JLabel resumen = new JLabel(String.format(
                "G = (V, T, P, S):  %d no terminales,  %d terminales,  %d producciones,  S = %s.    %s",
                g.noTerminales().size(), g.terminales().size(), g.producciones().size(), g.inicial(),
                ll1.esLL1() ? "✓ Es LL(1): la matriz predictiva no tiene conflictos (" + ll1.celdasOcupadas() + " celdas ocupadas)."
                        : "✗ NO es LL(1): " + ll1.conflictos()));
        resumen.setFont(resumen.getFont().deriveFont(Font.BOLD));
        resumen.setForeground(ll1.esLL1() ? new Color(0x1B5E20) : new Color(0xC62828));
        resumen.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JTabbedPane pestanas = new JTabbedPane();
        pestanas.addTab("Gramática (BNF)", panelBNF(g));
        pestanas.addTab("Producciones numeradas", new JScrollPane(tablaProducciones(g)));
        pestanas.addTab("FIRST y FOLLOW", new JScrollPane(tablaFirstFollow(g, ll1)));
        pestanas.addTab("Matriz predictiva M[A, a]", new JScrollPane(tablaMatriz(g, ll1)));

        add(resumen, BorderLayout.NORTH);
        add(pestanas, BorderLayout.CENTER);
    }

    private static JScrollPane panelBNF(Gramatica g) {
        JTextArea area = new JTextArea(g.comoTexto());
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        return new JScrollPane(area);
    }

    private static JTable tablaProducciones(Gramatica g) {
        DefaultTableModel m = modelo("#", "No terminal", "→", "Cuerpo");
        for (Gramatica.Produccion p : g.producciones()) m.addRow(new Object[]{p.numero(), p.izquierda(), "→", p.cuerpo()});
        JTable t = tabla(m);
        t.getColumnModel().getColumn(0).setMaxWidth(50);
        t.getColumnModel().getColumn(1).setPreferredWidth(160);
        t.getColumnModel().getColumn(2).setMaxWidth(30);
        t.getColumnModel().getColumn(3).setPreferredWidth(700);
        return t;
    }

    private static JTable tablaFirstFollow(Gramatica g, AnalisisLL1 ll1) {
        DefaultTableModel m = modelo("No terminal", "FIRST", "FOLLOW");
        for (String a : g.noTerminales()) {
            m.addRow(new Object[]{a, conjunto(ll1.first(a)), conjunto(ll1.follow(a))});
        }
        JTable t = tabla(m);
        t.getColumnModel().getColumn(0).setPreferredWidth(160);
        t.getColumnModel().getColumn(1).setPreferredWidth(450);
        t.getColumnModel().getColumn(2).setPreferredWidth(520);
        return t;
    }

    private static JTable tablaMatriz(Gramatica g, AnalisisLL1 ll1) {
        List<String> columnas = ll1.columnas();
        String[] encabezado = new String[columnas.size() + 1];
        encabezado[0] = "A \\ a";
        for (int i = 0; i < columnas.size(); i++) encabezado[i + 1] = columnas.get(i);
        DefaultTableModel m = modelo(encabezado);
        for (String a : g.noTerminales()) {
            Object[] fila = new Object[encabezado.length];
            fila[0] = a;
            for (int i = 0; i < columnas.size(); i++) {
                List<Integer> celda = ll1.celda(a, columnas.get(i));
                fila[i + 1] = celda.isEmpty() ? "" : celda.stream().map(String::valueOf).collect(Collectors.joining(","));
            }
            m.addRow(fila);
        }
        JTable t = new JTable(m) {
            @Override
            public String getToolTipText(java.awt.event.MouseEvent e) {
                int f = rowAtPoint(e.getPoint()), c = columnAtPoint(e.getPoint());
                if (f < 0 || c <= 0) return null;
                Object v = getValueAt(f, c);
                if (v == null || v.toString().isEmpty()) return "Error sintáctico: " + getValueAt(f, 0) + " no puede empezar con " + getColumnName(c);
                StringBuilder sb = new StringBuilder("<html>");
                for (String n : v.toString().split(",")) {
                    sb.append(n).append(". ").append(g.producciones().get(Integer.parseInt(n) - 1)).append("<br>");
                }
                return sb.append("</html>").toString();
            }
        };
        t.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        t.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        t.getTableHeader().setReorderingAllowed(false);
        t.getColumnModel().getColumn(0).setPreferredWidth(150);
        for (int i = 1; i < encabezado.length; i++) {
            t.getColumnModel().getColumn(i).setPreferredWidth(Math.max(40, encabezado[i].length() * 8));
        }
        t.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tb, Object v, boolean sel, boolean foco, int f, int c) {
                super.getTableCellRendererComponent(tb, v, sel, foco, f, c);
                setHorizontalAlignment(c == 0 ? LEFT : CENTER);
                if (!sel) {
                    String s = v == null ? "" : v.toString();
                    setBackground(c == 0 || s.isEmpty() ? Color.WHITE : s.contains(",") ? COLOR_CONFLICTO : COLOR_CELDA);
                }
                return this;
            }
        });
        return t;
    }

    private static String conjunto(java.util.Set<String> s) {
        return "{ " + String.join(", ", s) + " }";
    }

    private static DefaultTableModel modelo(String... columnas) {
        return new DefaultTableModel(columnas, 0) {
            @Override public boolean isCellEditable(int f, int c) { return false; }
        };
    }

    private static JTable tabla(DefaultTableModel m) {
        JTable t = new JTable(m);
        t.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        t.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        return t;
    }
}
