package client;

import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.plaf.basic.BasicButtonUI;

/*
 * 무대 아래 띠(발언·채팅·투표·정답 입력)를 오른쪽 사건 기록과 같은 종이 한 장으로 꾸미는 도구 (12/16)
 * 어두운 상자 안에 베이지 버튼만 떠 있어서 무대·오른쪽 종이와 따로 노는 느낌이었다.
 * 띠에서는 모두 "왼쪽 제목 + 가는 세로줄 + 오른쪽 조작" 한 가지 배치로 맞춘다.
 */
final class StagePaper {

    static final int HEADING_W = 230;
    private static final Color DISABLED_INK = new Color(0x9A8A70);

    private StagePaper() {}

    /** 띠 전체 종이: 오른쪽 사건 기록 종이와 같은 색·그림자·바랜 가장자리. */
    static void paint(Graphics2D g, int w, int h) {
        g.setColor(new Color(0, 0, 0, 110));
        g.fillRect(5, 5, w - 5, h - 5);
        Rectangle2D body = new Rectangle2D.Float(0, 0, w - 6, h - 6);
        g.setColor(PaperDesk.PAPER);
        g.fill(body);
        g.setPaint(new RadialGradientPaint(new Point2D.Float(w / 2f, h / 2f), Math.max(w, h) * .6f,
            new float[]{.5f, 1f}, new Color[]{new Color(0x8A, 0x6A, 0x2E, 0), new Color(0x8A, 0x6A, 0x2E, 70)}));
        g.fill(body);
        g.setColor(PaperDesk.PAPER_EDGE);
        g.draw(body);
        // 제목 칸과 조작 칸 사이 가는 세로줄
        g.setColor(PaperDesk.LINE);
        g.drawLine(HEADING_W + 14, 22, HEADING_W + 14, h - 28);
    }

    /** 왼쪽 제목 칸: 큰 제목 + 작은 안내 한두 줄. */
    static JPanel heading(JLabel title, JComponent... subs) {
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setPreferredSize(new Dimension(HEADING_W, 0));
        box.setBorder(BorderFactory.createEmptyBorder(0, 18, 0, 8));
        title(title);
        box.add(Box.createVerticalGlue());
        box.add(title);
        for (JComponent sub : subs) {
            sub.setAlignmentX(Component.LEFT_ALIGNMENT);
            box.add(Box.createVerticalStrut(5));
            box.add(sub);
        }
        box.add(Box.createVerticalGlue());
        return box;
    }

    /** 오른쪽 조작 칸: 세로 가운데에 오게 감싼다. */
    static JPanel body(JComponent content) {
        JPanel box = new JPanel(new GridBagLayout());
        box.setOpaque(false);
        box.setBorder(BorderFactory.createEmptyBorder(0, 26, 0, 22));
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        box.add(content, c);
        return box;
    }

    /** 띠 한 줄 = 제목 칸 + 조작 칸. */
    static void layout(JPanel panel, JPanel heading, JPanel body) {
        panel.removeAll();
        panel.setLayout(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, 6));   // 종이 그림자만큼
        panel.add(heading, BorderLayout.WEST);
        panel.add(body, BorderLayout.CENTER);
    }

    static void title(JLabel label) {
        label.setFont(Theme.titleFont(Font.BOLD, 21));
        label.setForeground(PaperDesk.INK);
        label.setHorizontalAlignment(SwingConstants.LEFT);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
    }

    static void sub(JLabel label) {
        label.setFont(Theme.font(Font.PLAIN, 13));
        label.setForeground(PaperDesk.INK_SUB);
        label.setHorizontalAlignment(SwingConstants.LEFT);
    }

    /** 강조 안내(내 차례, 고른 사람 등)는 황동 잉크. */
    static void accent(JLabel label) {
        label.setFont(Theme.font(Font.BOLD, 13));
        label.setForeground(PaperDesk.INK_BRASS);
        label.setHorizontalAlignment(SwingConstants.LEFT);
    }

    /** 로그인 서류처럼 밑줄만 있는 입력칸. */
    static void input(JTextField field) {
        field.setOpaque(false);
        field.setFont(Theme.font(Font.PLAIN, 16));
        field.setForeground(PaperDesk.INK);
        field.setDisabledTextColor(DISABLED_INK);
        field.setCaretColor(PaperDesk.INK);
        field.setSelectionColor(new Color(0xD9C9A8));
        Border line = BorderFactory.createMatteBorder(0, 0, 2, 0, PaperDesk.INK_SUB);
        field.setBorder(BorderFactory.createCompoundBorder(line, BorderFactory.createEmptyBorder(6, 4, 6, 4)));
    }

    /** 진갈색 네모 버튼 (마이페이지·로그인 버튼과 같은 색). */
    static void button(JButton button) {
        button.setUI(new InkButtonUI(true));
        button.setFont(Theme.font(Font.BOLD, 14));
        button.setPreferredSize(new Dimension(108, 40));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    /** 테두리만 있는 작은 버튼 (이모티콘처럼 여러 개 늘어놓는 것). */
    static void chip(JButton button) {
        Font keep = button.getFont();
        button.setUI(new InkButtonUI(false));
        button.setFont(keep);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    private static final class InkButtonUI extends BasicButtonUI {
        private final boolean filled;

        InkButtonUI(boolean filled) {
            this.filled = filled;
        }

        @Override public void installUI(JComponent c) {
            super.installUI(c);
            AbstractButton b = (AbstractButton) c;
            b.setOpaque(false);
            b.setContentAreaFilled(false);
            b.setBorderPainted(false);
            b.setFocusPainted(false);
            b.setRolloverEnabled(true);
        }

        @Override public void paint(Graphics g0, JComponent c) {
            AbstractButton b = (AbstractButton) c;
            ButtonModel m = b.getModel();
            Graphics2D g = PaperDesk.smooth(g0);
            int w = c.getWidth(), h = c.getHeight();
            if (filled) {
                g.setColor(!b.isEnabled() ? new Color(0xB3A58C)
                    : m.isPressed() ? new Color(0x241D18)
                    : m.isRollover() ? new Color(0x4A3F35) : PaperDesk.BUTTON);
                g.fillRect(0, 0, w, h);
            } else {
                if (b.isEnabled() && m.isRollover()) {
                    g.setColor(new Color(90, 75, 60, 30));
                    g.fillRect(0, 0, w, h);
                }
                g.setColor(b.isEnabled() ? new Color(0x8C7A62) : new Color(0xC9B99A));
                g.drawRect(0, 0, w - 1, h - 1);
            }
            if (b.isEnabled() && b.isFocusOwner()) {
                g.setColor(PaperDesk.BRASS);
                g.setStroke(new BasicStroke(2f));
                g.drawRect(1, 1, w - 3, h - 3);
            }
            g.setFont(b.getFont());
            g.setColor(filled ? (b.isEnabled() ? Theme.TEXT : new Color(0xEDE4D2))
                              : (b.isEnabled() ? PaperDesk.INK : DISABLED_INK));
            FontMetrics fm = g.getFontMetrics();
            String text = b.getText();
            g.drawString(text, (w - fm.stringWidth(text)) / 2f, (h + fm.getAscent() - fm.getDescent()) / 2f);
            g.dispose();
        }
    }
}
