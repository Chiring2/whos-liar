package client.anim;

import java.awt.*;
import java.awt.geom.*;
import java.util.ArrayList;
import java.util.List;

/**
 * 12/11 데모의 전체샷: 다른 사람은 원형 테이블 뒤에 앉고 나는 앞쪽 뒷모습으로 보인다.
 * 입장 순서의 자리 배치는 모든 화면에서 같고 카메라만 내 자리로 돌린다.
 * 좌표는 데모와 같은 1260 x 830 기준이고 StageArt.fit으로 실제 크기에 맞춘다.
 */
public class TableScene implements Scene {
    private static String lastMe = "";

    protected final String me;
    private List<String> roster = List.of();

    public TableScene(String players, String me) {
        this.me = me == null ? "" : me;
        lastMe = this.me;
        setPlayers(players);
    }

    /** 투표 결과처럼 참가자 목록을 받지 않는 장면이 같은 테이블을 그릴 때 쓴다. */
    public static String lastMe() { return lastMe; }

    public final void setPlayers(String players) {
        List<String> names = new ArrayList<>();
        for (String entry : players.split(",")) {
            String name = entry.trim();
            if (!name.isEmpty() && !names.contains(name)) names.add(name);
        }
        roster = List.copyOf(names);
        CharacterArt.rememberPlayers(players);
    }

    protected List<String> roster() { return roster; }

    @Override public void start() {}
    @Override public boolean isDone() { return false; } // 다음 서버 단계까지 무대 유지

    /** 데모 좌표의 자리: x, y는 테이블 가장자리, s는 원근 배율(뒤쪽일수록 작다). 자리 0은 나. */
    protected record Seat(double x, double y, double s) {
        double headY() { return y - 107 * s; }
        double top() { return y - 185 * s; }
    }

    protected Seat seat(int slot) {
        if (slot == 0) return new Seat(630, 830, 2.0);
        int others = Math.max(1, roster.size() - 1);
        // 각도를 고르게 나누면 타원 양 끝에서 사람이 몰려 보여서, 화면 가로 간격이 같도록 나눈다(양 끝은 데모의 203°, 337° 자리)
        double edge = 470 * Math.cos(Math.toRadians(23));
        edge *= Math.min(1, .35 + .15 * others);   // 사람이 적을 때 양 끝까지 벌리면 멀리 떨어져 보여서 가운데로 모은다
        double x = others == 1 ? 630 : 630 - edge + 2 * edge * (slot - 1) / (others - 1);
        double c = (x - 630) / 470;
        double y = 470 - 185 * Math.sqrt(Math.max(0, 1 - c * c)) + 12;
        return new Seat(x, y, .8 + (y - 280) / 600);
    }

    protected Seat seatOf(String name) {
        int index = roster.indexOf(name);
        return index < 0 ? null : seat(slot(index));
    }

    /** 실제 화면 좌표의 머리 가운데. 말풍선과 지목 화살표가 여기에 붙는다. */
    protected Point position(String name, int w, int h) {
        Seat s = seatOf(name);
        if (s == null) return null;
        Point2D p = StageArt.fit(w, h).transform(new Point2D.Double(s.x, s.headY()), null);
        return new Point((int) p.getX(), (int) p.getY());
    }

    /** 실제 화면에서 그 사람 모자 꼭대기 y(px). 말할 때 튀어 오르는 높이까지 띄워 둔다. */
    protected int headTop(String name, int w, int h) {
        Seat s = seatOf(name);
        if (s == null) return 0;
        // 나는 앞쪽에 뒷모습으로 크게 앉아 있어서 다른 자리와 몸 그림이 다르다. 다른 자리 공식(top)을 그대로 쓰면
        // 테이블 가운데(카드 더미) 높이가 나와 내 말풍선이 카드 위에 뜬다. 내 모자 꼭대기(데모 좌표 약 548)를 쓴다 (12/16)
        double top = name.equals(me) ? s.y - 145 * s.s : s.top() - 14 * s.s;
        return (int) StageArt.fit(w, h).transform(new Point2D.Double(s.x, top), null).getY();
    }

    /** 실제 화면에서 그 사람 머리 반지름(px). */
    protected double headRadius(String name, int w, int h) {
        Seat s = seatOf(name);
        return s == null ? 30 : 40 * s.s * StageArt.fit(w, h).getScaleX();
    }

    private int slot(int index) {
        int n = roster.size();
        int local = Math.max(0, roster.indexOf(me));
        return Math.floorMod(index - local, n);
    }

