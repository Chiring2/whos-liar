package client.anim;

import java.awt.*;
import java.awt.geom.*;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.IntConsumer;

/*
 * 카드 선택 연출 (6주차 애니메이션, 조현규 → 12/16 예린이 1인칭 테이블 장면으로 다시 그림)
 * 내 자리에서 테이블을 내려다보면 앞에 뒤집힌 카드가 펼쳐져 있고, 카드를 직접 눌러 고른다.
 * 누가 고른 카드는 종이색으로 뒤집히며 이름이 붙고, 내 카드는 황동 테두리.
 */
public final class CardScene implements Scene {

    private static final long DEAL = 700;      // 카드가 깔리는 시간
    private static final long FLIP = 320;      // 고른 카드가 뒤집히는 시간
    private static final double CARD_W = 124, CARD_H = 172, CARD_Y = 470;

    private final int count;
    private final String me;
    private final IntConsumer pick;
    private final FirstPersonTable view = new FirstPersonTable();
    private final Map<Integer, String> taken = new LinkedHashMap<>();
    private final Map<Integer, Long> takenAt = new HashMap<>();
    private volatile int hover = -1;
    private volatile int requested = -1;
    private volatile long requestedAt;
    private long start;

    public CardScene(int count, String me) {
        this(count, me, null);
    }

