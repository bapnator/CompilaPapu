package com.compilapapu.ide;

import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Una pestaña de árbol: barra con qué parte mostrar, zoom, ε y vista gráfica o de lista;
 * el árbol en el centro; y abajo una explicación y la frontera (las hojas de izquierda a derecha).
 */
public class VistaArbol extends JPanel {

    /** Una parte del árbol que se puede elegir en "Mostrar" (el programa completo o una sentencia). */
    public record Parte(String etiqueta, ArbolGrafico.Nodo nodo) {
        @Override public String toString() { return etiqueta; }
    }

    /** Más hojas que esto: al compilar se muestra la primera sentencia en lugar del programa completo. */
    private static final int MAX_HOJAS_PROGRAMA = 70;

    private final ArbolGrafico grafico = new ArbolGrafico();
    private final JScrollPane scrollGrafico = new JScrollPane(grafico);
    private final JTree lista = new JTree(new DefaultMutableTreeNode(""));
    private final JPanel centro = new JPanel(new CardLayout());
    private final JComboBox<Parte> partes = new JComboBox<>();
    private final JCheckBox epsilon = new JCheckBox("Mostrar ε", true);
    private final JLabel textoZoom = new JLabel("100 %");
    private final JCheckBox botonLista = new JCheckBox("Ver como lista");
    private final JTextArea pie = new JTextArea();
    private final String explicacion;
    private final boolean conEpsilon;
    private boolean mostrandoLista;
    private boolean cambiandoPartes;
    private BiConsumer<Integer, Integer> irA = (l, c) -> { };

