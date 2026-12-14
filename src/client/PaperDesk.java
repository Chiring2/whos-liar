package client;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

import javax.swing.BorderFactory;
import javax.swing.ButtonModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.plaf.basic.BasicScrollBarUI;

/*
 * 마이페이지와 로비가 같이 쓰는 책상·종이 그리기 (최예린, 6주차)
 * 두 화면이 같은 게임처럼 보이려면 색과 자리가 똑같아야 해서 한곳에 모았다.
 */
final class PaperDesk {

    static final int MARGIN = 34;
    static final int TOP = 84;             // 위쪽 로고 자리
    static final int TAB_H = 22;
    static final int SIDE_W = 316;         // 오른쪽 신분증 너비
    static final int ID_H = 206;           // 신분증 높이

    // 밝은 종이 위에서 쓰는 색 (PaperFormPanel과 같은 값)
    static final Color PAPER = new Color(0xEADFC6);
    static final Color PAPER_EDGE = new Color(0xB9A47E);
    static final Color INK = new Color(0x2A231D);
    static final Color INK_SUB = new Color(0x6B5B47);
    static final Color INK_BRASS = new Color(0x7A5A22);
    static final Color INK_FAINT = new Color(0x9A8A70);
    static final Color LINE = new Color(0xBFAE8C);
    static final Color STAMP = new Color(0x4F6E3E);
    static final Color BUTTON = new Color(0x3A302A);
    static final Color BRASS = new Color(0xB8914A);

    private PaperDesk() {}

    // 스탠드 불빛이 서류 쪽을 비추는 책상 + 왼쪽 위 로고
    static void drawDesk(Graphics2D g, int w, int h) {
        g.setPaint(new RadialGradientPaint(new Point2D.Float(w * 0.36f, h * 0.4f), Math.max(w, h) * 0.62f,
            new float[] {0f, 0.45f, 1f},
            new Color[] {new Color(0x3B312A), new Color(0x2A231E), new Color(0x17130F)}));
        g.fillRect(0, 0, w, h);

        g.setFont(Theme.titleFont(Font.BOLD, 26));
        g.setColor(Theme.PRIMARY);
        g.drawString("WHO'S LIAR", MARGIN, 50);
        int lw = g.getFontMetrics().stringWidth("WHO'S LIAR");
        g.setFont(Theme.titleFont(Font.PLAIN, 14));
        g.setColor(Theme.MUTED);
        g.drawString("누가 라이어인가?", MARGIN + lw + 14, 49);
    }

