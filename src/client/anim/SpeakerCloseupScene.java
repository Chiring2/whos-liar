package client.anim;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;

import client.Theme;

/*
 * 설명 클로즈업 연출 (6주차 애니메이션, 조현규)
 * 발언자 캐릭터를 크게 비추고(스포트라이트), 설명이 오면 말풍선에 큰 글씨로 한 글자씩 써 준다.
 * 아래 막대는 남은 발언 시간. 설명이 온 뒤에는 서버가 2초(Game.SPEECH_SHOW_MILLIS) 보여 주고 다음 차례로 넘긴다.
 *
 * 캐릭터 번호는 TableScene과 같은 규칙(참가자 목록 순서 i → (i % 6) + 1)이라
 * 자유 채팅·투표 장면과 같은 사람이 같은 캐릭터로 나온다. 목록이 없으면 닉네임으로 고정 번호를 정한다.
 */
public final class SpeakerCloseupScene implements Scene {

    private static final long ENTER = 450;
    private static final int CHAR_PER_SEC = 28;   // 타자 효과 속도

    private final String speaker;
    private final int seconds;
    private final int character;
    private volatile String speech = "";
    private volatile long speechAt;
    private long start;

    public SpeakerCloseupScene(String speaker, int seconds) {
        this(speaker, seconds, "");
    }

    // players: MainFrame의 currentPlayers ("닉1,닉2,...", 입장 순서)
    public SpeakerCloseupScene(String speaker, int seconds, String players) {
        this.speaker = speaker == null ? "" : speaker;
        this.seconds = Math.max(1, seconds);
        this.character = characterOf(this.speaker, players);
    }

    private static int characterOf(String speaker, String players) {
        List<String> names = new ArrayList<>();
        if (players != null) {
            for (String entry : players.split(",")) {
                String name = entry.trim();
                if (!name.isEmpty() && !names.contains(name)) names.add(name);
            }
        }
        int index = names.indexOf(speaker);
        if (index < 0) index = Math.floorMod(speaker.hashCode(), 6);
        return (index % 6) + 1;
    }

    public void onSpeech(String name, String message) {
        if (speaker.equals(name) && message != null) {
            speech = message;
            speechAt = System.nanoTime();
        }
    }

    @Override public void start() {
        start = System.nanoTime();
    }

    @Override public boolean isDone() {
        return false;   // 다음 차례(새 클로즈업)나 자유 채팅 장면이 올 때까지 유지
    }

    @Override public void paint(Graphics2D g, int w, int h) {
        Motion.smooth(g);
        Motion.backdrop(g, w, h);
        long t = Motion.since(start);
        String said = speech;
        boolean hasSpeech = !said.isEmpty();
        boolean timeout = "시간 초과".equals(said);

        float in = Motion.easeOut(Motion.progress(t, 0, ENTER));
        int figureX = Math.round(Math.min(150, w * 0.2f) - (1 - in) * 120);
        int figureY = h / 2 + 8;

        // 스포트라이트: 위에서 내려오는 사다리꼴 빛 + 바닥 원
        Graphics2D light = (Graphics2D) g.create();
        light.setColor(Motion.alpha(new Color(0xF1E6D0), 0.07f * in));
        light.fillPolygon(new int[] {figureX - 22, figureX + 22, figureX + 90, figureX - 90},
                          new int[] {10, 10, h - 12, h - 12}, 4);
        light.setColor(Motion.alpha(Theme.PRIMARY, 0.18f * in));
        light.fillOval(figureX - 80, h - 46, 160, 30);
        light.dispose();

        // 캐릭터 (말하는 중이면 입을 연다. 글자가 써지는 동안 입이 움직인다)
        CharacterArt.Face face = CharacterArt.Face.NORMAL;
        if (timeout) {
            face = CharacterArt.Face.SURPRISED;
        } else if (hasSpeech) {
            long typed = (System.nanoTime() - speechAt) / 1_000_000L;
            boolean typing = typed * CHAR_PER_SEC / 1000 < said.length();
            face = typing && (typed / 120) % 2 == 0 ? CharacterArt.Face.TALKING : CharacterArt.Face.NORMAL;
        }
        float bob = hasSpeech ? 0 : (float) Math.sin(t / 260.0) * 2;   // 생각하는 중엔 살짝 흔들림
        Graphics2D fig = (Graphics2D) g.create();
        fig.translate(figureX, figureY + bob);
        fig.scale(2.6, 2.6);
        CharacterArt.paint(fig, character, face, false);
        fig.dispose();

        // 이름표
        g.setFont(Motion.safe(Theme.font(Font.BOLD, 14), speaker));
        String name = Motion.fit(g, speaker, 150);
        int nw = g.getFontMetrics().stringWidth(name) + 18;
        g.setColor(Motion.alpha(Theme.PRIMARY, in));
        g.fillRoundRect(figureX - nw / 2, h - 44, nw, 24, 8, 8);
        g.setColor(Motion.alpha(Theme.NAVY, in));
        Motion.center(g, name, figureX, h - 27);

        // 말풍선
        int bx = figureX + 90;
        int by = 26;
        int bw = Math.max(120, w - bx - 24);
        int bh = h - 78;
        float bubble = Motion.easeOut(Motion.progress(t, 150, ENTER + 150));
        if (bubble > 0) {
            Graphics2D b = (Graphics2D) g.create();
            b.translate(bx, by + bh / 2.0);
            b.scale(bubble, bubble);
            b.translate(-bx, -(by + bh / 2.0));
            b.setColor(Motion.PAPER);
            b.fillRoundRect(bx, by, bw, bh, 18, 18);
            b.fillPolygon(new int[] {bx + 2, bx - 16, bx + 2}, new int[] {by + bh / 2 - 12, by + bh / 2 + 4, by + bh / 2 + 10}, 3);
            b.setColor(Motion.PAPER_DARK);
            b.setStroke(new BasicStroke(2f));
            b.drawRoundRect(bx + 4, by + 4, bw - 8, bh - 8, 14, 14);
            paintBubbleText(b, bx + 22, by, bw - 44, bh, said, hasSpeech, timeout, t);
            b.dispose();
        }

        // 남은 시간 막대 (설명이 오면 멈춘다)
        float used = hasSpeech ? Motion.progress((speechAt - start) / 1_000_000L, 0, seconds * 1000L)
                               : Motion.progress(t, 0, seconds * 1000L);
        int barX = bx;
        int barW = bw;
        int barY = h - 34;
        g.setColor(Theme.BORDER);
        g.fillRoundRect(barX, barY, barW, 6, 6, 6);
        Color barColor = used > 0.75f && !hasSpeech ? Theme.DANGER : Theme.PRIMARY;
        g.setColor(barColor);
        g.fillRoundRect(barX, barY, Math.round(barW * (1 - used)), 6, 6, 6);
        g.setFont(Theme.font(Font.PLAIN, 11));
        g.setColor(Theme.MUTED);
        String state = hasSpeech ? (timeout ? "시간 초과" : "설명 완료") : "설명 중";
        g.drawString(state, barX, barY + 20);
    }

