package remotecare.view;

import remotecare.model.ambulance.AmbulanceInfo;
import remotecare.model.config.LoadConfig;
import remotecare.model.doctor.DoctorInfo;
import remotecare.model.field.GridWorld;
import remotecare.model.general.Position;
import remotecare.model.hospital.HospitalInfo;
import remotecare.model.nurse.NurseInfo;
import remotecare.model.patient.PatientDirectory;
import remotecare.model.patient.PatientInfo;

import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// The RemoteCareMap class is responsible for rendering the simulation's grid world, including hospitals, 
// patients, ambulances, and staff members. It provides a visual representation of the current state of the 
// simulation based on the provided configuration and grid world data.
public final class RemoteCareMap extends JPanel {

    // ---- Layout
    // -----------------------------------------------------------------------------
    private static final int MIN_SIDE = 940;
    private static final int PREFERRED_SIDE = 940;
    private static final int PADDING = 28;
    private static final double MARKER = 22;
    private static final double HOSPITAL = 30;
    private static final double MIN_CELL_FOR_MINOR_GRID = 10;

    // ---- Palette
    // ----------------------------------------------------------------------------
    private static final Color BACKGROUND = new Color(241, 245, 249);
    private static final Color BOARD_BORDER = new Color(203, 213, 225);
    private static final Color GRID_MINOR = new Color(241, 245, 249);
    private static final Color GRID_MAJOR = new Color(226, 232, 240);
    private static final Color HOSPITAL_COLOR = new Color(225, 29, 72);
    private static final Color PATIENT_COLOR = new Color(245, 158, 11);
    private static final Color AMBULANCE_COLOR = new Color(14, 165, 233);
    private static final Color NURSE_COLOR = new Color(16, 185, 129);
    private static final Color DOCTOR_COLOR = new Color(139, 92, 246);
    private static final Color INK = new Color(15, 23, 42);
    private static final Color LABEL_BG = new Color(255, 255, 255, 225);
    private static final Color CARD_BORDER = new Color(226, 232, 240);

    // ---- Fonts
    // ------------------------------------------------------------------------------
    private static final Font FONT_GLYPH = new Font("Segoe UI", Font.BOLD, 12);
    private static final Font FONT_LABEL = new Font("Segoe UI", Font.BOLD, 11);
    private static final Font FONT_STAFF = new Font("Segoe UI", Font.PLAIN, 11);

    private final LoadConfig config;
    private final GridWorld gridWorld;

    public RemoteCareMap(final LoadConfig config, final GridWorld gridWorld) {
        this.config = config;
        this.gridWorld = gridWorld;
        setOpaque(true);
        setBackground(BACKGROUND);
    }

    public RemoteCareMap(final LoadConfig config) {
        this(config, null);
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(PREFERRED_SIDE, PREFERRED_SIDE);
    }

    @Override
    public Dimension getMinimumSize() {
        return new Dimension(MIN_SIDE, MIN_SIDE);
    }

    @Override
    protected void paintComponent(final Graphics g) {
        super.paintComponent(g);
        final Graphics2D g2 = (Graphics2D) g.create();
        try {
            setupQuality(g2);

            final int mapSize = Math.max(1, config.getMapSize());
            final int side = Math.max(1, Math.min(getWidth(), getHeight()) - 2 * PADDING);
            final Board board = new Board(
                    (getWidth() - side) / 2,
                    (getHeight() - side) / 2,
                    side,
                    side / (double) mapSize,
                    mapSize);

            drawBoard(g2, board);
            drawHospitals(g2, board);
            drawPatients(g2, board);
            drawAmbulances(g2, board);
        } finally {
            g2.dispose();
        }
    }

    // ---- Board
    // ------------------------------------------------------------------------------