    // 책상 위 장식 소품 (누를 수 없다). 마이페이지와 로비가 같은 모양을 쓴다
    static void drawMagnifier(Graphics2D g0, int cx, int cy) {
        Graphics2D g = (Graphics2D) g0.create();
        g.translate(cx, cy);
        g.rotate(Math.toRadians(-35));
        shadowed(g, new RoundRectangle2D.Float(52, -8, 84, 16, 14, 14), new Color(0x4A3322));
        g.setColor(new Color(0x9A7A40));
        g.fillRect(44, -7, 12, 14);
        g.setColor(new Color(0, 0, 0, 70));
        g.fill(new Ellipse2D.Float(-38, -32, 82, 82));
        g.setColor(new Color(255, 250, 235, 22));
        g.fill(new Ellipse2D.Float(-40, -40, 80, 80));
        g.setColor(BRASS);
        g.setStroke(new BasicStroke(6.5f));
        g.draw(new Ellipse2D.Float(-40, -40, 80, 80));
        g.setColor(new Color(255, 255, 255, 70));
        g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Float(-28, -28, 56, 56, 110, 50, Arc2D.OPEN));
        g.dispose();
    }

    static void drawPen(Graphics2D g0, int x, int y) {
        Graphics2D g = (Graphics2D) g0.create();
        g.translate(x, y);
        g.rotate(Math.toRadians(-12));
        shadowed(g, new RoundRectangle2D.Float(0, -6, 150, 12, 12, 12), new Color(0x1E1915));
        g.setColor(BRASS);
        g.fillRect(104, -6, 6, 12);
        g.fillRect(22, -8, 54, 3);
        Path2D nib = new Path2D.Float();
        nib.moveTo(150, -5);
        nib.lineTo(174, 0);
        nib.lineTo(150, 5);
        nib.closePath();
        g.fill(nib);
        g.dispose();
    }

    static void shadowed(Graphics2D g, Shape shape, Color color) {
        g.translate(2, 5);
        g.setColor(new Color(0, 0, 0, 110));
        g.fill(shape);
        g.translate(-2, -5);
        g.setColor(color);
        g.fill(shape);
    }

    // 종이 위에 기본 스크롤바가 뜨면 너무 튀어서 가는 황동 막대로 바꾼다
    static JScrollPane paperScroll(JComponent view) {
        JScrollPane scroll = new JScrollPane(view, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
            JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        JScrollBar bar = scroll.getVerticalScrollBar();
        bar.setOpaque(false);
        bar.setPreferredSize(new Dimension(6, 0));
        bar.setUnitIncrement(12);
        bar.setUI(new BasicScrollBarUI() {
            @Override
            protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
            }

            @Override
            protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
                g.setColor(new Color(0x7A, 0x5A, 0x22, 150));
                g.fillRect(r.x + 1, r.y, r.width - 2, r.height);
            }

            @Override
            protected JButton createDecreaseButton(int orientation) {
                return emptyButton();
            }

            @Override
            protected JButton createIncreaseButton(int orientation) {
                return emptyButton();
            }

            private JButton emptyButton() {
                JButton b = new JButton();
                b.setPreferredSize(new Dimension(0, 0));
                return b;
            }
        });
        return scroll;
    }

    // 로그인 서류와 같은 모양: 탭 + 누렇게 바랜 가장자리 + 안쪽 가는 테두리
    static void drawPaper(Graphics2D g, int w, int h, int top, String tabText) {
        g.setColor(new Color(0, 0, 0, 110));
        g.fillRect(8, top + 12, w, h);

        Path2D tab = new Path2D.Float();
        tab.moveTo(22, top);
        tab.lineTo(22, 0);
        tab.lineTo(180, 0);
        tab.lineTo(196, top);
        tab.closePath();
        g.setColor(new Color(0xE6D9BC));
        g.fill(tab);
        g.setColor(PAPER_EDGE);
        g.draw(tab);
        g.setFont(Theme.font(Font.BOLD, 10));
        g.setColor(INK_SUB);
        g.drawString(tabText, 36, top - 7);

        Rectangle2D body = new Rectangle2D.Float(0, top, w, h);
        g.setColor(PAPER);
        g.fill(body);
        g.setPaint(new RadialGradientPaint(new Point2D.Float(w / 2f, top + h / 2f), Math.max(w, h) * 0.7f,
            new float[] {0.45f, 1f}, new Color[] {new Color(0x8A, 0x6A, 0x2E, 0), new Color(0x8A, 0x6A, 0x2E, 60)},
            MultipleGradientPaint.CycleMethod.NO_CYCLE));
        g.fill(body);
        g.setColor(PAPER_EDGE);
        g.draw(body);
        g.setColor(new Color(0x8A, 0x6A, 0x2E, 90));
        g.draw(new Rectangle2D.Float(8, top + 8, w - 16, h - 16));
    }

    static void drawRule(Graphics2D g, int x1, int x2, int y) {
        int cx = (x1 + x2) / 2;
        g.setColor(LINE);
        g.drawLine(x1, y, x2, y);
        g.setColor(INK_BRASS);
        Path2D diamond = new Path2D.Float();
        diamond.moveTo(cx, y - 4);
        diamond.lineTo(cx + 4, y);
        diamond.lineTo(cx, y + 4);
        diamond.lineTo(cx - 4, y);
        diamond.closePath();
        g.fill(diamond);
    }

    static BasicStroke dashed() {
        return new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[] {3f, 3f}, 0f);
    }

    static Graphics2D smooth(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        // 사진을 기울여 붙일 때 이 설정이 없으면 픽셀을 그냥 옮겨 찍어서 눈·입이 뭉개진다
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        return g;
    }


    static JButton linkButton(String text) {
        JButton link = new JButton(text);
        link.setFont(Theme.font(Font.BOLD, 12));
        link.setForeground(INK_BRASS);
        link.setHorizontalAlignment(JButton.RIGHT);
        link.setContentAreaFilled(false);
        link.setBorderPainted(false);
        link.setFocusPainted(false);
        link.setMargin(new Insets(0, 0, 0, 0));
        link.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return link;
    }


    /** 진갈색으로 채운 버튼(filled) 또는 테두리만 있는 버튼. 로그인 서류의 버튼과 같은 색이다. */
    static class PaperButton extends JButton {
        private final boolean filled;

        PaperButton(String text, boolean filled) {
            super(text);
            this.filled = filled;
            setFont(Theme.font(Font.BOLD, 13));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            ButtonModel m = getModel();
            if (filled) {
                g.setColor(!isEnabled() ? new Color(0x8A7C69)
                    : m.isPressed() ? new Color(0x241D18)
                    : m.isRollover() ? new Color(0x4A3F35) : BUTTON);
                g.fillRect(0, 0, getWidth(), getHeight());
            } else {
                if (m.isRollover()) {
                    g.setColor(new Color(90, 75, 60, 30));
                    g.fillRect(0, 0, getWidth(), getHeight());
                }
                g.setColor(new Color(0x6A5844));
                g.setStroke(new BasicStroke(1.4f));
                g.drawRect(1, 1, getWidth() - 2, getHeight() - 2);
            }
            if (isFocusOwner()) {
                g.setColor(Theme.PRIMARY);
                g.setStroke(new BasicStroke(2f));
                g.drawRect(1, 1, getWidth() - 2, getHeight() - 2);
            }
            g.setFont(getFont());
            g.setColor(filled ? Theme.TEXT : INK);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(getText(), (getWidth() - fm.stringWidth(getText())) / 2f,
                (getHeight() + fm.getAscent() - fm.getDescent()) / 2f);
            g.dispose();
        }
    }

}
