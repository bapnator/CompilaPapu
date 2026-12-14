package com.compilapapu.ide;

import com.compilapapu.gramatica.Ambiguedad;
import com.compilapapu.gramatica.AnalisisLL1;
import com.compilapapu.gramatica.CYK;
import com.compilapapu.gramatica.EjemplosGramatica;
import com.compilapapu.gramatica.FormaNormalChomsky;
import com.compilapapu.gramatica.Gramatica;
import com.compilapapu.lexico.AnalizadorLexico;
import com.compilapapu.lexico.TipoToken;
import com.compilapapu.lexico.Token;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Laboratorio de gramáticas: se escribe (o se elige) una gramática y se calcula
 * FIRST, FOLLOW y la matriz predictiva LL(1), se estudia su ambigüedad, se convierte a
 * forma normal de Chomsky y se prueban cadenas con el algoritmo CYK.
 */
public class VentanaGramatica extends JFrame {

    private static final Color COLOR_CONFLICTO = new Color(0xFFCDD2);
    private static final Color COLOR_CELDA = new Color(0xE8F5E9);
    private static final Color COLOR_OK = new Color(0x1B5E20);
    private static final Color COLOR_MAL = new Color(0xC62828);
    private static final Font MONO = new Font(Font.MONOSPACED, Font.PLAIN, 13);

    private static final int TAB_AMBIGUEDAD = 3, TAB_CADENA = 5;

    private final Supplier<String> textoDelEditor;
    private final JComboBox<EjemplosGramatica.Ejemplo> ejemplos = new JComboBox<>(
            EjemplosGramatica.todos().toArray(new EjemplosGramatica.Ejemplo[0]));
    private final JTextArea editor = new JTextArea();
    private final JLabel resumen = new JLabel(" ");
    private final JTabbedPane pestanas = new JTabbedPane();

    // pestaña de cadenas
    private final JTextField cadena = new JTextField();
    private final JLabel resultadoCadena = new JLabel(" ");
    private final DefaultTableModel modeloCYK = modelo();
    private final JTable tablaCYK = new JTable(modeloCYK);
    private final JTree arbol1 = new JTree(new DefaultMutableTreeNode(""));
    private final JTree arbol2 = new JTree(new DefaultMutableTreeNode(""));
    private final JLabel tituloArbol1 = new JLabel("Árbol 1");
    private final JLabel tituloArbol2 = new JLabel("Árbol 2");

    private Gramatica gramatica;
    private Gramatica fnc;
    private boolean cykAcepta;

    public VentanaGramatica(JFrame padre) {
        this(padre, () -> "");
    }

