package Forms;

import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.util.List;
import javax.print.PrintService;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;

/**
 * Diálogo de configuración de impresora térmica optimizado para LOPEN LN-POS80-CX.
 * Permite seleccionar modo (USB ESC/POS, Red Ethernet IP:9100 o Gráfico 80mm),
 * ancho de papel/columnas, codificación de caracteres, cortador automático,
 * cajón de dinero RJ11 e imprimir un ticket de calibración de prueba.
 */
public class DlgPrinterConfig extends JDialog {

    private static final String AUTO_DETECT_ITEM = "(Autodetectar LN-POS80-CX / Predeterminada)";

    private static class ColumnOption {
        final int cols;
        final String label;

        ColumnOption(int cols, String label) {
            this.cols = cols;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final JComboBox<PrinterConfig.PrintMode> cbxMode = new JComboBox<>(PrinterConfig.PrintMode.values());
    private final JComboBox<String> cbxPrinter = new JComboBox<>();
    private final JButton btnRefreshPrinters = new JButton("Actualizar");
    private final JTextField txtHost = new JTextField(16);
    private final JSpinner spnPort = new JSpinner(new SpinnerNumberModel(9100, 1, 65535, 1));
    private final JComboBox<ColumnOption> cbxColumns = new JComboBox<>(new ColumnOption[]{
        new ColumnOption(48, "80mm Estándar - 48 columnas (LN-POS80-CX recomendado)"),
        new ColumnOption(42, "80mm Margen seguro - 42 columnas"),
        new ColumnOption(32, "58mm Compacto - 32 columnas")
    });
    private final JComboBox<PrinterConfig.CodePage> cbxCodePage = new JComboBox<>(PrinterConfig.CodePage.values());
    private final JComboBox<PrinterConfig.CutMode> cbxCutMode = new JComboBox<>(PrinterConfig.CutMode.values());
    private final JSpinner spnFeedLines = new JSpinner(new SpinnerNumberModel(4, 0, 10, 1));
    private final JSpinner spnCopies = new JSpinner(new SpinnerNumberModel(1, 1, 5, 1));
    private final JCheckBox chkPrintLogo = new JCheckBox("Imprimir logo de Sepriet al inicio del comprobante");
    private final JCheckBox chkCashDrawer = new JCheckBox("Abrir cajón de dinero (puerto RJ11) al imprimir");
    private final JLabel lblDetectedInfo = new JLabel();

    private boolean saved = false;

    public DlgPrinterConfig(Window owner) {
        super(owner, "Configuración de Impresora Térmica (LN-POS80-CX)", ModalityType.APPLICATION_MODAL);
        initUI();
        loadFromConfig(PrinterConfig.load());
        pack();
        setMinimumSize(getSize());
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    public boolean isSaved() {
        return saved;
    }

    private void initUI() {
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

        JLabel title = new JLabel("Impresora Térmica POS - LOPEN LN-POS80-CX (80mm / ESC/POS)");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 14f));
        root.add(title, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createTitledBorder("Parámetros de Impresión"));
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(5, 6, 5, 6);
        g.anchor = GridBagConstraints.WEST;
        g.fill = GridBagConstraints.HORIZONTAL;

        int row = 0;

        // Modo de impresión
        g.gridx = 0; g.gridy = row; g.weightx = 0;
        form.add(new JLabel("Modo de impresión:"), g);
        g.gridx = 1; g.gridwidth = 2; g.weightx = 1;
        form.add(cbxMode, g);
        row++;

        // Impresora del sistema (USB / Driver)
        g.gridx = 0; g.gridy = row; g.gridwidth = 1; g.weightx = 0;
        form.add(new JLabel("Impresora Windows:"), g);
        g.gridx = 1; g.weightx = 1;
        form.add(cbxPrinter, g);
        g.gridx = 2; g.weightx = 0;
        btnRefreshPrinters.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        form.add(btnRefreshPrinters, g);
        row++;

        // Info detectada
        g.gridx = 1; g.gridy = row; g.gridwidth = 2; g.weightx = 1;
        lblDetectedInfo.setFont(lblDetectedInfo.getFont().deriveFont(Font.ITALIC, 11f));
        form.add(lblDetectedInfo, g);
        row++;

        // Red Ethernet (IP / Puerto)
        g.gridx = 0; g.gridy = row; g.gridwidth = 1; g.weightx = 0;
        form.add(new JLabel("IP / Puerto (Ethernet):"), g);
        JPanel netPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        netPanel.add(txtHost);
        netPanel.add(new JLabel("Puerto:"));
        netPanel.add(spnPort);
        g.gridx = 1; g.gridwidth = 2; g.weightx = 1;
        form.add(netPanel, g);
        row++;

        // Ancho / Columnas
        g.gridx = 0; g.gridy = row; g.gridwidth = 1; g.weightx = 0;
        form.add(new JLabel("Ancho de papel:"), g);
        g.gridx = 1; g.gridwidth = 2; g.weightx = 1;
        form.add(cbxColumns, g);
        row++;

        // Codificación ESC/POS
        g.gridx = 0; g.gridy = row; g.gridwidth = 1; g.weightx = 0;
        form.add(new JLabel("Codificación (tildes/ñ):"), g);
        g.gridx = 1; g.gridwidth = 2; g.weightx = 1;
        form.add(cbxCodePage, g);
        row++;

        // Cortador automático
        g.gridx = 0; g.gridy = row; g.gridwidth = 1; g.weightx = 0;
        form.add(new JLabel("Cortador automático:"), g);
        g.gridx = 1; g.gridwidth = 2; g.weightx = 1;
        form.add(cbxCutMode, g);
        row++;

        // Líneas de avance y copias
        g.gridx = 0; g.gridy = row; g.gridwidth = 1; g.weightx = 0;
        form.add(new JLabel("Avance antes de corte:"), g);
        JPanel spinPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        spinPanel.add(spnFeedLines);
        spinPanel.add(new JLabel("líneas   |   Copias por defecto:"));
        spinPanel.add(spnCopies);
        g.gridx = 1; g.gridwidth = 2; g.weightx = 1;
        form.add(spinPanel, g);
        row++;

        // Logo en cabecera
        g.gridx = 1; g.gridy = row; g.gridwidth = 2; g.weightx = 1;
        form.add(chkPrintLogo, g);
        row++;

        // Cajón de dinero
        g.gridx = 1; g.gridy = row; g.gridwidth = 2; g.weightx = 1;
        form.add(chkCashDrawer, g);

        root.add(form, BorderLayout.CENTER);

        // Botones inferiores
        JPanel buttons = new JPanel(new BorderLayout());
        JPanel leftBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        JButton btnTest = new JButton("Imprimir Prueba (80mm)");
        btnTest.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        leftBtns.add(btnTest);

        JPanel rightBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        JButton btnSave = new JButton("Guardar");
        JButton btnCancel = new JButton("Cancelar");
        btnSave.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btnCancel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        rightBtns.add(btnSave);
        rightBtns.add(btnCancel);

        buttons.add(leftBtns, BorderLayout.WEST);
        buttons.add(rightBtns, BorderLayout.EAST);
        root.add(buttons, BorderLayout.SOUTH);

        setContentPane(root);

        // Listeners
        cbxMode.addActionListener(e -> updateFieldStates());
        cbxPrinter.addActionListener(e -> updateDetectedLabel());
        btnRefreshPrinters.addActionListener(e -> {
            String cur = getSelectedPrinterName();
            populatePrinters(cur);
            updateDetectedLabel();
        });
        btnTest.addActionListener(e -> onTestPrint());
        btnSave.addActionListener(e -> onSave());
        btnCancel.addActionListener(e -> dispose());
    }

