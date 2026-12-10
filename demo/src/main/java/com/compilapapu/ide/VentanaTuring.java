package com.compilapapu.ide;

import com.compilapapu.lexico.AnalizadorLexico;
import com.compilapapu.lexico.TipoToken;
import com.compilapapu.lexico.Token;
import com.compilapapu.turing.EjemplosTuring;
import com.compilapapu.turing.MaquinaTuring;
import com.compilapapu.turing.Simulador;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.Timer;
import javax.swing.table.DefaultTableModel;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.function.Supplier;

/**
 * Simulador de Máquinas de Turing: se escribe (o elige) la definición de la
 * máquina, se pone una entrada en la cinta y se ejecuta paso a paso o de corrido,
 * viendo la cinta, el cabezal, la transición aplicada y las descripciones instantáneas.
 */
public class VentanaTuring extends JFrame {

    private static final Color COLOR_OK = new Color(0x1B5E20);
    private static final Color COLOR_MAL = new Color(0xC62828);

    private final Supplier<String> textoDelEditor;
    private final JComboBox<EjemplosTuring.Ejemplo> ejemplos = new JComboBox<>();
    private final JLabel descripcion = new JLabel(" ");
    private final JTextArea definicion = new JTextArea();
    private final JTextArea formal = new JTextArea();
    private final JTextField entrada = new JTextField(22);
    private final JLabel estadoLabel = new JLabel(" ");
    private final DefaultTableModel modeloDelta = new DefaultTableModel(
            new String[]{"Estado", "Lee", "→", "Estado nuevo", "Escribe", "Mueve"}, 0) {
        @Override public boolean isCellEditable(int f, int c) { return false; }
    };
    private final JTable tablaDelta = new JTable(modeloDelta);
    private final JTextArea historial = new JTextArea();
    private final Cinta cinta = new Cinta();
    private final JSlider velocidad = new JSlider(1, 20, 8);
    private final JButton botonEjecutar = new JButton("▶ Ejecutar");
    private final Timer reloj = new Timer(200, e -> avanzar());

    private MaquinaTuring maquina;
    private Simulador simulador;