    public VentanaGramatica(JFrame padre, Supplier<String> textoDelEditor) {
        super("Gramáticas: LL(1), ambigüedad, forma normal de Chomsky y CYK");
        this.textoDelEditor = textoDelEditor;
        setSize(1300, 800);
        setLocationRelativeTo(padre);

        // ---- arriba: ejemplos y botón
        JButton analizar = new JButton("Analizar gramática");
        analizar.addActionListener(e -> analizar());
        ejemplos.addActionListener(e -> cargarEjemplo());
        JPanel barra = new JPanel(new FlowLayout(FlowLayout.LEFT));
        barra.add(new JLabel("Ejemplo:"));
        barra.add(ejemplos);
        barra.add(analizar);
        resumen.setFont(resumen.getFont().deriveFont(Font.BOLD));
        resumen.setBorder(BorderFactory.createEmptyBorder(0, 8, 6, 8));
        JPanel arriba = new JPanel(new BorderLayout());
        arriba.add(barra, BorderLayout.NORTH);
        arriba.add(resumen, BorderLayout.CENTER);

        // ---- izquierda: editor de la gramática
        editor.setFont(MONO);
        editor.setTabSize(4);
        JPanel izquierda = new JPanel(new BorderLayout());
        JLabel ayuda = new JLabel("<html><b>Gramática (BNF), editable.</b> Una producción por línea: "
                + "<tt>A → α | β</tt> (o <tt>-&gt;</tt>); <tt>ε</tt> es la cadena vacía; <tt>#</tt> comenta. "
                + "No terminales: los que están a la izquierda.</html>");
        ayuda.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        izquierda.add(ayuda, BorderLayout.NORTH);
        izquierda.add(new JScrollPane(editor), BorderLayout.CENTER);

        // ---- derecha: pestañas
        pestanas.addTab("Producciones", new JScrollPane());
        pestanas.addTab("FIRST y FOLLOW", new JScrollPane());
        pestanas.addTab("Matriz predictiva M[A, a]", new JScrollPane());
        pestanas.addTab("Ambigüedad", new JScrollPane());
        pestanas.addTab("Forma normal de Chomsky", new JScrollPane());
        pestanas.addTab("Probar cadena (CYK y árboles)", panelCadena());

        JSplitPane division = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, izquierda, pestanas);
        division.setDividerLocation(400);
        add(arriba, BorderLayout.NORTH);
        add(division, BorderLayout.CENTER);
        cargarEjemplo();
    }

    /** Carga la gramática de .ritmo y abre la pestaña de la matriz predictiva LL(1). */
    public VentanaGramatica mostrarMatrizRitmo() {
        if (ejemplos.getSelectedItem() != EjemplosGramatica.RITMO) {
            ejemplos.setSelectedItem(EjemplosGramatica.RITMO);   // dispara cargarEjemplo()
        }
        pestanas.setSelectedIndex(2);
        return this;
    }

    private void cargarEjemplo() {
        EjemplosGramatica.Ejemplo e = (EjemplosGramatica.Ejemplo) ejemplos.getSelectedItem();
        if (e == null) return;
        editor.setText(e.texto().strip() + "\n");
        editor.setCaretPosition(0);
        cadena.setText(e.cadena());
        analizar();
    }

    // ================================================================== análisis de la gramática

    private void analizar() {
        try {
            gramatica = Gramatica.desdeTexto(editor.getText());
        } catch (IllegalArgumentException ex) {
            gramatica = null;
            fnc = null;
            resumen.setForeground(COLOR_MAL);
            resumen.setText("✗ La gramática no se pudo leer: " + ex.getMessage());
            return;
        }
        Gramatica g = gramatica;
        AnalisisLL1 ll1 = new AnalisisLL1(g);
        FormaNormalChomsky.Resultado conversion = FormaNormalChomsky.convertir(g);
        fnc = conversion.fnc();

        resumen.setForeground(ll1.esLL1() ? COLOR_OK : COLOR_MAL);
        resumen.setText(String.format("G = (V, T, P, S):  %d no terminales,  %d terminales,  %d producciones,  S = %s.     %s",
                g.noTerminales().size(), g.terminales().size(), g.producciones().size(), g.inicial(),
                ll1.esLL1() ? "✓ Es LL(1): la matriz no tiene conflictos, así que no es ambigua."
                        : "✗ No es LL(1): " + ll1.conflictos().size() + " conflicto(s) en la matriz (ver pestaña Ambigüedad)."));

        pestanas.setComponentAt(0, new JScrollPane(tablaProducciones(g)));
        pestanas.setComponentAt(1, new JScrollPane(tablaFirstFollow(g, ll1)));
        pestanas.setComponentAt(2, new JScrollPane(tablaMatriz(g, ll1)));
        pestanas.setComponentAt(TAB_AMBIGUEDAD, panelAmbiguedad(g, ll1));
        pestanas.setComponentAt(4, panelFNC(g, conversion));
        probarCadena();
    }

    private static JTable tablaProducciones(Gramatica g) {
        DefaultTableModel m = modelo("#", "No terminal", "→", "Cuerpo");
        for (Gramatica.Produccion p : g.producciones()) m.addRow(new Object[]{p.numero(), p.izquierda(), "→", p.cuerpo()});
        JTable t = tabla(m);
        t.getColumnModel().getColumn(0).setMaxWidth(50);
        t.getColumnModel().getColumn(1).setPreferredWidth(160);
        t.getColumnModel().getColumn(2).setMaxWidth(30);
        t.getColumnModel().getColumn(3).setPreferredWidth(620);
        return t;
    }

    private static JTable tablaFirstFollow(Gramatica g, AnalisisLL1 ll1) {
        DefaultTableModel m = modelo("No terminal", "FIRST", "FOLLOW");
        for (String a : g.noTerminales()) {
            m.addRow(new Object[]{a, conjunto(ll1.first(a)), conjunto(ll1.follow(a))});
        }
        JTable t = tabla(m);
        t.getColumnModel().getColumn(0).setPreferredWidth(160);
        t.getColumnModel().getColumn(1).setPreferredWidth(400);
        t.getColumnModel().getColumn(2).setPreferredWidth(460);
        return t;
    }

    private static JTable tablaMatriz(Gramatica g, AnalisisLL1 ll1) {
        List<String> columnas = ll1.columnas();
        String[] encabezado = new String[columnas.size() + 1];
        encabezado[0] = "A \\ a";
        for (int i = 0; i < columnas.size(); i++) encabezado[i + 1] = columnas.get(i);
        DefaultTableModel m = modelo(encabezado);
        for (String a : g.noTerminales()) {
            Object[] fila = new Object[encabezado.length];
            fila[0] = a;
            for (int i = 0; i < columnas.size(); i++) {
                List<Integer> celda = ll1.celda(a, columnas.get(i));
                fila[i + 1] = celda.isEmpty() ? "" : celda.stream().map(String::valueOf).collect(Collectors.joining(","));
            }
            m.addRow(fila);
        }
        JTable t = new JTable(m) {
            @Override
            public String getToolTipText(java.awt.event.MouseEvent e) {
                int f = rowAtPoint(e.getPoint()), c = columnAtPoint(e.getPoint());
                if (f < 0 || c <= 0) return null;
                Object v = getValueAt(f, c);
                if (v == null || v.toString().isEmpty()) return "Error sintáctico: " + getValueAt(f, 0) + " no puede empezar con " + getColumnName(c);
                StringBuilder sb = new StringBuilder("<html>");
                for (String n : v.toString().split(",")) {
                    sb.append(n).append(". ").append(g.producciones().get(Integer.parseInt(n) - 1)).append("<br>");
                }
                return sb.append("</html>").toString();
            }
        };
        t.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        t.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        t.getTableHeader().setReorderingAllowed(false);
        t.getColumnModel().getColumn(0).setPreferredWidth(150);
        for (int i = 1; i < encabezado.length; i++) {
            t.getColumnModel().getColumn(i).setPreferredWidth(Math.max(40, encabezado[i].length() * 8));
        }
        t.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tb, Object v, boolean sel, boolean foco, int f, int c) {
                super.getTableCellRendererComponent(tb, v, sel, foco, f, c);
                setHorizontalAlignment(c == 0 ? LEFT : CENTER);
                if (!sel) {
                    String s = v == null ? "" : v.toString();
                    setBackground(c == 0 || s.isEmpty() ? Color.WHITE : s.contains(",") ? COLOR_CONFLICTO : COLOR_CELDA);
                }
                return this;
            }
        });
        return t;
    }

    // ================================================================== ambigüedad

    private Component panelAmbiguedad(Gramatica g, AnalisisLL1 ll1) {
        StringBuilder sb = new StringBuilder();
        sb.append("AMBIGÜEDAD\n\n");
        sb.append("Una gramática es ambigua si alguna cadena tiene dos árboles de derivación distintos\n")
          .append("(o, lo que es lo mismo, dos derivaciones por la izquierda). Decidirlo para cualquier\n")
          .append("gramática es imposible (es un problema indecidible), pero aquí se usan tres herramientas:\n\n");

        // 1. LL(1)
        sb.append("1. Prueba LL(1)\n");
        if (ll1.esLL1()) {
            sb.append("   ✓ La matriz predictiva no tiene conflictos: la gramática es LL(1).\n")
              .append("     Toda gramática LL(1) es NO ambigua: para cada cadena, la matriz elige una sola\n")
              .append("     producción en cada paso, así que hay una sola derivación por la izquierda.\n\n");
        } else {
            sb.append("   ✗ No es LL(1). Conflictos en la matriz (celdas en rojo):\n");
            for (String c : ll1.conflictos()) sb.append("       ").append(c).append('\n');
            Set<String> recursivos = Ambiguedad.recursivosPorLaIzquierda(g);
            Map<String, String> sinFactorizar = Ambiguedad.sinFactorizar(g);
            sb.append("   Causas posibles:\n");
            if (!recursivos.isEmpty()) {
                sb.append("     • Recursión por la izquierda en ").append(String.join(", ", recursivos))
                  .append(" (A ⇒+ A α). Se elimina reescribiendo A → A α | β como A → β A', A' → α A' | ε.\n");
            }
            for (Map.Entry<String, String> e : sinFactorizar.entrySet()) {
                sb.append("     • ").append(e.getKey()).append(" tiene dos producciones que empiezan con ").append(e.getValue())
                  .append(": falta factorizar por la izquierda (A → α β1 | α β2  ⇒  A → α A', A' → β1 | β2).\n");
            }
            sb.append("   ¡Ojo! No ser LL(1) NO significa ser ambigua. Por ejemplo, \"Expresiones con precedencia\"\n")
              .append("   no es LL(1) (tiene recursión por la izquierda) pero no es ambigua. En cambio, una gramática\n")
              .append("   ambigua nunca es LL(1).\n\n");
        }

        // 2. búsqueda
        sb.append("2. Búsqueda automática de una cadena ambigua\n");
        Ambiguedad.Testigo testigo = null;
        if (ll1.esLL1()) {
            sb.append("   No hace falta: ya se demostró que no es ambigua.\n\n");
        } else {
            int largo = 8;
            Ambiguedad.Busqueda b = Ambiguedad.buscar(g, largo, 60_000);
            testigo = b.testigo();
            if (testigo != null) {
                sb.append("   ✗ LA GRAMÁTICA ES AMBIGUA. La cadena\n\n         ")
                  .append(testigo.cadena().isEmpty() ? "ε (la cadena vacía)" : String.join(" ", testigo.cadena()))
                  .append("\n\n   tiene (al menos) dos derivaciones por la izquierda distintas:\n\n");
                List<String> d1 = testigo.derivacion1(), d2 = testigo.derivacion2();
                int ancho = d1.stream().mapToInt(String::length).max().orElse(0) + 4;
                sb.append("     ").append(rellenar("Derivación 1", ancho)).append("Derivación 2\n");
                for (int i = 0; i < Math.max(d1.size(), d2.size()); i++) {
                    sb.append("     ").append(rellenar(i < d1.size() ? d1.get(i) : "", ancho))
                      .append(i < d2.size() ? d2.get(i) : "").append('\n');
                }
                sb.append("\n   Con el botón de arriba se ven sus dos árboles en la pestaña \"Probar cadena\".\n\n");
            } else {
                sb.append("   No se encontró ninguna cadena ambigua de hasta ").append(largo).append(" símbolos (")
                  .append(b.formas()).append(" formas sentenciales exploradas")
                  .append(b.completa() ? ", todas" : "; la búsqueda se cortó por el límite").append(").\n")
                  .append("   Esto NO demuestra que no sea ambigua: podría haber una cadena ambigua más larga.\n\n");
            }
        }

        // 3. contar árboles
        sb.append("3. Contar árboles de una cadena\n")
          .append("   En la pestaña \"Probar cadena\" se cuentan los árboles de derivación de cualquier cadena\n")
          .append("   (de hasta ").append(Ambiguedad.MAX_ENTRADA).append(" símbolos) con la gramática original. Dos o más = ambigua.\n");

        JScrollPane area = new JScrollPane(areaDeTexto(sb.toString()));
        if (testigo == null) return area;
        String ambigua = String.join(" ", testigo.cadena());
        JButton ver = new JButton("Ver los árboles de la cadena ambigua: " + (ambigua.isEmpty() ? "ε" : ambigua));
        ver.addActionListener(e -> {
            cadena.setText(ambigua);
            probarCadena();
            pestanas.setSelectedIndex(TAB_CADENA);
        });
        JPanel p = new JPanel(new BorderLayout());
        JPanel arriba = new JPanel(new FlowLayout(FlowLayout.LEFT));
        arriba.add(ver);
        p.add(arriba, BorderLayout.NORTH);
        p.add(area, BorderLayout.CENTER);
        return p;
    }

    // ================================================================== FNC

    private static JScrollPane panelFNC(Gramatica g, FormaNormalChomsky.Resultado r) {
        StringBuilder sb = new StringBuilder();
        sb.append("FORMA NORMAL DE CHOMSKY: todas las producciones de la forma A → B C o A → a\n")
          .append("(y S → ε solo si ε ∈ L(G)). Genera el mismo lenguaje que la gramática original.\n\n");
        if (r.fnc() == null) {
            sb.append("✗ El lenguaje de esta gramática es vacío: ").append(g.inicial())
              .append(" no deriva ninguna cadena de terminales, así que no hay FNC.\n\n");
        } else {
            sb.append(String.format("%d producciones  →  %d producciones en FNC  (%d no terminales).   Verificación: %s%n%n",
                    g.producciones().size(), r.fnc().producciones().size(), r.fnc().noTerminales().size(),
                    FormaNormalChomsky.estaEnFNC(r.fnc()) ? "✓ todas cumplen la forma" : "✗ hay producciones que no cumplen"));
        }
        for (FormaNormalChomsky.Paso p : r.pasos()) {
            sb.append("──────── ").append(p.titulo()).append("   (").append(p.producciones()).append(" producciones)\n")
              .append(p.explicacion().strip()).append("\n\n")
              .append(sangrar(p.gramatica())).append('\n');
        }
        return new JScrollPane(areaDeTexto(sb.toString()));
    }

    // ================================================================== probar cadena

    private JPanel panelCadena() {
        cadena.setFont(MONO);
        cadena.addActionListener(e -> probarCadena());
        JButton probar = new JButton("Probar");
        probar.addActionListener(e -> probarCadena());
        JButton delArchivo = new JButton("Tokens del archivo abierto");
        delArchivo.setToolTipText("Pasa el programa del editor por el analizador léxico y usa los nombres de sus tokens "
                + "(sirve con la gramática de .ritmo)");
        delArchivo.addActionListener(e -> {
            List<String> nombres = new ArrayList<>();
            for (Token t : new AnalizadorLexico(textoDelEditor.get()).analizar().getTokens()) {
                if (t.tipo() != TipoToken.COMENTARIO) nombres.add(t.tipo().name());
            }
            if (nombres.isEmpty() || !nombres.get(nombres.size() - 1).equals(TipoToken.FIN.name())) nombres.add(TipoToken.FIN.name());
            cadena.setText(String.join(" ", nombres));
            probarCadena();
        });

        JPanel entrada = new JPanel(new BorderLayout(6, 0));
        entrada.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        entrada.add(new JLabel("Cadena w (terminales separados por espacios):"), BorderLayout.WEST);
        entrada.add(cadena, BorderLayout.CENTER);
        JPanel botones = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        botones.add(probar);
        botones.add(delArchivo);
        entrada.add(botones, BorderLayout.EAST);

        resultadoCadena.setFont(resultadoCadena.getFont().deriveFont(Font.BOLD));
        resultadoCadena.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        JPanel norte = new JPanel(new BorderLayout());
        norte.add(entrada, BorderLayout.NORTH);
        norte.add(resultadoCadena, BorderLayout.CENTER);

        tablaCYK.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        tablaCYK.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        tablaCYK.getTableHeader().setReorderingAllowed(false);
        tablaCYK.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foco, int f, int c) {
                super.getTableCellRendererComponent(t, v, sel, foco, f, c);
                if (!sel) {
                    boolean cima = c == 1 && f == 0;   // V[1, n]: la cima de la pirámide
                    setBackground(c == 0 ? new Color(0xEEEEEE) : cima ? (cykAcepta ? COLOR_CELDA : COLOR_CONFLICTO) : Color.WHITE);
                    setForeground("∅".equals(v) ? Color.GRAY : Color.BLACK);
                }
                return this;
            }
        });
        JPanel panelTabla = new JPanel(new BorderLayout());
        JLabel explicacion = new JLabel("<html>Tabla CYK con la gramática en FNC: la fila <i>l</i>, columna <i>i</i> tiene los no terminales "
                + "que derivan los <i>l</i> símbolos que empiezan en la posición <i>i</i>. w ∈ L(G) si el símbolo inicial está en la celda de arriba, V[1, n].</html>");
        explicacion.setBorder(BorderFactory.createEmptyBorder(2, 6, 4, 6));
        panelTabla.add(explicacion, BorderLayout.NORTH);
        panelTabla.add(new JScrollPane(tablaCYK), BorderLayout.CENTER);

        arbol1.setFont(MONO);
        arbol2.setFont(MONO);
        JPanel arboles = new JPanel(new GridLayout(1, 2, 6, 0));
        arboles.add(conTitulo(tituloArbol1, new JScrollPane(arbol1)));
        arboles.add(conTitulo(tituloArbol2, new JScrollPane(arbol2)));

        JSplitPane centro = new JSplitPane(JSplitPane.VERTICAL_SPLIT, panelTabla, arboles);
        centro.setResizeWeight(0.45);
        centro.setDividerLocation(260);
        JPanel p = new JPanel(new BorderLayout());
        p.add(norte, BorderLayout.NORTH);
        p.add(centro, BorderLayout.CENTER);
        return p;
    }

    private void probarCadena() {
        List<String> w = new ArrayList<>();
        for (String s : cadena.getText().strip().split("\\s+")) if (!s.isEmpty() && !s.equals(Gramatica.EPSILON)) w.add(s);
        modeloCYK.setRowCount(0);
        modeloCYK.setColumnCount(0);
        arbol1.setModel(new DefaultTreeModel(new DefaultMutableTreeNode("")));
        arbol2.setModel(new DefaultTreeModel(new DefaultMutableTreeNode("")));
        tituloArbol1.setText("Árbol 1");
        tituloArbol2.setText("Árbol 2");
        if (gramatica == null) return;

        // ---- CYK con la FNC
        StringBuilder texto = new StringBuilder();
        String nombreW = w.isEmpty() ? "ε" : "w (" + w.size() + " símbolos)";
        if (fnc == null) {
            cykAcepta = false;
            texto.append("✗ L(G) es vacío: ninguna cadena pertenece.");
        } else {
            CYK.Resultado r = CYK.analizar(fnc, w);
            cykAcepta = r.acepta();
            llenarTablaCYK(r);
            texto.append(r.acepta() ? "✓ CYK: " + nombreW + " ∈ L(G)" : "✗ CYK: " + nombreW + " ∉ L(G)");
            texto.append(w.isEmpty() ? (r.acepta() ? " (hay " + fnc.inicial() + " → ε)" : "")
                    : (r.acepta() ? " porque " : " porque no ") + fnc.inicial() + " ∈ V[1, " + w.size() + "]");
        }

        // ---- árboles con la gramática original
        if (w.size() > Ambiguedad.MAX_ENTRADA) {
            texto.append(".     La cadena es muy larga para contar árboles (máx. ").append(Ambiguedad.MAX_ENTRADA).append(" símbolos).");
        } else if (cykAcepta) {
            Ambiguedad.Conteo c = Ambiguedad.contarArboles(gramatica, w);
            texto.append(".     Con la gramática original tiene ").append(c.descripcion());
            texto.append(c.ambigua() ? "  →  la gramática es AMBIGUA." : ".");
            List<Ambiguedad.Arbol> ej = c.ejemplos();
            if (!ej.isEmpty()) mostrarArbol(arbol1, ej.get(0));
            if (ej.size() > 1) mostrarArbol(arbol2, ej.get(1));
            tituloArbol1.setText(ej.isEmpty() ? "Árbol 1" : "Árbol 1:  " + ej.get(0).comoTexto());
            tituloArbol2.setText(ej.size() > 1 ? "Árbol 2:  " + ej.get(1).comoTexto()
                    : c.infinitos() ? "Árbol 2: hay un ciclo A ⇒+ A, así que hay infinitos árboles"
                    : "Árbol 2: no hay (solo un árbol)");
        }
        resultadoCadena.setForeground(cykAcepta ? COLOR_OK : COLOR_MAL);
        resultadoCadena.setText(texto.toString());
    }

    private void llenarTablaCYK(CYK.Resultado r) {
        int n = r.entrada().size();
        modeloCYK.addColumn("l \\ i");
        for (int i = 0; i < n; i++) modeloCYK.addColumn((i + 1) + ": " + r.entrada().get(i));
        // filas de la más larga (arriba, V[1,n]) a la más corta: se lee como una pirámide
        for (int l = n; l >= 1; l--) {
            Object[] fila = new Object[n + 1];
            fila[0] = "l = " + l;
            List<Set<String>> celdas = r.tabla().get(l - 1);
            for (int i = 0; i < n; i++) {
                fila[i + 1] = i < celdas.size() ? (celdas.get(i).isEmpty() ? "∅" : String.join(", ", celdas.get(i))) : "";
            }
            modeloCYK.addRow(fila);
        }
        for (int c = 0; c <= n; c++) {
            tablaCYK.getColumnModel().getColumn(c).setPreferredWidth(c == 0 ? 60 : Math.max(90, modeloCYK.getColumnName(c).length() * 8));
        }
    }

    private static void mostrarArbol(JTree t, Ambiguedad.Arbol a) {
        t.setModel(new DefaultTreeModel(nodo(a)));
        for (int i = 0; i < t.getRowCount() && i < 500; i++) t.expandRow(i);
    }

    private static DefaultMutableTreeNode nodo(Ambiguedad.Arbol a) {
        DefaultMutableTreeNode r = new DefaultMutableTreeNode(a);
        if (a.produccion() > 0 && a.hijos().isEmpty()) r.add(new DefaultMutableTreeNode(Gramatica.EPSILON));
        for (Ambiguedad.Arbol h : a.hijos()) r.add(nodo(h));
        return r;
    }

    // ================================================================== utilidades

    private static JPanel conTitulo(JLabel titulo, Component c) {
        JPanel p = new JPanel(new BorderLayout());
        titulo.setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
        titulo.setBorder(BorderFactory.createEmptyBorder(2, 4, 2, 4));
        p.add(titulo, BorderLayout.NORTH);
        p.add(c, BorderLayout.CENTER);
        return p;
    }

    private static JTextArea areaDeTexto(String s) {
        JTextArea a = new JTextArea(s);
        a.setEditable(false);
        a.setFont(MONO);
        a.setLineWrap(true);
        a.setWrapStyleWord(true);
        a.setCaretPosition(0);
        return a;
    }

    private static String sangrar(String s) {
        return s.lines().map(l -> "    " + l).collect(Collectors.joining("\n")) + "\n";
    }

    private static String rellenar(String s, int ancho) {
        return s.length() >= ancho ? s + "  " : s + " ".repeat(ancho - s.length());
    }

    private static String conjunto(java.util.Set<String> s) {
        return "{ " + String.join(", ", s) + " }";
    }

    private static DefaultTableModel modelo(String... columnas) {
        return new DefaultTableModel(columnas, 0) {
            @Override public boolean isCellEditable(int f, int c) { return false; }
        };
    }

    private static JTable tabla(DefaultTableModel m) {
        JTable t = new JTable(m);
        t.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        t.setFont(MONO);
        return t;
    }
}