    private void populatePrinters(String selectName) {
        DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>();
        model.addElement(AUTO_DETECT_ITEM);
        List<String> names = PrinterConfig.listInstalledPrinterNames();
        for (String name : names) {
            model.addElement(name);
        }
        cbxPrinter.setModel(model);
        if (selectName != null && !selectName.isBlank()) {
            boolean found = false;
            for (int i = 1; i < model.getSize(); i++) {
                if (model.getElementAt(i).equalsIgnoreCase(selectName)) {
                    cbxPrinter.setSelectedIndex(i);
                    found = true;
                    break;
                }
            }
            if (!found) {
                model.addElement(selectName);
                cbxPrinter.setSelectedItem(selectName);
            }
        } else {
            cbxPrinter.setSelectedIndex(0);
        }
    }

    private void loadFromConfig(PrinterConfig cfg) {
        cbxMode.setSelectedItem(cfg.getMode());
        populatePrinters(cfg.getPrinterName());
        txtHost.setText(cfg.getNetworkHost());
        spnPort.setValue(cfg.getNetworkPort());
        for (int i = 0; i < cbxColumns.getItemCount(); i++) {
            if (cbxColumns.getItemAt(i).cols == cfg.getColumns()) {
                cbxColumns.setSelectedIndex(i);
                break;
            }
        }
        cbxCodePage.setSelectedItem(cfg.getCodePage());
        cbxCutMode.setSelectedItem(cfg.getCutMode());
        spnFeedLines.setValue(cfg.getFeedLinesBeforeCut());
        spnCopies.setValue(cfg.getDefaultCopies());
        chkPrintLogo.setSelected(cfg.isPrintLogo());
        chkCashDrawer.setSelected(cfg.isOpenCashDrawer());
        updateFieldStates();
        updateDetectedLabel();
    }