    private void paintBubbleText(Graphics2D g, int x, int top, int width, int height,
                                 String said, boolean hasSpeech, boolean timeout, long t) {
        if (!hasSpeech) {
            // 아직 설명 전: 점 세 개가 차례로 뛴다
            int cy = top + height / 2;
            for (int i = 0; i < 3; i++) {
                double phase = (t / 180.0) - i * 0.9;
                int jump = (int) Math.round(Math.max(0, Math.sin(phase)) * 6);
                g.setColor(Motion.INK_SUB);
                g.fillOval(x + i * 22, cy - 6 - jump, 12, 12);
            }
            g.setFont(Theme.font(Font.PLAIN, 13));
            g.drawString(speaker + "님이 설명을 고민하고 있습니다", x + 80, cy + 5);
            return;
        }
        if (timeout) {
            g.setColor(Theme.DANGER);
            g.setFont(Theme.titleFont(Font.BOLD, 26));
            g.drawString("…시간 초과!", x, top + height / 2 + 9);
            return;
        }
        // 타자 효과로 써지는 큰 글씨 (길면 줄을 나누고, 그래도 넘치면 글씨를 줄인다)
        long typed = (System.nanoTime() - speechAt) / 1_000_000L;
        int shown = (int) Math.min(said.length(), typed * CHAR_PER_SEC / 1000 + 1);
        int codeEnd = said.offsetByCodePoints(0, Math.min(shown, said.codePointCount(0, said.length())));
        String visible = said.substring(0, codeEnd);

        int[] sizes = {26, 22, 18, 15};
        for (int size : sizes) {
            g.setFont(Motion.safe(Theme.titleFont(Font.BOLD, size), said));
            FontMetrics fm = g.getFontMetrics();
            List<String> lines = wrap(said, fm, width);
            int lineH = fm.getHeight();
            if (lines.size() * lineH <= height - 24 || size == sizes[sizes.length - 1]) {
                int maxLines = Math.max(1, (height - 24) / lineH);
                List<String> show = wrap(visible, fm, width);
                int y = top + (height - Math.min(lines.size(), maxLines) * lineH) / 2 + fm.getAscent();
                g.setColor(Motion.INK);
                for (int i = 0; i < show.size() && i < maxLines; i++) {
                    String line = show.get(i);
                    if (i == maxLines - 1 && show.size() > maxLines) line = Motion.fit(g, line + "…", width);
                    g.drawString(line, x, y + i * lineH);
                }
                return;
            }
        }
    }

    // 폭에 맞춰 줄 나누기 (한글은 띄어쓰기가 없어도 글자 단위로 자른다)
    private static List<String> wrap(String text, FontMetrics fm, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            int next = text.offsetByCodePoints(i, 1);
            String ch = text.substring(i, next);
            if (fm.stringWidth(line + ch) > width && line.length() > 0) {
                // 가능하면 마지막 띄어쓰기에서 끊는다
                int space = line.lastIndexOf(" ");
                if (space > 0 && space > line.length() - 8) {
                    lines.add(line.substring(0, space));
                    line = new StringBuilder(line.substring(space + 1));
                } else {
                    lines.add(line.toString());
                    line = new StringBuilder();
                }
            }
            line.append(ch);
            i = next;
        }
        if (line.length() > 0) lines.add(line.toString());
        return lines;
    }
}
