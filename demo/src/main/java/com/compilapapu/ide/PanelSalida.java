package com.compilapapu.ide;

import com.compilapapu.ast.Programa;
import com.compilapapu.gramatica.AnalizadorPredictivo;
import com.compilapapu.gramatica.Gramatica;
import com.compilapapu.errores.ErrorCompilacion;
import com.compilapapu.lexico.CatalogoTokens;
import com.compilapapu.lexico.TipoToken;
import com.compilapapu.lexico.Token;
import com.compilapapu.sintactico.TablaSimbolos;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

/**
 * Panel inferior con los resultados de cada fase:
 * Tokens (léxico), Catálogo de tokens (todos los tipos de token del lenguaje), Tabla de
 * símbolos (léxico + sintáctico), Árbol abstracto (sintáctico), Errores y Consola.
 */
public class PanelSalida extends JTabbedPane {

    private static final Color COLOR_ERROR = new Color(0xC62828);
    private static final Color COLOR_ADVERTENCIA = new Color(0xB26A00);

    private final DefaultTableModel modeloTokens =
            modeloNoEditable("#", "Lexema", "Token", "Código", "Categoría", "Línea", "Columna");
    private final DefaultTableModel modeloCatalogo = modeloNoEditable("Código", "Token", "Categoría",
            "Patrón (expresión regular)", "Ejemplos", "Descripción", "En el programa");
    private final DefaultTableModel modeloSimbolos =
            modeloNoEditable("#", "Símbolo", "Token", "Código", "Categoría", "Tipo / valor", "Declarado en",
                    "Aparece en las líneas", "Veces");
    private final DefaultTableModel modeloErrores =
            modeloNoEditable("Tipo", "Fase", "Línea", "Columna", "Descripción");

    private final JTable tablaErrores = new JTable(modeloErrores);
    private final VistaArbol vistaDerivacion = new VistaArbol(
            "Árbol de derivación (árbol sintáctico concreto): muestra cómo la gramática BNF genera el programa. "
            + "La raíz es el símbolo inicial (programa), cada nodo interno es un no terminal con los hijos de la "
            + "producción que se aplicó (el número entre paréntesis, ver Herramientas → Gramáticas), y las hojas son "
            + "los tokens y las ε. Lo construye el analizador predictivo por tabla LL(1) con la misma gramática.",
            true, ArbolGrafico.Tipo.NO_TERMINAL, ArbolGrafico.Tipo.TERMINAL, ArbolGrafico.Tipo.EPSILON, ArbolGrafico.Tipo.ERROR);
    private final VistaArbol vistaAST = new VistaArbol(
            "Árbol de sintaxis abstracta (AST): la versión resumida que arma el analizador sintáctico para las "
            + "siguientes fases. Quita lo que solo sirve para la gramática (no terminales auxiliares, ε, '=', llaves, "
            + "paréntesis) y deja la estructura: sentencias, operaciones con sus operandos y elementos musicales.",
            false, ArbolGrafico.Tipo.PROGRAMA, ArbolGrafico.Tipo.SENTENCIA, ArbolGrafico.Tipo.EXPRESION,
            ArbolGrafico.Tipo.VALOR, ArbolGrafico.Tipo.MUSICA);
    private final JTextArea consola = new JTextArea();

    private final JScrollPane panelTokens;
    private final JPanel panelCatalogo = new JPanel(new BorderLayout());
    private final JScrollPane panelSimbolos;
    private final JScrollPane panelErrores;
    private final JScrollPane panelConsola;

    /** Línea a la que salta cada fila de la tabla de símbolos con doble clic. */
    private final List<Integer> lineasSimbolos = new ArrayList<>();

    /** Se llama con (línea, columna) cuando el usuario hace doble clic en un error o nodo del árbol. */
    private BiConsumer<Integer, Integer> irA = (l, c) -> { };

