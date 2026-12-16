package com.compilapapu.ide;

import com.compilapapu.ast.Programa;
import com.compilapapu.errores.ErrorCompilacion;
import com.compilapapu.generador.AnalizadorGenerado;
import com.compilapapu.generador.EspecificacionRitmo;
import com.compilapapu.gramatica.AnalisisLL1;
import com.compilapapu.gramatica.AnalizadorPredictivo;
import com.compilapapu.gramatica.GramaticaRitmo;
import com.compilapapu.lexico.AnalizadorLexico;
import com.compilapapu.lexico.TipoToken;
import com.compilapapu.lexico.Token;
import com.compilapapu.sintactico.AnalizadorSintactico;
import com.compilapapu.sintactico.TablaSimbolos;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JToolBar;
import javax.swing.KeyStroke;
import javax.swing.WindowConstants;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Ventana principal del IDE:
 *  - izquierda: explorador de archivos
 *  - centro: editor con pestañas
 *  - abajo: tokens / errores / consola
 */
public class VentanaPrincipal extends JFrame {

    public static final String EXTENSION = ".ritmo";
    private static final String TITULO = "CompilaPapu IDE";

    private final JTabbedPane pestanas = new JTabbedPane();
    private final PanelSalida salida = new PanelSalida();
    /** Analizador LL(1) por tabla: arma el árbol de derivación (se crea la primera vez que se compila). */
    private AnalizadorPredictivo predictivo;
    private final ExploradorArchivos explorador;
    private final JLabel barraEstado = new JLabel(" ");
    private int contadorSinTitulo = 1;
    private boolean saliendo;
    private JSplitPane editorYSalida;
    private final JCheckBoxMenuItem usarGenerado =
            new JCheckBoxMenuItem("Usar el analizador léxico generado (AFD mínimo)");

