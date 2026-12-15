package client.anim;

import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;

import client.Theme;

/*
 * 라운드 시작 연출 (6주차 애니메이션, 조현규)
 * "ROUND 1"이 왼쪽에서 미끄러져 들어오고 황동 밑줄이 그어진 뒤, 점수판 이름표가 한 장씩 떨어진다.
 * 서버는 /ROUND 뒤 2초(Game.ROUND_INTRO_MILLIS) 기다렸다가 카드 선택을 시작한다.
 *
 * @param scores /ROUND의 점수 칸 "닉1:점수,닉2:점수,..."
 */
public final class RoundStartScene implements Scene {

    private static final long LENGTH = 2400;   // 서버 대기(2초)보다 조금 길게. 그 사이 카드 장면이 오면 바로 바뀐다

    private final int round;
    private final int total;
    private final List<String[]> scores = new ArrayList<>();   // {닉네임, 점수}
    private long start;

    public int round() { return round; }
    public int total() { return total; }

    public RoundStartScene(int round, int total, String scores) {
        this.round = round;
        this.total = total;
        if (scores != null) {
            for (String item : scores.split(",")) {
                int colon = item.lastIndexOf(':');
                if (colon > 0) {
                    this.scores.add(new String[] {item.substring(0, colon), item.substring(colon + 1)});
                }
            }
        }
    }

    @Override public void start() {
        start = System.nanoTime();
    }

    @Override public boolean isDone() {
        return Motion.since(start) > LENGTH;
    }

    @Override public void paint(Graphics2D g, int w, int h) {
        Motion.smooth(g);
        Motion.backdrop(g, w, h);
        long t = Motion.since(start);

        // 끝나기 직전 0.4초는 전체가 서서히 사라진다
        float out = 1 - Motion.progress(t, LENGTH - 400, LENGTH);

        // ----- "ROUND 1" 제목 -----
        float in = Motion.easeOut(Motion.progress(t, 0, 550));
        Font big = Theme.titleFont(Font.BOLD, 54);
        g.setFont(big);
        FontMetrics fm = g.getFontMetrics();
        String title = "ROUND " + round;
        int titleW = fm.stringWidth(title);
        int cx = w / 2;
        int titleX = Math.round(cx - titleW / 2f - (1 - in) * (w / 2f));
        int base = h / 2 - 6;
        g.setColor(Motion.alpha(Theme.TEXT, in * out));
        g.drawString(title, titleX, base);

        // 라운드 수는 작게 오른쪽에
        g.setFont(Theme.font(Font.BOLD, 16));
        g.setColor(Motion.alpha(Theme.MUTED, Motion.progress(t, 350, 700) * out));
        g.drawString("/ " + total, titleX + titleW + 10, base);

        // 황동 밑줄이 가운데에서 양쪽으로 그어진다
        float line = Motion.easeOut(Motion.progress(t, 400, 850));
        int half = Math.round((titleW / 2f + 30) * line);
        g.setColor(Motion.alpha(Theme.PRIMARY, out));
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        if (half > 0) {
            g.drawLine(cx - half, base + 12, cx + half, base + 12);
        }

        // ----- 점수판: 이름표가 위에서 한 장씩 떨어진다 -----
        if (scores.isEmpty()) {
            return;
        }
        g.setFont(Theme.font(Font.BOLD, 13));
        FontMetrics small = g.getFontMetrics();
        int gap = 10;
        List<Integer> widths = new ArrayList<>();
        int row = -gap;
        for (String[] s : scores) {
            int cw = small.stringWidth(s[0]) + small.stringWidth(s[1]) + 34;
            widths.add(cw);
            row += cw + gap;
        }
        // 화면보다 넓으면(8명 등) 글씨를 조금 줄인다
        if (row > w - 40) {
            g.setFont(Theme.font(Font.BOLD, 11));
            small = g.getFontMetrics();
            row = -gap;
            widths.clear();
            for (String[] s : scores) {
                int cw = small.stringWidth(s[0]) + small.stringWidth(s[1]) + 26;
                widths.add(cw);
                row += cw + gap;
            }
        }
        int x = (w - row) / 2;
        int chipY = base + 34;
        for (int i = 0; i < scores.size(); i++) {
            long delay = 800 + i * 110L;
            float p = Motion.progress(t, delay, delay + 380);
            if (p <= 0) {
                x += widths.get(i) + gap;
                continue;
            }
            float drop = Motion.backOut(p);
            int y = Math.round(chipY - (1 - drop) * 24);
            int cw = widths.get(i);
            g.setColor(Motion.alpha(Motion.PAPER, p * out));
            g.fillRoundRect(x, y, cw, 26, 8, 8);
            g.setColor(Motion.alpha(Motion.INK, p * out));
            g.drawString(scores.get(i)[0], x + 10, y + 18);
            g.setColor(Motion.alpha(Theme.DANGER, p * out));
            g.drawString(scores.get(i)[1], x + cw - 10 - small.stringWidth(scores.get(i)[1]), y + 18);
            x += cw + gap;
        }
    }
}
