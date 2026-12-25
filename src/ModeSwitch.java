import javax.swing.JButton;
import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.function.Consumer;

final class ModeSwitch extends JPanel {
    private static final Color ACTIVE_COLOR = Color.BLACK;
    private static final Color INACTIVE_COLOR = new Color(138, 138, 138);

    private final JButton typingButton;
    private final JButton handwritingButton;
    private final Consumer<Boolean> onModeChanged;
    private boolean handwritingMode;

    ModeSwitch(Consumer<Boolean> onModeChanged) {
        super(new GridLayout(1, 2, 6, 0));
        this.onModeChanged = onModeChanged;

        setOpaque(false);
        setPreferredSize(new Dimension(184, 30));
        setMinimumSize(new Dimension(184, 30));

        typingButton = createButton("打字模式", false);
        handwritingButton = createButton("手写模式", true);
        add(typingButton);
        add(handwritingButton);
        updateColors();
    }

    private JButton createButton(String text, boolean forHandwriting) {
        JButton button = new JButton(text);
        button.setFocusPainted(false);
        button.setMargin(new Insets(2, 8, 2, 8));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.addActionListener(e -> selectMode(forHandwriting));
        return button;
    }

    private void selectMode(boolean toHandwriting) {
        if (handwritingMode == toHandwriting) {
            return;
        }
        handwritingMode = toHandwriting;
        updateColors();
        if (onModeChanged != null) {
            onModeChanged.accept(handwritingMode);
        }
    }

    void setHandwritingMode(boolean handwritingMode) {
        if (this.handwritingMode != handwritingMode) {
            this.handwritingMode = handwritingMode;
            updateColors();
        }
    }

    private void updateColors() {
        typingButton.setForeground(handwritingMode ? INACTIVE_COLOR : ACTIVE_COLOR);
        handwritingButton.setForeground(handwritingMode ? ACTIVE_COLOR : INACTIVE_COLOR);
    }

    @Override
    public void setFont(Font font) {
        super.setFont(font);
        if (typingButton != null) {
            typingButton.setFont(font);
        }
        if (handwritingButton != null) {
            handwritingButton.setFont(font);
        }
    }

    @Override
    public void setToolTipText(String text) {
        super.setToolTipText(text);
        if (typingButton != null) {
            typingButton.setToolTipText(text);
        }
        if (handwritingButton != null) {
            handwritingButton.setToolTipText(text);
        }
    }
}