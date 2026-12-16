package com.compilapapu.ide;

import com.compilapapu.errores.ErrorCompilacion;
import com.compilapapu.lexico.Token;

import javax.swing.AbstractAction;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.ToolTipManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultHighlighter;
import javax.swing.text.JTextComponent;
import javax.swing.text.Position;
import javax.swing.text.View;
import javax.swing.undo.UndoManager;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.ActionEvent;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Una pestaña del editor: área de texto + números de línea + estado del archivo.
 */
public class PestanaEditor extends JPanel {

    private File archivo;            // null si todavía no se ha guardado
    private final String nombreTemporal;
    private boolean modificado;
    private final JTextArea area = new JTextArea() {
        @Override
        public String getToolTipText(MouseEvent e) {
            return mensajeEn(e);
        }
    };
    private final NumerosLinea numeros;

    // ---- Marcas de error en el editor (subrayado ondulado, como en Visual Studio)
    private static final Color COLOR_ERROR = new Color(0xE51400);
    private static final Color COLOR_ADVERTENCIA = new Color(0xD08A00);
    private static final PincelOndulado PINCEL_ERROR = new PincelOndulado(COLOR_ERROR);
    private static final PincelOndulado PINCEL_ADVERTENCIA = new PincelOndulado(COLOR_ADVERTENCIA);

    /** Error marcado en el texto. Se usan Position para que la marca se mueva si el usuario edita antes de ella. */
    private record Marca(Position inicio, Position fin, ErrorCompilacion error, Object etiqueta) { }
    private final List<Marca> marcas = new ArrayList<>();
    private final UndoManager deshacer = new UndoManager();
    private final Runnable alCambiarEstado;

