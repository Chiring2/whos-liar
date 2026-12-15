package client.anim;

import java.awt.*;
import java.awt.geom.*;

import common.Protocol;

/*
 * 역할 공개 연출 (6주차 애니메이션, 조현규 → 12/16 예린이 1인칭으로 다시 그림)
 * 내가 고른 카드를 테이블에서 집어 들어 눈앞에서 뒤집는다. 앞면에 제시어(라이어는 카테고리)와 역할 도장.
 * 서버는 역할을 보낸 뒤 2초(Game.ROLE_REVEAL_MILLIS) 기다렸다가 첫 차례를 시작한다.
 *
 * @param role /ROLE의 역할 (CITIZEN, LIAR, SPY). 바보 모드 라이어는 CITIZEN으로 온다
 * @param wordOrCategory 시민·스파이는 제시어, 라이어는 카테고리
 */
public final class RoleRevealScene implements Scene {

    private static final long RISE = 450;
    private static final long FLIP_START = 450;
    private static final long FLIP_END = 950;
    private static final long STAMP = 1100;
    private static final long LENGTH = 2400;

    private final String role;
    private final String wordOrCategory;
    private final FirstPersonTable view = new FirstPersonTable();
    private long start;

    // 지호 뼈대의 record와 같은 생성자·읽기 메서드 (MainFrame은 그대로)
    public RoleRevealScene(String role, String wordOrCategory) {
        this.role = role;
        this.wordOrCategory = wordOrCategory;
    }

    public String role() { return role; }
    public String wordOrCategory() { return wordOrCategory; }

    @Override public void start() { start = System.nanoTime(); }
    private long elapsed() { return (System.nanoTime() - start) / 1_000_000; }
    @Override public boolean isDone() { return elapsed() > LENGTH; }

    // 카드 고르기 칸은 이미 끝났으니 접고 무대를 넓게 쓴다(예린)
    @Override public boolean coversStage() { return true; }

    @Override public void paint(Graphics2D g, int w, int h) {
        long t = elapsed();
        boolean liar = Protocol.LIAR.equals(role);
        boolean spy = Protocol.SPY.equals(role);
        Color color = liar ? StageArt.RED : spy ? StageArt.BLUE : StageArt.GREEN;
        String title = liar ? "라이어" : spy ? "스파이" : "시민";
        String text = wordOrCategory == null ? "" : wordOrCategory;

        view.paintView(g, w, h, .7 * StageArt.ease(t / 500.0));
        Graphics2D d = (Graphics2D) g.create();
        d.transform(StageArt.fit(w, h));

        // 테이블에서 집어 들어 눈앞으로 가져온다
        double rise = StageArt.ease(t / (double) RISE);
        double cx = 630, cy = 560 + (440 - 560) * rise;
        double size = .72 + .28 * rise;
        double flip = Math.max(0, Math.min(1, (t - FLIP_START) / (double) (FLIP_END - FLIP_START)));
        boolean front = flip >= .5;

        if (front) {   // 뒤집히면 역할 색 빛이 뒤에서 번진다
            double glow = Math.min(1, (t - FLIP_END + 100) / 500.0);
            d.setPaint(new RadialGradientPaint(new Point2D.Double(cx, cy), 330f, new float[]{0f, 1f},
                    new Color[]{new Color(color.getRed(), color.getGreen(), color.getBlue(), (int) (110 * Math.max(0, glow))),
                            new Color(color.getRed(), color.getGreen(), color.getBlue(), 0)}));
            d.fill(new Ellipse2D.Double(cx - 330, cy - 330, 660, 660));
        }

        double cw = 300, ch = 420;
        double rx = cx + cw * size / 2, by = cy + ch * size / 2 - 60;   // 손은 카드 오른쪽 가장자리를 잡는다
        hand(d, rx, by, rise);
        Graphics2D c = (Graphics2D) d.create();
        c.translate(cx, cy);
        c.rotate(Math.toRadians(-3 * (1 - rise) + 1.5));
        c.scale(size * Math.max(.03, Math.abs(Math.cos(Math.PI * flip))), size);
        c.setColor(new Color(0, 0, 0, 120));
        c.fill(new RoundRectangle2D.Double(-cw / 2 + 10, -ch / 2 + 16, cw, ch, 20, 20));
        RoundRectangle2D box = new RoundRectangle2D.Double(-cw / 2, -ch / 2, cw, ch, 20, 20);
        if (!front) {
            c.setPaint(new GradientPaint(0, (float) -ch / 2, new Color(0x6A3229), 0, (float) ch / 2, new Color(0x4A221C)));
            c.fill(box);
            c.setColor(StageArt.GOLD);
            c.setStroke(new BasicStroke(3));
            c.draw(new RoundRectangle2D.Double(-cw / 2 + 12, -ch / 2 + 12, cw - 24, ch - 24, 14, 14));
            Path2D diamond = new Path2D.Double();
            diamond.moveTo(0, -90); diamond.lineTo(70, 0); diamond.lineTo(0, 90); diamond.lineTo(-70, 0); diamond.closePath();
            c.setStroke(new BasicStroke(2.2f));
            c.draw(diamond);
            c.setFont(StageArt.font(80));
            c.drawString("?", -c.getFontMetrics().stringWidth("?") / 2f, 28);
        } else {
            c.setColor(StageArt.PAPER);
            c.fill(box);
            c.setColor(color);
            c.setStroke(new BasicStroke(4));
            c.draw(new RoundRectangle2D.Double(-cw / 2 + 12, -ch / 2 + 12, cw - 24, ch - 24, 14, 14));
            c.setFont(StageArt.font(22));
            c.setColor(new Color(0x6B5B48));
            String label = liar ? "카테고리" : "제시어";
            c.drawString(label, -c.getFontMetrics().stringWidth(label) / 2f, (float) (-ch / 2 + 70));
            c.setColor(new Color(0xD9CBB0));
            c.setStroke(new BasicStroke(1.5f));
            c.draw(new Line2D.Double(-90, -ch / 2 + 88, 90, -ch / 2 + 88));
            int fs = 62;
            c.setFont(StageArt.font(fs));
            while (fs > 26 && c.getFontMetrics().stringWidth(text) > cw - 50) c.setFont(StageArt.font(fs -= 4));
            c.setColor(StageArt.INK);
            c.drawString(text, -c.getFontMetrics().stringWidth(text) / 2f, -10);
            if (liar) {
                c.setFont(StageArt.font(17));
                c.setColor(new Color(0x8A7A66));
                String[] tip = {"제시어는 몰라요.", "들키지 않게 설명하세요."};
                for (int i = 0; i < tip.length; i++) c.drawString(tip[i], -c.getFontMetrics().stringWidth(tip[i]) / 2f, 28 + i * 24);
            }
        }
        c.dispose();
        // 도장은 카드 아래쪽에 쾅
        if (front) StageArt.stamp(d, title, color, cx + 36, cy + ch * size / 2 - 96, 48, t - STAMP);

        // 카드를 쥔 엄지는 카드 앞면 위에 옆으로 눕힌다(세운 손가락처럼 보이지 않게)
        thumb(d, rx, by, rise);

        String head = liar ? "당신은 라이어입니다" : spy ? "당신은 스파이입니다" : "당신은 시민입니다";
        StageArt.tag(d, "내 역할", 630, 26, 20, StageArt.GOLD, StageArt.INK, 1);
        StageArt.caption(d, front ? head : "카드를 확인하는 중...", 630, 108, 36, front ? StageArt.PAPER : StageArt.MUTED, front ? (t - FLIP_END) / 300.0 : t / 300.0);
        d.dispose();
    }

