package com.compilapapu.ide;

import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.BiConsumer;

/**
 * Panel inferior con las pestañas Tokens, Errores y Consola.
 * Los analizadores (léxico, sintáctico, semántico) escribirán aquí sus resultados.
 */
public class PanelSalida extends JTabbedPane {

    private static final int PESTANA_TOKENS = 0;
    private static final int PESTANA_ERRORES = 1;
    private static final int PESTANA_CONSOLA = 2;

    private final DefaultTableModel modeloTokens =
            modeloNoEditable("#", "Lexema", "Token", "Línea", "Columna");
    private final DefaultTableModel modeloErrores =
            modeloNoEditable("Fase", "Línea", "Columna", "Descripción");
    private final JTextArea consola = new JTextArea();
    private final JTable tablaErrores = new JTable(modeloErrores);

    /** Se llama con (línea, columna) cuando el usuario hace doble clic en un error. */
    private BiConsumer<Integer, Integer> alSeleccionarError = (l, c) -> { };

    public PanelSalida() {
        JTable tablaTokens = new JTable(modeloTokens);
        tablaTokens.getColumnModel().getColumn(0).setMaxWidth(50);
        tablaTokens.getColumnModel().getColumn(3).setMaxWidth(70);
        tablaTokens.getColumnModel().getColumn(4).setMaxWidth(70);

        tablaErrores.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tablaErrores.getColumnModel().getColumn(0).setMaxWidth(110);
        tablaErrores.getColumnModel().getColumn(1).setMaxWidth(70);
        tablaErrores.getColumnModel().getColumn(2).setMaxWidth(70);
        tablaErrores.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int fila = tablaErrores.getSelectedRow();
                if (e.getClickCount() == 2 && fila >= 0) {
                    int linea = (Integer) modeloErrores.getValueAt(fila, 1);
                    int columna = (Integer) modeloErrores.getValueAt(fila, 2);
                    alSeleccionarError.accept(linea, columna);
                }
            }
        });

        consola.setEditable(false);
        consola.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));

        addTab("Tokens", new JScrollPane(tablaTokens));
        addTab("Errores", new JScrollPane(tablaErrores));
        addTab("Consola", new JScrollPane(consola));
        setSelectedIndex(PESTANA_CONSOLA);
    }

    private static DefaultTableModel modeloNoEditable(String... columnas) {
        return new DefaultTableModel(columnas, 0) {
            @Override public boolean isCellEditable(int fila, int columna) { return false; }
        };
    }

    public void setAlSeleccionarError(BiConsumer<Integer, Integer> accion) {
        this.alSeleccionarError = accion;
    }

    public void limpiar() {
        modeloTokens.setRowCount(0);
        modeloErrores.setRowCount(0);
        consola.setText("");
        actualizarTituloErrores();
    }

    public void agregarToken(String lexema, String token, int linea, int columna) {
        modeloTokens.addRow(new Object[]{modeloTokens.getRowCount() + 1, lexema, token, linea, columna});
    }

    public void agregarError(String fase, int linea, int columna, String descripcion) {
        modeloErrores.addRow(new Object[]{fase, linea, columna, descripcion});
        actualizarTituloErrores();
    }

    public void log(String mensaje) {
        consola.append(mensaje + System.lineSeparator());
        consola.setCaretPosition(consola.getDocument().getLength());
    }

    public int cantidadErrores() { return modeloErrores.getRowCount(); }

    public void mostrarTokens() { setSelectedIndex(PESTANA_TOKENS); }
    public void mostrarErrores() { setSelectedIndex(PESTANA_ERRORES); }
    public void mostrarConsola() { setSelectedIndex(PESTANA_CONSOLA); }

    private void actualizarTituloErrores() {
        int n = modeloErrores.getRowCount();
        setTitleAt(PESTANA_ERRORES, n == 0 ? "Errores" : "Errores (" + n + ")");
    }
}