    private String getSelectedPrinterName() {
        Object sel = cbxPrinter.getSelectedItem();
        if (sel == null || AUTO_DETECT_ITEM.equals(sel.toString())) {
            return "";
        }
        return sel.toString().trim();
    }

    private PrinterConfig buildConfigFromForm() {
        PrinterConfig cfg = new PrinterConfig();
        cfg.setMode((PrinterConfig.PrintMode) cbxMode.getSelectedItem());
        cfg.setPrinterName(getSelectedPrinterName());
        cfg.setNetworkHost(txtHost.getText().trim());
        cfg.setNetworkPort(((Number) spnPort.getValue()).intValue());
        ColumnOption colOpt = (ColumnOption) cbxColumns.getSelectedItem();
        cfg.setColumns(colOpt != null ? colOpt.cols : 48);
        cfg.setCodePage((PrinterConfig.CodePage) cbxCodePage.getSelectedItem());
        cfg.setCutMode((PrinterConfig.CutMode) cbxCutMode.getSelectedItem());
        cfg.setFeedLinesBeforeCut(((Number) spnFeedLines.getValue()).intValue());
        cfg.setDefaultCopies(((Number) spnCopies.getValue()).intValue());
        cfg.setPrintLogo(chkPrintLogo.isSelected());
        cfg.setOpenCashDrawer(chkCashDrawer.isSelected());
        return cfg;
    }

    private void updateFieldStates() {
        PrinterConfig.PrintMode mode = (PrinterConfig.PrintMode) cbxMode.getSelectedItem();
        boolean isNet = mode == PrinterConfig.PrintMode.ESCPOS_NET;
        boolean isEscPos = mode != PrinterConfig.PrintMode.GRAPHICS_80MM;

        cbxPrinter.setEnabled(!isNet);
        btnRefreshPrinters.setEnabled(!isNet);
        txtHost.setEnabled(isNet);
        spnPort.setEnabled(isNet);
        cbxCodePage.setEnabled(isEscPos);
        cbxCutMode.setEnabled(isEscPos);
        spnFeedLines.setEnabled(isEscPos);
        chkCashDrawer.setEnabled(isEscPos);
        updateDetectedLabel();
    }

    private void updateDetectedLabel() {
        PrinterConfig cfg = buildConfigFromForm();
        if (cfg.getMode() == PrinterConfig.PrintMode.ESCPOS_NET) {
            lblDetectedInfo.setText("Destino de red: " + cfg.getNetworkHost() + ":" + cfg.getNetworkPort());
            return;
        }
        PrintService ps = cfg.resolvePrintService();
        if (ps != null) {
            lblDetectedInfo.setText("Impresora activa resuelta: " + ps.getName());
        } else {
            lblDetectedInfo.setText("No se detectaron impresoras instaladas en este equipo.");
        }
    }

    private void onTestPrint() {
        PrinterConfig cfg = buildConfigFromForm();
        try {
            ThermalPrinterService.printTestTicket(cfg);
            JOptionPane.showMessageDialog(this,
                    "Ticket de prueba enviado correctamente.\nVerifique que la regla de columnas y los acentos (áéíóúñ) salgan alineados.",
                    "Prueba de Impresión", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this,
                    "No se pudo imprimir el ticket de prueba:\n" + ex.getMessage()
                            + "\n\nSugerencia: si usa driver Windows y falla el modo ESC/POS Directo, pruebe el modo 'Gráfico 80mm' o 'ESC/POS Red'.",
                    "Error de Impresión", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void onSave() {
        PrinterConfig cfg = buildConfigFromForm();
        if (cfg.getMode() == PrinterConfig.PrintMode.ESCPOS_NET && cfg.getNetworkHost().isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "Ingrese la dirección IP de la impresora LN-POS80-CX para el modo Ethernet.",
                    "Validación", JOptionPane.WARNING_MESSAGE);
            txtHost.requestFocusInWindow();
            return;
        }
        try {
            cfg.save();
            saved = true;
            dispose();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this,
                    "Error guardando configuración de impresora:\n" + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }
}
