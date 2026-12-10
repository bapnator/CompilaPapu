package com.compilapapu.ide;

import com.compilapapu.ast.Nodo;
import com.compilapapu.errores.ErrorCompilacion;
import com.compilapapu.lexico.Token;
import com.compilapapu.semantico.Simbolo;

import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTree;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.BiConsumer;

/**
 * Panel inferior con los resultados de cada fase:
 * Tokens (léxico), Árbol sintáctico, Tabla de símbolos (semántico), Errores y Consola.
 */
public class PanelSalida extends JTabbedPane {

    private static final Color COLOR_ERROR = new Color(0xC62828);
    private static final Color COLOR_ADVERTENCIA = new Color(0xB26A00);

    private final DefaultTableModel modeloTokens =
            modeloNoEditable("#", "Lexema", "Token", "Código", "Categoría", "Línea", "Columna");
    private final DefaultTableModel modeloSimbolos =
            modeloNoEditable("Nombre", "Categoría", "Tipo", "Ámbito", "Línea", "Valor / detalle", "Usado");
    private final DefaultTableModel modeloErrores =
            modeloNoEditable("Tipo", "Fase", "Línea", "Columna", "Descripción");

    private final JTable tablaErrores = new JTable(modeloErrores);
    private final JTree arbol = new JTree(new DefaultMutableTreeNode("(ejecuta el análisis sintáctico)"));
    private final JTextArea consola = new JTextArea();

    private final JScrollPane panelTokens;
    private final JScrollPane panelArbol;
    private final JScrollPane panelSimbolos;
    private final JScrollPane panelErrores;
    private final JScrollPane panelConsola;

    /** Se llama con (línea, columna) cuando el usuario hace doble clic en un error o nodo del árbol. */
    private BiConsumer<Integer, Integer> irA = (l, c) -> { };

    /** Envoltorio para mostrar un nodo del AST en el JTree con su posición. */
    private record ElementoArbol(Nodo nodo) {
        @Override
        public String toString() {
            return nodo.linea() > 0 ? nodo.etiqueta() + "   [" + nodo.linea() + ":" + nodo.columna() + "]" : nodo.etiqueta();
        }
    }

    public PanelSalida() {
        JTable tablaTokens = new JTable(modeloTokens);
        anchoMaximo(tablaTokens, 0, 50);
        anchoMaximo(tablaTokens, 3, 70);
        anchoMaximo(tablaTokens, 5, 70);
        anchoMaximo(tablaTokens, 6, 70);

        JTable tablaSimbolos = new JTable(modeloSimbolos);
        anchoMaximo(tablaSimbolos, 4, 60);
        anchoMaximo(tablaSimbolos, 6, 60);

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

        arbol.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() != 2) return;
                TreePath ruta = arbol.getPathForLocation(e.getX(), e.getY());
                if (ruta == null) return;
                Object dato = ((DefaultMutableTreeNode) ruta.getLastPathComponent()).getUserObject();
                if (dato instanceof ElementoArbol el && el.nodo().linea() > 0) {
                    irA.accept(el.nodo().linea(), el.nodo().columna());
                }
            }
        });

        consola.setEditable(false);
        consola.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));

        panelTokens = new JScrollPane(tablaTokens);
        panelArbol = new JScrollPane(arbol);
        panelSimbolos = new JScrollPane(tablaSimbolos);
        panelErrores = new JScrollPane(tablaErrores);
        panelConsola = new JScrollPane(consola);

        addTab("Tokens", panelTokens);
        addTab("Árbol sintáctico", panelArbol);
        addTab("Tabla de símbolos", panelSimbolos);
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
    }

    public void limpiar() {
        modeloTokens.setRowCount(0);
        modeloSimbolos.setRowCount(0);
        modeloErrores.setRowCount(0);
        arbol.setModel(new DefaultTreeModel(new DefaultMutableTreeNode("(ejecuta el análisis sintáctico)")));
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

    public void agregarSimbolo(Simbolo s) {
        String categoria = switch (s.getCategoria()) {
            case VARIABLE -> "variable";
            case PISTA -> "pista";
            case FUNCION -> "función";
        };
        String tipo = s.getCategoria() == Simbolo.Categoria.FUNCION ? "predefinida"
                : s.getTipo() == null ? "-" : s.getTipo().toString();
        Object linea = s.getLinea() > 0 ? s.getLinea() : "-";
        String usado = s.getCategoria() == Simbolo.Categoria.VARIABLE ? (s.isUsado() ? "sí" : "no") : "-";
        modeloSimbolos.addRow(new Object[]{s.getNombre(), categoria, tipo, s.getAmbito(), linea, s.descripcionValor(), usado});
    }

    public void mostrarArbol(Nodo raiz) {
        DefaultMutableTreeNode nodoRaiz = construirNodo(raiz);
        arbol.setModel(new DefaultTreeModel(nodoRaiz));
        for (int i = 0; i < arbol.getRowCount() && i < 400; i++) arbol.expandRow(i);
    }

    private DefaultMutableTreeNode construirNodo(Nodo nodo) {
        DefaultMutableTreeNode n = new DefaultMutableTreeNode(new ElementoArbol(nodo));
        for (Nodo hijo : nodo.hijos()) n.add(construirNodo(hijo));
        return n;
    }

    public void log(String mensaje) {
        consola.append(mensaje + System.lineSeparator());
        consola.setCaretPosition(consola.getDocument().getLength());
    }

    public void mostrarTokens() { setSelectedComponent(panelTokens); }
    public void mostrarArbol() { setSelectedComponent(panelArbol); }
    public void mostrarSimbolos() { setSelectedComponent(panelSimbolos); }
    public void mostrarErrores() { setSelectedComponent(panelErrores); }
    public void mostrarConsola() { setSelectedComponent(panelConsola); }

    private void actualizarTituloErrores() {
        int n = modeloErrores.getRowCount();
        setTitleAt(indexOfComponent(panelErrores), n == 0 ? "Errores" : "Errores (" + n + ")");
    }
}
