package client.anim;

import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.Graphics2D;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import client.Theme;

/*
 * 카드 선택 연출 (6주차 애니메이션, 조현규)
 * 뒤집힌 카드가 가운데 한 장에서 부채처럼 펼쳐지고, 누가 고른 카드는 위로 들리며 이름표가 붙는다.
 * 내가 고른 카드는 황동 테두리. 카드 선택 단계 동안 계속 보여 준다 (다음 장면이 오면 바뀐다).
 */
public final class CardScene implements Scene {

    private static final long SPREAD = 650;    // 펼쳐지는 시간
    private static final long LIFT = 320;      // 고른 카드가 들리는 시간

    private final int count;
    private final String me;
    private final Map<Integer, String> taken = new LinkedHashMap<>();
    private final Map<Integer, Long> takenAt = new HashMap<>();
    private long start;

    public CardScene(int count, String me) {
        this.count = Math.max(1, count);
        this.me = me == null ? "" : me;
    }

    // 다른 스레드(서버 수신)에서 불린다. 그리기는 Swing 타이머 쪽이라 맵을 잠근다
    public void markTaken(int number, String name) {
        synchronized (taken) {
            if (!taken.containsKey(number)) {
                taken.put(number, name);
                takenAt.put(number, System.nanoTime());
            }
        }
    }

    @Override public void start() {
        start = System.nanoTime();
    }

    @Override public boolean isDone() {
        return false;   // 카드 선택 단계가 끝나 역할 공개 장면이 올 때까지 유지
    }

    @Override public void paint(Graphics2D g, int w, int h) {
        Motion.smooth(g);
        Motion.backdrop(g, w, h);
        long t = Motion.since(start);

        // 안내 문구
        g.setFont(Theme.font(Font.BOLD, 14));
        g.setColor(Theme.MUTED);
        int picked;
        String mine = null;
        synchronized (taken) {
            picked = taken.size();
            for (Map.Entry<Integer, String> e : taken.entrySet()) {
                if (e.getValue().equals(me)) mine = String.valueOf(e.getKey());
            }
        }
        String guide = mine == null ? "카드 한 장을 고르세요" : mine + "번 카드를 골랐습니다";
        Motion.center(g, guide + "   (" + picked + "/" + count + ")", w / 2, 34);

        // 카드 크기: 8장이 들어가도록 폭에 맞춘다
        int cardW = Math.min(70, (w - 60) / count - 12);
        cardW = Math.max(36, cardW);
        int cardH = Math.round(cardW * 1.4f);
        int gap = Math.max(8, Math.min(20, cardW / 4));
        int rowW = count * cardW + (count - 1) * gap;
        int baseY = h / 2 - cardH / 2 + 18;

        float spread = Motion.easeOut(Motion.progress(t, 0, SPREAD));
        double mid = (count - 1) / 2.0;
        for (int i = 0; i < count; i++) {
            int number = i + 1;
            String owner;
            long at;
            synchronized (taken) {
                owner = taken.get(number);
                at = owner == null ? 0 : takenAt.get(number);
            }
            int finalX = (w - rowW) / 2 + i * (cardW + gap);
            int x = Math.round(w / 2f - cardW / 2f + (finalX - (w / 2f - cardW / 2f)) * spread);
            double angle = (i - mid) * 0.05 * (1 - spread);   // 처음엔 겹쳐 기울어 있다가 펴진다

            float lift = owner == null ? 0 : Motion.backOut(Motion.progress((System.nanoTime() - at) / 1_000_000L, 0, LIFT));
            int y = Math.round(baseY - lift * 14);

            Graphics2D c = (Graphics2D) g.create();
            c.rotate(angle, x + cardW / 2.0, y + cardH);
            paintCard(c, x, y, cardW, cardH, number, owner, lift);
            c.dispose();
        }
    }

    private void paintCard(Graphics2D g, int x, int y, int cw, int ch, int number, String owner, float lift) {
        boolean mine = owner != null && owner.equals(me);
        // 그림자
        g.setColor(Motion.alpha(java.awt.Color.BLACK, 0.35f));
        g.fillRoundRect(x + 3, y + 5, cw, ch, 10, 10);

        if (owner == null) {
            // 뒷면: 가죽 + 황동 테두리 + 물음표
            g.setColor(Theme.SURFACE);
            g.fillRoundRect(x, y, cw, ch, 10, 10);
            g.setColor(Theme.BORDER);
            g.setStroke(new BasicStroke(1.5f));
            g.drawRoundRect(x + 4, y + 4, cw - 8, ch - 8, 7, 7);
            g.setColor(Theme.PRIMARY);
            g.setFont(Theme.titleFont(Font.BOLD, Math.max(14, cw / 2)));
            Motion.center(g, "?", x + cw / 2, y + ch / 2 + cw / 6);
            g.setFont(Theme.font(Font.BOLD, 11));
            g.setColor(Theme.MUTED);
            Motion.center(g, String.valueOf(number), x + cw / 2, y + ch - 8);
        } else {
            // 고른 카드: 종이색으로 바뀌고 고른 사람 이름이 붙는다
            g.setColor(mine ? Motion.PAPER : Motion.PAPER_DARK);
            g.fillRoundRect(x, y, cw, ch, 10, 10);
            g.setColor(mine ? Theme.PRIMARY : Motion.INK_SUB);
            g.setStroke(new BasicStroke(mine ? 3f : 1.5f));
            g.drawRoundRect(x, y, cw, ch, 10, 10);
            g.setColor(Motion.INK);
            g.setFont(Theme.titleFont(Font.BOLD, Math.max(14, cw / 2)));
            Motion.center(g, String.valueOf(number), x + cw / 2, y + ch / 2 + cw / 6);

            // 이름표 (카드 아래)
            g.setFont(Motion.safe(Theme.font(Font.BOLD, 11), owner));
            String label = Motion.fit(g, owner, cw + 16);
            int lw = g.getFontMetrics().stringWidth(label) + 10;
            int lx = x + cw / 2 - lw / 2;
            int ly = y + ch + 6;
            g.setColor(Motion.alpha(mine ? Theme.PRIMARY : Theme.SELECTION, Math.min(1f, lift)));
            g.fillRoundRect(lx, ly, lw, 18, 6, 6);
            g.setColor(Motion.alpha(mine ? Theme.NAVY : Theme.TEXT, Math.min(1f, lift)));
            g.drawString(label, lx + 5, ly + 13);
        }
    }
}