    /**
     * @param explicacion texto fijo del pie (qué es este árbol)
     * @param conEpsilon  si se ofrece la casilla para mostrar u ocultar ε
     * @param leyenda     clases de nodo que se explican en la barra
     */
    public VistaArbol(String explicacion, boolean conEpsilon, ArbolGrafico.Tipo... leyenda) {
        super(new BorderLayout());
        this.explicacion = explicacion;
        this.conEpsilon = conEpsilon;

        // ---- barra superior
        JPanel barra = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 3));
        barra.add(new JLabel("Mostrar:"));
        partes.setPrototypeDisplayValue(new Parte("Línea 000: xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx", null));
        partes.addActionListener(e -> { if (!cambiandoPartes) dibujarParteElegida(true); });
        barra.add(partes);
        if (conEpsilon) {
            epsilon.setToolTipText("Las ε son las producciones vacías (A → ε) que usó la derivación");
            epsilon.addActionListener(e -> {
                grafico.setMostrarEpsilon(epsilon.isSelected());
                if (mostrandoLista) llenarLista();
                actualizarPie();
            });
            barra.add(epsilon);
        }
        barra.add(boton("−", "Alejar (Ctrl + rueda)", () -> grafico.setZoom(grafico.getZoom() / 1.25, null)));
        textoZoom.setPreferredSize(new java.awt.Dimension(44, 20));
        textoZoom.setHorizontalAlignment(JLabel.CENTER);
        barra.add(textoZoom);
        barra.add(boton("+", "Acercar (Ctrl + rueda)", () -> grafico.setZoom(grafico.getZoom() * 1.25, null)));
        barra.add(boton("Ajustar", "Que todo el árbol quepa en la vista", grafico::ajustar));
        barra.add(boton("100 %", "Tamaño normal", () -> { grafico.setZoom(1.0, null); grafico.centrarRaiz(); }));
        botonLista.setToolTipText("Cambiar entre el dibujo del árbol y la lista desplegable");
        botonLista.addActionListener(e -> cambiarVista(botonLista.isSelected()));
        barra.add(botonLista);
        JPanel filaLeyenda = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 1));
        JLabel tituloLeyenda = new JLabel("Colores:");
        tituloLeyenda.setFont(tituloLeyenda.getFont().deriveFont(11f));
        filaLeyenda.add(tituloLeyenda);
        for (ArbolGrafico.Tipo t : leyenda) {
            JLabel l = new JLabel(t.nombre, new Muestra(t), JLabel.LEFT);
            l.setFont(l.getFont().deriveFont(11f));
            filaLeyenda.add(l);
        }
        JLabel consejo = new JLabel("   Arrastra para moverte · Ctrl + rueda: zoom · pasa el ratón sobre un nodo para ver el detalle · doble clic: ir al código");
        consejo.setFont(consejo.getFont().deriveFont(Font.ITALIC, 11f));
        consejo.setForeground(new Color(0x757575));
        filaLeyenda.add(consejo);
        JPanel arriba = new JPanel(new BorderLayout());
        arriba.add(barra, BorderLayout.NORTH);
        arriba.add(filaLeyenda, BorderLayout.SOUTH);
        grafico.setAlCambiarZoom(() -> textoZoom.setText(Math.round(grafico.getZoom() * 100) + " %"));

        // ---- centro: gráfico o lista
        scrollGrafico.getVerticalScrollBar().setUnitIncrement(24);
        scrollGrafico.getHorizontalScrollBar().setUnitIncrement(24);
        scrollGrafico.getViewport().setBackground(Color.WHITE);
        lista.setLargeModel(true);   // calcula el ancho de cada fila al pintarla: no corta los textos
        lista.setRowHeight(22);
        lista.setCellRenderer(new RenderLista());
        lista.setToolTipText("");
        lista.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() != 2) return;
                TreePath ruta = lista.getPathForLocation(e.getX(), e.getY());
                if (ruta == null) return;
                Object dato = ((DefaultMutableTreeNode) ruta.getLastPathComponent()).getUserObject();
                if (dato instanceof ArbolGrafico.Nodo n && n.linea() > 0) irA.accept(n.linea(), n.columna());
            }
        });
        centro.add(scrollGrafico, "grafico");
        centro.add(new JScrollPane(lista), "lista");

        // ---- pie: explicación y frontera
        pie.setEditable(false);
        pie.setLineWrap(true);
        pie.setWrapStyleWord(true);
        pie.setRows(3);
        pie.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        pie.setBackground(new Color(0xFAFAFA));
        pie.setMargin(new Insets(4, 8, 4, 8));

        add(arriba, BorderLayout.NORTH);
        add(centro, BorderLayout.CENTER);
        JScrollPane scrollPie = new JScrollPane(pie, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPie.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(0xDDDDDD)));
        add(scrollPie, BorderLayout.SOUTH);
        limpiar("(compila para ver el árbol)");
    }

    public void setIrA(BiConsumer<Integer, Integer> accion) {
        this.irA = accion;
        grafico.setIrA(accion);
    }

    public void limpiar(String mensaje) {
        cambiandoPartes = true;
        partes.removeAllItems();
        cambiandoPartes = false;
        grafico.mostrar(null);
        lista.setModel(new DefaultTreeModel(new DefaultMutableTreeNode(mensaje)));
        pie.setText(mensaje + "\n" + explicacion);
    }

    /**
     * Muestra un árbol nuevo.
     *
     * @param lista la primera parte es el programa completo; las demás, cada sentencia
     * @param aviso texto extra para el pie (por ejemplo, si hubo errores); puede ser null
     */
    public void mostrar(List<Parte> lista, String aviso) {
        cambiandoPartes = true;
        partes.removeAllItems();
        for (Parte p : lista) partes.addItem(p);
        // un programa grande no se lee completo: se empieza por su primera sentencia
        if (lista.size() > 1 && contarHojas(lista.get(0).nodo()) > MAX_HOJAS_PROGRAMA) partes.setSelectedIndex(1);
        cambiandoPartes = false;
        this.aviso = aviso;
        dibujarParteElegida(true);
    }

    private String aviso;

    private void dibujarParteElegida(boolean reiniciarZoom) {
        Parte p = (Parte) partes.getSelectedItem();
        grafico.mostrar(p == null ? null : p.nodo());
        if (reiniciarZoom) grafico.setZoom(1.0, null);
        SwingUtilities.invokeLater(grafico::centrarRaiz);
        if (mostrandoLista) llenarLista();
        actualizarPie();
    }

    private void cambiarVista(boolean aLista) {
        mostrandoLista = aLista;
        if (aLista) llenarLista();
        ((CardLayout) centro.getLayout()).show(centro, aLista ? "lista" : "grafico");
    }

    private void llenarLista() {
        Parte p = (Parte) partes.getSelectedItem();
        if (p == null) return;
        lista.setModel(new DefaultTreeModel(nodoLista(p.nodo())));
        for (int i = 0; i < lista.getRowCount() && i < 800; i++) lista.expandRow(i);
    }

    private DefaultMutableTreeNode nodoLista(ArbolGrafico.Nodo n) {
        DefaultMutableTreeNode r = new DefaultMutableTreeNode(n);
        for (ArbolGrafico.Nodo h : n.hijos()) {
            if (!epsilon.isSelected() && conEpsilon && h.tipo() == ArbolGrafico.Tipo.EPSILON) continue;
            r.add(nodoLista(h));
        }
        return r;
    }

    private void actualizarPie() {
        Parte p = (Parte) partes.getSelectedItem();
        StringBuilder s = new StringBuilder();
        if (aviso != null) s.append(aviso).append('\n');
        if (p != null) {
            int[] cuenta = new int[3];   // nodos, hojas, ε
            List<String> frontera = new ArrayList<>();
            recorrer(p.nodo(), cuenta, frontera);
            s.append(cuenta[0]).append(" nodos · ").append(cuenta[1]).append(" hojas");
            if (conEpsilon) {
                // en un árbol de derivación las hojas, de izquierda a derecha, son exactamente los tokens
                s.append(" (").append(cuenta[2]).append(" son ε).   Frontera (las hojas de izquierda a derecha, sin las ε; ")
                 .append("es el mismo texto del programa):  ")
                 .append(frontera.isEmpty() ? "(vacía)" : String.join(" ", frontera));
            } else {
                s.append('.');
            }
            s.append('\n');
        }
        s.append(explicacion);
        pie.setText(s.toString());
        pie.setCaretPosition(0);
    }

    private static void recorrer(ArbolGrafico.Nodo n, int[] cuenta, List<String> frontera) {
        cuenta[0]++;
        if (n.esHoja()) {
            cuenta[1]++;
            if (n.tipo() == ArbolGrafico.Tipo.EPSILON) cuenta[2]++;
            else if (frontera.size() < 400) {
                // un token que faltaba no está en el programa: se marca aparte
                frontera.add(n.tipo() == ArbolGrafico.Tipo.ERROR ? "‹falta " + n.titulo() + "›" : n.titulo());
            }
        }
        for (ArbolGrafico.Nodo h : n.hijos()) recorrer(h, cuenta, frontera);
    }

    private static int contarHojas(ArbolGrafico.Nodo n) {
        if (n.esHoja()) return 1;
        int s = 0;
        for (ArbolGrafico.Nodo h : n.hijos()) s += contarHojas(h);
        return s;
    }

    private static JButton boton(String texto, String ayuda, Runnable accion) {
        JButton b = new JButton(texto);
        b.setToolTipText(ayuda);
        b.setMargin(new Insets(2, 8, 2, 8));
        b.addActionListener(e -> accion.run());
        return b;
    }

    /** Cuadrito de color para la leyenda y la lista. */
    private static final class Muestra implements Icon {
        private final ArbolGrafico.Tipo tipo;

        Muestra(ArbolGrafico.Tipo tipo) { this.tipo = tipo; }

        @Override public void paintIcon(Component c, Graphics g0, int x, int y) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(tipo.relleno());
            g.fillRoundRect(x, y + 1, 14, 12, 5, 5);
            g.setColor(tipo.borde());
            g.drawRoundRect(x, y + 1, 14, 12, 5, 5);
            g.dispose();
        }

        @Override public int getIconWidth() { return 15; }
        @Override public int getIconHeight() { return 14; }
    }

    /** Renglón de la vista de lista: cuadrito de color, título y detalle. */
    private static final class RenderLista extends DefaultTreeCellRenderer {
        @Override
        public Component getTreeCellRendererComponent(javax.swing.JTree arbol, Object valor, boolean sel, boolean expandido,
                                                      boolean hoja, int fila, boolean foco) {
            super.getTreeCellRendererComponent(arbol, valor, sel, expandido, hoja, fila, foco);
            Object dato = ((DefaultMutableTreeNode) valor).getUserObject();
            if (dato instanceof ArbolGrafico.Nodo n) {
                setIcon(new Muestra(n.tipo()));
                String detalle = n.detalle() == null ? "" : "   <font color='#607D8B'>" + escapar(n.detalle()) + "</font>";
                String posicion = n.linea() > 0 && n.esHoja() ? "   <font color='#9E9E9E'>[" + n.linea() + ":" + n.columna() + "]</font>" : "";
                String titulo = n.tipo() == ArbolGrafico.Tipo.TERMINAL ? "<tt><b>" + escapar(n.titulo()) + "</b></tt>" : "<b>" + escapar(n.titulo()) + "</b>";
                setText("<html>" + titulo + detalle + posicion + "</html>");
                setToolTipText(n.ayuda());
            } else {
                setIcon(null);
            }
            return this;
        }

        private static String escapar(String s) {
            return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        }
    }
}
