package client.anim;

import client.Emotes;
import client.Theme;
import java.awt.*;

/** 가장 최근 수신 발언을 표시한다. 전체 대화는 바로 아래 기록에 남는다. */
public final class FreeChatScene extends TableScene {
    private String speaker = "";
    private String text = "";
    private long expires;

    public FreeChatScene(String players, String me) { super(players, me); }

    public void say(String name, String message) {
        speaker = name;
        text = message.strip();
        expires = System.nanoTime() + 3_000_000_000L;
    }

    @Override protected CharacterArt.Face face(String name) {
        return name.equals(speaker) && System.nanoTime() < expires
                ? CharacterArt.Face.TALKING : CharacterArt.Face.NORMAL;
    }

    @Override protected boolean highlighted(String name) {
        return name.equals(speaker) && System.nanoTime() < expires;
    }

    @Override protected void paintAboveSeats(Graphics2D g, int w, int h) {
        Point p = position(speaker, w, h);
        if (p == null || System.nanoTime() >= expires || text.isEmpty()) return;
        int emote = Emotes.indexOf(text);
        if (emote >= 0) {
            paintEmote(g, w, h, p, emote);
            return;
        }
        Font font = Theme.BODY_FONT;
        if (font.canDisplayUpTo(text) >= 0) font = new Font(Font.DIALOG, Font.PLAIN, font.getSize());
        g.setFont(font);
        FontMetrics metrics = g.getFontMetrics();
        int limit = Math.max(30, Math.min(270, w - 30));
        String shown = text;
        if (metrics.stringWidth(text) > limit) {
            int end = 0;
            while (end < text.length()) {
                int next = text.offsetByCodePoints(end, 1);
                if (metrics.stringWidth(text.substring(0, next) + "…") > limit) break;
                end = next;
            }
            shown = text.substring(0, end) + "…";
        }
        int width = metrics.stringWidth(shown) + 16;
        // 옆자리의 이름표를 가리지 않게 말풍선은 테이블 안쪽으로 펼친다.
        int anchor = p.x;
        if (p.x < w / 3) anchor += width / 2 - 12;
        if (p.x > w * 2 / 3) anchor -= width / 2 - 12;
        int x = Math.max(3, Math.min(w - width - 3, anchor - width / 2));
        int y = Math.max(1, headTop(speaker, w, h) - 32); // 머리가 아니라 모자 위에 띄운다
        g.setColor(Theme.TEXT);
        g.fillRoundRect(x, y, width, 24, 12, 12);
        g.fillPolygon(new int[]{p.x - 4, p.x + 5, p.x}, new int[]{y + 21, y + 21, y + 30}, 3);
        g.setColor(Theme.NAVY);
        g.drawString(shown, x + 8, y + 17);
    }

    // 이모티콘만 보낸 경우: 글자 대신 그림을 크게, 아래 짧은 말 (12/17)
    private void paintEmote(Graphics2D g, int w, int h, Point p, int emote) {
        Graphics2D d = (Graphics2D) g.create();
        d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        String label = Emotes.label(emote);
        d.setFont(Theme.font(Font.BOLD, 14));
        FontMetrics fm = d.getFontMetrics();
        int size = 40;
        int width = size + 16 + fm.stringWidth(label) + 14, height = size + 12;
        int x = Math.max(3, Math.min(w - width - 3, p.x - width / 2));
        int y = Math.max(1, headTop(speaker, w, h) - height - 8);
        d.setColor(Theme.TEXT);
        d.fillRoundRect(x, y, width, height, 14, 14);
        d.fillPolygon(new int[]{p.x - 5, p.x + 6, p.x}, new int[]{y + height - 2, y + height - 2, y + height + 8}, 3);
        Emotes.draw(d, emote, x + 8, y + 6, size);
        d.setColor(Theme.NAVY);
        d.drawString(label, x + size + 16, y + height / 2 + (fm.getAscent() - fm.getDescent()) / 2);
        d.dispose();
    }
}