    public VentanaTuring(JFrame padre, Supplier<String> textoDelEditor) {
        super("Simulador de Máquinas de Turing");
        this.textoDelEditor = textoDelEditor;
        setSize(1200, 760);
        setLocationRelativeTo(padre);

        for (EjemplosTuring.Ejemplo e : EjemplosTuring.todos()) ejemplos.addItem(e);
        ejemplos.addActionListener(e -> cargarEjemplo());

        JPanel arriba = new JPanel(new FlowLayout(FlowLayout.LEFT));
        arriba.add(new JLabel("Ejemplo:"));
        arriba.add(ejemplos);
        arriba.add(descripcion);

        // ---- izquierda: definición de la máquina
        definicion.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        definicion.setTabSize(4);
        formal.setEditable(false);
        formal.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        formal.setBackground(new Color(0xF5F5F5));
        formal.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        JButton aplicar = new JButton("Aplicar definición");
        aplicar.addActionListener(e -> aplicarDefinicion());
        JPanel panelDef = new JPanel(new BorderLayout(4, 4));
        panelDef.setBorder(BorderFactory.createTitledBorder("Definición  (estado, lee -> estado nuevo, escribe, L|R|S)"));
        panelDef.add(new JScrollPane(definicion), BorderLayout.CENTER);
        JPanel abajoDef = new JPanel(new BorderLayout());
        abajoDef.add(aplicar, BorderLayout.NORTH);
        abajoDef.add(formal, BorderLayout.CENTER);
        panelDef.add(abajoDef, BorderLayout.SOUTH);

        // ---- derecha: cinta, controles y resultados
        entrada.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        entrada.addActionListener(e -> reiniciar());
        JButton cargar = new JButton("Poner en la cinta");
        cargar.addActionListener(e -> reiniciar());
        JButton llaves = new JButton("Llaves del archivo abierto");
        llaves.setToolTipText("Pone en la cinta las { } del programa .ritmo del editor (sin contar las de cadenas y comentarios)");
        llaves.addActionListener(e -> llavesDelArchivo());
        JButton paso = new JButton("Paso ⏭");
        paso.addActionListener(e -> { reloj.stop(); botonEjecutar.setText("▶ Ejecutar"); avanzar(); });
        botonEjecutar.addActionListener(e -> alternarEjecucion());
        JButton reiniciar = new JButton("⟲ Reiniciar");
        reiniciar.addActionListener(e -> reiniciar());
        velocidad.addChangeListener(e -> reloj.setDelay(1000 / velocidad.getValue()));
        reloj.setDelay(1000 / velocidad.getValue());

        JPanel controles1 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        controles1.add(new JLabel("Entrada:"));
        controles1.add(entrada);
        controles1.add(cargar);
        controles1.add(llaves);
        JPanel controles2 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        controles2.add(paso);
        controles2.add(botonEjecutar);
        controles2.add(reiniciar);
        controles2.add(new JLabel("   Velocidad:"));
        controles2.add(velocidad);

        estadoLabel.setFont(estadoLabel.getFont().deriveFont(Font.BOLD, 14f));
        estadoLabel.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));

        JPanel panelCinta = new JPanel(new BorderLayout());
        panelCinta.add(controles1, BorderLayout.NORTH);
        panelCinta.add(cinta, BorderLayout.CENTER);
        JPanel sur = new JPanel(new BorderLayout());
        sur.add(controles2, BorderLayout.NORTH);
        sur.add(estadoLabel, BorderLayout.SOUTH);
        panelCinta.add(sur, BorderLayout.SOUTH);

        tablaDelta.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        tablaDelta.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        historial.setEditable(false);
        historial.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        JTabbedPane resultados = new JTabbedPane();
        resultados.addTab("Función de transición δ", new JScrollPane(tablaDelta));
        resultados.addTab("Descripciones instantáneas (α q β ⊢ ...)", new JScrollPane(historial));

        JPanel derecha = new JPanel(new BorderLayout());
        derecha.add(panelCinta, BorderLayout.NORTH);
        derecha.add(resultados, BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, panelDef, derecha);
        split.setDividerLocation(470);
        add(arriba, BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);

        cargarEjemplo();
    }

    // ------------------------------------------------------------------ acciones

    private void cargarEjemplo() {
        EjemplosTuring.Ejemplo e = (EjemplosTuring.Ejemplo) ejemplos.getSelectedItem();
        if (e == null) return;
        descripcion.setText(e.descripcion());
        definicion.setText(e.definicion());
        definicion.setCaretPosition(0);
        entrada.setText(e.entrada());
        aplicarDefinicion();
    }

    private void aplicarDefinicion() {
        reloj.stop();
        botonEjecutar.setText("▶ Ejecutar");
        try {
            maquina = MaquinaTuring.desdeTexto(definicion.getText());
        } catch (IllegalArgumentException ex) {
            maquina = null;
            simulador = null;
            formal.setText("Error en la definición:\n" + ex.getMessage());
            formal.setForeground(COLOR_MAL);
            modeloDelta.setRowCount(0);
            estadoLabel.setText(" ");
            cinta.repaint();
            return;
        }
        formal.setText(maquina.definicionFormal());
        formal.setForeground(Color.BLACK);
        modeloDelta.setRowCount(0);
        for (MaquinaTuring.Transicion t : maquina.transiciones()) {
            modeloDelta.addRow(new Object[]{t.estado(), String.valueOf(t.lee()), "→", t.siguiente(),
                    String.valueOf(t.escribe()), t.mueve() + " (" + t.mueve().descripcion() + ")"});
        }
        reiniciar();
    }

    private void llavesDelArchivo() {
        StringBuilder sb = new StringBuilder();
        for (Token t : new AnalizadorLexico(textoDelEditor.get()).analizar().getTokens()) {
            if (t.tipo() == TipoToken.LLAVE_IZQ) sb.append('{');
            else if (t.tipo() == TipoToken.LLAVE_DER) sb.append('}');
        }
        ejemplos.setSelectedItem(EjemplosTuring.LLAVES); // carga la máquina de llaves
        entrada.setText(sb.toString());
        reiniciar();
        historial.insert("Entrada tomada del archivo abierto: " + sb.length() + " llaves.\n\n", 0);
    }

    private void reiniciar() {
        reloj.stop();
        botonEjecutar.setText("▶ Ejecutar");
        if (maquina == null) return;
        String texto = entrada.getText();
        for (char c : texto.toCharArray()) {
            if (!maquina.alfabetoEntrada().isEmpty() && !maquina.alfabetoEntrada().contains(c)) {
                estadoLabel.setForeground(COLOR_MAL);
                estadoLabel.setText("El símbolo '" + c + "' no está en el alfabeto de entrada Σ = "
                        + maquina.alfabetoEntrada());
                simulador = null;
                cinta.repaint();
                return;
            }
        }
        simulador = new Simulador(maquina, texto);
        historial.setText("    " + simulador.descripcionInstantanea() + "\n");
        tablaDelta.clearSelection();
        actualizarEstado();
    }

    private void alternarEjecucion() {
        if (reloj.isRunning()) {
            reloj.stop();
            botonEjecutar.setText("▶ Ejecutar");
        } else if (simulador != null && simulador.resultado() == Simulador.Resultado.EJECUTANDO) {
            reloj.start();
            botonEjecutar.setText("⏸ Pausa");
        }
    }

    private void avanzar() {
        if (simulador == null || simulador.resultado() != Simulador.Resultado.EJECUTANDO) {
            reloj.stop();
            botonEjecutar.setText("▶ Ejecutar");
            return;
        }
        boolean avanzo = simulador.paso();
        if (avanzo) {
            MaquinaTuring.Transicion t = simulador.ultima();
            historial.append(" ⊢  " + simulador.descripcionInstantanea() + "        " + t + "\n");
            int fila = maquina.transiciones().indexOf(t);
            tablaDelta.setRowSelectionInterval(fila, fila);
            tablaDelta.scrollRectToVisible(tablaDelta.getCellRect(fila, 0, true));
        }
        if (simulador.resultado() != Simulador.Resultado.EJECUTANDO) {
            reloj.stop();
            botonEjecutar.setText("▶ Ejecutar");
            historial.append("\n" + textoResultado() + "\n");
        }
        actualizarEstado();
    }

    private void actualizarEstado() {
        if (simulador == null) return;
        String base = "Estado: " + simulador.estado() + "    Pasos: " + simulador.pasos()
                + "    Cabezal en la celda " + simulador.cabezal() + "    ";
        switch (simulador.resultado()) {
            case EJECUTANDO -> {
                estadoLabel.setForeground(Color.DARK_GRAY);
                estadoLabel.setText(base + "Lee '" + simulador.leer(simulador.cabezal()) + "'");
            }
            case ACEPTADA, RECHAZADA, LIMITE -> {
                estadoLabel.setForeground(simulador.resultado() == Simulador.Resultado.ACEPTADA ? COLOR_OK : COLOR_MAL);
                estadoLabel.setText(base + textoResultado());
            }
        }
        cinta.repaint();
    }

    private String textoResultado() {
        return switch (simulador.resultado()) {
            case ACEPTADA -> "✓ ACEPTADA: llegó al estado final " + simulador.estado()
                    + ".   Cinta: " + (simulador.contenido().isEmpty() ? "(vacía)" : simulador.contenido());
            case RECHAZADA -> "✗ RECHAZADA: no hay transición δ(" + simulador.estado() + ", "
                    + simulador.leer(simulador.cabezal()) + ") y " + simulador.estado() + " no es final.";
            case LIMITE -> "⚠ Se detuvo después de " + Simulador.LIMITE_PASOS + " pasos (¿la máquina nunca se detiene?).";
            case EJECUTANDO -> "";
        };
    }

    // ------------------------------------------------------------------ dibujo de la cinta

    /** La cinta: celdas alrededor del cabezal, con el cabezal marcado y el estado actual. */
    private class Cinta extends JPanel {
        private static final int CELDA = 40;

        Cinta() {
            setPreferredSize(new Dimension(600, 150));
            setBackground(Color.WHITE);
            setBorder(BorderFactory.createTitledBorder("Cinta"));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            if (simulador == null) return;
            Graphics2D g = (Graphics2D) g0;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int visibles = Math.max(5, (getWidth() - 40) / CELDA);
            int cabezal = simulador.cabezal();
            int primera = cabezal - visibles / 2;
            int x0 = (getWidth() - visibles * CELDA) / 2;
            int y0 = 38;
            Font simbolos = new Font(Font.MONOSPACED, Font.BOLD, 20);
            Font chica = new Font(Font.SANS_SERIF, Font.PLAIN, 10);
            for (int i = 0; i < visibles; i++) {
                int pos = primera + i;
                int x = x0 + i * CELDA;
                boolean actual = pos == cabezal;
                g.setColor(actual ? new Color(0xFFF59D) : new Color(0xFAFAFA));
                g.fillRect(x, y0, CELDA, CELDA);
                g.setColor(Color.GRAY);
                g.setStroke(new BasicStroke(1f));
                g.drawRect(x, y0, CELDA, CELDA);
                char c = simulador.leer(pos);
                g.setFont(simbolos);
                g.setColor(c == MaquinaTuring.BLANCO ? new Color(0xBDBDBD) : Color.BLACK);
                FontMetrics fm = g.getFontMetrics();
                String s = String.valueOf(c);
                g.drawString(s, x + (CELDA - fm.stringWidth(s)) / 2, y0 + (CELDA + fm.getAscent()) / 2 - 4);
                g.setFont(chica);
                g.setColor(Color.GRAY);
                g.drawString(String.valueOf(pos), x + 2, y0 + CELDA + 12);
            }
            // cabezal
            int xc = x0 + (cabezal - primera) * CELDA + CELDA / 2;
            g.setColor(new Color(0x1565C0));
            g.setStroke(new BasicStroke(2.5f));
            g.drawRect(x0 + (cabezal - primera) * CELDA, y0, CELDA, CELDA);
            int[] xs = {xc - 9, xc + 9, xc};
            int[] ys = {y0 - 16, y0 - 16, y0 - 3};
            g.fillPolygon(xs, ys, 3);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
            String est = simulador.estado();
            g.drawString(est, xc - g.getFontMetrics().stringWidth(est) / 2, y0 - 19);
        }
    }
}
