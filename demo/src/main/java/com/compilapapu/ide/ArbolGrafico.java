package com.compilapapu.ide;

import javax.swing.JComponent;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Dibuja un árbol de arriba hacia abajo: la raíz arriba, cada hijo debajo de su padre
 * y los hermanos de izquierda a derecha. Cada padre queda centrado sobre sus hijos.
 *
 * Se puede acercar y alejar (Ctrl + rueda), mover arrastrando con el ratón, ver el
 * detalle de un nodo al pasar el ratón encima y, con doble clic, ir a su línea.
 */
public class ArbolGrafico extends JComponent {

    /** Clase de nodo: decide los colores. */
    public enum Tipo {
        NO_TERMINAL(0xE3F2FD, 0x1565C0, "No terminal"),
        TERMINAL(0xE8F5E9, 0x2E7D32, "Terminal (token)"),
        EPSILON(0xF5F5F5, 0x9E9E9E, "ε (cadena vacía)"),
        ERROR(0xFFEBEE, 0xC62828, "Error / faltante"),
        PROGRAMA(0xECEFF1, 0x37474F, "Programa"),
        SENTENCIA(0xEDE7F6, 0x5E35B1, "Sentencia"),
        EXPRESION(0xFFF3E0, 0xE65100, "Expresión"),
        MUSICA(0xE0F2F1, 0x00695C, "Música"),
        VALOR(0xFFFDE7, 0x8D6E00, "Valor");

        final Color relleno;
        final Color borde;
        public final String nombre;

        Tipo(int relleno, int borde, String nombre) {
            this.relleno = new Color(relleno);
            this.borde = new Color(borde);
            this.nombre = nombre;
        }

        public Color relleno() { return relleno; }
        public Color borde() { return borde; }
    }

    /**
     * Un nodo para dibujar.
     *
     * @param titulo  texto principal (símbolo o lexema)
     * @param detalle segunda línea, más chica (tipo de token, número de producción...); puede ser null
     * @param ayuda   texto del tooltip
     * @param linea   línea del código fuente (0 = sin posición)
     */
    public record Nodo(String titulo, String detalle, Tipo tipo, String ayuda, int linea, int columna, List<Nodo> hijos) {
        public boolean esHoja() { return hijos.isEmpty(); }
    }

    private static final Font FUENTE_TITULO = new Font(Font.SANS_SERIF, Font.BOLD, 12);
    private static final Font FUENTE_LEXEMA = new Font(Font.MONOSPACED, Font.BOLD, 13);
    private static final Font FUENTE_DETALLE = new Font(Font.SANS_SERIF, Font.PLAIN, 10);
    private static final Color COLOR_LINEA = new Color(0x90A4AE);
    private static final Color COLOR_DETALLE = new Color(0x607D8B);
    private static final int MARGEN = 24;
    private static final int SEPARACION_HERMANOS = 14;
    private static final int SEPARACION_NIVELES = 34;
    private static final int RELLENO_X = 9;
    private static final int ALTO_NODO = 38;
    private static final int ALTO_EPSILON = 22;

    /** Caja ya colocada (coordenadas sin zoom). */
    private static final class Caja {
        final Nodo nodo;
        final List<Caja> hijos = new ArrayList<>();
        double x, y, ancho, alto, anchoSubarbol;

        Caja(Nodo nodo) { this.nodo = nodo; }

        double centroX() { return x + ancho / 2; }
    }

    private Caja raiz;
    private boolean mostrarEpsilon = true;
    private double zoom = 1.0;
    private double anchoTotal, altoTotal;
    private Caja bajoElRaton;
    private BiConsumer<Integer, Integer> irA = (l, c) -> { };
    private Runnable alCambiarZoom = () -> { };
    private final FontMetrics metricasTitulo, metricasLexema, metricasDetalle;

