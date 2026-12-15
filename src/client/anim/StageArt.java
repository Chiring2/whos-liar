package client.anim;

import client.Theme;
import java.awt.*;
import java.awt.font.TextLayout;
import java.awt.geom.*;

/**
 * 12/11 데모 화면을 Swing으로 옮길 때 여러 장면이 같이 쓰는 무대 소품(조명, 테이블, 명패, 자막, 도장).
 * 좌표는 데모와 같은 1260 x 830 기준으로 적고, 실제 무대 크기에 맞춰 줄여 그린다.
 */
final class StageArt {
    static final double W = 1260, H = 830;
    static final Color GOLD = new Color(0xC9A45C);
    static final Color PAPER = new Color(0xF1E6D0);
    static final Color INK = new Color(0x1E1A16);
    static final Color MUTED = new Color(0xA8977F);
    static final Color RED = new Color(0x9E3B2E);
    static final Color GREEN = new Color(0x6F8F5B);
    static final Color BLUE = new Color(0x4E6B80);

    private StageArt() {}

    /** 데모 좌표 → 실제 좌표 변환. 무대 비율이 달라도 가운데에 맞춘다. */
    static AffineTransform fit(int w, int h) {
        double k = Math.min(w / W, h / H);
        AffineTransform t = AffineTransform.getTranslateInstance((w - W * k) / 2, (h - H * k) / 2);
        t.scale(k, k);
        return t;
    }

    static double now() { return System.nanoTime() / 1_000_000.0; }

    // ---------- 배경 ----------

    /** 전체샷 배경: 가운데가 밝은 방, 천장 등 하나와 빛 기둥. */
    static void wideBackdrop(Graphics2D g, int w, int h) {
        g.setPaint(new RadialGradientPaint(new Point2D.Double(w / 2.0, h * .55), (float) Math.max(w, h) * .62f,
                new float[]{0f, .55f, 1f}, new Color[]{new Color(0x3A3029), new Color(0x251F1B), new Color(0x161311)}));
        g.fillRect(0, 0, w, h);
        Graphics2D d = (Graphics2D) g.create();
        d.transform(fit(w, h));
        lightCone(d, 230, 0, 800, 480, .336, .664, .04f, .14f); // 빛은 테이블 위에서 멈춘다(아래 바닥까지 비치면 테이블을 뚫은 것처럼 보인다)
        lamp(d, 630, 1);
        d.dispose();
    }

    /** 클로즈업 배경: 더 어둡고 사람 위로 빛이 좁게 떨어진다. */
    static void closeBackdrop(Graphics2D g, int w, int h) {
        g.setColor(new Color(0x0B0A08));
        g.fillRect(0, 0, w, h);
        Graphics2D d = (Graphics2D) g.create();
        d.transform(fit(w, h));
        d.setPaint(new RadialGradientPaint(new Point2D.Double(630, 515), 520f, new float[]{0f, .6f, 1f},
                new Color[]{new Color(0x2B241F), new Color(0x15120F), new Color(0x0B0A08)}));
        d.fill(new Rectangle2D.Double(-400, -200, 2060, 1230));
        lightCone(d, 280, 60, 700, 700, .43, .57, .10f, .22f);
        lamp(d, 630, 1.66);
        d.dispose();
    }

    private static void lightCone(Graphics2D d, double x, double y, double w, double h,
                                  double topLeft, double topRight, float alphaTop, float alphaBottom) {
        Path2D cone = new Path2D.Double();
        cone.moveTo(x + w * topLeft, y);
        cone.lineTo(x + w * topRight, y);
        cone.lineTo(x + w, y + h);
        cone.lineTo(x, y + h);
        cone.closePath();
        d.setPaint(new GradientPaint(0, (float) y, new Color(240, 215, 160, (int) (255 * alphaTop)),
                0, (float) (y + h), new Color(240, 215, 160, (int) (255 * alphaBottom))));
        d.fill(cone);
    }