    protected CharacterArt.Face face(String name) { return CharacterArt.Face.NORMAL; }
    /** 지금 말하는 사람: 뒤에 따뜻한 빛, 금색 명패, 통통 튀기. */
    protected boolean highlighted(String name) { return false; }
    /** 명패 색을 바꾸고 싶을 때(예: 표를 많이 받은 사람은 빨간 명패). null이면 기본. */
    protected Color plateColor(String name) { return null; }
    protected void paintAcrossTable(Graphics2D g, int w, int h) {}
    protected void paintAboveSeats(Graphics2D g, int w, int h) {}
    /** 데모 좌표로 그리는 덧그림(득표 칩 등). */
    protected void paintOnStage(Graphics2D d) {}

    @Override public void paint(Graphics2D g, int w, int h) {
        StageArt.wideBackdrop(g, w, h);
        Graphics2D d = (Graphics2D) g.create();
        d.transform(StageArt.fit(w, h));

        List<String> others = new ArrayList<>(roster);
        others.remove(me);
        // 뒤에 앉은 사람부터 그려야 앞사람이 가린다
        others.sort((a, b) -> Double.compare(seatOf(a).y, seatOf(b).y));
        for (String name : others) {
            Seat s = seatOf(name);
            if (highlighted(name)) {
                d.setPaint(new RadialGradientPaint(new Point2D.Double(s.x, s.y - 60 * s.s), 150f, new float[]{0f, .68f},
                        new Color[]{new Color(240, 212, 150, 77), new Color(240, 212, 150, 0)}));
                d.fill(new Ellipse2D.Double(s.x - 150, s.y - 60 * s.s - 150, 300, 300));
            }
            chair(d, s);
            figure(d, name, s, false);
        }

        // 원형 테이블 (데모 SVG와 같은 타원 다섯 겹)
        d.setColor(new Color(0, 0, 0, 115));
        d.fill(new Ellipse2D.Double(630 - 486, 508 - 193, 972, 386));
        d.setColor(new Color(0x33251A));
        d.fill(new Ellipse2D.Double(630 - 472, 488 - 187, 944, 374));
        Ellipse2D top = new Ellipse2D.Double(630 - 470, 470 - 185, 940, 370);
        d.setPaint(new RadialGradientPaint(new Point2D.Double(630, 470 - 185 * .1), 564f, new float[]{0f, .7f, 1f},
                new Color[]{new Color(0x5E4532), new Color(0x3F2D20), new Color(0x2E2118)}));
        d.fill(top);
        d.setColor(new Color(0x7A5A3A));
        d.setStroke(new BasicStroke(8));
        d.draw(top);
        d.setColor(new Color(92, 68, 48, 180));
        d.setStroke(new BasicStroke(2));
        d.draw(new Ellipse2D.Double(630 - 420, 474 - 151, 840, 302));
        d.setColor(new Color(240, 212, 150, 18));
        d.fill(new Ellipse2D.Double(630 - 300, 480 - 110, 600, 220));
        tableProps(d);

        for (String name : others) {
            Seat s = seatOf(name);
            Color custom = plateColor(name);
            boolean lit = highlighted(name);
            Color bg = custom != null ? custom : lit ? StageArt.GOLD : new Color(20, 17, 16, 217);
            Color fg = custom != null ? StageArt.PAPER : lit ? StageArt.INK : StageArt.MUTED;
            StageArt.tag(d, name, s.x, s.y + 22, 17, bg, fg, 1);
        }
        if (roster.contains(me)) {
            figure(d, me, seat(0), true);
            chair(d, new Seat(630, 1082, 2.2)); // 내 의자는 등 뒤에서 보이니 몸 앞에 그린다
            StageArt.tag(d, "나 · " + me, 630, 741, 20, StageArt.GOLD, StageArt.INK, 1); // 의자 가로대에 붙은 명패처럼
        }
        paintOnStage(d);
        d.dispose();

        paintAcrossTable(g, w, h);
        paintAboveSeats(g, w, h);
    }

