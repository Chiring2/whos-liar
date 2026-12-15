package client.anim;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;

import client.Theme;
import common.Protocol;

/*
 * 역할 공개 연출 (6주차 애니메이션, 조현규)
 * 내 카드가 가운데로 올라와 뒤집히며(가로로 줄었다 펴짐) 앞면의 역할 도장과 제시어(라이어는 카테고리)를 보여 준다.
 * 서버는 역할을 보낸 뒤 2초(Game.ROLE_REVEAL_MILLIS) 기다렸다가 첫 차례를 시작한다.
 *
 * @param role /ROLE의 역할 (CITIZEN, LIAR, SPY). 바보 모드 라이어는 CITIZEN으로 온다
 * @param wordOrCategory 시민·스파이는 제시어, 라이어는 카테고리
 */
public final class RoleRevealScene implements Scene {

    private static final long FLIP_START = 350;
    private static final long FLIP_END = 900;
    private static final long STAMP = 1000;
    private static final long LENGTH = 2400;

    private final String role;
    private final String wordOrCategory;
    private long start;

    // 지호 뼈대의 record와 같은 생성자·읽기 메서드 (MainFrame은 그대로)
    public RoleRevealScene(String role, String wordOrCategory) {
        this.role = role;
        this.wordOrCategory = wordOrCategory;
    }

    public String role() { return role; }
    public String wordOrCategory() { return wordOrCategory; }

    @Override public void start() {
        start = System.nanoTime();
    }

    private long elapsed() {
        return Motion.since(start);
    }

    @Override public boolean isDone() {
        return elapsed() > LENGTH;
    }

    @Override public void paint(Graphics2D g, int w, int h) {
        Motion.smooth(g);
        Motion.backdrop(g, w, h);
        long t = elapsed();

        boolean liar = Protocol.LIAR.equals(role);
        boolean spy = Protocol.SPY.equals(role);
        Color color = liar ? Theme.LIAR : spy ? Theme.SPY : Theme.CITIZEN;
        String title = liar ? "라이어" : spy ? "스파이" : "시민";
        String caption = liar ? "카테고리" : "제시어";
        String text = wordOrCategory == null ? "" : wordOrCategory;

        int cardW = 150;
        int cardH = Math.min(h - 40, 168);
        int cx = w / 2;
        // 아래에서 올라온다
        float rise = Motion.easeOut(Motion.progress(t, 0, FLIP_START));
        int cy = Math.round(h / 2f + (1 - rise) * 60);

        // 뒤집기: 앞 절반은 뒷면이 줄어들고, 뒤 절반은 앞면이 펴진다
        float flip = Motion.progress(t, FLIP_START, FLIP_END);
        boolean front = flip >= 0.5f;
        float scaleX = (float) Math.abs(Math.cos(flip * Math.PI));
        scaleX = Math.max(scaleX, 0.02f);

        // 카드 뒤 빛
        if (front) {
            float glow = Motion.progress(t, FLIP_END - 100, FLIP_END + 400);
            // 띠 높이 안에 들어가는 부드러운 빛 (가운데가 진하고 바깥으로 옅어짐)
            float r = Math.min(150f, h / 2f + 30);
            g.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Float(cx, cy), r,
                new float[] {0f, 1f}, new Color[] {Motion.alpha(color, 0.35f * glow), Motion.alpha(color, 0f)}));
            g.fillOval(Math.round(cx - r), Math.round(cy - r), Math.round(2 * r), Math.round(2 * r));
        }

        Graphics2D c = (Graphics2D) g.create();
        c.translate(cx, cy);
        c.scale(scaleX, 1);
        int x = -cardW / 2;
        int y = -cardH / 2;
        c.setColor(Motion.alpha(Color.BLACK, 0.35f));
        c.fillRoundRect(x + 4, y + 6, cardW, cardH, 14, 14);
        if (!front) {
            c.setColor(Theme.SURFACE);
            c.fillRoundRect(x, y, cardW, cardH, 14, 14);
            c.setColor(Theme.PRIMARY);
            c.setStroke(new BasicStroke(2f));
            c.drawRoundRect(x + 6, y + 6, cardW - 12, cardH - 12, 10, 10);
            c.setFont(Theme.titleFont(Font.BOLD, 44));
            Motion.center(c, "?", 0, 16);
        } else {
            c.setColor(Motion.PAPER);
            c.fillRoundRect(x, y, cardW, cardH, 14, 14);
            c.setColor(color);
            c.setStroke(new BasicStroke(3f));
            c.drawRoundRect(x + 5, y + 5, cardW - 10, cardH - 10, 10, 10);

            c.setColor(Motion.INK_SUB);
            c.setFont(Theme.font(Font.BOLD, 12));
            Motion.center(c, caption, 0, y + 30);
            c.setColor(Motion.INK);
            c.setFont(Motion.safe(Theme.titleFont(Font.BOLD, 24), text));
            String fitted = Motion.fit(c, text, cardW - 20);
            if (c.getFontMetrics().stringWidth(text) > cardW - 20) {
                c.setFont(Motion.safe(Theme.titleFont(Font.BOLD, 18), text));
                fitted = Motion.fit(c, text, cardW - 20);
            }
            Motion.center(c, fitted, 0, y + 64);
        }
        c.dispose();

        // 역할 도장: 크게 찍혔다가 제자리로
        if (front) {
            float p = Motion.progress(t, STAMP, STAMP + 300);
            if (p > 0) {
                float scale = 1 + (1 - Motion.easeOut(p)) * 1.4f;
                Graphics2D s = (Graphics2D) g.create();
                s.translate(cx, cy + cardH / 2 - 42);
                s.rotate(-0.12);
                s.scale(scale, scale);
                s.setFont(Theme.titleFont(Font.BOLD, 26));
                int tw = s.getFontMetrics().stringWidth(title) + 28;
                s.setColor(Motion.alpha(color, p));
                s.setStroke(new BasicStroke(3f));
                s.drawRoundRect(-tw / 2, -20, tw, 40, 8, 8);
                Motion.center(s, title, 0, 10);
                s.dispose();
            }
        }

        // 라이어 안내 한 줄
        if (front && liar) {
            g.setFont(Theme.font(Font.BOLD, 13));
            g.setColor(Motion.alpha(Theme.MUTED, Motion.progress(t, STAMP + 200, STAMP + 600)));
            int right = cx + cardW / 2 + 24;
            g.drawString("제시어를 모릅니다.", right, cy - 4);
            g.drawString("들키지 않게 설명하세요.", right, cy + 16);
        }
    }
}
