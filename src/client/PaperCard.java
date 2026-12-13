package client;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.ButtonModel;
import javax.swing.plaf.basic.BasicButtonUI;

/** 로그인 서류와 같은 종이색을 쓰는 선택 카드. */
class PaperCard extends JButton {
    PaperCard(String text) {
        super(text);
        setUI(new BasicButtonUI() {
            @Override protected void paintText(Graphics g, AbstractButton b, Rectangle r, String label) {
                g.setColor(b.isEnabled() ? PaperFormPanel.INK : Theme.DISABLED_TEXT);
                g.drawString(label, r.x, r.y + g.getFontMetrics().getAscent());
            }
        });
        setForeground(PaperFormPanel.INK);
        setFont(Theme.BUTTON_FONT);
        setOpaque(false);
        setContentAreaFilled(false);
        setBorderPainted(false);
        setRolloverEnabled(true);
    }

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            ButtonModel model = getModel();
            g.setColor(!isEnabled() ? Theme.DISABLED_BG
                : model.isPressed() && model.isArmed() ? Theme.PRIMARY : PaperFormPanel.PAPER);
            g.fillRoundRect(0, 0, getWidth(), getHeight(), Theme.RADIUS, Theme.RADIUS);
            if (isEnabled() && (model.isRollover() || hasFocus())) {
                g.setColor(PaperFormPanel.INK_BRASS);
                g.drawRoundRect(3, 3, getWidth() - 7, getHeight() - 7, Theme.RADIUS, Theme.RADIUS);
            }
        } finally {
            g.dispose();
        }
        super.paintComponent(graphics);
    }
}
