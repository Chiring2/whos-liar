package client.anim;

import client.Theme;
import java.awt.*;

public final class VoteScene extends TableScene {
    private String target = "";

    public VoteScene(String players, String me) { super(players, me); }

    public void select(String nickname) { target = nickname; }

    @Override protected CharacterArt.Face face(String name) {
        return name.equals(target) ? CharacterArt.Face.POINTED : CharacterArt.Face.NORMAL;
    }

    @Override protected void paintAcrossTable(Graphics2D g, int w, int h) {
        Point from = position(me, w, h);
        Point to = position(target, w, h);
        if (from == null || to == null || from.equals(to)) return;
        Graphics2D line = (Graphics2D) g.create();
        line.translate(from.x, from.y);
        line.rotate(Math.atan2(to.y - from.y, to.x - from.x));
        int end = (int) from.distance(to) - 24;
        line.setColor(Theme.PRIMARY);
        line.setStroke(new BasicStroke(2));
        line.drawLine(18, 0, end - 3, 0);
        line.fillPolygon(new int[]{end, end - 10, end - 10}, new int[]{0, -5, 5}, 3);
        line.dispose();
        g.setColor(Theme.DANGER);
        g.setStroke(new BasicStroke(3));
        g.drawOval(to.x - 25, to.y - 24, 50, 48);
    }
}
