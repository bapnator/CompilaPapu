package com.compilapapu.ide;

import com.compilapapu.generador.AFD;
import com.compilapapu.generador.ConjuntoCaracteres;

import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.QuadCurve2D;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Map;

/**
 * Dibuja un AFD como diagrama de estados: círculos para los estados (doble círculo
 * si es final), flechas etiquetadas con los caracteres de cada transición.
 * Los estados se acomodan por capas según su distancia al estado inicial.
 */
public class DiagramaAFD extends JPanel {

    public static final int MAX_ESTADOS = 40;

    private static final int RADIO = 22;
    private static final int SEP_X = 160;
    private static final int SEP_Y = 95;
    private static final int MARGEN = 70;
    private static final Color COLOR_ESTADO = new Color(0xE3F2FD);
    private static final Color COLOR_FINAL = new Color(0xC8E6C9);
    private static final Color COLOR_LINEA = new Color(0x37474F);
    private static final Color COLOR_ETIQUETA = new Color(0xB71C1C);

    private AFD afd;
    private int[] x, y;
    private String mensaje = "Elige una regla o escribe una expresión regular y presiona Generar.";

    public DiagramaAFD() {
        setBackground(Color.WHITE);
    }

    public void mostrar(AFD afd) {
        this.afd = null;
        if (afd.numEstados() > MAX_ESTADOS) {
            mensaje = "El AFD tiene " + afd.numEstados() + " estados: demasiados para dibujarlo de forma legible (máximo "
                    + MAX_ESTADOS + "). Elige una sola regla para ver su diagrama; las tablas sí muestran todo.";
        } else {
            this.afd = afd;
            acomodar();
        }
        revalidate();
        repaint();
    }

    /** Capa = distancia (BFS) desde q0; dentro de cada capa, en orden de descubrimiento. */
    private void acomodar() {
        int n = afd.numEstados();
        int[] capa = new int[n];
        Arrays.fill(capa, -1);
        List<List<Integer>> capas = new ArrayList<>();
        Deque<Integer> cola = new ArrayDeque<>();
        capa[0] = 0;
        cola.add(0);
        while (!cola.isEmpty()) {
            int e = cola.poll();
            while (capas.size() <= capa[e]) capas.add(new ArrayList<>());
            capas.get(capa[e]).add(e);
            for (int d : afd.transicionesPorDestino(e).keySet()) {
                if (capa[d] < 0) {
                    capa[d] = capa[e] + 1;
                    cola.add(d);
                }
            }
        }
        int maxFilas = capas.stream().mapToInt(List::size).max().orElse(1);
        x = new int[n];
        y = new int[n];
        for (int c = 0; c < capas.size(); c++) {
            List<Integer> lista = capas.get(c);
            int desplazamiento = (maxFilas - lista.size()) * SEP_Y / 2;
            for (int i = 0; i < lista.size(); i++) {
                x[lista.get(i)] = MARGEN + 30 + c * SEP_X;
                y[lista.get(i)] = MARGEN + desplazamiento + i * SEP_Y;
            }
        }
        setPreferredSize(new Dimension(MARGEN * 2 + 60 + (capas.size() - 1) * SEP_X + 120,
                MARGEN * 2 + (maxFilas - 1) * SEP_Y + 60));
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        if (afd == null) {
            g.setColor(Color.DARK_GRAY);
            g.drawString(mensaje, 20, 30);
            return;
        }
        Font normal = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
        Font etiqueta = new Font(Font.MONOSPACED, Font.BOLD, 12);

        // flecha de inicio
        g.setColor(COLOR_LINEA);
        g.setStroke(new BasicStroke(1.5f));
        flecha(g, x[0] - RADIO - 45, y[0], x[0] - RADIO, y[0]);
        g.setFont(normal);
        g.drawString("inicio", x[0] - RADIO - 50, y[0] - 8);

        // transiciones
        for (int s = 0; s < afd.numEstados(); s++) {
            for (Map.Entry<Integer, List<ConjuntoCaracteres>> e : afd.transicionesPorDestino(s).entrySet()) {
                int d = e.getKey();
                String texto = AFD.unir(e.getValue()).toString();
                g.setColor(COLOR_LINEA);
                g.setStroke(new BasicStroke(1.3f));
                g.setFont(etiqueta);
                if (d == s) {
                    bucle(g, s, texto);
                } else {
                    boolean regreso = afd.transicionesPorDestino(d).containsKey(s) || x[d] <= x[s];
                    arco(g, s, d, texto, regreso);
                }
            }
        }

        // estados
        g.setFont(normal);
        for (int s = 0; s < afd.numEstados(); s++) {
            boolean fin = afd.aceptacion(s) >= 0;
            g.setColor(fin ? COLOR_FINAL : COLOR_ESTADO);
            g.fillOval(x[s] - RADIO, y[s] - RADIO, 2 * RADIO, 2 * RADIO);
            g.setColor(COLOR_LINEA);
            g.setStroke(new BasicStroke(1.6f));
            g.drawOval(x[s] - RADIO, y[s] - RADIO, 2 * RADIO, 2 * RADIO);
            if (fin) g.drawOval(x[s] - RADIO + 4, y[s] - RADIO + 4, 2 * RADIO - 8, 2 * RADIO - 8);
            String nombre = "q" + s;
            FontMetrics fm = g.getFontMetrics();
            g.drawString(nombre, x[s] - fm.stringWidth(nombre) / 2, y[s] + fm.getAscent() / 2 - 2);
        }
    }

