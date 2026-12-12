package com.compilapapu.ide;

import com.compilapapu.lexico.AnalizadorLexico;
import com.compilapapu.lexico.TipoToken;
import com.compilapapu.lexico.Token;

import javax.swing.plaf.basic.BasicTextAreaUI;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import javax.swing.text.Element;
import javax.swing.text.PlainView;
import javax.swing.text.Segment;
import javax.swing.text.Utilities;
import javax.swing.text.View;
import java.awt.Color;
import java.awt.Graphics2D;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Coloreado de sintaxis para el editor.
 *
 * Cada línea se pasa por el mismo {@link AnalizadorLexico} del compilador y cada
 * token se pinta según su tipo. Así los colores siempre coinciden con lo que
 * el compilador entiende. (Los comentarios y cadenas no cruzan líneas, por eso
 * se puede analizar línea por línea.)
 *
 * Se instala con {@code area.setUI(new ResaltadoSintaxis())}: solo cambia cómo se
 * dibuja el texto, el JTextArea sigue funcionando igual.
 */
public class ResaltadoSintaxis extends BasicTextAreaUI {

    // Paleta (fondo claro)
    public static final Color PALABRA_RESERVADA = new Color(0x0033B3); // azul
    public static final Color INSTRUMENTO_ESCALA = new Color(0x871094); // morado
    public static final Color FUNCION = new Color(0x00808A);           // verde azulado
    public static final Color IDENTIFICADOR = new Color(0xB35900);     // naranja oscuro
    public static final Color NOTA = new Color(0x067D17);              // verde
    public static final Color DURACION = new Color(0x5A8F00);          // verde olivo
    public static final Color NUMERO = new Color(0x1750EB);            // azul claro
    public static final Color DINAMICA = new Color(0xB0007A);          // magenta
    public static final Color CADENA = new Color(0xA31515);            // rojo vino
    public static final Color COMENTARIO = new Color(0x8C8C8C);        // gris

    /** Colores ya calculados por texto de línea (las líneas no cambian casi nunca al repintar). */
    private final Map<String, Color[]> cache = new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Color[]> e) { return size() > 2000; }
    };

    @Override
    public View create(Element elemento) {
        return new VistaColoreada(elemento);
    }

    /** Color de cada carácter de la línea (null = color normal del texto). */
    private Color[] coloresDeLinea(String linea) {
        Color[] guardados = cache.get(linea);
        if (guardados != null) return guardados;

        Color[] colores = new Color[linea.length()];
        try {
            for (Token t : new AnalizadorLexico(linea).analizar().getTokens()) {
                int inicio = t.columna() - 1;
                int fin = Math.min(inicio + t.lexema().length(), linea.length());
                Color c = colorDe(t, linea, fin);
                for (int i = Math.max(0, inicio); i < fin; i++) colores[i] = c;
            }
        } catch (RuntimeException e) {
            // Si algo falla al analizar, la línea se dibuja sin colores
        }
        cache.put(linea, colores);
        return colores;
    }

    private static Color colorDe(Token t, String linea, int finToken) {
        TipoToken tipo = t.tipo();
        switch (tipo) {
            case INSTRUMENTO, TONICA, MODO -> { return INSTRUMENTO_ESCALA; }
            case ID -> { return siguienteNoEspacio(linea, finToken) == '(' ? FUNCION : IDENTIFICADOR; }
            case NOTA, NOTA_LETRA, SILENCIO -> { return NOTA; }
            case DURACION, CIFRA_COMPAS -> { return DURACION; }
            case DINAMICA -> { return DINAMICA; }
            case ENTERO, REPETICION -> { return NUMERO; }
            case CADENA -> { return CADENA; }
            case COMENTARIO -> { return COMENTARIO; }
            case BOOLEANO, OP_Y, OP_O, OP_NO -> { return PALABRA_RESERVADA; }
            default -> {
                // Resto de palabras reservadas: titulo, tempo, si, repetir, entero, frase...
                return tipo.categoria().equals("Palabra reservada") ? PALABRA_RESERVADA : null;
            }
        }
    }

    private static char siguienteNoEspacio(String linea, int desde) {
        for (int i = desde; i < linea.length(); i++) {
            char c = linea.charAt(i);
            if (c != ' ' && c != '\t') return c;
        }
        return '\0';
    }

    /** Vista de texto plano que dibuja cada tramo de la línea con el color de su token. */
    private final class VistaColoreada extends PlainView {

        private final Segment segmento = new Segment();

        VistaColoreada(Element elemento) {
            super(elemento);
        }

        @Override
        protected float drawUnselectedText(Graphics2D g, float x, float y, int p0, int p1)
                throws BadLocationException {
            Document doc = getDocument();
            Element raiz = doc.getDefaultRootElement();
            Element linea = raiz.getElement(raiz.getElementIndex(p0));
            int inicioLinea = linea.getStartOffset();
            int finLinea = Math.min(linea.getEndOffset(), doc.getLength());
            Color[] colores = coloresDeLinea(doc.getText(inicioLinea, finLinea - inicioLinea));
            Color normal = getContainer().isEnabled() ? getContainer().getForeground() : Color.GRAY;

            int pos = p0;
            while (pos < p1) {
                Color c = colorEn(colores, pos - inicioLinea);
                int fin = pos + 1;
                while (fin < p1 && Objects.equals(colorEn(colores, fin - inicioLinea), c)) fin++;
                doc.getText(pos, fin - pos, segmento);
                g.setColor(c != null ? c : normal);
                x = Utilities.drawTabbedText(segmento, x, y, g, this, pos);
                pos = fin;
            }
            return x;
        }

        private Color colorEn(Color[] colores, int i) {
            return i >= 0 && i < colores.length ? colores[i] : null;
        }
    }
}