    private void drawBoard(final Graphics2D g2, final Board b) {
        for (int i = 7; i >= 1; i--) {
            g2.setColor(new Color(15, 23, 42, 5));
            g2.fill(new RoundRectangle2D.Double(
                    b.x() - i, b.y() - i + 3, b.side() + 2.0 * i, b.side() + 2.0 * i, 22 + i, 22 + i));
        }

        final Shape boardShape = new RoundRectangle2D.Double(b.x(), b.y(), b.side(), b.side(), 20, 20);
        g2.setColor(Color.WHITE);
        g2.fill(boardShape);

        final Shape oldClip = g2.getClip();
        g2.clip(boardShape);
        g2.setStroke(new BasicStroke(1f));

        final int majorStep = b.mapSize() <= 20 ? 5 : b.mapSize() <= 60 ? 10 : 20;
        final boolean drawMinor = b.cell() >= MIN_CELL_FOR_MINOR_GRID;

        for (int i = 0; i <= b.mapSize(); i++) {
            final boolean major = i % majorStep == 0;
            if (!major && !drawMinor) {
                continue;
            }
            g2.setColor(major ? GRID_MAJOR : GRID_MINOR);
            final int offset = (int) Math.round(i * b.cell());
            g2.drawLine(b.x() + offset, b.y(), b.x() + offset, b.y() + b.side());
            g2.drawLine(b.x(), b.y() + offset, b.x() + b.side(), b.y() + offset);
        }
        g2.setClip(oldClip);

        g2.setColor(BOARD_BORDER);
        g2.setStroke(new BasicStroke(1.2f));
        g2.draw(boardShape);
    }

    // ---- Entities
    // ---------------------------------------------------------------------------

    private void drawHospitals(final Graphics2D g2, final Board b) {
        for (final HospitalInfo hospital : config.getHospitals().all()) {
            final Position pos = hospital.getPosition();
            final double cx = b.px(pos.x());
            final double cy = b.py(pos.y());

            final List<StaffRow> staff = new ArrayList<>();
            for (final NurseInfo n : config.getNurses().all()) {
                if (n.getHospitalId().equals(hospital.getId())) {
                    staff.add(new StaffRow(NURSE_COLOR, n.getId()));
                }
            }
            for (final DoctorInfo d : config.getDoctors().all()) {
                if (d.getHospitalId().equals(hospital.getId())) {
                    staff.add(new StaffRow(DOCTOR_COLOR, d.getId()));
                }
            }

            if (!staff.isEmpty()) {
                drawStaffCard(g2, b, cx, cy, staff);
            }
            drawMarker(g2, cx, cy, HOSPITAL, HOSPITAL_COLOR, "H", true);
            drawLabel(g2, hospital.getId(), cx, cy, HOSPITAL / 2, b);
        }
    }

    private void drawPatients(final Graphics2D g2, final Board b) {
        final PatientDirectory dir = gridWorld != null
                ? gridWorld.getPatientDirectory()
                : config.getPatients();

        if (dir == null || dir.all().isEmpty()) {
            return;
        }

        for (final PatientInfo p : dir.all()) {
            drawHomeMarker(g2, b, p);
        }

        final Map<Position, Integer> psSlotByPos = new HashMap<>();
        for (final PatientInfo p : dir.all()) {
            final Position current = p.position();
            final boolean atHospital = !p.isBoarded() && !current.equals(p.homePosition());
            final int psSlot = atHospital
                    ? psSlotByPos.merge(current, 1, Integer::sum) - 1
                    : 0;
            drawActivePatient(g2, b, p, psSlot);
        }
    }

