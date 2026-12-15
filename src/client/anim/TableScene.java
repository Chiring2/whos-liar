package client.anim;

import client.Theme;
import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.util.ArrayList;
import java.util.List;

/** 입장 순서의 캐릭터 번호는 모든 화면에서 같고 카메라만 내 자리로 돌린다. */
public class TableScene implements Scene {
    protected final String me;
    private List<String> roster = List.of();

    public TableScene(String players, String me) {
        this.me = me;
        setPlayers(players);
    }

    public final void setPlayers(String players) {
        List<String> names = new ArrayList<>();
        for (String entry : players.split(",")) {
            String name = entry.trim();
            if (!name.isEmpty() && !names.contains(name)) names.add(name);
        }
        roster = List.copyOf(names);
    }

    @Override public void start() {}
    @Override public boolean isDone() { return false; } // 다음 서버 단계까지 무대 유지

    protected Point seat(int slot, int w, int h) {
        int count = Math.max(6, roster.size());
        double angle = 2 * Math.PI * slot / count;
        return new Point((int)(w / 2.0 + Math.sin(angle) * w * .37),
                (int)(h * .50 + Math.cos(angle) * (h * .5 - 43)));
    }

    protected Point position(String name, int w, int h) {
        int index = roster.indexOf(name);
        return index < 0 ? null : seat(slot(index), w, h);
    }

    private int slot(int index) {
        int n = roster.size();
        int local = Math.max(0, roster.indexOf(me));
        return Math.floorMod(index - local, n) * Math.max(6, n) / n;
    }

    protected CharacterArt.Face face(String name) { return CharacterArt.Face.NORMAL; }
    protected void paintAcrossTable(Graphics2D g, int w, int h) {}
    protected void paintAboveSeats(Graphics2D g, int w, int h) {}

    @Override public void paint(Graphics2D g, int w, int h) {
        var felt = new Ellipse2D.Double(w * .11, h * .21, w * .78, h * .59);
        g.setColor(Theme.SURFACE);
        g.fill(felt);
        g.setColor(Theme.SELECTION);
        g.setStroke(new BasicStroke(2));
        g.draw(felt);
        g.draw(new Ellipse2D.Double(w * .13, h * .235, w * .74, h * .54));
        for (int i = 0; i < Math.max(6, roster.size()); i++) {
            Point p = seat(i, w, h);
            g.setColor(Theme.BORDER);
            g.drawOval(p.x - 16, p.y - 9, 32, 18);
        }
        paintAcrossTable(g, w, h);
        for (int i = 0; i < roster.size(); i++) {
            String name = roster.get(i);
            Point p = seat(slot(i), w, h);
            boolean local = name.equals(me);
            Graphics2D figure = (Graphics2D) g.create();
            figure.translate(p.x, p.y);
            CharacterArt.paint(figure, (i % 6) + 1, face(name), local);
            figure.dispose();
            g.setFont(Theme.SMALL_FONT);
            String label = local ? name + " · 나" : name;
            int labelWidth = g.getFontMetrics().stringWidth(label);
            g.setColor(Theme.NAVY);
            g.fillRoundRect(p.x - labelWidth / 2 - 5, p.y + 21, labelWidth + 10, 17, 7, 7);
            g.setColor(local ? Theme.PRIMARY : Theme.TEXT);
            g.drawString(label, p.x - labelWidth / 2, p.y + 34);
        }
        paintAboveSeats(g, w, h);
    }
}