    public PestanaEditor(File archivo, String nombreTemporal, String contenido, Runnable alCambiarEstado) {
        super(new BorderLayout());
        this.archivo = archivo;
        this.nombreTemporal = nombreTemporal;
        this.alCambiarEstado = alCambiarEstado;

        area.setUI(new ResaltadoSintaxis()); // colores por tipo de token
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

        ToolTipManager.sharedInstance().registerComponent(area);

        numeros = new NumerosLinea(area);
        numeros.setColorDeLinea(this::colorDeLinea);
        JScrollPane scroll = new JScrollPane(area);
        scroll.setRowHeaderView(numeros);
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

    // ------------------------------------------------------------------ marcas de error

    /**
     * Subraya en el texto los errores (rojo) y advertencias (amarillo) encontrados al compilar.
     * Reemplaza las marcas anteriores.
     *
     * @param tokens tokens del análisis léxico; sirven para saber cuánto mide la palabra señalada
     */
    public void marcarErrores(List<ErrorCompilacion> errores, List<Token> tokens) {
        limpiarErrores();
        Map<String, Integer> largos = new HashMap<>();
        for (Token t : tokens) largos.merge(t.linea() + ":" + t.columna(), t.lexema().length(), Math::max);

        String texto = area.getText();
        if (texto.isEmpty()) return;
        for (ErrorCompilacion e : errores) {
            try {
                List<int[]> pedazos = new ArrayList<>();
                pedazos.add(rango(e, texto, largos));
                // El pedazo de código que el error deja inválido (un bloque { } completo, un acorde
                // sin cerrar...): se subraya línea por línea, sin la sangría
                if (e.tramo() != null) pedazos.addAll(lineasDelTramo(e.tramo(), texto));
                for (int[] r : pedazos) {
                    Object etiqueta = area.getHighlighter().addHighlight(r[0], r[1],
                            e.advertencia() ? PINCEL_ADVERTENCIA : PINCEL_ERROR);
                    marcas.add(new Marca(area.getDocument().createPosition(r[0]),
                            area.getDocument().createPosition(r[1]), e, etiqueta));
                }
            } catch (BadLocationException ignorada) {
                // posición fuera del texto: el error sigue apareciendo en la tabla
            }
        }
        numeros.repaint();
    }

    /** Las partes [inicio, fin) de cada línea del tramo, sin los espacios de los extremos. */
    private List<int[]> lineasDelTramo(ErrorCompilacion.Tramo t, String texto) throws BadLocationException {
        List<int[]> partes = new ArrayList<>();
        for (int l = t.linea(); l <= t.lineaFin() && l - 1 < area.getLineCount(); l++) {
            if (l < 1) continue;
            int inicioLinea = area.getLineStartOffset(l - 1);
            int finLinea = area.getLineEndOffset(l - 1);
            if (finLinea > inicioLinea && texto.charAt(finLinea - 1) == '\n') finLinea--;
            int a = l == t.linea() ? Math.min(inicioLinea + t.columna() - 1, finLinea) : inicioLinea;
            int b = l == t.lineaFin() ? Math.min(inicioLinea + t.columnaFin() - 1, finLinea) : finLinea;
            while (a < b && Character.isWhitespace(texto.charAt(a))) a++;
            while (b > a && Character.isWhitespace(texto.charAt(b - 1))) b--;
            if (a < b) partes.add(new int[]{a, b});
        }
        return partes;
    }

    /** Quita todos los subrayados de error. */
    public void limpiarErrores() {
        for (Marca m : marcas) area.getHighlighter().removeHighlight(m.etiqueta());
        marcas.clear();
        numeros.repaint();
    }

    /** Calcula qué parte del texto subrayar: [inicio, fin). */
    private int[] rango(ErrorCompilacion e, String texto, Map<String, Integer> largos) throws BadLocationException {
        int largoTexto = texto.length();
        int linea = e.linea() - 1;
        int pos;
        if (linea < 0) {
            pos = 0;
        } else if (linea >= area.getLineCount()) {
            pos = largoTexto;
        } else {
            int inicioLinea = area.getLineStartOffset(linea);
            int finLinea = area.getLineEndOffset(linea);
            if (finLinea > inicioLinea && texto.charAt(finLinea - 1) == '\n') finLinea--;
            pos = Math.min(inicioLinea + Math.max(0, e.columna() - 1), finLinea);
        }

        // 1) Si en esa posición empieza un token, se subraya el token completo.
        Integer largo = largos.get(e.linea() + ":" + e.columna());
        if (largo != null && largo > 0 && pos + largo <= largoTexto) return new int[]{pos, pos + largo};

        // 2) Si apunta a un espacio o al final (p. ej. "falta '}'"), se subraya la palabra anterior.
        if (pos >= largoTexto || Character.isWhitespace(texto.charAt(pos))) {
            int q = pos - 1;
            while (q >= 0 && Character.isWhitespace(texto.charAt(q))) q--;
            if (q < 0) return new int[]{0, 1};
            int fin = q + 1;
            while (q > 0 && !Character.isWhitespace(texto.charAt(q - 1))) q--;
            return new int[]{q, fin};
        }

        // 3) Cadena sin cerrar: hasta la comilla de cierre o el final de la línea.
        int fin = pos + 1;
        if (texto.charAt(pos) == '"') {
            while (fin < largoTexto && texto.charAt(fin) != '\n' && texto.charAt(fin) != '"') fin++;
            if (fin < largoTexto && texto.charAt(fin) == '"') fin++;
            return new int[]{pos, fin};
        }

        // 4) En otro caso, hasta el siguiente espacio.
        while (fin < largoTexto && !Character.isWhitespace(texto.charAt(fin))) fin++;
        return new int[]{pos, fin};
    }

    /** Texto del recuadro que aparece al pasar el mouse sobre un subrayado. */
    private String mensajeEn(MouseEvent e) {
        if (marcas.isEmpty()) return null;
        int pos = area.viewToModel2D(e.getPoint());
        StringBuilder sb = new StringBuilder();
        // Un error puede tener varios subrayados encimados (su lugar y su bloque): se muestra una vez
        java.util.Set<ErrorCompilacion> mostrados = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Marca m : marcas) {
            if (pos >= m.inicio().getOffset() && pos <= m.fin().getOffset() && mostrados.add(m.error())) {
                if (sb.length() > 0) sb.append("<br>");
                ErrorCompilacion err = m.error();
                String color = err.advertencia() ? "#B26A00" : "#C62828";
                sb.append("<b><font color='").append(color).append("'>")
                  .append(err.advertencia() ? "Advertencia" : "Error").append(' ')
                  .append(err.fase().toLowerCase()).append("</font></b> [")
                  .append(err.linea()).append(':').append(err.columna()).append("] ")
                  .append(escaparHtml(err.mensaje()));
            }
        }
        return sb.length() == 0 ? null : "<html>" + sb + "</html>";
    }

    private static String escaparHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** Color del número de línea: rojo si la línea tiene un error, amarillo si solo advertencias. */
    private Color colorDeLinea(int linea) {
        Color color = null;
        for (Marca m : marcas) {
            try {
                if (area.getLineOfOffset(m.inicio().getOffset()) != linea) continue;
            } catch (BadLocationException e) {
                continue;
            }
            if (!m.error().advertencia()) return COLOR_ERROR;
            color = COLOR_ADVERTENCIA;
        }
        return color;
    }

    /** Dibuja una línea ondulada debajo del texto marcado. */
    private static final class PincelOndulado extends DefaultHighlighter.DefaultHighlightPainter {
        PincelOndulado(Color color) { super(color); }

        @Override
        public Shape paintLayer(Graphics g, int p0, int p1, Shape limites, JTextComponent c, View vista) {
            Rectangle r;
            try {
                r = vista.modelToView(p0, Position.Bias.Forward, p1, Position.Bias.Backward, limites).getBounds();
            } catch (BadLocationException e) {
                return null;
            }
            int ancho = Math.max(r.width, 6);
            int y = r.y + r.height - 3;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setColor(getColor());
            g2.setStroke(new BasicStroke(1.2f));
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            for (int x = r.x; x < r.x + ancho; x += 4) {
                g2.drawLine(x, y + 2, x + 2, y);
                g2.drawLine(x + 2, y, x + 4, y + 2);
            }
            g2.dispose();
            return new Rectangle(r.x, r.y, ancho, r.height);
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
