package client.anim;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import client.Theme;

/*
 * 현규 장면들(라운드 시작·카드·역할 공개·설명 클로즈업)이 같이 쓰는 작은 도우미 (6주차 애니메이션, 조현규)
 * 시간 → 진행률 계산, 부드럽게 움직이는 곡선, 가운데 글씨, 종이 색.
 */
final class Motion {

    // 종이·잉크 색 (client.PaperFormPanel과 같은 값. 다른 패키지라 여기 따로 둔다)
    static final Color PAPER = new Color(0xEADFC6);
    static final Color PAPER_DARK = new Color(0xD9CBAA);
    static final Color INK = new Color(0x2A231D);
    static final Color INK_SUB = new Color(0x6B5B47);

    private Motion() {}

    // 장면이 시작된 뒤 흐른 시간 (밀리초)
    static long since(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

    // t를 a~b 구간의 0~1 진행률로
    static float progress(long t, long a, long b) {
        if (t <= a) return 0f;
        if (t >= b) return 1f;
        return (float) (t - a) / (b - a);
    }

    // 빠르게 시작해서 천천히 멈춤
    static float easeOut(float p) {
        float q = 1 - p;
        return 1 - q * q * q;
    }

    // 살짝 지나쳤다가 제자리로 (도장·카드 착지)
    static float backOut(float p) {
        float c = 1.70158f;
        float q = p - 1;
        return 1 + (c + 1) * q * q * q + c * q * q;
    }

    static void smooth(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    }

    static Color alpha(Color c, float a) {
        int v = Math.max(0, Math.min(255, Math.round(a * c.getAlpha())));
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), v);
    }

    // x를 가운데로 글씨 쓰기 (y는 글씨 기준선)
    static void center(Graphics2D g, String text, int cx, int y) {
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, cx - fm.stringWidth(text) / 2, y);
    }

    // 폭을 넘으면 뒤를 …로 자르기
    static String fit(Graphics2D g, String text, int maxWidth) {
        FontMetrics fm = g.getFontMetrics();
        if (fm.stringWidth(text) <= maxWidth) return text;
        int end = 0;
        while (end < text.length()) {
            int next = text.offsetByCodePoints(end, 1);
            if (fm.stringWidth(text.substring(0, next) + "…") > maxWidth) break;
            end = next;
        }
        return text.substring(0, end) + "…";
    }

    // Pretendard에 없는 글자(이모지 등)가 있으면 기본 글꼴로 바꿔 네모가 안 나오게
    static Font safe(Font font, String text) {
        return font.canDisplayUpTo(text) >= 0 ? new Font(Font.DIALOG, font.getStyle(), font.getSize()) : font;
    }

    // 장면 바탕: 위아래로 조금 어두운 호두나무 띠
    static void backdrop(Graphics2D g, int w, int h) {
        g.setColor(Theme.NAVY);
        g.fillRect(0, 0, w, h);
        g.setColor(new Color(0x221D18));
        g.fillRect(0, 10, w, h - 20);
        g.setColor(Theme.BORDER);
        g.drawLine(0, 10, w, 10);
        g.drawLine(0, h - 11, w, h - 11);
    }
}
