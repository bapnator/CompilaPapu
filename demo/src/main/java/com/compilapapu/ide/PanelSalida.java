package com.compilapapu.ide;

import com.compilapapu.ast.Programa;
import com.compilapapu.gramatica.AnalizadorPredictivo;
import com.compilapapu.gramatica.Gramatica;
import com.compilapapu.errores.ErrorCompilacion;
import com.compilapapu.lexico.Token;

import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.BiConsumer;

/**
 * Panel inferior con los resultados de cada fase:
 * Tokens (léxico), Árbol de derivación y Árbol abstracto (sintáctico), Errores y Consola.
 */
public class PanelSalida extends JTabbedPane {

    private static final Color COLOR_ERROR = new Color(0xC62828);
    private static final Color COLOR_ADVERTENCIA = new Color(0xB26A00);

    private final DefaultTableModel modeloTokens =
            modeloNoEditable("#", "Lexema", "Token", "Código", "Categoría", "Línea", "Columna");
    private final DefaultTableModel modeloErrores =
            modeloNoEditable("Tipo", "Fase", "Línea", "Columna", "Descripción");

    private final JTable tablaErrores = new JTable(modeloErrores);
    private final VistaArbol vistaDerivacion = new VistaArbol(
            "Árbol de derivación (árbol sintáctico concreto): muestra cómo la gramática BNF genera el programa. "
            + "La raíz es el símbolo inicial (programa), cada nodo interno es un no terminal con los hijos de la "
            + "producción que se aplicó (el número entre paréntesis, ver Herramientas → Gramáticas), y las hojas son "
            + "los tokens y las ε. Lo construye el analizador predictivo por tabla LL(1) con la misma gramática.",
            true, ArbolGrafico.Tipo.NO_TERMINAL, ArbolGrafico.Tipo.TERMINAL, ArbolGrafico.Tipo.EPSILON, ArbolGrafico.Tipo.ERROR);
    private final VistaArbol vistaAST = new VistaArbol(
            "Árbol de sintaxis abstracta (AST): la versión resumida que arma el analizador sintáctico para las "
            + "siguientes fases. Quita lo que solo sirve para la gramática (no terminales auxiliares, ε, '=', llaves, "
            + "paréntesis) y deja la estructura: sentencias, operaciones con sus operandos y elementos musicales.",
            false, ArbolGrafico.Tipo.PROGRAMA, ArbolGrafico.Tipo.SENTENCIA, ArbolGrafico.Tipo.EXPRESION,
            ArbolGrafico.Tipo.VALOR, ArbolGrafico.Tipo.MUSICA);
    private final JTextArea consola = new JTextArea();

    private final JScrollPane panelTokens;
    private final JScrollPane panelErrores;
    private final JScrollPane panelConsola;

    /** Se llama con (línea, columna) cuando el usuario hace doble clic en un error o nodo del árbol. */
    private BiConsumer<Integer, Integer> irA = (l, c) -> { };