    /** 테이블 가운데가 비어 보이지 않게 엎어 둔 카드 더미만 올려 둔다 (서류철·만년필은 예린 요청으로 뺐다, 12/16). */
    private static void tableProps(Graphics2D d) {
        Graphics2D g = (Graphics2D) d.create();
        // 위에서 비스듬히 보는 테이블이라 세로를 눌러 그린다
        g.translate(630, 468);
        g.scale(1, .42);
        for (int i = 0; i < 4; i++) {
            Graphics2D card = (Graphics2D) g.create();
            card.translate(i * 3, -8 - i * 5);
            card.rotate(Math.toRadians(8 - i * 5));
            card.setColor(new Color(0, 0, 0, 60));
            card.fill(new RoundRectangle2D.Double(-34, -46, 72, 96, 10, 10));
            card.setColor(new Color(0x5A2A22));
            card.fill(new RoundRectangle2D.Double(-36, -48, 72, 96, 10, 10));
            card.setColor(new Color(0xC9A45C));
            card.setStroke(new BasicStroke(2));
            card.draw(new RoundRectangle2D.Double(-30, -42, 60, 84, 8, 8));
            card.dispose();
        }
        g.dispose();
    }

    /** 나무 의자 등받이: 양쪽 기둥 위에 둥근 가로대. 어깨 바로 위로 살짝 보인다. */
    private static void chair(Graphics2D d, Seat s) {
        double k = s.s, top = s.y - 150 * k;
        Color wood = new Color(0x4E3826), edge = new Color(0x6E5034);
        d.setColor(wood);
        for (int side = -1; side <= 1; side += 2) {
            RoundRectangle2D post = new RoundRectangle2D.Double(s.x + side * 70 * k - 7 * k, top - 6 * k, 14 * k, 160 * k, 8 * k, 8 * k);
            d.fill(post);
        }
        Path2D rail = new Path2D.Double();
        rail.moveTo(s.x - 80 * k, top + 8 * k);
        rail.quadTo(s.x, top - 22 * k, s.x + 80 * k, top + 8 * k);
        rail.lineTo(s.x + 80 * k, top + 26 * k);
        rail.quadTo(s.x, top - 4 * k, s.x - 80 * k, top + 26 * k);
        rail.closePath();
        d.setPaint(new GradientPaint(0, (float) (top - 22 * k), edge, 0, (float) (top + 26 * k), wood));
        d.fill(rail);
        d.setColor(new Color(240, 212, 150, 45));   // 가로대 윗면에 조명이 닿은 느낌
        d.setStroke(new BasicStroke((float) (2 * k), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        Path2D shine = new Path2D.Double();
        shine.moveTo(s.x - 74 * k, top + 6 * k);
        shine.quadTo(s.x, top - 20 * k, s.x + 74 * k, top + 6 * k);
        d.draw(shine);
    }

    private void figure(Graphics2D d, String name, Seat s, boolean back) {
        double t = StageArt.now();
        double phase = (name.hashCode() & 0xFFF) * 0.53;
        double breathe = Math.sin((t + phase) / 3200 * Math.PI * 2) * 1.5;
        double bounce = !back && highlighted(name) ? -Math.abs(Math.sin(t / 380 * Math.PI)) * 12 : 0;
        double lift = (back ? 58 : 100) * s.s - (breathe + bounce) * s.s;
        double scale = 3.9 * s.s;
        if (back) {
            Graphics2D f = (Graphics2D) d.create();
            f.translate(s.x, s.y - lift);
            CharacterArt.paintFigure(f, CharacterArt.numberOf(name), CharacterArt.Face.NORMAL, true, scale);
            f.dispose();
            return;
        }
        // 테이블 옆으로 나온 몸은 아래로 갈수록 투명해져 어둠에 묻히게 한다(잘린 선이 안 보이게).
        // 그림 위에만 흐림을 주려고 따로 그린 뒤 아래쪽을 지워서 붙인다
        double zoom = Math.max(1, d.getTransform().getScaleX());
        double left = 150 * s.s, up = 260 * s.s, down = 70 * s.s;
        int iw = (int) Math.ceil(left * 2 * zoom), ih = (int) Math.ceil((up + down) * zoom);
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(Math.max(1, iw), Math.max(1, ih), java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D f = img.createGraphics();
        f.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        f.scale(zoom, zoom);
        f.translate(left, up - lift);
        CharacterArt.paintFigure(f, CharacterArt.numberOf(name), face(name), false, scale);
        f.setTransform(new java.awt.geom.AffineTransform());
        f.setComposite(AlphaComposite.DstIn);
        f.setPaint(new GradientPaint(0, (float) ((up - 10 * s.s) * zoom), new Color(0, 0, 0, 255), 0, ih, new Color(0, 0, 0, 0)));
        f.fillRect(0, 0, iw, ih);
        f.dispose();
        Graphics2D p = (Graphics2D) d.create();
        p.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        p.translate(s.x - left, s.y - up);
        p.scale(1 / zoom, 1 / zoom);
        p.drawImage(img, 0, 0, null);
        p.dispose();
    }
}
