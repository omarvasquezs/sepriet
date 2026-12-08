/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JFrame.java to edit this template
 */
package Forms;

import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import javax.swing.JFrame;
import javax.swing.UIManager;

/**
 *
 * @author omarv
 */
public class frmMain extends javax.swing.JFrame {

    private static final java.util.logging.Logger logger = java.util.logging.Logger.getLogger(frmMain.class.getName());

    /**
     * Creates new form frmMain
     */
    public frmMain() {
        initComponents();
        setExtendedState(JFrame.MAXIMIZED_BOTH); // Maximize the window
        setIconImage(new javax.swing.ImageIcon(getClass().getResource("/Forms/icon.png")).getImage());
        // Set cursor to pointer for menus (safe checks)
        java.awt.Cursor hand = new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR);
        if (menuRegistrar != null)
            menuRegistrar.setCursor(hand);
        if (menuConsultar != null)
            menuConsultar.setCursor(hand);
        if (menuOpcionesAvanzadas != null)
            menuOpcionesAvanzadas.setCursor(hand);
        if (menuCaja != null)
            menuCaja.setCursor(hand);
        if (menuReportes != null)
            menuReportes.setCursor(hand);
        if (menuSalir != null)
            menuSalir.setCursor(hand);

        // Set cursor to pointer for submenu items
        menuRegistrarComprobante.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
        menuRegistrarCliente.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
        menuConsultarTodosComprobantes.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
        menuConsultarComprobantesNoCancelados.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
        menuConsultarComprobantesCancelados.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
        menuConsultarClientes.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
        menuAvanzadoServicios.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
        menuAvanzadoUsuarios.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
        menuCajaCerrar.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
        menuReportesFinancieros.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
        menuReportesCargaTrabajo.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
        menuReportesExportarComprobantes.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
        menuReportesHistorico.setCursor(hand);
        if (menuReportesRecogidosCancelados != null)
            menuReportesRecogidosCancelados.setCursor(hand);

