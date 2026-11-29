package com.compilapapu.ide;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import java.awt.FlowLayout;
import java.awt.Insets;

/** Encabezado de pestaña con el nombre del archivo y un botón "×" para cerrarla. */
public class TituloPestana extends JPanel {

    private final JTabbedPane pestanas;
    private final PestanaEditor editor;
    private final JLabel etiqueta = new JLabel();

    public TituloPestana(JTabbedPane pestanas, PestanaEditor editor, Runnable alCerrar) {
        super(new FlowLayout(FlowLayout.LEFT, 4, 0));
        this.pestanas = pestanas;
        this.editor = editor;
        setOpaque(false);

        JButton cerrar = new JButton("×");
        cerrar.setMargin(new Insets(0, 4, 0, 4));
        cerrar.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 4));
        cerrar.setContentAreaFilled(false);
        cerrar.setFocusable(false);
        cerrar.setToolTipText("Cerrar");
        cerrar.addActionListener(e -> alCerrar.run());

        add(etiqueta);
        add(cerrar);
        actualizar();
    }

    public void actualizar() {
        etiqueta.setText(editor.getTitulo());
        revalidate();
        if (pestanas.indexOfComponent(editor) >= 0) pestanas.repaint();
    }
}
