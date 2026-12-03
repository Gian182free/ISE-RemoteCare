package remotecare.view;

import remotecare.model.config.LoadConfig;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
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
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.geom.RoundRectangle2D;

/**
 * Main window of the RemoteCare simulation: header, map and legend.
 *
 */
public final class RemoteCareFrame extends JFrame {

    private static final Color HEADER_BG = new Color(15, 23, 42);
    private static final Color HEADER_SUBTITLE = new Color(148, 163, 184);
    private static final Color LEGEND_BG = new Color(248, 250, 252);
    private static final Color LEGEND_BORDER = new Color(226, 232, 240);
    private static final Color LEGEND_TEXT = new Color(51, 65, 85);

    /**
     * Builds the window; call from the Swing thread (or use {@link #open(LoadConfig)}).
     *
     * @param config the loaded simulation configuration
     */
    public RemoteCareFrame(final LoadConfig config) {
        super("RemoteCare — Medical Command Center");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLayout(new BorderLayout());

        add(buildHeader(), BorderLayout.NORTH);
        add(new RemoteCareMap(config), BorderLayout.CENTER); // no JScrollPane on purpose
        add(buildLegend(), BorderLayout.SOUTH);

        pack();
        lockMinimumSize();
        setLocationRelativeTo(null);
    }

    /**
     * Creates and shows the window on the Swing event thread.
     *
     * @param config the loaded simulation configuration
     */
    public static void open(final LoadConfig config) {
        SwingUtilities.invokeLater(() -> new RemoteCareFrame(config).setVisible(true));
    }

    private JComponent buildHeader() {
        final JPanel header = new JPanel();
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.setBackground(HEADER_BG);
        header.setBorder(BorderFactory.createEmptyBorder(22, 24, 18, 24));

        final JLabel title = new JLabel("REMOTECARE");
        title.setFont(new Font("Segoe UI", Font.BOLD, 26));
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
        final JPanel legend = new JPanel(new FlowLayout(FlowLayout.LEFT, 26, 10));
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

    /** Small rounded color square used in the legend. */
    private record Swatch(Color color) implements Icon {
        private static final int SIZE = 16;

        @Override
        public void paintIcon(final Component c, final Graphics g, final int x, final int y) {
            final Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(color);
                g2.fill(new RoundRectangle2D.Double(x, y, SIZE, SIZE, 5, 5));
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

    /**
     * Prevents the window from being shrunk below its packed size (capped to the screen size).
     * Must be called right after {@link #pack()}.
     */
    private void lockMinimumSize() {
        final Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        final Dimension packed = getSize();
        final Dimension min = new Dimension(
                Math.min(packed.width, screen.width),
                Math.min(packed.height, screen.height));

        setMinimumSize(min);

        // Safety net: some window managers ignore setMinimumSize, so snap back manually
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(final ComponentEvent e) {
                final int w = Math.max(getWidth(), min.width);
                final int h = Math.max(getHeight(), min.height);
                if (w != getWidth() || h != getHeight()) {
                    setSize(w, h);
                }
            }
        });
    }
} 