        // Custom action for menu Salir
        menuSalir.addMouseListener(new MouseListener() {
            @Override
            public void mouseClicked(MouseEvent e) {

            }

            @Override
            public void mousePressed(MouseEvent e) {
                // Set button text to Spanish
                UIManager.put("OptionPane.yesButtonText", "Sí");
                UIManager.put("OptionPane.noButtonText", "No");

                int response = javax.swing.JOptionPane.showConfirmDialog(
                        null,
                        "¿Estás seguro de salir?",
                        "SISTEMA DE LAVANDERÍA 1.0",
                        javax.swing.JOptionPane.YES_NO_OPTION,
                        javax.swing.JOptionPane.WARNING_MESSAGE);

                if (response == javax.swing.JOptionPane.YES_OPTION) {
                    System.exit(0); // Exit the application
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {

            }

            @Override
            public void mouseEntered(MouseEvent e) {

            }

            @Override
            public void mouseExited(MouseEvent e) {

            }
        });

        // Open standalone client dialog when selecting Registrar -> Cliente
        menuRegistrarCliente.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                DlgNuevoCliente dlg = new DlgNuevoCliente(frmMain.this);
                dlg.setLocationRelativeTo(frmMain.this);
                dlg.setVisible(true);
            }
        });

        // Comprobantes listings
        menuConsultarTodosComprobantes.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                openComprobantesFrame(frmConsultarComprobantes.Mode.DEFAULT);
            }
        });
        menuConsultarComprobantesNoCancelados.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                openComprobantesFrame(frmConsultarComprobantes.Mode.RECIBIDOS);
            }
        });
        menuConsultarComprobantesCancelados.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                openComprobantesFrame(frmConsultarComprobantes.Mode.CANCELADOS);
            }
        });
        menuConsultarClientsAction();
        menuReportesHistorico.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                // 'Historico comprobantes' should open the unfiltered Todos listing
                openComprobantesFrame(frmConsultarComprobantes.Mode.TODOS);
            }
        });
        menuReportesRecogidosCancelados.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                // Abrir reporte filtrado: RECOGIDO + CANCELADO
                openComprobantesRecogidosCancelados();
            }
        });
        // Mover 'Historico comprobantes' y 'Recogidos y Cancelados' del menú Reportes
        // al menú Consultar, colocándolos encima del submenú 'Clientes'
        try {
            int idxClientes = -1;
            for (int i = 0; i < menuConsultar.getItemCount(); i++) {
                javax.swing.JMenuItem it = menuConsultar.getItem(i);
                if (it == menuConsultarClientes) {
                    idxClientes = i;
                    break;
                }
            }
            if (idxClientes >= 0) {
                // quitar del menú Reportes para evitar duplicados
                if (menuReportesHistorico.getParent() == menuReportes)
                    menuReportes.remove(menuReportesHistorico);
                if (menuReportesRecogidosCancelados != null
                        && menuReportesRecogidosCancelados.getParent() == menuReportes)
                    menuReportes.remove(menuReportesRecogidosCancelados);
                // insertar en Consultar, justo antes de 'Clientes'
                menuConsultar.insert(menuReportesHistorico, idxClientes);
                if (menuReportesRecogidosCancelados != null)
                    menuConsultar.insert(menuReportesRecogidosCancelados, idxClientes + 1);
            }
        } catch (Exception ignored) {
        }
        menuReportesFinancieros.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                // close existing instances first
                for (javax.swing.JInternalFrame f : desktopPane.getAllFrames()) {
                    if (f instanceof frmReporteFinanciero) {
                        try {
                            f.setClosed(true);
                        } catch (Exception ignored) {
                        }
                    }
                }
                frmReporteFinanciero frm = new frmReporteFinanciero();
                desktopPane.add(frm);
                frm.setVisible(true);
            }
        });
        menuReportesCargaTrabajo.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                for (javax.swing.JInternalFrame f : desktopPane.getAllFrames()) {
                    if (f instanceof frmReporteTrabajo) {
                        try {
                            f.setClosed(true);
                        } catch (Exception ignored) {
                        }
                    }
                }
                frmReporteTrabajo frm = new frmReporteTrabajo();
                desktopPane.add(frm);
                frm.setVisible(true);
            }
        });
        menuReportesExportarComprobantes.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                ExportComprobantes.exportAllToCsv(frmMain.this);
            }
        });
        // Usuarios menu - open internal frame (CRUD)
        menuAvanzadoUsuarios.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                // Close any existing instances first
                for (javax.swing.JInternalFrame f : desktopPane.getAllFrames()) {
                    if (f instanceof frmUsuarios) {
                        try {
                            f.setClosed(true);
                        } catch (Exception ignored) {
                        }
                    }
                }
                frmUsuarios frm = new frmUsuarios();
                desktopPane.add(frm);
                frm.setVisible(true);
            }
        });
        // Servicios menu - open internal frame (CRUD servicios)
        menuAvanzadoServicios.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                for (javax.swing.JInternalFrame f : desktopPane.getAllFrames()) {
                    if (f instanceof frmServicios) {
                        try {
                            f.setClosed(true);
                        } catch (Exception ignored) {
                        }
                    }
                }
                frmServicios frm = new frmServicios();
                desktopPane.add(frm);
                frm.setVisible(true);
            }
        });

        // Configuración de impresora térmica 80mm (LN-POS80-CX) en Opciones Avanzadas
        javax.swing.JMenuItem menuAvanzadoImpresora = new javax.swing.JMenuItem("Impresora Térmica (LN-POS80-CX)");
        menuAvanzadoImpresora.setFont(new java.awt.Font("Segoe UI", 1, 14));
        menuAvanzadoImpresora.setCursor(hand);
        menuAvanzadoImpresora.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                DlgPrinterConfig dlg = new DlgPrinterConfig(frmMain.this);
                dlg.setVisible(true);
            }
        });
        menuOpcionesAvanzadas.add(menuAvanzadoImpresora);

        // Caja - Aperturar Caja (manual, útil si se cerró una caja previa o quedó abierto desde ayer)
        javax.swing.JMenuItem menuCajaAperturar = new javax.swing.JMenuItem("Aperturar Caja");
        menuCajaAperturar.setFont(new java.awt.Font("Segoe UI", 1, 14));
        menuCajaAperturar.setMargin(new java.awt.Insets(3, 6, 4, 6));
        menuCajaAperturar.setCursor(hand);
        menuCajaAperturar.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                if (DlgAperturaCajaSimple.hayAperturaHoy()) {
                    javax.swing.JOptionPane.showMessageDialog(frmMain.this,
                            "Ya existe una caja abierta para el día de hoy.",
                            "Caja Abierta",
                            javax.swing.JOptionPane.INFORMATION_MESSAGE);
                    return;
                }
                DlgAperturaCajaSimple dlg = new DlgAperturaCajaSimple(frmMain.this, currentUserId, false);
                dlg.setVisible(true);
            }
        });
        menuCaja.insert(menuCajaAperturar, 0);

        // Caja - Cerrar Caja
        menuCajaCerrar.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                DlgCierreCajaSimple dlg = new DlgCierreCajaSimple(frmMain.this, currentUserId);
                dlg.setVisible(true);
            }
        });
        
        // Caja - Ver Estado / Egresos
        menuCajaEstado.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                DlgEstadoCaja dlg = new DlgEstadoCaja(frmMain.this, currentUserId);
                dlg.setVisible(true);
            }
        });
    }

    /**
     * Create main frame and apply role-based menu visibility.
     * If roleId != 1 then hide advanced options and reports menus.
     */
    public frmMain(int roleId) {
        this();
        // keep role id so child frames can enforce role-based behavior
        this.currentUserRole = roleId;
        // role 1 is admin; hide menus for other roles
        boolean isAdmin = (roleId == 1);
        menuOpcionesAvanzadas.setVisible(isAdmin);
        // Make reports menu visible for all roles per user request
        menuReportes.setVisible(true);
    }

    /**
     * Constructor that receives both roleId and userId from the login form.
     */
    public frmMain(int roleId, int userId) {
        this(roleId);
        this.currentUserId = userId;

        // Verificar apertura de caja después de que la ventana esté visible
        javax.swing.SwingUtilities.invokeLater(() -> verificarAperturaCaja());
    }

    /**
     * Verifica si hay apertura de caja HOY.
     * Si no hay, muestra el diálogo de apertura automáticamente.
     */
    private void verificarAperturaCaja() {
        if (!DlgAperturaCajaSimple.hayAperturaHoy()) {
            DlgAperturaCajaSimple dlg = new DlgAperturaCajaSimple(this, currentUserId);
            dlg.setVisible(true);

            // Si el usuario canceló la apertura, cerrar el sistema
            if (!dlg.isAperturaExitosa()) {
                System.exit(0);
            }
        }
    }

    // store current user's role for internal frames to query
    private int currentUserRole = 1;

    // store current user's id (from users.id)
    private int currentUserId = 1;

    public int getCurrentUserRole() {
        return currentUserRole;
    }

    public int getCurrentUserId() {
        return currentUserId;
    }

    private void menuConsultarClientsAction() {
        menuConsultarClientes.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                // if already open bring to front
                for (javax.swing.JInternalFrame f : desktopPane.getAllFrames()) {
                    if (f instanceof frmConsultarClientes) {
                        try {
                            f.setSelected(true);
                        } catch (java.beans.PropertyVetoException ignored) {
                        }
                        f.toFront();
                        return;
                    }
                }
                frmConsultarClientes frm = new frmConsultarClientes();
                desktopPane.add(frm);
                frm.setVisible(true);
            }
        });
    }

    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    // <editor-fold defaultstate="collapsed" desc="Generated
    // <editor-fold defaultstate="collapsed" desc="Generated
    // <editor-fold defaultstate="collapsed" desc="Generated
    // Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        desktopPane = new javax.swing.JDesktopPane();
        jMenuBar1 = new javax.swing.JMenuBar();
        menuRegistrar = new javax.swing.JMenu();
        menuRegistrarComprobante = new javax.swing.JMenuItem();
        menuRegistrarCliente = new javax.swing.JMenuItem();
        menuConsultar = new javax.swing.JMenu();
        menuConsultarTodosComprobantes = new javax.swing.JMenuItem();
        menuConsultarComprobantesNoCancelados = new javax.swing.JMenuItem();
        menuConsultarComprobantesCancelados = new javax.swing.JMenuItem();
        menuConsultarClientes = new javax.swing.JMenuItem();
        menuOpcionesAvanzadas = new javax.swing.JMenu();
        menuAvanzadoServicios = new javax.swing.JMenuItem();
        menuAvanzadoUsuarios = new javax.swing.JMenuItem();
        menuReportes = new javax.swing.JMenu();
        menuReportesFinancieros = new javax.swing.JMenuItem();
        menuReportesCargaTrabajo = new javax.swing.JMenuItem();
        menuReportesExportarComprobantes = new javax.swing.JMenuItem();
        menuReportesHistorico = new javax.swing.JMenuItem();
        menuSalir = new javax.swing.JMenu();

        setDefaultCloseOperation(javax.swing.WindowConstants.EXIT_ON_CLOSE);
        setTitle("SISTEMA DE LAVANDERIA 1.0");

        desktopPane.setBackground(new java.awt.Color(171, 171, 171));

        javax.swing.GroupLayout desktopPaneLayout = new javax.swing.GroupLayout(desktopPane);
        desktopPane.setLayout(desktopPaneLayout);
        desktopPaneLayout.setHorizontalGroup(
                desktopPaneLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                        .addGap(0, 1132, Short.MAX_VALUE));
        desktopPaneLayout.setVerticalGroup(
                desktopPaneLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                        .addGap(0, 524, Short.MAX_VALUE));

        menuRegistrar.setText("Registrar");
        menuRegistrar.setMargin(new java.awt.Insets(3, 8, 3, 8));

        menuRegistrarComprobante.setAccelerator(javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_N,
                java.awt.event.InputEvent.CTRL_DOWN_MASK));
        menuRegistrarComprobante.setText("Comprobante");
        menuRegistrarComprobante.setMargin(new java.awt.Insets(3, 6, 4, 6));
        menuRegistrarComprobante.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                menuRegistrarComprobanteActionPerformed(evt);
            }
        });
        menuRegistrar.add(menuRegistrarComprobante);

        menuRegistrarCliente.setText("Cliente");
        menuRegistrarCliente.setMargin(new java.awt.Insets(3, 5, 4, 6));
        menuRegistrar.add(menuRegistrarCliente);

        jMenuBar1.add(menuRegistrar);

        menuConsultar.setText("Consultar");
        menuConsultar.setMargin(new java.awt.Insets(3, 8, 3, 8));

        menuConsultarTodosComprobantes.setText("Todos los Comprobantes (MENOS LOS RECOGIDOS o ANULADOS)");
        menuConsultarTodosComprobantes.setMargin(new java.awt.Insets(3, 6, 4, 6));
        menuConsultar.add(menuConsultarTodosComprobantes);

        menuConsultarComprobantesNoCancelados.setText("Comprobantes NO Cancelados");
        menuConsultarComprobantesNoCancelados.setMargin(new java.awt.Insets(3, 6, 4, 6));
        menuConsultar.add(menuConsultarComprobantesNoCancelados);

        menuConsultarComprobantesCancelados.setText("Comprobantes YA Cancelados");
        menuConsultarComprobantesCancelados.setMargin(new java.awt.Insets(3, 6, 4, 6));
        menuConsultar.add(menuConsultarComprobantesCancelados);

        menuConsultarClientes.setText("Clientes");
        menuConsultarClientes.setMargin(new java.awt.Insets(3, 6, 4, 6));
        menuConsultar.add(menuConsultarClientes);

        jMenuBar1.add(menuConsultar);

        menuOpcionesAvanzadas.setText("Opciones Avanzadas");
        menuOpcionesAvanzadas.setMargin(new java.awt.Insets(3, 8, 3, 8));

        menuAvanzadoServicios.setText("Servicios");
        menuAvanzadoServicios.setMargin(new java.awt.Insets(3, 6, 4, 6));
        menuOpcionesAvanzadas.add(menuAvanzadoServicios);

        menuAvanzadoUsuarios.setText("Usuarios");
        menuAvanzadoUsuarios.setMargin(new java.awt.Insets(3, 6, 4, 6));
        menuOpcionesAvanzadas.add(menuAvanzadoUsuarios);

        jMenuBar1.add(menuOpcionesAvanzadas);

        // --- Caja menu (re-added) ---
        menuCaja = new javax.swing.JMenu();
        menuCaja.setText("Caja");
        menuCaja.setMargin(new java.awt.Insets(3, 8, 3, 8));
        
        menuCajaEstado = new javax.swing.JMenuItem();
        menuCajaEstado.setText("Estado de Caja / Egresos");
        menuCajaEstado.setMargin(new java.awt.Insets(3, 6, 4, 6));
        menuCaja.add(menuCajaEstado);

        menuCajaCerrar = new javax.swing.JMenuItem();
        menuCajaCerrar.setText("Cerrar Caja");
        menuCajaCerrar.setMargin(new java.awt.Insets(3, 6, 4, 6));
        menuCaja.add(menuCajaCerrar);
        jMenuBar1.add(menuCaja);

        menuReportes.setText("Reportes");
        menuReportes.setMargin(new java.awt.Insets(3, 8, 3, 8));

        menuReportesFinancieros.setText("Financieros");
        menuReportesFinancieros.setMargin(new java.awt.Insets(3, 6, 4, 6));
        menuReportes.add(menuReportesFinancieros);

        menuReportesCargaTrabajo.setText("Carga de trabajo");
        menuReportesCargaTrabajo.setMargin(new java.awt.Insets(3, 6, 4, 6));
        menuReportes.add(menuReportesCargaTrabajo);

        menuReportesExportarComprobantes.setText("Exportar todos los comprobantes");
        menuReportesExportarComprobantes.setMargin(new java.awt.Insets(3, 6, 4, 6));
        menuReportes.add(menuReportesExportarComprobantes);

        menuReportesHistorico.setText("Historico comprobantes (ABSOLUTAMENTE TODOS)");
        menuReportesHistorico.setMargin(new java.awt.Insets(3, 6, 4, 6));
        menuReportes.add(menuReportesHistorico);

        // Add 'Recogidos y Cancelados' so it exists; later we may relocate it to
        // Consultar
        menuReportesRecogidosCancelados = new javax.swing.JMenuItem();
        menuReportesRecogidosCancelados.setText("Recogidos y Cancelados");
        menuReportesRecogidosCancelados.setMargin(new java.awt.Insets(3, 6, 4, 6));
        menuReportes.add(menuReportesRecogidosCancelados);

        jMenuBar1.add(menuReportes);

        menuSalir.setText("Salir");
        menuSalir.setMargin(new java.awt.Insets(3, 8, 3, 8));
        jMenuBar1.add(menuSalir);

        setJMenuBar(jMenuBar1);

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(getContentPane());
        getContentPane().setLayout(layout);
        layout.setHorizontalGroup(
                layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                        .addComponent(desktopPane));
        layout.setVerticalGroup(
                layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                        .addComponent(desktopPane));

        pack();
    }// </editor-fold>//GEN-END:initComponents

    private void menuRegistrarComprobanteActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_menuRegistrarComprobanteActionPerformed

        // Check if the internal frame is already open
        for (javax.swing.JInternalFrame frame : desktopPane.getAllFrames()) {
            if (frame instanceof frmRegistrarComprobante) {
                frame.toFront(); // Bring the existing frame to the front
                try {
                    frame.setSelected(true); // Select the frame
                } catch (java.beans.PropertyVetoException ex) {
                    ex.printStackTrace();
                }
                return; // Exit the method to prevent opening a new instance
            }
        }

        // Create a new instance of frmRegistrarComprobante
        frmRegistrarComprobante registrarForm = new frmRegistrarComprobante();
        // pass current user's role so the child frame can enforce edit rules
        registrarForm.setCurrentUserRole(this.currentUserRole);
        // pass current user's id so the child frame can record who created the
        // comprobante
        registrarForm.setCurrentUserId(this.currentUserId);

        // Add the internal frame to the desktop pane
        desktopPane.add(registrarForm);

        // Make the internal frame visible
        registrarForm.setVisible(true);
    }// GEN-LAST:event_menuRegistrarComprobanteActionPerformed

    private void openComprobantesFrame(frmConsultarComprobantes.Mode mode) {
        // Close any existing frmConsultarComprobantes instances so opening a
        // different listing replaces the previous one automatically.
        for (javax.swing.JInternalFrame f : desktopPane.getAllFrames()) {
            if (f instanceof frmConsultarComprobantes) {
                try {
                    f.setClosed(true);
                } catch (Exception ignored) {
                }
            }
        }
        frmConsultarComprobantes frm;
        if (mode == frmConsultarComprobantes.Mode.RECIBIDOS) {
            frm = new frmConsultarComprobantesNoCancelados();
        } else if (mode == frmConsultarComprobantes.Mode.CANCELADOS) {
            frm = new frmConsultarComprobantesCancelados();
        } else if (mode == frmConsultarComprobantes.Mode.TODOS) {
            frm = new frmConsultarComprobantesTodos();
        } else {
            frm = new frmConsultarComprobantes(mode);
        }
        frm.setCurrentUserRole(this.currentUserRole);
        desktopPane.add(frm);
        frm.setVisible(true);
    }

    /**
     * Abre el reporte de comprobantes RECOGIDOS y CANCELADOS
     */
    private void openComprobantesRecogidosCancelados() {
        // Cerrar cualquier instancia existente de frmConsultarComprobantes
        for (javax.swing.JInternalFrame f : desktopPane.getAllFrames()) {
            if (f instanceof frmConsultarComprobantes) {
                try {
                    f.setClosed(true);
                } catch (Exception ignored) {
                }
            }
        }
        frmConsultarComprobantesRecogidosCancelados frm = new frmConsultarComprobantesRecogidosCancelados();
        frm.setCurrentUserRole(this.currentUserRole);
        desktopPane.add(frm);
        frm.setVisible(true);
    }

    /**
     * @param args the command line arguments
     */
    public static void main(String args[]) {
        /* Set the Nimbus look and feel */
        // <editor-fold defaultstate="collapsed" desc=" Look and feel setting code
        // (optional) ">
        /*
         * If Nimbus (introduced in Java SE 6) is not available, stay with the default
         * look and feel.
         * For details see
         * http://download.oracle.com/javase/tutorial/uiswing/lookandfeel/plaf.html
         */
        try {
            for (javax.swing.UIManager.LookAndFeelInfo info : javax.swing.UIManager.getInstalledLookAndFeels()) {
                if ("Windows".equals(info.getName())) {
                    javax.swing.UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
        } catch (ReflectiveOperationException | javax.swing.UnsupportedLookAndFeelException ex) {
            logger.log(java.util.logging.Level.SEVERE, null, ex);
        }
        // </editor-fold>

        /* Create and display the form */
        // When run directly from IDE, open as admin so menus are visible for
        // development
        java.awt.EventQueue.invokeLater(() -> new frmMain(1).setVisible(true));
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JDesktopPane desktopPane;
    private javax.swing.JMenuBar jMenuBar1;
    private javax.swing.JMenuItem menuAvanzadoServicios;
    private javax.swing.JMenuItem menuAvanzadoUsuarios;
    private javax.swing.JMenu menuConsultar;
    private javax.swing.JMenuItem menuConsultarClientes;
    private javax.swing.JMenuItem menuConsultarComprobantesCancelados;
    private javax.swing.JMenuItem menuConsultarComprobantesNoCancelados;
    private javax.swing.JMenuItem menuConsultarTodosComprobantes;
    private javax.swing.JMenu menuOpcionesAvanzadas;
    private javax.swing.JMenu menuRegistrar;
    private javax.swing.JMenuItem menuRegistrarCliente;
    private javax.swing.JMenuItem menuRegistrarComprobante;
    private javax.swing.JMenu menuReportes;
    private javax.swing.JMenuItem menuReportesCargaTrabajo;
    private javax.swing.JMenuItem menuReportesExportarComprobantes;
    private javax.swing.JMenuItem menuReportesFinancieros;
    private javax.swing.JMenuItem menuReportesHistorico;
    private javax.swing.JMenuItem menuReportesRecogidosCancelados;
    private javax.swing.JMenu menuSalir;
    private javax.swing.JMenu menuCaja;
    private javax.swing.JMenuItem menuCajaEstado;
    private javax.swing.JMenuItem menuCajaCerrar;
    // End of variables declaration//GEN-END:variables
}