    private static void lamp(Graphics2D d, double cx, double s) {
        d.setColor(new Color(0x4A4038));
        d.fill(new Rectangle2D.Double(cx - 1, 0, 2, 22 * s));
        Path2D shade = new Path2D.Double();
        shade.moveTo(cx - 20 * s, 22 * s);
        shade.lineTo(cx + 20 * s, 22 * s);
        shade.lineTo(cx + 36 * s, 48 * s);
        shade.lineTo(cx - 36 * s, 48 * s);
        shade.closePath();
        d.setColor(new Color(0x3A322B));
        d.fill(shade);
        d.setPaint(new RadialGradientPaint(new Point2D.Double(cx, 48 * s), (float) (40 * s), new float[]{0f, 1f},
                new Color[]{new Color(244, 223, 168, 150), new Color(244, 223, 168, 0)}));
        d.fill(new Ellipse2D.Double(cx - 40 * s, 8 * s, 80 * s, 80 * s));
        d.setColor(new Color(0xF4DFA8));
        d.fill(new Ellipse2D.Double(cx - 18 * s, 44 * s, 36 * s, 9 * s));
    }

    /** 클로즈업 앞쪽 테이블 가장자리. 사람 몸 아래를 가린다. */
    static void closeTable(Graphics2D d) {
        Ellipse2D top = new Ellipse2D.Double(630 - 920, 1070 - 318, 1840, 636);
        d.setPaint(new RadialGradientPaint(new Point2D.Double(630, 1070 - 318 * .6), 1100f, new float[]{0f, .6f, 1f},
                new Color[]{new Color(0x6A4E38), new Color(0x3F2D20), new Color(0x241A13)}));
        d.fill(top);
        d.setColor(new Color(0x7A5A3A));
        d.setStroke(new BasicStroke(10));
        d.draw(top);
        d.setColor(new Color(240, 212, 150, 40));
        d.fill(new Ellipse2D.Double(330, 765, 600, 80));
    }

    /** 클로즈업 인물: 데모처럼 2.4배 크기로 가운데 아래에 앉힌다. shake는 도장 찍힐 때 떨림, bounce는 말할 때. */
    static void closeFigure(Graphics2D d, int character, CharacterArt.Face face, boolean shake, boolean bounce) {
        double t = now();
        double breathe = Math.sin(t / 3200 * Math.PI * 2) * 3;
        double dx = shake ? Math.sin(t / 22) * 8 : 0;
        double dy = bounce ? -Math.abs(Math.sin(t / 380 * Math.PI)) * 12 : 0;
        Graphics2D f = (Graphics2D) d.create();
        f.translate(630 + dx, 500 + breathe + dy);   // 머리만 보이지 않게 가슴까지 올린다
        CharacterArt.paintFigure(f, character, face, false, 7.2);
        f.dispose();
    }

    // ---------- 글자 ----------

    static Font font(int size) { return Theme.font(Font.BOLD, size); }

    /** 명패·자막 꼬리표처럼 바탕이 있는 짧은 글. */
    static void tag(Graphics2D d, String text, double cx, double top, int size, Color bg, Color fg, double alpha) {
        if (alpha <= 0) return;
        Graphics2D g = (Graphics2D) d.create();
        g.setComposite(AlphaComposite.SrcOver.derive((float) Math.min(1, alpha)));
        g.setFont(font(size));
        FontMetrics m = g.getFontMetrics();
        double tw = m.stringWidth(text), padX = size * .7, hgt = size * 1.55;
        RoundRectangle2D box = new RoundRectangle2D.Double(cx - tw / 2 - padX, top, tw + padX * 2, hgt, 6, 6);
        g.setColor(bg);
        g.fill(box);
        g.setColor(fg);
        g.drawString(text, (float) (cx - tw / 2), (float) (top + hgt / 2 + m.getAscent() * .36));
        g.dispose();
    }