    public PanelSalida() {
        JTable tablaTokens = new JTable(modeloTokens);
        anchoMaximo(tablaTokens, 0, 50);
        anchoMaximo(tablaTokens, 3, 70);
        anchoMaximo(tablaTokens, 5, 70);
        anchoMaximo(tablaTokens, 6, 70);

        // Catálogo: todos los tipos de token, siempre visible (no depende de compilar)
        for (CatalogoTokens.Entrada e : CatalogoTokens.entradas()) {
            modeloCatalogo.addRow(new Object[]{e.tipo().codigo(), e.tipo().name(), e.tipo().categoria(), e.patron(),
                    e.ejemplos(), e.descripcion(), "-"});
        }
        JTable tablaCatalogo = new JTable(modeloCatalogo);
        anchoMaximo(tablaCatalogo, 0, 60);
        anchoMaximo(tablaCatalogo, 6, 100);
        tablaCatalogo.getColumnModel().getColumn(1).setPreferredWidth(130);
        tablaCatalogo.getColumnModel().getColumn(3).setPreferredWidth(260);
        tablaCatalogo.getColumnModel().getColumn(4).setPreferredWidth(220);
        tablaCatalogo.getColumnModel().getColumn(5).setPreferredWidth(300);
        long delLexico = CatalogoTokens.entradas().stream().filter(e -> CatalogoTokens.loGeneraElLexico(e.tipo())).count();
        JLabel resumen = new JLabel(CatalogoTokens.entradas().size() + " tipos de token: " + delLexico
                + " los genera el analizador léxico; ERROR_LEXICO y FIN los agrega el sintáctico. "
                + "La última columna dice cuántas veces salió cada uno al compilar.");
        resumen.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        panelCatalogo.add(resumen, BorderLayout.NORTH);
        panelCatalogo.add(new JScrollPane(tablaCatalogo), BorderLayout.CENTER);

        JTable tablaSimbolos = new JTable(modeloSimbolos);
        anchoMaximo(tablaSimbolos, 0, 50);
        anchoMaximo(tablaSimbolos, 3, 70);
        anchoMaximo(tablaSimbolos, 6, 110);
        anchoMaximo(tablaSimbolos, 8, 60);
        tablaSimbolos.setToolTipText("Doble clic para ir a la declaración (o a la primera aparición)");
        tablaSimbolos.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int fila = tablaSimbolos.getSelectedRow();
                if (e.getClickCount() == 2 && fila >= 0 && lineasSimbolos.get(fila) > 0) {
                    irA.accept(lineasSimbolos.get(fila), 1);
                }
            }
        });

        tablaErrores.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        anchoMaximo(tablaErrores, 0, 100);
        anchoMaximo(tablaErrores, 1, 90);
        anchoMaximo(tablaErrores, 2, 60);
        anchoMaximo(tablaErrores, 3, 70);
        // Toda la fila en rojo (error) o amarillo oscuro (advertencia).
        DefaultTableCellRenderer pintarFila = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object valor, boolean sel, boolean foco, int f, int c) {
                super.getTableCellRendererComponent(t, valor, sel, foco, f, c);
                if (!sel) setForeground("Error".equals(t.getValueAt(f, 0)) ? COLOR_ERROR : COLOR_ADVERTENCIA);
                setFont(getFont().deriveFont(c == 0 ? Font.BOLD : Font.PLAIN));
                return this;
            }
        };
        for (int i = 0; i < tablaErrores.getColumnCount(); i++) {
            tablaErrores.getColumnModel().getColumn(i).setCellRenderer(pintarFila);
        }
        tablaErrores.setToolTipText("Doble clic para ir al error");
        tablaErrores.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int fila = tablaErrores.getSelectedRow();
                if (e.getClickCount() == 2 && fila >= 0) {
                    irA.accept((Integer) modeloErrores.getValueAt(fila, 2), (Integer) modeloErrores.getValueAt(fila, 3));
                }
            }
        });

        consola.setEditable(false);
        consola.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));

        panelTokens = new JScrollPane(tablaTokens);
        panelSimbolos = new JScrollPane(tablaSimbolos);
        panelErrores = new JScrollPane(tablaErrores);
        panelConsola = new JScrollPane(consola);

        addTab("Tokens", panelTokens);
        addTab("Catálogo de tokens", panelCatalogo);
        addTab("Tabla de símbolos", panelSimbolos);
        // addTab("Árbol de derivación", vistaDerivacion);   // oculto: solo se muestra el AST (quitar // para volver a mostrarlo)
        addTab("Árbol abstracto (AST)", vistaAST);
        addTab("Errores", panelErrores);
        addTab("Consola", panelConsola);
        setSelectedComponent(panelConsola);
    }

    private static DefaultTableModel modeloNoEditable(String... columnas) {
        return new DefaultTableModel(columnas, 0) {
            @Override public boolean isCellEditable(int fila, int columna) { return false; }
        };
    }

    private static void anchoMaximo(JTable tabla, int columna, int ancho) {
        tabla.getColumnModel().getColumn(columna).setMaxWidth(ancho);
    }

    public void setIrA(BiConsumer<Integer, Integer> accion) {
        this.irA = accion;
        vistaDerivacion.setIrA(accion);
        vistaAST.setIrA(accion);
    }

    public void limpiar() {
        modeloTokens.setRowCount(0);
        for (int f = 0; f < modeloCatalogo.getRowCount(); f++) modeloCatalogo.setValueAt("-", f, 6);
        modeloSimbolos.setRowCount(0);
        lineasSimbolos.clear();
        modeloErrores.setRowCount(0);
        vistaDerivacion.limpiar("(compila para ver el árbol)");
        vistaAST.limpiar("(compila para ver el árbol)");
        consola.setText("");
        actualizarTituloErrores();
    }

    public void agregarToken(Token t) {
        modeloTokens.addRow(new Object[]{modeloTokens.getRowCount() + 1, t.lexema(), t.tipo().name(),
                t.tipo().codigo(), t.tipo().categoria(), t.linea(), t.columna()});
    }

    /** Pone en el catálogo cuántas veces salió cada tipo de token en el programa compilado. */
    public void contarEnCatalogo(List<Token> tokens) {
        Map<TipoToken, Integer> veces = new EnumMap<>(TipoToken.class);
        for (Token t : tokens) veces.merge(t.tipo(), 1, Integer::sum);
        for (int f = 0; f < modeloCatalogo.getRowCount(); f++) {
            TipoToken tipo = TipoToken.valueOf((String) modeloCatalogo.getValueAt(f, 1));
            modeloCatalogo.setValueAt(CatalogoTokens.loGeneraElLexico(tipo) ? veces.getOrDefault(tipo, 0) : "-", f, 6);
        }
    }

    public void agregarSimbolo(TablaSimbolos.Simbolo s) {
        String declarado = s.linea() > 0 ? "línea " + s.linea() : "-";
        String lineas = s.apariciones().stream().map(String::valueOf).collect(Collectors.joining(", "));
        modeloSimbolos.addRow(new Object[]{modeloSimbolos.getRowCount() + 1, s.nombre(), s.token().name(),
                s.token().codigo(), s.categoria(), s.tipo(), declarado, lineas, s.veces()});
        lineasSimbolos.add(s.linea() > 0 ? s.linea() : s.apariciones().get(0));
    }

    public void agregarError(ErrorCompilacion e) {
        modeloErrores.addRow(new Object[]{e.advertencia() ? "Advertencia" : "Error", e.fase(), e.linea(), e.columna(), e.mensaje()});
        actualizarTituloErrores();
    }

    /** Árbol de sintaxis abstracta que armó el analizador sintáctico. */
    public void mostrarArbol(Programa programa, boolean conErrores) {
        vistaAST.mostrar(ConvertirArbol.ast(programa), conErrores
                ? "Hay errores sintácticos: el árbol solo tiene las partes que se pudieron reconocer." : null);
    }

    /** Árbol de derivación del analizador predictivo por tabla. */
    public void mostrarDerivacion(AnalizadorPredictivo.Resultado r, Gramatica g) {
        vistaDerivacion.mostrar(ConvertirArbol.derivacion(r, g), r.aceptado() ? null
                : "Hay errores sintácticos: en rojo están los no terminales donde la tabla no tenía producción "
                  + "y los tokens que faltaban; el analizador se recuperó ahí y siguió.");
    }

    public void log(String mensaje) {
        consola.append(mensaje + System.lineSeparator());
        consola.setCaretPosition(consola.getDocument().getLength());
    }

    public void mostrarTokens() { setSelectedComponent(panelTokens); }
    public void mostrarCatalogo() { setSelectedComponent(panelCatalogo); }
    public void mostrarSimbolos() { setSelectedComponent(panelSimbolos); }
    public void mostrarArbol() { setSelectedComponent(vistaAST); }
    public void mostrarErrores() { setSelectedComponent(panelErrores); }
    public void mostrarConsola() { setSelectedComponent(panelConsola); }

    private void actualizarTituloErrores() {
        int n = modeloErrores.getRowCount();
        setTitleAt(indexOfComponent(panelErrores), n == 0 ? "Errores" : "Errores (" + n + ")");
    }
}