    public ArbolGrafico() {
        setBackground(Color.WHITE);
        setOpaque(true);
        Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        metricasTitulo = g.getFontMetrics(FUENTE_TITULO);
        metricasLexema = g.getFontMetrics(FUENTE_LEXEMA);
        metricasDetalle = g.getFontMetrics(FUENTE_DETALLE);
        g.dispose();
        ToolTipManager.sharedInstance().registerComponent(this);

        MouseAdapter raton = new MouseAdapter() {
            private Point inicioArrastre;

            @Override public void mousePressed(MouseEvent e) { inicioArrastre = e.getPoint(); }

            @Override public void mouseDragged(MouseEvent e) {
                // arrastrar mueve la vista (como una mano)
                if (inicioArrastre == null || !(getParent() instanceof JViewport vp)) return;
                Point p = vp.getViewPosition();
                p.translate(inicioArrastre.x - e.getX(), inicioArrastre.y - e.getY());
                p.x = Math.max(0, Math.min(p.x, getWidth() - vp.getWidth()));
                p.y = Math.max(0, Math.min(p.y, getHeight() - vp.getHeight()));
                vp.setViewPosition(p);
            }

            @Override public void mouseMoved(MouseEvent e) {
                Caja c = cajaEn(e.getPoint());
                if (c != bajoElRaton) {
                    bajoElRaton = c;
                    setCursor(java.awt.Cursor.getPredefinedCursor(c != null && c.nodo.linea() > 0
                            ? java.awt.Cursor.HAND_CURSOR : java.awt.Cursor.DEFAULT_CURSOR));
                    repaint();
                }
            }

            @Override public void mouseExited(MouseEvent e) {
                bajoElRaton = null;
                repaint();
            }

            @Override public void mouseClicked(MouseEvent e) {
                Caja c = cajaEn(e.getPoint());
                if (e.getClickCount() == 2 && c != null && c.nodo.linea() > 0) irA.accept(c.nodo.linea(), c.nodo.columna());
            }

            @Override public void mouseWheelMoved(MouseWheelEvent e) {
                if (e.isControlDown()) {
                    setZoom(zoom * (e.getWheelRotation() < 0 ? 1.15 : 1 / 1.15), e.getPoint());
                } else if (getParent() != null) {
                    getParent().getParent().dispatchEvent(SwingUtilities.convertMouseEvent(ArbolGrafico.this, e, getParent().getParent()));
                }
            }
        };
        addMouseListener(raton);
        addMouseMotionListener(raton);
        addMouseWheelListener(raton);
    }

    public void setIrA(BiConsumer<Integer, Integer> accion) { this.irA = accion; }

    public void setAlCambiarZoom(Runnable accion) { this.alCambiarZoom = accion; }

    public void setMostrarEpsilon(boolean mostrar) {
        this.mostrarEpsilon = mostrar;
        if (raiz != null) mostrar(raiz.nodo);
    }

    /** Dibuja el árbol con raíz en {@code nodo} (null = vacío). */
    public void mostrar(Nodo nodo) {
        bajoElRaton = null;
        if (nodo == null) {
            raiz = null;
            anchoTotal = altoTotal = 0;
        } else {
            raiz = construir(nodo);
            medir(raiz);
            colocar(raiz, MARGEN, MARGEN);
            anchoTotal = raiz.anchoSubarbol + 2 * MARGEN;
            altoTotal = altoMaximo(raiz) + MARGEN;
        }
        actualizarTamano();
    }

    public double getZoom() { return zoom; }

    /** Cambia el zoom manteniendo fijo el punto {@code ancla} (en coordenadas de pantalla del componente). */
    public void setZoom(double nuevo, Point ancla) {
        nuevo = Math.max(0.15, Math.min(3.0, nuevo));
        if (Math.abs(nuevo - zoom) < 1e-6) return;
        JViewport vp = getParent() instanceof JViewport v ? v : null;
        Point vista = vp == null ? new Point() : vp.getViewPosition();
        if (ancla == null) ancla = vp == null ? new Point() : new Point(vista.x + vp.getWidth() / 2, vista.y + vp.getHeight() / 2);
        double factor = nuevo / zoom;
        zoom = nuevo;
        actualizarTamano();
        if (vp != null) {
            int x = (int) Math.round(ancla.x * factor - (ancla.x - vista.x));
            int y = (int) Math.round(ancla.y * factor - (ancla.y - vista.y));
            vp.setViewPosition(new Point(Math.max(0, x), Math.max(0, y)));
        }
        alCambiarZoom.run();
    }