    private void drawHomeMarker(final Graphics2D g2, final Board b, final PatientInfo p) {
        final Position home = p.homePosition();
        final double hx = b.px(home.x());
        final double hy = b.py(home.y());

        final Shape homeRing = new Ellipse2D.Double(hx - MARKER / 2.0, hy - MARKER / 2.0, MARKER, MARKER);
        final Stroke oldStroke = g2.getStroke();

        g2.setColor(new Color(245, 158, 11, 35));
        g2.fill(homeRing);

        g2.setColor(new Color(180, 83, 9, 180));
        g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                1f, new float[]{4f, 4f}, 0f));
        g2.draw(homeRing);
        g2.setStroke(oldStroke);

        final int w = 10;
        final int h = 7;
        final int baseX = (int) Math.round(hx - w / 2.0);
        final int baseY = (int) Math.round(hy - 1);
        final int[] roofX = {baseX - 2, (int) Math.round(hx), baseX + w + 2};
        final int[] roofY = {baseY, baseY - 5, baseY};

        g2.setColor(new Color(180, 83, 9, 200));
        g2.fillPolygon(roofX, roofY, 3);
        g2.fillRect(baseX, baseY, w, h);

        final boolean patientLeftHome = p.isBoarded() || !p.position().equals(home);
        if (patientLeftHome) {
            drawLabelBelow(g2, p.name() + " home", hx, hy, MARKER / 2.0, b);
        }
    }

    private void drawActivePatient(final Graphics2D g2, final Board b, final PatientInfo p, final int psSlot) {
        if (p.isBoarded()) {
            return;
        }

        final Position current = p.position();
        final boolean atHospital = !current.equals(p.homePosition());

        double cx = b.px(current.x());
        double cy = b.py(current.y());
        double size = MARKER;
        String labelText = p.name();
        boolean below = false;

        if (atHospital) {
            size = 16;
            cx -= 22;
            cy += 16 + psSlot * 40.0;
            labelText = p.name() + " @ PS";
            below = true;
        }

        drawMarker(g2, cx, cy, size, PATIENT_COLOR, "P", false);
        if (below) {
            drawLabelBelow(g2, labelText, cx, cy, size / 2.0, b);
        } else {
            drawLabel(g2, labelText, cx, cy, size / 2.0, b);
        }
    }
    
    private void drawAmbulances(final Graphics2D g2, final Board b) {
        final List<AmbulanceInfo> ambulances = gridWorld != null
                ? gridWorld.getAllAmbulances()
                : List.copyOf(config.getAmbulances().getAllAmbulances());

        final PatientDirectory patients = gridWorld != null
                ? gridWorld.getPatientDirectory()
                : config.getPatients();

        for (final AmbulanceInfo ambulance : ambulances) {
            final Position pos = ambulance.getPosition();
            final double cx = b.px(pos.x());
            final double cy = b.py(pos.y());
            drawMarker(g2, cx, cy, MARKER, AMBULANCE_COLOR, "A", false);

            final List<String> lines = new ArrayList<>();
            lines.add(ambulance.getId());

            if (patients != null) {
                for (final PatientInfo p : patients.all()) {
                    if (p.isBoarded() && ambulance.getId().equals(p.boardedByAmbulance())) {
                        lines.add("with " + p.name());
                        break;
                    }
                }
            }

            drawMultiLineLabel(g2, lines, cx, cy, MARKER / 2.0, b);
        }
    }

    private void drawMultiLineLabel(final Graphics2D g2, final List<String> lines, final double cx, final double cy,
                                  final double radius, final Board b) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        g2.setFont(FONT_LABEL);
        final FontMetrics fm = g2.getFontMetrics();
        final int lineHeight = fm.getHeight();

        double maxTextWidth = 0;
        for (final String line : lines) {
            maxTextWidth = Math.max(maxTextWidth, fm.stringWidth(line));
        }

        final double w = maxTextWidth + 12;
        final double h = lineHeight * lines.size() + 4;

        final double x = clamp(cx - w / 2.0, b.x() + 4, b.x() + b.side() - w - 4);
        double y = cy - radius - h - 4;
        if (y < b.y() + 4) {
            y = cy + radius + 4;
        }

        g2.setColor(LABEL_BG);
        g2.fill(new RoundRectangle2D.Double(x, y, w, h, 10, 10));
        g2.setColor(INK);

        double drawY = y + 2 + fm.getAscent();
        for (final String line : lines) {
            final double lineX = x + (w - fm.stringWidth(line)) / 2.0;
            g2.drawString(line, (float) lineX, (float) drawY);
            drawY += lineHeight;
        }
    }

    private void drawLabelBelow(final Graphics2D g2, final String text, final double cx, final double cy,
                            final double radius, final Board b) {
        g2.setFont(FONT_LABEL);
        final FontMetrics fm = g2.getFontMetrics();
        final double w = fm.stringWidth(text) + 12;
        final double h = fm.getHeight() + 2;

        final double x = clamp(cx - w / 2, b.x() + 4, b.x() + b.side() - w - 4);
        double y = cy + radius + 4;
        if (y + h > b.y() + b.side() - 4) {
            y = cy - radius - h - 4;
        }

        g2.setColor(LABEL_BG);
        g2.fill(new RoundRectangle2D.Double(x, y, w, h, h, h));
        g2.setColor(INK);
        g2.drawString(text, (float) (x + 6), (float) (y + fm.getAscent() + 1));
    }

    // ---- Drawing helpers
    // --------------------------------------------------------------------

    private void drawMarker(final Graphics2D g2, final double cx, final double cy, final double size,
            final Color color, final String glyph, final boolean square) {
        final double x = cx - size / 2;
        final double y = cy - size / 2;
        final Shape shape = square
                ? new RoundRectangle2D.Double(x, y, size, size, 9, 9)
                : new Ellipse2D.Double(x, y, size, size);
        final Shape shadow = square
                ? new RoundRectangle2D.Double(x, y + 2, size, size, 9, 9)
                : new Ellipse2D.Double(x, y + 2, size, size);

        g2.setColor(new Color(15, 23, 42, 45));
        g2.fill(shadow);

        g2.setColor(color);
        g2.fill(shape);

        g2.setColor(Color.WHITE);
        g2.setStroke(new BasicStroke(2f));
        g2.draw(shape);

        g2.setFont(FONT_GLYPH);
        final FontMetrics fm = g2.getFontMetrics();
        g2.drawString(glyph,
                (float) (cx - fm.stringWidth(glyph) / 2.0),
                (float) (cy + (fm.getAscent() - fm.getDescent()) / 2.0));
    }

    private void drawLabel(final Graphics2D g2, final String text, final double cx, final double cy,
            final double radius, final Board b) {
        g2.setFont(FONT_LABEL);
        final FontMetrics fm = g2.getFontMetrics();
        final double w = fm.stringWidth(text) + 12;
        final double h = fm.getHeight() + 2;

        final double x = clamp(cx - w / 2, b.x() + 4, b.x() + b.side() - w - 4);
        double y = cy - radius - h - 4;
        if (y < b.y() + 4) {
            y = cy + radius + 4;
        }

        g2.setColor(LABEL_BG);
        g2.fill(new RoundRectangle2D.Double(x, y, w, h, h, h));
        g2.setColor(INK);
        g2.drawString(text, (float) (x + 6), (float) (y + fm.getAscent() + 1));
    }

    private void drawStaffCard(final Graphics2D g2, final Board b, final double cx, final double cy,
            final List<StaffRow> rows) {
        g2.setFont(FONT_STAFF);
        final FontMetrics fm = g2.getFontMetrics();
        final double rowH = 18;
        final double padX = 10;
        final double padY = 7;

        double textW = 0;
        for (final StaffRow row : rows) {
            textW = Math.max(textW, fm.stringWidth(row.text()));
        }
        final double w = padX * 2 + 14 + textW;
        final double h = padY * 2 + rowH * rows.size();

        double x = cx + HOSPITAL / 2 + 8;
        if (x + w > b.x() + b.side() - 4) {
            x = cx - HOSPITAL / 2 - 8 - w;
        }
        final double y = clamp(cy - HOSPITAL / 2, b.y() + 4, b.y() + b.side() - h - 4);

        final Shape card = new RoundRectangle2D.Double(x, y, w, h, 12, 12);
        g2.setColor(new Color(15, 23, 42, 18));
        g2.fill(new RoundRectangle2D.Double(x, y + 2, w, h, 12, 12));
        g2.setColor(Color.WHITE);
        g2.fill(card);
        g2.setColor(CARD_BORDER);
        g2.setStroke(new BasicStroke(1f));
        g2.draw(card);

        double ry = y + padY;
        for (final StaffRow row : rows) {
            g2.setColor(row.color());
            g2.fill(new Ellipse2D.Double(x + padX, ry + rowH / 2 - 4, 8, 8));
            g2.setColor(INK);
            g2.drawString(row.text(), (float) (x + padX + 14),
                    (float) (ry + (rowH + fm.getAscent() - fm.getDescent()) / 2));
            ry += rowH;
        }
    }

    private static void setupQuality(final Graphics2D g2) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    }

    private static double clamp(final double value, final double min, final double max) {
        return Math.max(min, Math.min(max, value));
    }

    private record Board(int x, int y, int side, double cell, int mapSize) {
        double px(final int gridX) {
            return x + (gridX + 0.5) * cell;
        }

        double py(final int gridY) {
            return y + (gridY + 0.5) * cell;
        }
    }

    private record StaffRow(Color color, String text) {
    }
}