    /** Transición entre dos estados distintos; si es de regreso se curva para no encimarse. */
    private void arco(Graphics2D g, int s, int d, String texto, boolean curvo) {
        double dx = x[d] - x[s], dy = y[d] - y[s];
        double largo = Math.hypot(dx, dy);
        double ux = dx / largo, uy = dy / largo;
        double x1 = x[s] + ux * RADIO, y1 = y[s] + uy * RADIO;
        double x2 = x[d] - ux * RADIO, y2 = y[d] - uy * RADIO;
        if (!curvo) {
            flecha(g, x1, y1, x2, y2);
            texto(g, texto, (x1 + x2) / 2, (y1 + y2) / 2 - 6);
            return;
        }
        // punto de control desplazado a la izquierda del sentido de la flecha
        double curva = Math.min(70, 25 + largo / 5);
        double cx = (x1 + x2) / 2 + uy * curva, cy = (y1 + y2) / 2 - ux * curva;
        g.draw(new QuadCurve2D.Double(x1, y1, cx, cy, x2, y2));
        cabeza(g, cx, cy, x2, y2);
        texto(g, texto, (x1 + 2 * cx + x2) / 4, (y1 + 2 * cy + y2) / 4 - 4);
    }

    private void bucle(Graphics2D g, int s, String texto) {
        int r = 14;
        g.drawArc(x[s] - r, y[s] - RADIO - 2 * r + 6, 2 * r, 2 * r, -30, 240);
        cabeza(g, x[s] + r * 0.2, y[s] - RADIO - 10, x[s] + r * 0.87 - 2, y[s] - RADIO + 2);
        texto(g, texto, x[s], y[s] - RADIO - 2 * r + 2);
    }

    private void flecha(Graphics2D g, double x1, double y1, double x2, double y2) {
        g.draw(new java.awt.geom.Line2D.Double(x1, y1, x2, y2));
        cabeza(g, x1, y1, x2, y2);
    }

    /** Punta de flecha en (x2, y2) apuntando en la dirección (x1, y1) → (x2, y2). */
    private void cabeza(Graphics2D g, double x1, double y1, double x2, double y2) {
        double ang = Math.atan2(y2 - y1, x2 - x1);
        int t = 9;
        Path2D p = new Path2D.Double();
        p.moveTo(x2, y2);
        p.lineTo(x2 - t * Math.cos(ang - 0.4), y2 - t * Math.sin(ang - 0.4));
        p.lineTo(x2 - t * Math.cos(ang + 0.4), y2 - t * Math.sin(ang + 0.4));
        p.closePath();
        g.fill(p);
    }

    private void texto(Graphics2D g, String texto, double cx, double cy) {
        FontMetrics fm = g.getFontMetrics();
        int w = fm.stringWidth(texto);
        g.setColor(new Color(255, 255, 255, 220));
        g.fillRect((int) cx - w / 2 - 2, (int) cy - fm.getAscent(), w + 4, fm.getHeight());
        g.setColor(COLOR_ETIQUETA);
        g.drawString(texto, (int) cx - w / 2, (int) cy);
        g.setColor(COLOR_LINEA);
    }
}