    /** Ajusta el zoom para que todo el árbol quepa en el área visible (sin pasar de 100 %). */
    public void ajustar() {
        if (raiz == null || !(getParent() instanceof JViewport vp) || vp.getWidth() == 0) return;
        double z = Math.min(vp.getWidth() / anchoTotal, vp.getHeight() / altoTotal);
        zoom = Math.max(0.15, Math.min(1.0, z));
        actualizarTamano();
        vp.setViewPosition(new Point(0, 0));
        alCambiarZoom.run();
    }

    /** Desplaza la vista para que la raíz quede arriba y centrada. */
    public void centrarRaiz() {
        if (raiz == null || !(getParent() instanceof JViewport vp)) return;
        int x = (int) (raiz.centroX() * zoom - vp.getWidth() / 2.0);
        vp.setViewPosition(new Point(Math.max(0, Math.min(x, getPreferredSize().width - vp.getWidth())), 0));
    }

    private void actualizarTamano() {
        setPreferredSize(new Dimension((int) Math.ceil(anchoTotal * zoom), (int) Math.ceil(altoTotal * zoom)));
        revalidate();
        repaint();
    }

    // ================================================================== disposición

    private Caja construir(Nodo n) {
        Caja c = new Caja(n);
        for (Nodo h : n.hijos()) {
            if (!mostrarEpsilon && h.tipo() == Tipo.EPSILON) continue;
            c.hijos.add(construir(h));
        }
        return c;
    }

    private void medir(Caja c) {
        Nodo n = c.nodo;
        if (n.tipo() == Tipo.EPSILON) {
            c.ancho = metricasTitulo.stringWidth("ε") + 2 * RELLENO_X;
            c.alto = ALTO_EPSILON;
        } else {
            FontMetrics fm = n.tipo() == Tipo.TERMINAL ? metricasLexema : metricasTitulo;
            int anchoDetalle = n.detalle() == null ? 0 : metricasDetalle.stringWidth(n.detalle());
            c.ancho = Math.max(fm.stringWidth(n.titulo()), anchoDetalle) + 2 * RELLENO_X;
            c.alto = n.detalle() == null ? ALTO_NODO - 12 : ALTO_NODO;
        }
        double suma = 0;
        for (Caja h : c.hijos) {
            medir(h);
            suma += h.anchoSubarbol;
        }
        if (!c.hijos.isEmpty()) suma += SEPARACION_HERMANOS * (c.hijos.size() - 1);
        c.anchoSubarbol = Math.max(c.ancho, suma);
    }

    /** Coloca el subárbol dentro de la franja [izquierda, izquierda + anchoSubarbol]. */
    private void colocar(Caja c, double izquierda, double y) {
        c.y = y;
        if (c.hijos.isEmpty()) {
            c.x = izquierda + (c.anchoSubarbol - c.ancho) / 2;
            return;
        }
        double total = -SEPARACION_HERMANOS;
        for (Caja h : c.hijos) total += h.anchoSubarbol + SEPARACION_HERMANOS;
        double x = izquierda + (c.anchoSubarbol - total) / 2;
        double yHijos = y + ALTO_NODO + SEPARACION_NIVELES;
        for (Caja h : c.hijos) {
            colocar(h, x, yHijos);
            x += h.anchoSubarbol + SEPARACION_HERMANOS;
        }
        double centro = (c.hijos.get(0).centroX() + c.hijos.get(c.hijos.size() - 1).centroX()) / 2;
        c.x = centro - c.ancho / 2;
    }

    private static double altoMaximo(Caja c) {
        double m = c.y + c.alto;
        for (Caja h : c.hijos) m = Math.max(m, altoMaximo(h));
        return m;
    }

    private Caja cajaEn(Point p) {
        if (raiz == null) return null;
        return buscar(raiz, p.x / zoom, p.y / zoom);
    }

    private static Caja buscar(Caja c, double x, double y) {
        if (x >= c.x && x <= c.x + c.ancho && y >= c.y && y <= c.y + c.alto) return c;
        for (Caja h : c.hijos) {
            Caja r = buscar(h, x, y);
            if (r != null) return r;
        }
        return null;
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        Caja c = cajaEn(e.getPoint());
        return c == null || c.nodo.ayuda() == null ? null
                : "<html>" + c.nodo.ayuda().replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                    .replace("\n", "<br>") + "</html>";
    }

