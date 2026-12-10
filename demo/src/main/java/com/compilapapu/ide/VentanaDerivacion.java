package com.compilapapu.ide;

import com.compilapapu.errores.ErrorCompilacion;
import com.compilapapu.gramatica.AnalisisLL1;
import com.compilapapu.gramatica.AnalizadorPredictivo;
import com.compilapapu.gramatica.GramaticaRitmo;
import com.compilapapu.lexico.AnalizadorLexico;
import com.compilapapu.sintactico.AnalizadorSintactico;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTree;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.util.function.Supplier;

/**
 * Análisis sintáctico con la matriz predictiva LL(1) y una pila explícita:
 * muestra la traza (pila | entrada | acción), el árbol de derivación completo
 * y la derivación por la izquierda del programa abierto en el editor.
 */
public class VentanaDerivacion extends JFrame {

    private static final Color COLOR_OK = new Color(0x1B5E20);
    private static final Color COLOR_MAL = new Color(0xC62828);
    private static final int MAX_FILAS_EXPANDIDAS = 600;

    private final Supplier<String> textoDelEditor;
    private final JLabel resumen = new JLabel(" ");
    private final DefaultTableModel modeloTraza = new DefaultTableModel(
            new String[]{"#", "Pila (tope a la izquierda)", "Entrada", "Acción"}, 0) {
        @Override public boolean isCellEditable(int f, int c) { return false; }
    };
    private final JTable tablaTraza = new JTable(modeloTraza);
    private final JTree arbol = new JTree(new DefaultMutableTreeNode("(sin analizar)"));
    private final JTextArea derivacion = new JTextArea();
    private final JTextArea errores = new JTextArea();
    private final AnalizadorPredictivo analizador =
            new AnalizadorPredictivo(new AnalisisLL1(GramaticaRitmo.gramatica()));
    private boolean[] filasConError = new boolean[0];