    public PanelSalida() {
        JTable tablaTokens = new JTable(modeloTokens);
        anchoMaximo(tablaTokens, 0, 50);
        anchoMaximo(tablaTokens, 3, 70);
        anchoMaximo(tablaTokens, 5, 70);
        anchoMaximo(tablaTokens, 6, 70);

        tablaErrores.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        anchoMaximo(tablaErrores, 0, 100);
        anchoMaximo(tablaErrores, 1, 90);
        anchoMaximo(tablaErrores, 2, 60);
        anchoMaximo(tablaErrores, 3, 70);
        // Toda la fila en rojo (error) o amarillo oscuro (advertencia).
        DefaultTableCellRenderer pintarFila = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object valor, boolean sel, boolean foco, int f, int c) {
                super.getTableCellRendererComponent(t, valor, sel, foco, f, c);
                if (!sel) setForeground("Error".equals(t.getValueAt(f, 0)) ? COLOR_ERROR : COLOR_ADVERTENCIA);
                setFont(getFont().deriveFont(c == 0 ? Font.BOLD : Font.PLAIN));
                return this;
            }
        };
        for (int i = 0; i < tablaErrores.getColumnCount(); i++) {
            tablaErrores.getColumnModel().getColumn(i).setCellRenderer(pintarFila);
        }
        tablaErrores.setToolTipText("Doble clic para ir al error");
        tablaErrores.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int fila = tablaErrores.getSelectedRow();
                if (e.getClickCount() == 2 && fila >= 0) {
                    irA.accept((Integer) modeloErrores.getValueAt(fila, 2), (Integer) modeloErrores.getValueAt(fila, 3));
                }
            }
        });

        consola.setEditable(false);
        consola.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));

        panelTokens = new JScrollPane(tablaTokens);
        panelErrores = new JScrollPane(tablaErrores);
        panelConsola = new JScrollPane(consola);

        addTab("Tokens", panelTokens);
        addTab("Árbol de derivación", vistaDerivacion);
        addTab("Árbol abstracto (AST)", vistaAST);
        addTab("Errores", panelErrores);
        addTab("Consola", panelConsola);
        setSelectedComponent(panelConsola);
    }

    private static DefaultTableModel modeloNoEditable(String... columnas) {
        return new DefaultTableModel(columnas, 0) {
            @Override public boolean isCellEditable(int fila, int columna) { return false; }
        };
    }

    private static void anchoMaximo(JTable tabla, int columna, int ancho) {
        tabla.getColumnModel().getColumn(columna).setMaxWidth(ancho);
    }

    public void setIrA(BiConsumer<Integer, Integer> accion) {
        this.irA = accion;
        vistaDerivacion.setIrA(accion);
        vistaAST.setIrA(accion);
    }

    public void limpiar() {
        modeloTokens.setRowCount(0);
        modeloErrores.setRowCount(0);
        vistaDerivacion.limpiar("(compila para ver el árbol)");
        vistaAST.limpiar("(compila para ver el árbol)");
        consola.setText("");
        actualizarTituloErrores();
    }

    public void agregarToken(Token t) {
        modeloTokens.addRow(new Object[]{modeloTokens.getRowCount() + 1, t.lexema(), t.tipo().name(),
                t.tipo().codigo(), t.tipo().categoria(), t.linea(), t.columna()});
    }

    public void agregarError(ErrorCompilacion e) {
        modeloErrores.addRow(new Object[]{e.advertencia() ? "Advertencia" : "Error", e.fase(), e.linea(), e.columna(), e.mensaje()});
        actualizarTituloErrores();
    }

    /** Árbol de sintaxis abstracta que armó el analizador sintáctico. */
    public void mostrarArbol(Programa programa, boolean conErrores) {
        vistaAST.mostrar(ConvertirArbol.ast(programa), conErrores
                ? "Hay errores sintácticos: el árbol solo tiene las partes que se pudieron reconocer." : null);
    }

    /** Árbol de derivación del analizador predictivo por tabla. */
    public void mostrarDerivacion(AnalizadorPredictivo.Resultado r, Gramatica g) {
        vistaDerivacion.mostrar(ConvertirArbol.derivacion(r, g), r.aceptado() ? null
                : "Hay errores sintácticos: en rojo están los no terminales donde la tabla no tenía producción "
                  + "y los tokens que faltaban; el analizador se recuperó ahí y siguió.");
    }

    public void log(String mensaje) {
        consola.append(mensaje + System.lineSeparator());
        consola.setCaretPosition(consola.getDocument().getLength());
    }

    public void mostrarTokens() { setSelectedComponent(panelTokens); }
    public void mostrarArbol() { setSelectedComponent(vistaDerivacion); }
    public void mostrarErrores() { setSelectedComponent(panelErrores); }
    public void mostrarConsola() { setSelectedComponent(panelConsola); }

    private void actualizarTituloErrores() {
        int n = modeloErrores.getRowCount();
        setTitleAt(indexOfComponent(panelErrores), n == 0 ? "Errores" : "Errores (" + n + ")");
    }
}