    /** pick: 카드를 눌렀을 때 서버에 보낼 동작(CardSelectionPanel이 중복 요청을 막는다). */
    public CardScene(int count, String me, IntConsumer pick) {
        this.count = Math.max(1, count);
        this.me = me == null ? "" : me;
        this.pick = pick;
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

    @Override public void start() { start = System.nanoTime(); }
    @Override public boolean isDone() { return false; }   // 역할 공개 장면이 올 때까지 유지
    @Override public boolean coversStage() { return true; }   // 카드를 무대에서 바로 고르므로 아래 칸은 접는다

    private long elapsed() { return (System.nanoTime() - start) / 1_000_000; }

    private String mine() {
        synchronized (taken) {
            for (Map.Entry<Integer, String> e : taken.entrySet()) if (e.getValue().equals(me)) return String.valueOf(e.getKey());
        }
        return null;
    }

    private boolean open(int number) {
        synchronized (taken) {
            return mine() == null && !taken.containsKey(number) && elapsed() > DEAL;
        }
    }

    /** 카드 자리(데모 좌표): 내 앞에 부채꼴로 펼친다. 가운데가 조금 더 앞으로 나온다. */
    private double[] cardAt(int i) {
        double gap = count > 6 ? 10 : 22;
        double row = count * CARD_W + (count - 1) * gap;
        double x = 630 - row / 2 + CARD_W / 2 + i * (CARD_W + gap);
        double off = count == 1 ? 0 : (i - (count - 1) / 2.0) / ((count - 1) / 2.0);
        return new double[]{x, CARD_Y + off * off * 26, off * 7};
    }

    private int cardHit(int x, int y, int w, int h) {
        try {
            Point2D p = StageArt.fit(w, h).inverseTransform(new Point2D.Double(x, y), null);
            for (int i = count - 1; i >= 0; i--) {
                double[] c = cardAt(i);
                Point2D local = AffineTransform.getRotateInstance(Math.toRadians(-c[2]), c[0], c[1]).transform(p, null);
                if (Math.abs(local.getX() - c[0]) <= CARD_W / 2 && Math.abs(local.getY() - c[1]) <= CARD_H / 2) return i + 1;
            }
        } catch (NoninvertibleTransformException ignored) {
            // 무대 크기가 0일 때만 생긴다
        }
        return -1;
    }

    @Override public boolean clickable(int x, int y, int w, int h) {
        int n = cardHit(x, y, w, h);
        hover = n;
        return n > 0 && pick != null && open(n);
    }

    @Override public void click(int x, int y, int w, int h) {
        int n = cardHit(x, y, w, h);
        if (n < 0 || pick == null || !open(n)) return;
        requested = n;
        requestedAt = System.nanoTime();
        pick.accept(n);
    }

    @Override public void paint(Graphics2D g, int w, int h) {
        view.paintView(g, w, h, 0);
        Graphics2D d = (Graphics2D) g.create();
        d.transform(StageArt.fit(w, h));
        long t = elapsed();
        String mine = mine();
        int picked;
        synchronized (taken) { picked = taken.size(); }
        // 요청 후 3초가 지나도 답이 없으면(다른 사람이 먼저 가져감) 다시 고를 수 있게 문구를 되돌린다
        if (requested > 0 && mine == null && (System.nanoTime() - requestedAt) > 3_000_000_000L) requested = -1;

        StageArt.tag(d, "카드 고르기  " + picked + " / " + count, 630, 26, 20, StageArt.GOLD, StageArt.INK, 1);
        String line = mine != null ? mine + "번 카드를 골랐어요"
                : requested > 0 ? requested + "번 카드를 여는 중..."
                : "카드를 한 장 골라 주세요";
        StageArt.caption(d, line, 630, 200, 36, StageArt.PAPER, t / 400.0);

        for (int i = 0; i < count; i++) {
            int number = i + 1;
            String owner;
            long at;
            synchronized (taken) {
                owner = taken.get(number);
                at = owner == null ? 0 : takenAt.get(number);
            }
            // 가운데 한 더미에서 한 장씩 미끄러져 펼쳐진다
            double p = StageArt.ease((t - i * 70) / (double) (DEAL - 200));
            if (p <= 0) continue;
            double[] to = cardAt(i);
            double x = 630 + (to[0] - 630) * p, y = 560 + (to[1] - 560) * p;
            boolean hot = owner == null && hover == number && mine == null && pick != null;
            boolean lifted = hot || (requested == number && owner == null);
            double flip = owner == null ? 0 : Math.min(1, (System.nanoTime() - at) / 1_000_000.0 / FLIP);
            Graphics2D c = (Graphics2D) d.create();
            c.translate(x, y - (lifted ? 22 : 0));
            c.rotate(Math.toRadians(to[2] * p));
            c.scale(Math.max(.04, Math.abs(Math.cos(Math.PI * flip))), 1);
            if (lifted) c.scale(1.06, 1.06);
            paintCard(c, number, flip >= .5 ? owner : null, hot, lifted);
            c.dispose();
        }
        d.dispose();
    }

    private void paintCard(Graphics2D g, int number, String owner, boolean hot, boolean lifted) {
        double w = CARD_W, h = CARD_H;
        RoundRectangle2D box = new RoundRectangle2D.Double(-w / 2, -h / 2, w, h, 14, 14);
        g.setColor(new Color(0, 0, 0, lifted ? 90 : 120));
        g.fill(new RoundRectangle2D.Double(-w / 2 + (lifted ? 8 : 4), -h / 2 + (lifted ? 16 : 7), w, h, 14, 14));
        if (owner == null) {
            g.setPaint(new GradientPaint(0, (float) -h / 2, new Color(0x6A3229), 0, (float) h / 2, new Color(0x4A221C)));
            g.fill(box);
            g.setColor(hot ? new Color(0xF0D48A) : StageArt.GOLD);
            g.setStroke(new BasicStroke(hot ? 3.5f : 2.2f));
            g.draw(new RoundRectangle2D.Double(-w / 2 + 7, -h / 2 + 7, w - 14, h - 14, 10, 10));
            // 가운데 무늬: 황동 마름모 안의 물음표
            Path2D diamond = new Path2D.Double();
            diamond.moveTo(0, -38); diamond.lineTo(30, 0); diamond.lineTo(0, 38); diamond.lineTo(-30, 0); diamond.closePath();
            g.setStroke(new BasicStroke(1.6f));
            g.draw(diamond);
            g.setFont(StageArt.font(34));
            String q = "?";
            g.drawString(q, -g.getFontMetrics().stringWidth(q) / 2f, 12);
            g.setFont(StageArt.font(16));
            g.setColor(new Color(0xD9C49A));
            String n = String.valueOf(number);
            g.drawString(n, -g.getFontMetrics().stringWidth(n) / 2f, (float) (h / 2 - 14));
        } else {
            boolean mine = owner.equals(me);
            g.setColor(StageArt.PAPER);
            g.fill(box);
            g.setColor(mine ? StageArt.GOLD : new Color(0xB8A88C));
            g.setStroke(new BasicStroke(mine ? 4.5f : 2f));
            g.draw(box);
            g.setFont(StageArt.font(40));
            g.setColor(StageArt.INK);
            String n = String.valueOf(number);
            g.drawString(n, -g.getFontMetrics().stringWidth(n) / 2f, 4);
            g.setFont(StageArt.font(owner.length() > 4 ? 15 : 18));
            String name = mine ? "나" : owner;
            g.setColor(mine ? new Color(0x8A6A2A) : new Color(0x6B5B48));
            g.drawString(name, -g.getFontMetrics().stringWidth(name) / 2f, (float) (h / 2 - 20));
        }
    }
}
