package com.compilapapu.ide;

import javax.swing.JComponent;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Rectangle;
import java.util.function.IntFunction;

/**
 * Columna con los números de línea que se coloca a la izquierda del editor
 * (como "row header" del JScrollPane).
 */
public class NumerosLinea extends JComponent implements DocumentListener {

    private static final Color FONDO = new Color(0xF2F2F2);
    private static final Color TEXTO = new Color(0x999999);
    private static final Color TEXTO_ACTUAL = new Color(0x333333);
    private static final Color BORDE = new Color(0xDDDDDD);

    private final JTextArea area;
    /** Color especial para una línea (índice desde 0), o null. Se usa para marcar líneas con errores. */
    private IntFunction<Color> colorDeLinea = i -> null;

    public NumerosLinea(JTextArea area) {
        this.area = area;
        setFont(area.getFont());
        area.getDocument().addDocumentListener(this);
        area.addCaretListener(e -> repaint());
    }

    public void setColorDeLinea(IntFunction<Color> colorDeLinea) {
        this.colorDeLinea = colorDeLinea;
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        int digitos = Math.max(3, String.valueOf(area.getLineCount()).length());
        FontMetrics fm = getFontMetrics(getFont());
        return new Dimension(fm.charWidth('0') * digitos + 24, area.getPreferredSize().height);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Rectangle clip = g.getClipBounds();
        g.setColor(FONDO);
        g.fillRect(clip.x, clip.y, clip.width, clip.height);
        g.setColor(BORDE);
        g.drawLine(getWidth() - 1, clip.y, getWidth() - 1, clip.y + clip.height);

        FontMetrics fm = area.getFontMetrics(area.getFont());
        g.setFont(area.getFont());
        int alto = fm.getHeight();
        Insets in = area.getInsets();

        int primera = Math.max(0, (clip.y - in.top) / alto);
        int ultima = Math.min(area.getLineCount() - 1, (clip.y + clip.height - in.top) / alto);
        int lineaCursor = lineaDelCursor();

        for (int i = primera; i <= ultima; i++) {
            String numero = String.valueOf(i + 1);
            int x = getWidth() - 8 - fm.stringWidth(numero);
            int y = in.top + i * alto + fm.getAscent();
            Color especial = colorDeLinea.apply(i);
            if (especial != null) {
                // punto y número en color para señalar la línea con error
                g.setColor(especial);
                int d = Math.max(6, fm.getAscent() / 2);
                g.fillOval(3, y - fm.getAscent() / 2 - d / 2 + 1, d, d);
                g.setFont(area.getFont().deriveFont(Font.BOLD));
                g.drawString(numero, x, y);
                g.setFont(area.getFont());
            } else {
                g.setColor(i == lineaCursor ? TEXTO_ACTUAL : TEXTO);
                g.drawString(numero, x, y);
            }
        }
    }

    private int lineaDelCursor() {
        try {
            return area.getLineOfOffset(area.getCaretPosition());
        } catch (BadLocationException e) {
            return -1;
        }
    }

    private void actualizar() {
        SwingUtilities.invokeLater(() -> {
            revalidate();
            repaint();
        });
    }

    @Override public void insertUpdate(DocumentEvent e) { actualizar(); }
    @Override public void removeUpdate(DocumentEvent e) { actualizar(); }
    @Override public void changedUpdate(DocumentEvent e) { actualizar(); }
}