    // ================================================================== dibujo

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setColor(getBackground());
        g.fillRect(0, 0, getWidth(), getHeight());
        if (raiz == null) {
            g.dispose();
            return;
        }
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(zoom, zoom);
        Rectangle visible = g.getClipBounds();
        dibujarLineas(g, raiz, visible);
        dibujarNodos(g, raiz, visible);
        g.dispose();
    }

    private void dibujarLineas(Graphics2D g, Caja c, Rectangle visible) {
        if (c.hijos.isEmpty()) return;
        g.setColor(COLOR_LINEA);
        g.setStroke(new BasicStroke(1.3f));
        double yPadre = c.y + c.alto;
        double yMedio = c.y + ALTO_NODO + SEPARACION_NIVELES / 2.0;
        for (Caja h : c.hijos) {
            // línea en codo: baja del padre, va de lado y baja al hijo
            g.drawLine((int) c.centroX(), (int) yPadre, (int) c.centroX(), (int) yMedio);
            g.drawLine((int) c.centroX(), (int) yMedio, (int) h.centroX(), (int) yMedio);
            g.drawLine((int) h.centroX(), (int) yMedio, (int) h.centroX(), (int) h.y);
        }
        for (Caja h : c.hijos) {
            // solo baja a los subárboles que se cruzan con la zona visible
            if (visible == null || h.y <= visible.getMaxY()) dibujarLineas(g, h, visible);
        }
    }

    private void dibujarNodos(Graphics2D g, Caja c, Rectangle visible) {
        if (visible == null || visible.intersects(c.x - 2, c.y - 2, c.ancho + 4, c.alto + 4)) dibujarNodo(g, c);
        for (Caja h : c.hijos) dibujarNodos(g, h, visible);
    }

    private void dibujarNodo(Graphics2D g, Caja c) {
        Nodo n = c.nodo;
        Tipo t = n.tipo();
        boolean resaltado = c == bajoElRaton;
        RoundRectangle2D forma = new RoundRectangle2D.Double(c.x, c.y, c.ancho, c.alto,
                t == Tipo.EPSILON ? c.alto : 12, t == Tipo.EPSILON ? c.alto : 12);

        // sombra suave
        g.setColor(new Color(0, 0, 0, 22));
        g.fill(new RoundRectangle2D.Double(c.x + 1.5, c.y + 2, c.ancho, c.alto, forma.getArcWidth(), forma.getArcHeight()));
        g.setColor(t.relleno);
        g.fill(forma);
        g.setColor(t.borde);
        if (t == Tipo.EPSILON) {
            g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{3f, 3f}, 0f));
        } else {
            g.setStroke(new BasicStroke(resaltado ? 2.6f : 1.4f));
        }
        g.draw(forma);

        // texto
        if (t == Tipo.EPSILON) {
            g.setFont(FUENTE_TITULO);
            g.setColor(t.borde);
            centrar(g, "ε", c, c.y + (c.alto + metricasTitulo.getAscent() - metricasTitulo.getDescent()) / 2);
            return;
        }
        boolean terminal = t == Tipo.TERMINAL;
        FontMetrics fm = terminal ? metricasLexema : metricasTitulo;
        if (n.detalle() == null) {
            g.setFont(terminal ? FUENTE_LEXEMA : FUENTE_TITULO);
            g.setColor(t.borde.darker());
            centrar(g, n.titulo(), c, c.y + (c.alto + fm.getAscent() - fm.getDescent()) / 2);
        } else {
            g.setFont(terminal ? FUENTE_LEXEMA : FUENTE_TITULO);
            g.setColor(t.borde.darker());
            centrar(g, n.titulo(), c, c.y + 5 + fm.getAscent());
            g.setFont(FUENTE_DETALLE);
            g.setColor(COLOR_DETALLE);
            centrar(g, n.detalle(), c, c.y + c.alto - 6);
        }
    }

    private void centrar(Graphics2D g, String texto, Caja c, double base) {
        int ancho = g.getFontMetrics().stringWidth(texto);
        g.drawString(texto, (float) (c.x + (c.ancho - ancho) / 2), (float) base);
    }
}
