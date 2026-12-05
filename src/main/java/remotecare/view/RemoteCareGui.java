package remotecare.view;

import remotecare.model.config.LoadConfig;
import remotecare.model.field.GridWorld;
import remotecare.rbac.Role;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Main GUI window for the RemoteCare simulation, displaying the header,
 * territorial map, live side monitor (actors and recent events), and legend.
 */
public final class RemoteCareGui {

    private static final Color HEADER_BG = new Color(15, 23, 42);
    private static final Color HEADER_SUBTITLE = new Color(148, 163, 184);
    private static final Color LEGEND_BG = new Color(248, 250, 252);
    private static final Color LEGEND_BORDER = new Color(226, 232, 240);
    private static final Color LEGEND_TEXT = new Color(51, 65, 85);
    private static final Color PANEL_BG = new Color(248, 250, 252);

    private static final Color ROW_GREEN = new Color(220, 252, 231);
    private static final Color ROW_YELLOW = new Color(254, 249, 195);
    private static final Color ROW_RED = new Color(254, 226, 226);

    private static final int MAX_RECENT_EVENTS = 25;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final JFrame frame = new JFrame("RemoteCare — Medical Command Center");
    private final RemoteCareMap map;
    private final GridWorld gridWorld;

    private final DefaultTableModel actorsModel = new DefaultTableModel(
            new Object[]{"Agents", "Role", "Status", "Action"}, 0) {
        @Override
        public boolean isCellEditable(final int row, final int column) {
            return false;
        }
    };
    private final JTable actorsTable = new JTable(actorsModel);
    private final JTextArea eventsArea = new JTextArea();

    private final Map<String, ActorRow> actorRows = new LinkedHashMap<>();
    private final Deque<String> recentEvents = new ArrayDeque<>();

    private record ActorRow(String name, String role, String status, String action) {
    }

    public RemoteCareGui(final LoadConfig config) {
        this(config, null);
    }

    public RemoteCareGui(final LoadConfig config, final GridWorld gridWorld) {
        this.gridWorld = gridWorld;
        this.map = new RemoteCareMap(config, gridWorld);
        this.map.setMinimumSize(new Dimension(120, 200));

        seedInitialActors(config);

        final JSplitPane horizontalSplit = new JSplitPane(
                JSplitPane.HORIZONTAL_SPLIT,
                map,
                buildSideMonitor()
        );
        horizontalSplit.setOneTouchExpandable(true);
        horizontalSplit.setContinuousLayout(true);
        horizontalSplit.setResizeWeight(0.68);
        horizontalSplit.setDividerSize(10);

        frame.setLayout(new BorderLayout());
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

        frame.add(buildHeader(), BorderLayout.NORTH);
        frame.add(horizontalSplit, BorderLayout.CENTER);
        frame.add(buildLegend(), BorderLayout.SOUTH);

        configureBounds();
    }

    private void seedInitialActors(final LoadConfig config) {
        if (config == null) {
            return;
        }
        registerActor("control_center", "IDLE", "Monitoring");
        if (config.getAmbulances() != null) {
            for (final var amb : config.getAmbulances().getAllAmbulances()) {
                registerActor(amb.getId(), "IDLE", "At base " + amb.getPosition());
            }
        }
        if (config.getHospitals() != null) {
            for (final var hosp : config.getHospitals().all()) {
                registerActor(hosp.getId(), "IDLE", "Awaiting calls");
            }
        }
        if (config.getNurses() != null) {
            for (final var nurse : config.getNurses().all()) {
                registerActor(nurse.getId(), "IDLE", "Standby");
            }
        }
        if (config.getDoctors() != null) {
            for (final var doc : config.getDoctors().all()) {
                registerActor(doc.getId(), "IDLE", "On duty");
            }
        }
        if (config.getPatients() != null) {
            for (final var pat : config.getPatients().all()) {
                final String risk = pat.currentRisk() != null ? pat.currentRisk().name() : "GREEN";
                registerActor(pat.name(), risk, pat.pathology());
            }
        }
        rebuildTableModel();
    }

    private void registerActor(final String name, final String status, final String action) {
        final String roleName = Role.fromAgentName(name).name();
        actorRows.putIfAbsent(name, new ActorRow(name, roleName, status, action));
    }

