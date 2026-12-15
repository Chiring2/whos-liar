package client.anim;

import client.Theme;
import java.awt.*;

/** 예린 담당 교체 지점. 원점은 상반신 중심, 기본 그림의 크기는 44 x 42이다. */
public final class CharacterArt {
    public enum Face { NORMAL, TALKING, SURPRISED, POINTED }
    private CharacterArt() {}

    public static void paint(Graphics2D g, int character, Face face, boolean back) {
        Color coat = switch (character % 3) {
            case 0 -> Theme.INFO;
            case 1 -> Theme.SELECTION;
            default -> Theme.SUCCESS.darker();
        };
        g.setColor(Theme.NAVY);
        g.fillRoundRect(-22, 4, 44, 18, 16, 12);
        g.setColor(coat);
        g.fillRoundRect(-20, 5, 40, 16, 14, 10);
        g.setColor(back ? Theme.BORDER : Theme.TEXT);
        g.fillOval(-11, -16, 22, 25);
        if (!back) {
            g.setColor(Theme.NAVY);
            g.fillOval(-6, -6, 3, 3);
            g.fillOval(3, -6, 3, 3);
            if (face == Face.TALKING || face == Face.SURPRISED) g.fillOval(-3, 0, 6, 5);
            if (face == Face.POINTED) {
                g.drawLine(-8, -8, -3, -6);
                g.drawLine(3, -6, 8, -8);
                g.drawArc(-4, 1, 8, 5, 10, 160);
            }
        }
        g.setColor(coat);
        g.fillRoundRect(-12, -21, 24, 13, 6, 6);
        g.setColor(Theme.PRIMARY);
        g.fillRect(-12, -13, 24, 2);
        g.setColor(coat);
        g.fillRoundRect(-18, -11, 36, 4, 4, 4);
    }
}
