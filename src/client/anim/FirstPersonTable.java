package client.anim;

import java.awt.*;
import java.awt.geom.*;

/**
 * 내 자리에서 테이블을 내려다보는 시점(카드 고르기·역할 공개).
 * 다른 사람은 보이지 않고 화면 가득 나무 테이블 면과 위 조명이 만든 빛 웅덩이만 있다.
 */
final class FirstPersonTable {

    /** dim: 0이면 그대로, 1에 가까울수록 어둡게 눌러 앞의 물건을 돋보이게 한다. */
    void paintView(Graphics2D g, int w, int h, double dim) {
        g.setColor(new Color(0x2A1E15));
        g.fillRect(0, 0, w, h);
        Graphics2D d = (Graphics2D) g.create();
        d.transform(StageArt.fit(w, h));
        Rectangle2D all = new Rectangle2D.Double(-400, -200, 2060, 1230);
        d.setColor(new Color(0x4A3526));
        d.fill(all);

        // 나무 판자: 가로로 긴 판 여러 장과 결
        d.setStroke(new BasicStroke(2));
        for (int i = 0; i < 12; i++) {
            double y = -200 + i * 105;
            d.setColor(i % 2 == 0 ? new Color(0x503A29) : new Color(0x473224));
            d.fill(new Rectangle2D.Double(-400, y, 2060, 105));
            d.setColor(new Color(0, 0, 0, 70));
            d.draw(new Line2D.Double(-400, y, 1660, y));
            d.setColor(new Color(255, 230, 190, 14));
            for (int k = 0; k < 3; k++) {
                double gy = y + 24 + k * 28;
                d.draw(new QuadCurve2D.Double(-400, gy, 630 + (i * 97 % 300) - 150, gy + (k % 2 == 0 ? 10 : -8), 1660, gy + 4));
            }
        }
        // 위 조명이 만든 빛 웅덩이와 가장자리 어둠
        d.setPaint(new RadialGradientPaint(new Point2D.Double(630, 470), 620f, new float[]{0f, .55f, 1f},
                new Color[]{new Color(255, 214, 150, 70), new Color(255, 214, 150, 18), new Color(255, 214, 150, 0)}));
        d.fill(all);
        d.setPaint(new RadialGradientPaint(new Point2D.Double(630, 470), 900f, new float[]{.45f, 1f},
                new Color[]{new Color(10, 8, 6, 0), new Color(10, 8, 6, 200)}));
        d.fill(all);
        d.dispose();
        if (dim > 0) {
            g.setColor(new Color(11, 10, 8, (int) (200 * Math.min(1, dim))));
            g.fillRect(0, 0, w, h);
        }
    }
}
