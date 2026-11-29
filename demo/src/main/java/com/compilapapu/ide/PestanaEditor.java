package com.compilapapu.ide;

import javax.swing.AbstractAction;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.undo.UndoManager;
import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Una pestaña del editor: área de texto + números de línea + estado del archivo.
 */
public class PestanaEditor extends JPanel {

    private File archivo;            // null si todavía no se ha guardado
    private final String nombreTemporal;
    private boolean modificado;
    private final JTextArea area = new JTextArea();
    private final UndoManager deshacer = new UndoManager();
    private final Runnable alCambiarEstado;

    public PestanaEditor(File archivo, String nombreTemporal, String contenido, Runnable alCambiarEstado) {
        super(new BorderLayout());
        this.archivo = archivo;
        this.nombreTemporal = nombreTemporal;
        this.alCambiarEstado = alCambiarEstado;

        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        area.setTabSize(4);
        area.setText(contenido);
        area.setCaretPosition(0);

        // Se registran los oyentes DESPUÉS de cargar el texto para que no cuente como modificación.
        area.getDocument().addUndoableEditListener(e -> deshacer.addEdit(e.getEdit()));
        area.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { marcarModificado(); }
            @Override public void removeUpdate(DocumentEvent e) { marcarModificado(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        });
        configurarAtajos();

        JScrollPane scroll = new JScrollPane(area);
        scroll.setRowHeaderView(new NumerosLinea(area));
        add(scroll, BorderLayout.CENTER);
    }

    private void configurarAtajos() {
        area.getInputMap().put(KeyStroke.getKeyStroke("control Z"), "deshacer");
        area.getInputMap().put(KeyStroke.getKeyStroke("control Y"), "rehacer");
        area.getActionMap().put("deshacer", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { deshacer(); }
        });
        area.getActionMap().put("rehacer", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { rehacer(); }
        });
    }

    private void marcarModificado() {
        if (!modificado) {
            modificado = true;
            alCambiarEstado.run();
        }
    }

    public void deshacer() {
        if (deshacer.canUndo()) deshacer.undo();
    }

    public void rehacer() {
        if (deshacer.canRedo()) deshacer.redo();
    }

    /** Guarda en el archivo actual. Devuelve false si aún no tiene archivo (hay que usar guardarComo). */
    public boolean guardar() throws IOException {
        if (archivo == null) return false;
        Files.writeString(archivo.toPath(), area.getText(), StandardCharsets.UTF_8);
        modificado = false;
        alCambiarEstado.run();
        return true;
    }

    public void guardarComo(File destino) throws IOException {
        this.archivo = destino;
        guardar();
    }

    /** Mueve el cursor a una línea/columna (empezando en 1). Útil para saltar a un error. */
    public void irA(int linea, int columna) {
        try {
            int l = Math.max(0, Math.min(linea - 1, area.getLineCount() - 1));
            int inicio = area.getLineStartOffset(l);
            int fin = area.getLineEndOffset(l);
            int pos = Math.min(inicio + Math.max(0, columna - 1), Math.max(inicio, fin - 1));
            area.setCaretPosition(pos);
            area.requestFocusInWindow();
        } catch (BadLocationException ignorada) {
            // línea fuera de rango: no se mueve el cursor
        }
    }

    /** Línea y columna actuales del cursor (empezando en 1). */
    public int[] posicionCursor() {
        try {
            int pos = area.getCaretPosition();
            int linea = area.getLineOfOffset(pos);
            int columna = pos - area.getLineStartOffset(linea);
            return new int[]{linea + 1, columna + 1};
        } catch (BadLocationException e) {
            return new int[]{1, 1};
        }
    }

    public String getTitulo() {
        String nombre = archivo != null ? archivo.getName() : nombreTemporal;
        return modificado ? "*" + nombre : nombre;
    }

    public String getTexto() { return area.getText(); }
    public JTextArea getArea() { return area; }
    public File getArchivo() { return archivo; }
    public boolean isModificado() { return modificado; }

    /** Se usa cuando el archivo se renombra/mueve desde el explorador. */
    public void setArchivo(File archivo) {
        this.archivo = archivo;
        alCambiarEstado.run();
    }
}
