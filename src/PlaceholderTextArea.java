import javax.swing.JTextArea;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;

final class PlaceholderTextArea extends JTextArea {
    private static final Color PLACEHOLDER_COLOR = new Color(155, 155, 155);

    private final String placeholder;

    PlaceholderTextArea(String placeholder) {
        super(8, 36);
        this.placeholder = placeholder;
        setMargin(new Insets(8, 8, 8, 8));
        setLineWrap(true);
        setWrapStyleWord(true);
        setTabSize(4);
        setBackground(Color.WHITE);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (!getText().isEmpty()) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setColor(PLACEHOLDER_COLOR);
            g2.setFont(getFont());
            FontMetrics fm = g2.getFontMetrics();
            Insets insets = getInsets();
            Insets margin = getMargin();
            int x = insets.left + margin.left;
            int y = insets.top + margin.top + fm.getAscent();
            g2.drawString(placeholder, x, y);
        } finally {
            g2.dispose();
        }
    }
}