    public VentanaDerivacion(JFrame padre, Supplier<String> textoDelEditor) {
        super("Análisis sintáctico por tabla LL(1): traza y árbol de derivación");
        this.textoDelEditor = textoDelEditor;
        setSize(1200, 740);
        setLocationRelativeTo(padre);

        JButton analizar = new JButton("Analizar el archivo abierto");
        analizar.addActionListener(e -> analizar());
        JPanel arriba = new JPanel(new BorderLayout());
        arriba.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        arriba.add(analizar, BorderLayout.WEST);
        resumen.setFont(resumen.getFont().deriveFont(Font.BOLD));
        resumen.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));
        arriba.add(resumen, BorderLayout.CENTER);

        Font mono = new Font(Font.MONOSPACED, Font.PLAIN, 12);
        tablaTraza.setFont(mono);
        tablaTraza.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        tablaTraza.getColumnModel().getColumn(0).setPreferredWidth(55);
        tablaTraza.getColumnModel().getColumn(1).setPreferredWidth(430);
        tablaTraza.getColumnModel().getColumn(2).setPreferredWidth(330);
        tablaTraza.getColumnModel().getColumn(3).setPreferredWidth(620);
        tablaTraza.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foco, int f, int c) {
                super.getTableCellRendererComponent(t, v, sel, foco, f, c);
                if (!sel) setForeground(f < filasConError.length && filasConError[f] ? COLOR_MAL : Color.BLACK);
                return this;
            }
        });
        arbol.setFont(mono);
        derivacion.setFont(mono);
        derivacion.setEditable(false);
        errores.setFont(mono);
        errores.setEditable(false);

        JTabbedPane pestanas = new JTabbedPane();
        pestanas.addTab("Traza: pila | entrada | acción", new JScrollPane(tablaTraza));
        pestanas.addTab("Árbol de derivación", new JScrollPane(arbol));
        pestanas.addTab("Derivación por la izquierda", new JScrollPane(derivacion));
        pestanas.addTab("Errores y comparación", new JScrollPane(errores));

        add(arriba, BorderLayout.NORTH);
        add(pestanas, BorderLayout.CENTER);
        analizar();
    }

    private void analizar() {
        String texto = textoDelEditor.get();
        AnalizadorLexico lexico = new AnalizadorLexico(texto).analizar();
        AnalizadorPredictivo.Resultado r = analizador.analizar(lexico.getTokens(), lexico.getErrores());

        // ---- traza
        modeloTraza.setRowCount(0);
        filasConError = new boolean[r.pasos().size()];
        for (AnalizadorPredictivo.Paso p : r.pasos()) {
            modeloTraza.addRow(new Object[]{p.numero(), p.pila(), p.entrada(), p.accion()});
            filasConError[p.numero() - 1] = p.error();
        }

        // ---- árbol de derivación
        arbol.setModel(new DefaultTreeModel(nodo(r.raiz())));
        for (int i = 0; i < arbol.getRowCount() && i < MAX_FILAS_EXPANDIDAS; i++) arbol.expandRow(i);

        // ---- derivación por la izquierda
        StringBuilder d = new StringBuilder();
        d.append("Cada línea es una forma sentencial; (n) es la producción que se aplicó.\n");
        d.append("Los terminales ya reconocidos se abrevian con … cuando son muchos.\n\n");
        d.append("    ").append(r.derivacion().get(0)).append('\n');
        for (int i = 1; i < r.derivacion().size(); i++) d.append(r.derivacion().get(i)).append('\n');
        if (r.totalFormas() > r.derivacion().size()) {
            d.append("\n… (se muestran ").append(r.derivacion().size()).append(" de ").append(r.totalFormas())
             .append(" pasos de derivación)\n");
        }
        derivacion.setText(d.toString());
        derivacion.setCaretPosition(0);

        // ---- errores y comparación con el analizador recursivo
        StringBuilder e = new StringBuilder();
        if (!lexico.getErrores().isEmpty()) {
            e.append("Hay ").append(lexico.getErrores().size())
             .append(" error(es) léxico(s); se analizaron solo los tokens válidos.\n");
            if (r.suprimidos() > 0) {
                e.append(r.suprimidos()).append(" error(es) sintáctico(s) no se reportan porque son consecuencia de un error\n")
                 .append("léxico (en la traza sí aparecen, en rojo, como pasos de recuperación).\n");
            }
            e.append('\n');
        }
        if (r.errores().isEmpty()) e.append("Sin errores sintácticos.\n");
        for (ErrorCompilacion err : r.errores()) e.append(err).append('\n');
        AnalizadorSintactico recursivo = new AnalizadorSintactico(lexico.getTokens(), lexico.getErrores());
        recursivo.analizar();
        boolean recursivoAcepta = recursivo.getErrores().isEmpty();
        e.append("\nComparación con el analizador descendente recursivo (Compilar, F5):\n  ")
         .append("por tabla: ").append(r.aceptado() ? "ACEPTA" : "RECHAZA")
         .append("   ·   recursivo: ").append(recursivoAcepta ? "ACEPTA" : "RECHAZA")
         .append(r.aceptado() == recursivoAcepta ? "   ✓ coinciden" : "   (difieren)").append('\n');
        if (r.aceptado() != recursivoAcepta) {
            e.append("  El analizador recursivo hace algunas verificaciones extra que no son de la gramática,\n")
             .append("  por ejemplo que una nota (5, 5#) solo se use dentro de una frase { ... } o una pista.\n");
        }
        errores.setText(e.toString());
        errores.setCaretPosition(0);

        resumen.setForeground(r.aceptado() ? COLOR_OK : COLOR_MAL);
        resumen.setText((r.aceptado() ? "✓ Programa aceptado" : "✗ " + r.errores().size() + " error(es) sintáctico(s)")
                + "   ·   " + r.pasos().size() + " pasos   ·   " + r.totalFormas() + " formas sentenciales");
    }

    private static DefaultMutableTreeNode nodo(AnalizadorPredictivo.Nodo n) {
        DefaultMutableTreeNode r = new DefaultMutableTreeNode(n);
        for (AnalizadorPredictivo.Nodo h : n.hijos()) r.add(nodo(h));
        return r;
    }
}