    private static final Color SKIN = new Color(0xD4A383), SKIN_LIGHT = new Color(0xE2B898), SLEEVE = new Color(0x2C2622);

    /** 카드 오른쪽 가장자리를 잡은 오른손. 손바닥과 소매는 카드 뒤, 가장자리 밖으로 보인다. */
    private static void hand(Graphics2D d, double x, double y, double alpha) {
        if (alpha <= 0) return;
        Graphics2D g = (Graphics2D) d.create();
        g.setComposite(AlphaComposite.SrcOver.derive((float) Math.min(1, alpha)));
        g.translate(x, y);
        g.setColor(SLEEVE);
        Path2D arm = new Path2D.Double();
        arm.moveTo(-10, 90);
        arm.lineTo(120, 40);
        arm.lineTo(330, 420);
        arm.lineTo(120, 480);
        arm.closePath();
        g.fill(arm);
        g.setColor(new Color(0x3A322B));
        g.setStroke(new BasicStroke(16, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(-6, 92, 118, 44));   // 소맷부리
        g.setColor(SKIN);
        g.fill(new Ellipse2D.Double(-70, -70, 170, 160));   // 손바닥(카드 뒤)
        g.setColor(SKIN.darker());
        g.setStroke(new BasicStroke(3));
        g.draw(new Arc2D.Double(-70, -70, 170, 160, -60, 120, Arc2D.OPEN));
        g.dispose();
    }

    /** 가장자리 밖에서 카드 앞면 위로 넘어온 엄지. */
    private static void thumb(Graphics2D d, double x, double y, double alpha) {
        if (alpha <= 0) return;
        Graphics2D g = (Graphics2D) d.create();
        g.setComposite(AlphaComposite.SrcOver.derive((float) Math.min(1, alpha)));
        g.translate(x, y);
        g.rotate(Math.toRadians(-16));
        Path2D t = new Path2D.Double();   // 가장자리 밖의 굵은 뿌리에서 끝으로 갈수록 가늘어진다
        t.moveTo(34, -30);
        t.curveTo(0, -34, -60, -30, -86, -16);
        t.curveTo(-104, -4, -98, 22, -78, 24);
        t.curveTo(-40, 28, 10, 34, 40, 34);
        t.closePath();
        g.setColor(new Color(0, 0, 0, 55));
        g.translate(4, 6);
        g.fill(t);
        g.translate(-4, -6);
        g.setColor(SKIN);
        g.fill(t);
        g.setColor(SKIN_LIGHT);
        g.fill(new RoundRectangle2D.Double(-92, -14, 28, 26, 14, 14));   // 손톱
        g.setColor(SKIN.darker());
        g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(-40, -20, -36, 18));   // 마디 주름
        g.dispose();
    }
}
