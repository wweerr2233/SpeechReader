import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;

final class HandwritingPanel extends JPanel {
    private static final Color PLACEHOLDER_COLOR = new Color(155, 155, 155);
    private static final Font PLACEHOLDER_FONT = new Font("Microsoft YaHei UI", Font.PLAIN, 16);

    private final List<List<Point>> strokes = new ArrayList<>();
    private List<Point> currentStroke;
    private final JButton clearButton = new JButton("清空");
    private final Runnable onStrokeStarted;
    private final Runnable onStrokeFinished;
    private final Runnable onCleared;

    HandwritingPanel(Runnable onStrokeStarted, Runnable onStrokeFinished, Runnable onCleared) {
        this.onStrokeStarted = onStrokeStarted;
        this.onStrokeFinished = onStrokeFinished;
        this.onCleared = onCleared;

        setLayout(null);
        setBackground(Color.WHITE);
        setOpaque(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));

        clearButton.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 14));
        clearButton.setFocusable(false);
        clearButton.setToolTipText("清空手写区域");
        clearButton.addActionListener(e -> {
            clearStrokes();
            if (this.onCleared != null) {
                this.onCleared.run();
            }
        });
        add(clearButton);

        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e)) {
                    return;
                }
                currentStroke = new ArrayList<>();
                currentStroke.add(e.getPoint());
                strokes.add(currentStroke);
                if (HandwritingPanel.this.onStrokeStarted != null) {
                    HandwritingPanel.this.onStrokeStarted.run();
                }
                repaint();
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (currentStroke == null) {
                    return;
                }
                Point p = e.getPoint();
                Point last = currentStroke.get(currentStroke.size() - 1);
                if (last.distance(p) >= 1.0) {
                    currentStroke.add(p);
                    repaint();
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (currentStroke == null) {
                    return;
                }
                currentStroke = null;
                if (HandwritingPanel.this.onStrokeFinished != null) {
                    HandwritingPanel.this.onStrokeFinished.run();
                }
                repaint();
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    boolean isDrawing() {
        return currentStroke != null;
    }

    boolean hasStrokes() {
        return !strokes.isEmpty();
    }

    void clearStrokes() {
        strokes.clear();
        currentStroke = null;
        repaint();
    }

    List<List<Point>> copyStrokes() {
        List<List<Point>> copy = new ArrayList<>();
        for (List<Point> stroke : strokes) {
            if (stroke.isEmpty()) {
                continue;
            }
            List<Point> one = new ArrayList<>(stroke.size());
            for (Point p : stroke) {
                one.add(new Point(p));
            }
            if (one.size() == 1) {
                Point p = one.get(0);
                one.add(new Point(p.x + 1, p.y));
            }
            copy.add(one);
        }
        return copy;
    }

    @Override
    public void doLayout() {
        Dimension size = clearButton.getPreferredSize();
        clearButton.setBounds(Math.max(8, getWidth() - size.width - 10), 8, size.width, size.height);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (strokes.isEmpty()) {
                g2.setColor(PLACEHOLDER_COLOR);
                g2.setFont(PLACEHOLDER_FONT);
                String hint = "在此区域手写";
                FontMetrics fm = g2.getFontMetrics();
                int x = Math.max(8, (getWidth() - fm.stringWidth(hint)) / 2);
                int y = (getHeight() - fm.getHeight()) / 2 + fm.getAscent();
                g2.drawString(hint, x, y);
                return;
            }

            g2.setColor(Color.BLACK);
            g2.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (List<Point> stroke : strokes) {
                drawStroke(g2, stroke);
            }
        } finally {
            g2.dispose();
        }
    }

    private static void drawStroke(Graphics2D g2, List<Point> stroke) {
        if (stroke.isEmpty()) {
            return;
        }
        Point first = stroke.get(0);
        if (stroke.size() == 1) {
            g2.fillOval(first.x - 2, first.y - 2, 4, 4);
            return;
        }
        Path2D path = new Path2D.Double();
        path.moveTo(first.x, first.y);
        for (int i = 1; i < stroke.size(); i++) {
            Point p = stroke.get(i);
            path.lineTo(p.x, p.y);
        }
        g2.draw(path);
    }
}