    /** 큰 자막. 데모처럼 아래에 진한 그림자를 깔아 밝은 조명 위에서도 읽히게 한다. 위로 10px 떠오르며 나타난다. */
    static void caption(Graphics2D d, String text, double cx, double baseline, int size, Color color, double appear) {
        if (appear <= 0) return;
        double a = Math.min(1, appear);
        Graphics2D g = (Graphics2D) d.create();
        g.setFont(font(size));
        FontMetrics m = g.getFontMetrics();
        float x = (float) (cx - m.stringWidth(text) / 2.0);
        float y = (float) (baseline + 10 * (1 - a));
        for (int i = 4; i >= 1; i--) {
            g.setComposite(AlphaComposite.SrcOver.derive((float) (a * .16)));
            g.setColor(Color.BLACK);
            g.drawString(text, x, y + i + 1);
        }
        g.setComposite(AlphaComposite.SrcOver.derive((float) a));
        g.setColor(color);
        g.drawString(text, x, y);
        g.dispose();
    }

    /** 데모의 LIAR 도장: 3.2배에서 떨어져 살짝 튕긴 뒤 자리 잡는다. since는 찍히기 시작한 뒤 지난 ms. */
    static void stamp(Graphics2D d, String text, Color color, double cx, double cy, double size, double since) {
        if (since < 0) return;
        double p = Math.min(1, since / 500);
        double scale;
        if (p < .55) scale = 3.2 + (.9 - 3.2) * ease(p / .55);
        else if (p < .75) scale = .9 + .15 * ((p - .55) / .2);
        else scale = 1.05 - .05 * ((p - .75) / .25);
        double alpha = Math.min(1, p / .55);
        Graphics2D g = (Graphics2D) d.create();
        g.setComposite(AlphaComposite.SrcOver.derive((float) alpha));
        g.translate(cx, cy);
        g.rotate(Math.toRadians(-12));
        g.scale(scale, scale);
        Font font = new Font(Font.MONOSPACED, Font.BOLD, (int) size);
        if (font.canDisplayUpTo(text) >= 0) font = font((int) size);
        TextLayout layout = new TextLayout(text, font, g.getFontRenderContext());
        Rectangle2D b = layout.getBounds();
        double padX = size * .3, padY = size * .18;
        RoundRectangle2D box = new RoundRectangle2D.Double(-b.getWidth() / 2 - padX, -b.getHeight() / 2 - padY,
                b.getWidth() + padX * 2, b.getHeight() + padY * 2, 8, 8);
        g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 31));
        g.fill(box);
        g.setColor(color);
        g.setStroke(new BasicStroke((float) (size * .08)));
        g.draw(box);
        layout.draw(g, (float) (-b.getX() - b.getWidth() / 2), (float) (-b.getY() - b.getHeight() / 2));
        g.dispose();
    }

    /** 도장이 쾅 찍힐 때 화면 전체가 짧게 흔들린다(데모의 thud). */
    static void thud(Graphics2D g, double since) {
        if (since < 0 || since > 350) return;
        double f = 1 - since / 350;
        g.translate(Math.sin(since / 25) * 8 * f, Math.cos(since / 31) * 6 * f);
    }

    /** 빨간 득표 칩. 처음 생길 때 데모의 pop처럼 커지며 나온다. */
    static void chip(Graphics2D d, String text, double x, double y, double since) {
        if (since < 0) return;
        double p = Math.min(1, since / 300);
        double scale = p < .7 ? .6 + .46 * (p / .7) : 1.06 - .06 * ((p - .7) / .3);
        Graphics2D g = (Graphics2D) d.create();
        g.setComposite(AlphaComposite.SrcOver.derive((float) Math.min(1, p / .7)));
        g.translate(x, y + 28);
        g.scale(scale, scale);
        g.setFont(font(16));
        FontMetrics m = g.getFontMetrics();
        double tw = m.stringWidth(text) + 22;
        g.setColor(new Color(0, 0, 0, 128));
        g.fill(new RoundRectangle2D.Double(2, -26, tw, 28, 28, 28));
        g.setColor(RED);
        g.fill(new RoundRectangle2D.Double(0, -28, tw, 28, 28, 28));
        g.setColor(PAPER);
        g.drawString(text, 11, -8);
        g.dispose();
    }

    static double ease(double p) { return 1 - Math.pow(1 - Math.max(0, Math.min(1, p)), 3); }
}