    public VentanaPrincipal() {
        super(TITULO);
        setSize(1200, 800);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { salir(); }
            @Override public void windowOpened(WindowEvent e) {
                editorYSalida.setDividerLocation(0.68);   // el editor ocupa ~2/3 de la altura
                enfocarEditor();
            }
        });

        explorador = new ExploradorArchivos(carpetaInicial(), new ExploradorArchivos.Oyente() {
            @Override public void abrirArchivo(File archivo) { abrir(archivo); }
            @Override public void archivoRenombrado(File anterior, File nuevo) { renombrado(anterior, nuevo); }
            @Override public void archivoEliminado(File archivo) { eliminado(archivo); }
        });

        salida.setIrA((linea, columna) -> {
            PestanaEditor ed = editorActual();
            if (ed != null) ed.irA(linea, columna);
        });
        pestanas.addChangeListener(e -> actualizarEstado());

        setJMenuBar(crearMenu());
        add(crearBarraHerramientas(), BorderLayout.NORTH);
        add(crearAreaPrincipal(), BorderLayout.CENTER);
        add(crearBarraEstado(), BorderLayout.SOUTH);

        salida.log("Bienvenido a " + TITULO + ". Carpeta de trabajo: " + explorador.getRaiz().getAbsolutePath());

        // Al arrancar se abre una pestaña en blanco para poder escribir de inmediato.
        nuevo();
    }

    // ------------------------------------------------------------------ construcción de la interfaz

    private static File carpetaInicial() {
        File proyectos = new File(System.getProperty("user.dir"), "proyectos");
        if (!proyectos.exists()) proyectos.mkdirs();
        return proyectos;
    }

    private JMenuBar crearMenu() {
        JMenuBar barra = new JMenuBar();

        JMenu archivo = new JMenu("Archivo");
        archivo.add(item("Nuevo", "control N", this::nuevo));
        archivo.add(item("Abrir archivo...", "control O", this::abrirConDialogo));
        archivo.add(item("Abrir carpeta...", "control shift O", this::abrirCarpeta));
        archivo.addSeparator();
        archivo.add(item("Guardar", "control S", () -> guardar(editorActual())));
        archivo.add(item("Guardar como...", "control shift S", () -> guardarComo(editorActual())));
        archivo.add(item("Guardar todo", null, this::guardarTodo));
        archivo.addSeparator();
        archivo.add(item("Cerrar pestaña", "control W", () -> cerrar(editorActual())));
        archivo.add(item("Salir", null, this::salir));

        JMenu editar = new JMenu("Editar");
        editar.add(item("Deshacer", null, () -> { PestanaEditor e = editorActual(); if (e != null) e.deshacer(); }));
        editar.add(item("Rehacer", null, () -> { PestanaEditor e = editorActual(); if (e != null) e.rehacer(); }));
        editar.addSeparator();
        editar.add(item("Cortar", null, () -> { PestanaEditor e = editorActual(); if (e != null) e.getArea().cut(); }));
        editar.add(item("Copiar", null, () -> { PestanaEditor e = editorActual(); if (e != null) e.getArea().copy(); }));
        editar.add(item("Pegar", null, () -> { PestanaEditor e = editorActual(); if (e != null) e.getArea().paste(); }));
        editar.add(item("Seleccionar todo", null, () -> { PestanaEditor e = editorActual(); if (e != null) e.getArea().selectAll(); }));

        JMenu compilar = new JMenu("Compilar");
        compilar.add(item("Compilar (léxico → sintáctico)", "F5", this::compilar));
        compilar.addSeparator();
        usarGenerado.setToolTipText("En lugar del analizador léxico escrito a mano, usa el que construye "
                + "el generador a partir de las expresiones regulares (producen los mismos tokens)");
        compilar.add(usarGenerado);

        JMenu herramientas = new JMenu("Herramientas");
        herramientas.add(item("Generador léxico y autómatas (AFND, AFD, AFD mínimo)...", "F9",
                () -> new VentanaAutomatas(this).setVisible(true)));
        herramientas.add(item("Gramáticas: LL(1), ambigüedad, forma normal de Chomsky y CYK...", "F10",
                () -> new VentanaGramatica(this, () -> {
                    PestanaEditor ed = editorActual();
                    return ed == null ? "" : ed.getTexto();
                }).setVisible(true)));
        herramientas.add(item("Analizar con la tabla LL(1): traza y árbol de derivación...", "F11",
                () -> new VentanaDerivacion(this, () -> {
                    PestanaEditor ed = editorActual();
                    return ed == null ? "" : ed.getTexto();
                }).setVisible(true)));
        herramientas.addSeparator();
        herramientas.add(item("Simulador de Máquinas de Turing...", "F8", () -> new VentanaTuring(this, () -> {
            PestanaEditor ed = editorActual();
            return ed == null ? "" : ed.getTexto();
        }).setVisible(true)));

        JMenu ayuda = new JMenu("Ayuda");
        ayuda.add(item("Acerca de", null, () -> JOptionPane.showMessageDialog(this,
                TITULO + "\nCompilador para un lenguaje de caja de ritmos.\nMateria: Lenguajes y Autómatas",
                "Acerca de", JOptionPane.INFORMATION_MESSAGE)));

        barra.add(archivo);
        barra.add(editar);
        barra.add(compilar);
        barra.add(herramientas);
        herramientas.setVisible(false); // oculto por ahora; cambiar a true para volver a mostrarlo
        barra.add(ayuda);
        return barra;
    }

    private JToolBar crearBarraHerramientas() {
        JToolBar barra = new JToolBar();
        barra.setFloatable(false);
        barra.add(boton("Nuevo", this::nuevo));
        barra.add(boton("Abrir", this::abrirConDialogo));
        barra.add(boton("Guardar", () -> guardar(editorActual())));
        barra.addSeparator();
        JButton compilar = boton("▶ Compilar", this::compilar);
        compilar.setToolTipText("Ejecuta el análisis léxico y sintáctico (F5)");
        compilar.setFont(compilar.getFont().deriveFont(java.awt.Font.BOLD));
        barra.add(compilar);
        barra.addSeparator();
        JButton matriz = boton("Matriz LL(1)", () -> new VentanaGramatica(this).mostrarMatrizRitmo().setVisible(true));
        matriz.setToolTipText("Muestra FIRST, FOLLOW y la matriz predictiva de la gramática de .ritmo (112 producciones, 0 conflictos)");
        barra.add(matriz);
        return barra;
    }

    private JSplitPane crearAreaPrincipal() {
        editorYSalida = new JSplitPane(JSplitPane.VERTICAL_SPLIT, pestanas, salida);
        editorYSalida.setResizeWeight(0.72);

        JSplitPane principal = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, explorador, editorYSalida);
        principal.setDividerLocation(240);
        return principal;
    }

    private JPanel crearBarraEstado() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        panel.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, panel.getBackground().darker()));
        panel.add(barraEstado);
        return panel;
    }

    private static JMenuItem item(String texto, String atajo, Runnable accion) {
        JMenuItem item = new JMenuItem(texto);
        if (atajo != null) item.setAccelerator(KeyStroke.getKeyStroke(atajo));
        item.addActionListener(e -> accion.run());
        return item;
    }

    private static JButton boton(String texto, Runnable accion) {
        JButton b = new JButton(texto);
        b.setFocusable(false);
        b.addActionListener(e -> accion.run());
        return b;
    }

    // ------------------------------------------------------------------ pestañas

    /** Pone el cursor en el editor de la pestaña actual. */
    private void enfocarEditor() {
        PestanaEditor ed = editorActual();
        if (ed != null) javax.swing.SwingUtilities.invokeLater(() -> ed.getArea().requestFocusInWindow());
    }

    /** Si ya no queda ninguna pestaña, abre una en blanco para que siempre se pueda escribir. */
    private void asegurarPestana() {
        if (!saliendo && pestanas.getTabCount() == 0) nuevo();
    }

    /** La única pestaña abierta si está en blanco y sin tocar (como la que se crea al iniciar); si no, null. */
    private PestanaEditor pestanaVaciaSinUsar() {
        if (pestanas.getTabCount() != 1) return null;
        PestanaEditor ed = (PestanaEditor) pestanas.getComponentAt(0);
        return ed.getArchivo() == null && !ed.isModificado() && ed.getTexto().isEmpty() ? ed : null;
    }

    private PestanaEditor editorActual() {
        return (PestanaEditor) pestanas.getSelectedComponent();
    }

    private PestanaEditor buscarAbierto(File archivo) {
        for (int i = 0; i < pestanas.getTabCount(); i++) {
            PestanaEditor ed = (PestanaEditor) pestanas.getComponentAt(i);
            if (archivo.equals(ed.getArchivo())) return ed;
        }
        return null;
    }

    private void agregarPestana(PestanaEditor editor) {
        pestanas.addTab(editor.getTitulo(), editor);
        int indice = pestanas.indexOfComponent(editor);
        pestanas.setTabComponentAt(indice, new TituloPestana(pestanas, editor, () -> cerrar(editor)));
        pestanas.setToolTipTextAt(indice, editor.getArchivo() != null ? editor.getArchivo().getAbsolutePath() : null);
        pestanas.setSelectedComponent(editor);
        editor.getArea().addCaretListener(e -> actualizarEstado());
        editor.getArea().requestFocusInWindow();
    }

    /** Refresca el título de la pestaña (asterisco de modificado) y la barra de estado. */
    private void refrescarTitulo(PestanaEditor editor) {
        int i = pestanas.indexOfComponent(editor);
        if (i < 0) return;
        pestanas.setTitleAt(i, editor.getTitulo());
        if (pestanas.getTabComponentAt(i) instanceof TituloPestana t) t.actualizar();
        pestanas.setToolTipTextAt(i, editor.getArchivo() != null ? editor.getArchivo().getAbsolutePath() : null);
        actualizarEstado();
    }

    private void actualizarEstado() {
        PestanaEditor ed = editorActual();
        if (ed == null) {
            barraEstado.setText(" ");
            setTitle(TITULO);
            return;
        }
        int[] pos = ed.posicionCursor();
        String ruta = ed.getArchivo() != null ? ed.getArchivo().getAbsolutePath() : "(sin guardar)";
        barraEstado.setText("Lín " + pos[0] + ", Col " + pos[1] + "    |    " + ruta);
        setTitle(ed.getTitulo() + " - " + TITULO);
    }

    // ------------------------------------------------------------------ acciones de archivo

    private void nuevo() {
        String nombre = "sin_titulo_" + (contadorSinTitulo++) + EXTENSION;
        PestanaEditor[] ref = new PestanaEditor[1];
        ref[0] = new PestanaEditor(null, nombre, "", () -> refrescarTitulo(ref[0]));
        agregarPestana(ref[0]);
    }

    private void abrir(File archivo) {
        PestanaEditor yaAbierto = buscarAbierto(archivo);
        if (yaAbierto != null) {
            pestanas.setSelectedComponent(yaAbierto);
            return;
        }
        try {
            String contenido = Files.readString(archivo.toPath(), StandardCharsets.UTF_8);
            PestanaEditor vacia = pestanaVaciaSinUsar();
            PestanaEditor[] ref = new PestanaEditor[1];
            ref[0] = new PestanaEditor(archivo, archivo.getName(), contenido, () -> refrescarTitulo(ref[0]));
            agregarPestana(ref[0]);
            if (vacia != null) pestanas.remove(vacia);   // se reemplaza la pestaña en blanco del inicio
            salida.log("Abierto: " + archivo.getAbsolutePath());
        } catch (IOException e) {
            error("No se pudo abrir el archivo:\n" + e.getMessage());
        }
    }

    private void abrirConDialogo() {
        JFileChooser selector = crearSelector();
        if (selector.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            abrir(selector.getSelectedFile());
        }
    }

    private void abrirCarpeta() {
        JFileChooser selector = new JFileChooser(explorador.getRaiz());
        selector.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (selector.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            explorador.setRaiz(selector.getSelectedFile());
            salida.log("Carpeta de trabajo: " + selector.getSelectedFile().getAbsolutePath());
        }
    }

    /** @return true si se guardó (o no hacía falta), false si el usuario canceló o hubo error. */
    private boolean guardar(PestanaEditor editor) {
        if (editor == null) return true;
        if (editor.getArchivo() == null) return guardarComo(editor);
        try {
            editor.guardar();
            salida.log("Guardado: " + editor.getArchivo().getAbsolutePath());
            return true;
        } catch (IOException e) {
            error("No se pudo guardar:\n" + e.getMessage());
            return false;
        }
    }

    private boolean guardarComo(PestanaEditor editor) {
        if (editor == null) return true;
        JFileChooser selector = crearSelector();
        selector.setSelectedFile(new File(explorador.getRaiz(), editor.getTitulo().replace("*", "")));
        if (selector.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return false;

        File destino = selector.getSelectedFile();
        if (!destino.getName().contains(".")) destino = new File(destino.getPath() + EXTENSION);
        if (destino.exists() && !destino.equals(editor.getArchivo())) {
            int r = JOptionPane.showConfirmDialog(this, "El archivo ya existe. ¿Reemplazarlo?",
                    "Guardar como", JOptionPane.YES_NO_OPTION);
            if (r != JOptionPane.YES_OPTION) return false;
        }
        try {
            editor.guardarComo(destino);
            salida.log("Guardado: " + destino.getAbsolutePath());
            explorador.actualizar();
            return true;
        } catch (IOException e) {
            error("No se pudo guardar:\n" + e.getMessage());
            return false;
        }
    }

    private void guardarTodo() {
        for (int i = 0; i < pestanas.getTabCount(); i++) {
            PestanaEditor ed = (PestanaEditor) pestanas.getComponentAt(i);
            if (ed.isModificado() && !guardar(ed)) return;
        }
    }

    /** Cierra la pestaña preguntando si hay cambios sin guardar. */
    private boolean cerrar(PestanaEditor editor) {
        if (editor == null) return true;
        if (editor.isModificado()) {
            pestanas.setSelectedComponent(editor);
            int r = JOptionPane.showConfirmDialog(this,
                    "\"" + editor.getTitulo().replace("*", "") + "\" tiene cambios sin guardar.\n¿Guardar antes de cerrar?",
                    "Cerrar", JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
            if (r == JOptionPane.CANCEL_OPTION || r == JOptionPane.CLOSED_OPTION) return false;
            if (r == JOptionPane.YES_OPTION && !guardar(editor)) return false;
        }
        pestanas.remove(editor);
        asegurarPestana();
        return true;
    }

    private void salir() {
        saliendo = true;
        while (pestanas.getTabCount() > 0) {
            if (!cerrar((PestanaEditor) pestanas.getComponentAt(0))) {
                saliendo = false;   // el usuario canceló
                return;
            }
        }
        dispose();
        System.exit(0);
    }

    private void renombrado(File anterior, File nuevo) {
        for (int i = 0; i < pestanas.getTabCount(); i++) {
            PestanaEditor ed = (PestanaEditor) pestanas.getComponentAt(i);
            File f = ed.getArchivo();
            if (f == null) continue;
            if (f.equals(anterior)) {
                ed.setArchivo(nuevo);
            } else if (f.toPath().startsWith(anterior.toPath())) {
                // se renombró una carpeta que contiene el archivo abierto
                ed.setArchivo(nuevo.toPath().resolve(anterior.toPath().relativize(f.toPath())).toFile());
            }
        }
    }

    private void eliminado(File archivo) {
        for (int i = pestanas.getTabCount() - 1; i >= 0; i--) {
            PestanaEditor ed = (PestanaEditor) pestanas.getComponentAt(i);
            if (ed.getArchivo() != null && ed.getArchivo().toPath().startsWith(archivo.toPath())) {
                pestanas.remove(ed);
            }
        }
        asegurarPestana();
    }

    private JFileChooser crearSelector() {
        JFileChooser selector = new JFileChooser(explorador.getRaiz());
        selector.setFileFilter(new FileNameExtensionFilter("Archivos de ritmo (*" + EXTENSION + ")",
                EXTENSION.substring(1)));
        return selector;
    }

    private void error(String mensaje) {
        JOptionPane.showMessageDialog(this, mensaje, "Error", JOptionPane.ERROR_MESSAGE);
    }

    // ------------------------------------------------------------------ compilación

    private PestanaEditor editorParaAnalizar() {
        PestanaEditor ed = editorActual();
        if (ed == null) {
            JOptionPane.showMessageDialog(this, "Abre o crea un archivo primero.", "Compilar",
                    JOptionPane.INFORMATION_MESSAGE);
        }
        return ed;
    }

    /**
     * Ejecuta las dos fases del compilador en orden (léxico y sintáctico) y llena las pestañas
     * de abajo. El analizador semántico se retiró del proyecto (está en demo/muerto/).
     */
    private void compilar() {
        PestanaEditor ed = editorParaAnalizar();
        if (ed == null) return;
        salida.limpiar();
        salida.log("== Compilando " + ed.getTitulo().replace("*", "") + " ==");
        List<ErrorCompilacion> todos = new ArrayList<>();   // para subrayarlos en el editor

        // ---- Fase 1: análisis léxico (escrito a mano o generado desde las expresiones regulares)
        List<Token> tokens;
        List<ErrorCompilacion> listaLexicos;
        if (usarGenerado.isSelected()) {
            AnalizadorGenerado generado = EspecificacionRitmo.analizador();
            AnalizadorGenerado.Salida r = generado.analizar(ed.getTexto());
            tokens = r.tokens();
            listaLexicos = r.errores();
            salida.log("(Léxico generado: AFD mínimo de " + generado.automatas().minimo().numEstados() + " estados)");
        } else {
            AnalizadorLexico lexico = new AnalizadorLexico(ed.getTexto()).analizar();
            tokens = lexico.getTokens();
            listaLexicos = lexico.getErrores();
        }
        // Tabla de tokens: sin comentarios y ordenada por código (primero las palabras reservadas 1xx,
        // luego elementos musicales 2xx, literales 3xx, identificadores 4xx, operadores 5xx y
        // delimitadores 6xx). Con el mismo código quedan en el orden del programa (el orden es estable).
        // Es solo para mostrar: el sintáctico recibe la lista original, en el orden del programa.
        List<Token> paraMostrar = new ArrayList<>();
        for (Token t : tokens) if (t.tipo() != TipoToken.COMENTARIO) paraMostrar.add(t);
        paraMostrar.sort(Comparator.comparingInt(t -> t.tipo().codigo()));
        for (Token t : paraMostrar) {
            salida.agregarToken(t);
        }
        salida.contarEnCatalogo(tokens);

        // ---- Fase 2: análisis sintáctico
        AnalizadorSintactico sintactico = new AnalizadorSintactico(tokens, listaLexicos);
        Programa programa = sintactico.analizar();
        // Todos los errores juntos (léxicos y sintácticos), en el orden del programa, contados por la
        // fase que dice cada error.
        todos.addAll(listaLexicos);
        todos.addAll(sintactico.getErrores());
        todos.sort(Comparator.comparingInt(ErrorCompilacion::linea).thenComparingInt(ErrorCompilacion::columna));
        int erroresLexicos = contar(todos, "Léxico"), erroresSintacticos = contar(todos, "Sintáctico");
        int comentarios = tokens.size() - paraMostrar.size();
        salida.log("1. Léxico:     " + paraMostrar.size() + " tokens" + (comentarios > 0 ? " (y " + comentarios
                + " comentario(s), que no se muestran)" : "") + ", " + erroresLexicos + " error(es).");
        boolean arbolIncompleto = sintactico.getErrores().stream().anyMatch(e -> !e.advertencia());
        salida.mostrarArbol(programa, arbolIncompleto);
        if (predictivo == null) predictivo = new AnalizadorPredictivo(new AnalisisLL1(GramaticaRitmo.gramatica()));
        salida.mostrarDerivacion(predictivo.analizar(tokens, listaLexicos), GramaticaRitmo.gramatica());
        salida.log("2. Sintáctico: " + programa.sentencias().size() + " sentencias, " + erroresSintacticos + " error(es).");
        reportar(todos);

        // ---- Tabla de símbolos: todos los símbolos del programa (sin comentarios) + lo que el sintáctico sabe de los nombres
        TablaSimbolos tabla = TablaSimbolos.construir(programa, tokens);
        for (TablaSimbolos.Simbolo s : tabla.simbolos()) salida.agregarSimbolo(s);
        salida.log("   Tabla de símbolos: " + tabla.simbolos().size() + " símbolo(s), " + tabla.identificadores()
                + " de ellos identificador(es).");
        terminar(ed, todos, tokens, erroresLexicos + erroresSintacticos);
    }

    /** Muestra todos los errores y advertencias en la tabla y la consola. */
    private void reportar(List<ErrorCompilacion> todos) {
        for (ErrorCompilacion e : todos) {
            salida.agregarError(e);
            salida.log("  " + e);
        }
    }

    /** Cuántos errores (sin contar advertencias) son de la fase dada. */
    private static int contar(List<ErrorCompilacion> lista, String fase) {
        int n = 0;
        for (ErrorCompilacion e : lista) if (!e.advertencia() && e.fase().equals(fase)) n++;
        return n;
    }

    /** Subraya los errores en el editor y muestra la pestaña de errores, o la consola con el resumen. */
    private void terminar(PestanaEditor ed, List<ErrorCompilacion> todos, List<Token> tokens, int errores) {
        ed.marcarErrores(todos, tokens);   // subrayado rojo/amarillo en el editor
        if (errores > 0) {
            salida.log("Resultado: con errores.");
            salida.mostrarErrores();
        } else {
            salida.log("Resultado: compilado correctamente.");
            salida.mostrarConsola();
        }
    }
}
