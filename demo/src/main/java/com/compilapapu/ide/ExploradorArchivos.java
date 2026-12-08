package com.compilapapu.ide;

import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTree;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Árbol de archivos de la carpeta de trabajo, con menú contextual para
 * crear, renombrar y eliminar archivos/carpetas.
 */
public class ExploradorArchivos extends JPanel {

    /** Eventos que el explorador notifica a la ventana principal. */
    public interface Oyente {
        void abrirArchivo(File archivo);
        void archivoRenombrado(File anterior, File nuevo);
        void archivoEliminado(File archivo);
    }

    private final Oyente oyente;
    // Se crea vacío: el JTree por defecto trae datos de ejemplo de Swing
    private final JTree arbol = new JTree(new DefaultTreeModel(null));
    private File raiz;

    public ExploradorArchivos(File raiz, Oyente oyente) {
        super(new BorderLayout());
        this.oyente = oyente;

        arbol.setCellRenderer(new Renderizador());
        arbol.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { clic(e); }
            @Override public void mousePressed(MouseEvent e) { menuContextual(e); }
            @Override public void mouseReleased(MouseEvent e) { menuContextual(e); }
        });

        add(new JScrollPane(arbol), BorderLayout.CENTER);
        setRaiz(raiz);
    }

    public File getRaiz() { return raiz; }

    public void setRaiz(File nuevaRaiz) {
        this.raiz = nuevaRaiz;
        arbol.setModel(new DefaultTreeModel(construirNodo(nuevaRaiz)));
        arbol.expandRow(0);
    }

    /** Vuelve a leer el disco conservando las carpetas que estaban expandidas. */
    public void actualizar() {
        Set<File> expandidas = new HashSet<>();
        Enumeration<TreePath> e = arbol.getExpandedDescendants(new TreePath(arbol.getModel().getRoot()));
        if (e != null) {
            while (e.hasMoreElements()) expandidas.add(archivoDe(e.nextElement()));
        }
        arbol.setModel(new DefaultTreeModel(construirNodo(raiz)));
        for (int i = 0; i < arbol.getRowCount(); i++) {
            if (expandidas.contains(archivoDe(arbol.getPathForRow(i)))) arbol.expandRow(i);
        }
    }

    private DefaultMutableTreeNode construirNodo(File archivo) {
        DefaultMutableTreeNode nodo = new DefaultMutableTreeNode(archivo);
        if (archivo.isDirectory()) {
            File[] hijos = archivo.listFiles(f -> !f.isHidden() && !f.getName().startsWith("."));
            if (hijos != null) {
                Arrays.sort(hijos, Comparator
                        .comparing((File f) -> !f.isDirectory())
                        .thenComparing(f -> f.getName().toLowerCase()));
                for (File hijo : hijos) nodo.add(construirNodo(hijo));
            }
        }
        return nodo;
    }

    private static File archivoDe(TreePath ruta) {
        return (File) ((DefaultMutableTreeNode) ruta.getLastPathComponent()).getUserObject();
    }

    private void clic(MouseEvent e) {
        if (e.getClickCount() != 2) return;
        TreePath ruta = arbol.getPathForLocation(e.getX(), e.getY());
        if (ruta == null) return;
        File archivo = archivoDe(ruta);
        if (archivo.isFile()) oyente.abrirArchivo(archivo);
    }

    private void menuContextual(MouseEvent e) {
        if (!e.isPopupTrigger()) return;
        TreePath ruta = arbol.getPathForLocation(e.getX(), e.getY());
        File seleccionado = ruta != null ? archivoDe(ruta) : raiz;
        if (ruta != null) arbol.setSelectionPath(ruta);

        // Carpeta donde se crean los nuevos elementos
        File carpeta = seleccionado.isDirectory() ? seleccionado : seleccionado.getParentFile();

        JPopupMenu menu = new JPopupMenu();
        if (seleccionado.isFile()) menu.add(item("Abrir", () -> oyente.abrirArchivo(seleccionado)));
        menu.add(item("Nuevo archivo...", () -> nuevoArchivo(carpeta)));
        menu.add(item("Nueva carpeta...", () -> nuevaCarpeta(carpeta)));
        if (!seleccionado.equals(raiz)) {
            menu.addSeparator();
            menu.add(item("Renombrar...", () -> renombrar(seleccionado)));
            menu.add(item("Eliminar", () -> eliminar(seleccionado)));
        }
        menu.addSeparator();
        menu.add(item("Actualizar", this::actualizar));
        menu.show(arbol, e.getX(), e.getY());
    }

    private static JMenuItem item(String texto, Runnable accion) {
        JMenuItem item = new JMenuItem(texto);
        item.addActionListener(ev -> accion.run());
        return item;
    }

    public void nuevoArchivo(File carpeta) {
        String nombre = JOptionPane.showInputDialog(this, "Nombre del archivo:", "nuevo" + VentanaPrincipal.EXTENSION);
        if (nombre == null || nombre.isBlank()) return;
        nombre = nombre.trim();
        if (!nombre.contains(".")) nombre += VentanaPrincipal.EXTENSION;
        File nuevo = new File(carpeta, nombre);
        try {
            Files.createFile(nuevo.toPath());
            actualizar();
            oyente.abrirArchivo(nuevo);
        } catch (IOException ex) {
            error("No se pudo crear el archivo:\n" + ex.getMessage());
        }
    }

    private void nuevaCarpeta(File carpeta) {
        String nombre = JOptionPane.showInputDialog(this, "Nombre de la carpeta:", "nueva_carpeta");
        if (nombre == null || nombre.isBlank()) return;
        try {
            Files.createDirectory(new File(carpeta, nombre.trim()).toPath());
            actualizar();
        } catch (IOException ex) {
            error("No se pudo crear la carpeta:\n" + ex.getMessage());
        }
    }

    private void renombrar(File archivo) {
        String nombre = JOptionPane.showInputDialog(this, "Nuevo nombre:", archivo.getName());
        if (nombre == null || nombre.isBlank() || nombre.equals(archivo.getName())) return;
        File nuevo = new File(archivo.getParentFile(), nombre.trim());
        try {
            Files.move(archivo.toPath(), nuevo.toPath());
            oyente.archivoRenombrado(archivo, nuevo);
            actualizar();
        } catch (IOException ex) {
            error("No se pudo renombrar:\n" + ex.getMessage());
        }
    }

    private void eliminar(File archivo) {
        String tipo = archivo.isDirectory() ? "la carpeta" : "el archivo";
        int r = JOptionPane.showConfirmDialog(this,
                "¿Eliminar " + tipo + " \"" + archivo.getName() + "\"?" +
                        (archivo.isDirectory() ? "\nSe borrará todo su contenido." : ""),
                "Eliminar", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (r != JOptionPane.YES_OPTION) return;
        try (Stream<Path> rutas = Files.walk(archivo.toPath())) {
            // Se borra de lo más profundo hacia arriba
            for (Path p : (Iterable<Path>) rutas.sorted(Comparator.reverseOrder())::iterator) {
                Files.delete(p);
            }
            oyente.archivoEliminado(archivo);
            actualizar();
        } catch (IOException ex) {
            error("No se pudo eliminar:\n" + ex.getMessage());
            actualizar();
        }
    }

    private void error(String mensaje) {
        JOptionPane.showMessageDialog(this, mensaje, "Error", JOptionPane.ERROR_MESSAGE);
    }

    /** Muestra solo el nombre del archivo (no la ruta completa) con el icono adecuado. */
    private static class Renderizador extends DefaultTreeCellRenderer {
        @Override
        public Component getTreeCellRendererComponent(JTree tree, Object value, boolean sel, boolean expanded,
                                                      boolean leaf, int row, boolean hasFocus) {
            super.getTreeCellRendererComponent(tree, value, sel, expanded, leaf, row, hasFocus);
            if (!(value instanceof DefaultMutableTreeNode nodo) || !(nodo.getUserObject() instanceof File f)) {
                return this;
            }
            setText(f.getName().isEmpty() ? f.getPath() : f.getName());
            if (f.isDirectory()) setIcon(expanded ? getOpenIcon() : getClosedIcon());
            else setIcon(getLeafIcon());
            return this;
        }
    }
}
