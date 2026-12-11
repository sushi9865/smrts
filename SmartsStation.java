import javax.swing.*;
import javax.swing.border.*;
import javax.swing.plaf.basic.BasicComboBoxUI;
import java.awt.*;
import java.awt.event.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * SMARTS check-in station (input only).
 *
 * Run: java SmartsStation.java [http://server-ip:8080]
 */
public class SmartsStation {

    static final String STATION_KEY = "change-this-key"; // must match SmartsServer

    // ---- Aesthetic color tokens ----
    static final Color BG        = new Color(0xF4F6FC);
    static final Color BG_TOP    = new Color(0xEEF1FB);
    static final Color BG_BOTTOM = new Color(0xF6F8FE);
    static final Color CARD      = Color.WHITE;
    static final Color TEXT      = new Color(0x1B2233);
    static final Color MUTED     = new Color(0x7A8397);
    static final Color MAIN      = new Color(0x6C5CE7);
    static final Color ACCENT    = new Color(0x00B894);
    static final Color LINE      = new Color(0xE2E6EF);
    static final Color GLOW      = new Color(0x6C5CE7);
    static final Color ERROR     = new Color(0xD64545);

    // Fredoka is the requested font. Fall back gracefully if not installed.
    static final String FONT_FAMILY = pickFont("Fredoka", "Segoe UI", "SansSerif");

    static String pickFont(String... names) {
        java.util.Set<String> available =
                new java.util.HashSet<>(java.util.Arrays.asList(
                        GraphicsEnvironment.getLocalGraphicsEnvironment()
                                .getAvailableFontFamilyNames()));
        for (String n : names) if (available.contains(n)) return n;
        return "SansSerif";
    }

    static Font font(int style, int size) {
        return new Font(FONT_FAMILY, style, size);
    }

    public static void main(String[] args) {
        String server = args.length > 0 ? args[0] : "http://localhost:8080";
        HttpClient http = HttpClient.newHttpClient();

        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("SMARTS Check-In");

            // ---- Lab picker (rounded, clean) ----
            JComboBox<String> location = new JComboBox<>(new String[]{
                    "Computer Lab 1", "Computer Lab 2", "Lab 3 Networking"
            });
            location.setFont(font(Font.PLAIN, 17));
            location.setBackground(CARD);
            location.setForeground(TEXT);
            location.setBorder(BorderFactory.createCompoundBorder(
                    new RoundedLineBorder(LINE, 14, 2),
                    BorderFactory.createEmptyBorder(6, 10, 6, 10)));
            styleCombo(location);

            // ---- Student ID input (big, rounded, focus glow) ----
            JTextField id = new JTextField();
            id.setFont(font(Font.BOLD, 30));
            id.setHorizontalAlignment(JTextField.CENTER);
            id.setBackground(CARD);
            id.setForeground(TEXT);
            id.setCaretColor(MAIN);
            id.setBorder(BorderFactory.createCompoundBorder(
                    new RoundedLineBorder(LINE, 16, 2),
                    BorderFactory.createEmptyBorder(10, 14, 10, 14)));
            id.addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent e) {
                    id.setBorder(BorderFactory.createCompoundBorder(
                            new RoundedLineBorder(GLOW, 16, 2),
                            BorderFactory.createEmptyBorder(10, 14, 10, 14)));
                }
                @Override public void focusLost(FocusEvent e) {
                    id.setBorder(BorderFactory.createCompoundBorder(
                            new RoundedLineBorder(LINE, 16, 2),
                            BorderFactory.createEmptyBorder(10, 14, 10, 14)));
                }
            });

            // ---- Status label with smooth color-tween ----
            JLabel result = new JLabel("Type your student ID and press Enter",
                    SwingConstants.CENTER);
            result.setFont(font(Font.PLAIN, 17));
            result.setForeground(MUTED);

            final Color[] current = {MUTED};
            final Color[] target  = {MUTED};
            Timer tween = new Timer(16, null);
            tween.addActionListener(e -> {
                Color c = current[0], t = target[0];
                int r = approach(c.getRed(),   t.getRed());
                int g = approach(c.getGreen(), t.getGreen());
                int b = approach(c.getBlue(),  t.getBlue());
                current[0] = new Color(r, g, b);
                result.setForeground(current[0]);
                if (current[0].equals(target[0])) ((Timer) e.getSource()).stop();
            });

            java.util.function.Consumer<Color> fadeTo = col -> {
                target[0] = col;
                tween.start();
            };

            // Keyboard-type RFID reader types then presses Enter.
            id.addActionListener(e -> {
                String raw = id.getText().trim();
                if (raw.isEmpty()) return;
                String body = "id=" + enc(raw)
                        + "&location=" + enc((String) location.getSelectedItem());
                id.setText("");

                fadeTo.accept(MAIN);
                result.setText("Saving...");

                HttpRequest req = HttpRequest.newBuilder(URI.create(server + "/api/checkin"))
                        .header("X-Station-Key", STATION_KEY)
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build();

                http.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                        .whenComplete((res, err) -> SwingUtilities.invokeLater(() -> {
                            if (err != null) {
                                fadeTo.accept(ERROR);
                                result.setText("Cannot reach the server. NOT recorded.");
                            } else {
                                String bodyText = res.body();
                                String stamped = bodyText + "  ·  " + t12(LocalDateTime.now());
                                fadeTo.accept(bodyText.startsWith("TIME IN")
                                        ? ACCENT : new Color(0x2A9D8F));
                                result.setText(stamped);
                            }
                        }));
            });

            // ---- Layout with soft vertical gradient background ----
            JPanel panel = new JPanel(new GridLayout(0, 1, 0, 16)) {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_RENDERING,
                            RenderingHints.VALUE_RENDER_QUALITY);
                    g2.setPaint(new GradientPaint(
                            0, 0, BG_TOP, 0, getHeight(), BG_BOTTOM));
                    g2.fillRect(0, 0, getWidth(), getHeight());
                    g2.dispose();
                }
            };
            panel.setOpaque(false);
            panel.setBorder(BorderFactory.createEmptyBorder(28, 40, 30, 40));

            JLabel title = new JLabel("SMARTS Check-In", SwingConstants.CENTER);
            title.setFont(font(Font.BOLD, 24));
            title.setForeground(TEXT);
            JLabel sub = new JLabel("Tap your card or type your ID, then press Enter",
                    SwingConstants.CENTER);
            sub.setFont(font(Font.PLAIN, 13));
            sub.setForeground(MUTED);

            JPanel head = new JPanel();
            head.setOpaque(false);
            head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
            title.setAlignmentX(Component.CENTER_ALIGNMENT);
            sub.setAlignmentX(Component.CENTER_ALIGNMENT);
            head.add(title);
            head.add(Box.createVerticalStrut(4));
            head.add(sub);
            head.add(Box.createVerticalStrut(10));
            head.add(new AccentUnderline());
            head.add(Box.createVerticalStrut(6));

            panel.add(head);
            panel.add(location);
            panel.add(id);
            panel.add(result);

            frame.getContentPane().setBackground(BG);
            frame.add(panel);
            frame.setSize(540, 400);
            frame.setLocationRelativeTo(null);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setVisible(true);
            id.requestFocusInWindow();
        });
    }

    /** Smooth approach used by the color-tween timer. */
    static int approach(int from, int to) {
        if (from == to) return to;
        int step = Math.max(1, Math.abs(to - from) / 6);
        return from < to ? Math.min(to, from + step) : Math.max(to, from - step);
    }

    // ---- Rounded combo styling (custom UI keeps default popup behavior) ----
    static void styleCombo(JComboBox<?> combo) {
        combo.setUI(new BasicComboBoxUI() {
            @Override protected JButton createArrowButton() {
                // v3.3 Fix — instead of using a text character like "▾" (which can show as □),
                // we draw a clean vector arrow, guaranteeing it renders perfectly on all screens.
                JButton b = new JButton() {
                    @Override protected void paintComponent(Graphics g) {
                        super.paintComponent(g);
                        Graphics2D g2 = (Graphics2D) g.create();
                        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                        g2.setColor(MUTED);
                        int w = getWidth(), h = getHeight();
                        int cx = w / 2, cy = h / 2;
                        int[] x = {cx - 5, cx + 5, cx};
                        int[] y = {cy - 2, cy - 2, cy + 4};
                        g2.fillPolygon(x, y, 3);
                        g2.dispose();
                    }
                };
                b.setPreferredSize(new Dimension(30, 0));
                b.setBackground(CARD);
                b.setBorder(BorderFactory.createEmptyBorder());
                b.setFocusPainted(false);
                b.setContentAreaFilled(false);
                return b;
            }
        });
        combo.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(
                    JList<?> list, Object value, int index,
                    boolean sel, boolean focus) {
                JLabel l = (JLabel) super.getListCellRendererComponent(
                        list, value, index, sel, focus);
                l.setFont(font(Font.PLAIN, 16));
                l.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
                l.setBackground(sel ? new Color(0xEDEBFF) : CARD);
                l.setForeground(sel ? MAIN : TEXT);
                return l;
            }
        });
    }

    /** Small gradient underline for the title (aesthetic accent). */
    static class AccentUnderline extends JComponent {
        AccentUnderline() { setPreferredSize(new Dimension(120, 4)); }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            g2.setPaint(new GradientPaint(0, 0, MAIN, w, 0, ACCENT));
            g2.fillRoundRect(0, 0, w, h, h, h);
            g2.dispose();
        }
    }

    /** Rounded border used on the field and combo. */
    static class RoundedLineBorder extends AbstractBorder {
        final Color color; final int radius; final int thickness;
        RoundedLineBorder(Color c, int radius, int thickness) {
            this.color = c; this.radius = radius; this.thickness = thickness;
        }
        @Override public void paintBorder(Component c, Graphics g,
                                          int x, int y, int w, int h) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(color);
            g2.setStroke(new BasicStroke(thickness));
            g2.drawRoundRect(x + thickness / 2, y + thickness / 2,
                    w - thickness, h - thickness, radius, radius);
            g2.dispose();
        }
        @Override public Insets getBorderInsets(Component c) {
            return new Insets(thickness, thickness, thickness, thickness);
        }
    }

    static String t12(LocalDateTime t) {
        return t.format(DateTimeFormatter.ofPattern("hh:mm:ss a", Locale.ENGLISH));
    }

    static String enc(String v) {
        return URLEncoder.encode(v, StandardCharsets.UTF_8);
    }
}