    private JComponent buildSideMonitor() {
        actorsTable.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        actorsTable.setRowHeight(22);
        actorsTable.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);
        actorsTable.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));

        if (actorsTable.getColumnModel().getColumnCount() >= 4) {
            actorsTable.getColumnModel().getColumn(0).setPreferredWidth(105);
            actorsTable.getColumnModel().getColumn(1).setPreferredWidth(115);
            actorsTable.getColumnModel().getColumn(2).setPreferredWidth(75);
            actorsTable.getColumnModel().getColumn(3).setPreferredWidth(155);
        }

        final JPanel actorsPanel = new JPanel(new BorderLayout(0, 6));
        actorsPanel.setBackground(PANEL_BG);
        actorsPanel.setBorder(BorderFactory.createTitledBorder("Actors"));
        actorsPanel.add(new JScrollPane(actorsTable), BorderLayout.CENTER);

        eventsArea.setEditable(false);
        eventsArea.setFont(new Font("Consolas", Font.PLAIN, 11));
        eventsArea.setLineWrap(true);
        eventsArea.setWrapStyleWord(true);

        final JPanel eventsPanel = new JPanel(new BorderLayout(0, 6));
        eventsPanel.setBackground(PANEL_BG);
        eventsPanel.setBorder(BorderFactory.createTitledBorder("The latest events"));
        eventsPanel.add(new JScrollPane(eventsArea), BorderLayout.CENTER);

        final JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, actorsPanel, eventsPanel);
        split.setResizeWeight(0.62);
        split.setDividerSize(6);
        split.setPreferredSize(new Dimension(450, 500));
        split.setMinimumSize(new Dimension(120, 200));

        actorsTable.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value,
                    boolean isSelected, boolean hasFocus, int row, int column) {
                final Component c = super.getTableCellRendererComponent(
                        table, value, isSelected, hasFocus, row, column);
                setToolTipText(value != null ? value.toString() : null);

                if (!isSelected) {
                    final Object agentObj = table.getModel().getValueAt(row, 0);
                    final Color bg = rowColorForAgent(agentObj != null ? agentObj.toString() : null);
                    c.setBackground(bg != null ? bg : Color.WHITE);
                    c.setForeground(new Color(15, 23, 42));
                }
                return c;
            }
        });

        return split;
    }

    private Color rowColorForAgent(final String agentName) {
        if (agentName == null || gridWorld == null || gridWorld.getPatientDirectory() == null) {
            return null;
        }
        return gridWorld.getPatientDirectory().find(agentName)
                .map(pat -> {
                    if (pat.currentRisk() == null) {
                        return ROW_GREEN;
                    }
                    return switch (pat.currentRisk()) {
                        case RED -> ROW_RED;
                        case YELLOW -> ROW_YELLOW;
                        case GREEN -> ROW_GREEN;
                    };
                })
                .orElse(null);
    }

    public void updateAgentActivity(final String agentName, final String status, final String action) {
        if (agentName == null || agentName.isBlank()) {
            return;
        }
        SwingUtilities.invokeLater(() -> {
            final String roleName = Role.fromAgentName(agentName).name();
            actorRows.put(agentName, new ActorRow(agentName, roleName, status, action));
            rebuildTableModel();
        });
    }

    public void recordEvent(final String message) {
        if (message == null || message.isBlank()) {
            return;
        }
        final String stamped = "[" + LocalTime.now().format(TIME_FMT) + "] " + message;
        SwingUtilities.invokeLater(() -> {
            if (recentEvents.size() >= MAX_RECENT_EVENTS) {
                recentEvents.removeLast();
            }
            recentEvents.addFirst(stamped);
            eventsArea.setText(String.join("\n", recentEvents));
            eventsArea.setCaretPosition(0);
        });
    }

    private void syncLiveWorldStates() {
        if (gridWorld == null) {
            return;
        }
        for (final var amb : gridWorld.getAllAmbulances()) {
            final ActorRow prev = actorRows.get(amb.getId());
            final String prevStatus = prev != null ? prev.status() : "ACTIVE";
            final String detail = amb.getDestination() != null
                    ? "-> " + amb.getDestination() + " @ " + amb.getPosition()
                    : "@ " + amb.getPosition();
            actorRows.put(amb.getId(), new ActorRow(
                    amb.getId(),
                    Role.AMBULANCE.name(),
                    prevStatus,
                    detail));
        }
        if (gridWorld.getPatientDirectory() != null) {
            for (final var pat : gridWorld.getPatientDirectory().all()) {
                final String risk = pat.currentRisk() != null ? pat.currentRisk().name() : "GREEN";
                final String status = pat.isBoarded()
                        ? "BOARDED (" + pat.boardedByAmbulance() + ")"
                        : risk;
                final String vitals = String.format("HR=%d BP=%d SpO2=%d Glu=%d",
                        pat.heartRate(), pat.bloodPressure(), pat.spO2(), pat.glucose());
                final String action = pat.pathology() + " [" + vitals + "] @ " + pat.position();
                actorRows.put(pat.name(), new ActorRow(
                        pat.name(),
                        Role.PATIENT.name(),
                        status,
                        action));
            }
        }
        rebuildTableModel();
    }

    private void rebuildTableModel() {
        actorsModel.setRowCount(0);
        for (final ActorRow row : actorRows.values()) {
            actorsModel.addRow(new Object[]{row.name(), row.role(), row.status(), row.action()});
        }
    }

    private void configureBounds() {
        final Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        frame.pack();

        final Dimension packed = frame.getSize();
        final int maxAllowedWidth = Math.max(720, screen.width - 40);
        final int maxAllowedHeight = Math.max(480, screen.height - 40);

        final int initialWidth = Math.min(packed.width, maxAllowedWidth);
        final int initialHeight = Math.min(packed.height, maxAllowedHeight);
        frame.setSize(initialWidth, initialHeight);

        final int minWidth = Math.min(820, initialWidth);
        final int minHeight = Math.min(540, initialHeight);
        frame.setMinimumSize(new Dimension(minWidth, minHeight));

        frame.setLocation(
                screen.x + (screen.width - frame.getWidth()) / 2,
                screen.y + (screen.height - frame.getHeight()) / 2
        );
    }

    private JComponent buildHeader() {
        final JPanel header = new JPanel();
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.setBackground(HEADER_BG);
        header.setBorder(BorderFactory.createEmptyBorder(16, 22, 14, 22));

        final JLabel title = new JLabel("REMOTECARE");
        title.setFont(new Font("Segoe UI", Font.BOLD, 24));
        title.setForeground(Color.WHITE);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);

        final JLabel subtitle = new JLabel("Autonomous Multi-Agent Healthcare Simulation");
        subtitle.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        subtitle.setForeground(HEADER_SUBTITLE);
        subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);

        header.add(title);
        header.add(subtitle);
        return header;
    }

    private JComponent buildLegend() {
        final JPanel legend = new JPanel(new FlowLayout(FlowLayout.LEFT, 22, 10));
        legend.setBackground(LEGEND_BG);
        legend.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, LEGEND_BORDER));

        legend.add(legendItem("Hospital", new Color(225, 29, 72)));
        legend.add(legendItem("Ambulance", new Color(14, 165, 233)));
        legend.add(legendItem("Patient", new Color(245, 158, 11)));
        legend.add(legendItem("Nurse", new Color(16, 185, 129)));
        legend.add(legendItem("Doctor", new Color(139, 92, 246)));
        return legend;
    }

    private static JLabel legendItem(final String text, final Color color) {
        final JLabel label = new JLabel(text, new Swatch(color), JLabel.LEFT);
        label.setIconTextGap(8);
        label.setFont(new Font("Segoe UI", Font.BOLD, 13));
        label.setForeground(LEGEND_TEXT);
        return label;
    }

    private record Swatch(Color color) implements Icon {
        private static final int SIZE = 15;

        @Override
        public void paintIcon(final Component c, final Graphics g, final int x, final int y) {
            final Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(color);
                g2.fill(new RoundRectangle2D.Double(x, y, SIZE, SIZE, 4, 4));
            } finally {
                g2.dispose();
            }
        }

        @Override
        public int getIconWidth() {
            return SIZE;
        }

        @Override
        public int getIconHeight() {
            return SIZE;
        }
    }

    public void open() {
        SwingUtilities.invokeLater(() -> frame.setVisible(true));
    }

    public void refresh() {
        if (!frame.isDisplayable()) {
            return;
        }
        SwingUtilities.invokeLater(() -> {
            syncLiveWorldStates();
            map.repaint();
        });
    }

    public void close() {
        SwingUtilities.invokeLater(frame::dispose);
    }
}