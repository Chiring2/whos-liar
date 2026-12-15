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
 * 발언자 캐릭터를 크게 비추고(스포트라이트), 설명이 오면 머리 위 말풍선에 큰 글씨로 한 글자씩 써 준다.
 * 아래 막대는 남은 발언 시간. 설명이 온 뒤에는 서버가 2초(Game.SPEECH_SHOW_MILLIS) 보여 주고 다음 차례로 넘긴다.
 *
 * 캐릭터 번호는 CharacterArt.numberOf(프로필 사진 번호)라 자유 채팅·투표 장면과 같은 사람이 같은 캐릭터로 나온다.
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
        // 테이블·결과 장면과 같은 사람이 나오게 프로필 사진 번호를 먼저 쓴다(예린)
        CharacterArt.rememberPlayers(players);
        this.character = CharacterArt.numberOf(this.speaker);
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

    /**
     * 정체 공개와 같은 클로즈업 틀(데모 좌표 1260x830): 가운데 인물 위로 말풍선이 뜨고 설명이 한 글자씩 써진다.
     * 남은 발언 시간은 말풍선 옆 회중시계로 보여 준다(예린, 12/16).
     */
    @Override public void paint(Graphics2D g, int w, int h) {
        long t = Motion.since(start);
        String said = speech;
        boolean hasSpeech = !said.isEmpty();
        boolean timeout = "시간 초과".equals(said);
        CharacterArt.Face face = CharacterArt.Face.NORMAL;
        String visible = said;
        if (timeout) face = CharacterArt.Face.POINTED;
        else if (hasSpeech) {
            long typed = (System.nanoTime() - speechAt) / 1_000_000L;
            int shown = (int) Math.min(said.codePointCount(0, said.length()), typed * CHAR_PER_SEC / 1000 + 1);
            visible = said.substring(0, said.offsetByCodePoints(0, shown));
            if (visible.length() < said.length() && (typed / 120) % 2 == 0) face = CharacterArt.Face.TALKING;
        }
        float used = hasSpeech ? Motion.progress((speechAt - start) / 1_000_000L, 0, seconds * 1000L)
                               : Motion.progress(t, 0, seconds * 1000L);
        float in = Motion.easeOut(Motion.progress(t, 0, ENTER));

        StageArt.closeBackdrop(g, w, h);
        Graphics2D d = (Graphics2D) g.create();
        d.transform(StageArt.fit(w, h));
        StageArt.closeFigure(d, character, face, false, false);
        StageArt.closeTable(d);
        StageArt.tag(d, speaker, 630, 770, 20, StageArt.GOLD, StageArt.INK, 1);
        StageArt.tag(d, "설명 차례", 630, 26, 20, StageArt.GOLD, StageArt.INK, 1);

        // 말풍선: 머리 위 가운데, 가는 꼬리가 머리 쪽을 가리킨다
        double bw = 820, bh = 190, bx = 630 - bw / 2, by = 96;
        Graphics2D b = (Graphics2D) d.create();
        b.translate(630, by + bh);
        b.scale(.85 + .15 * in, .85 + .15 * in);
        b.translate(-630, -(by + bh));
        b.setComposite(java.awt.AlphaComposite.SrcOver.derive(in));
        java.awt.geom.Path2D tail = new java.awt.geom.Path2D.Double();
        tail.moveTo(618, by + bh - 4);
        tail.lineTo(630, by + bh + 40);
        tail.lineTo(642, by + bh - 4);
        tail.closePath();
        b.setColor(new Color(0, 0, 0, 100));
        b.fill(new java.awt.geom.RoundRectangle2D.Double(bx + 6, by + 8, bw, bh, 70, 70));
        b.setColor(StageArt.PAPER);
        b.fill(new java.awt.geom.RoundRectangle2D.Double(bx, by, bw, bh, 70, 70));
        b.fill(tail);
        if (!hasSpeech) {
            b.setColor(new Color(0x6B5B48));
            for (int i = 0; i < 3; i++) {
                double jump = Math.max(0, Math.sin(t / 180.0 - i * .9)) * 10;
                b.fill(new java.awt.geom.Ellipse2D.Double(630 - 50 + i * 40 - 10, by + bh / 2 - 22 - jump, 20, 20));
            }
            b.setFont(StageArt.font(20));
            String note = speaker + " 님이 설명을 고민하는 중";
            b.drawString(note, 630 - b.getFontMetrics().stringWidth(note) / 2f, (float) (by + bh / 2 + 34));
        } else {
            b.setFont(StageArt.font(timeout ? 46 : 42));
            b.setColor(timeout ? StageArt.RED : StageArt.INK);
            List<String> lines = wrap(timeout ? "시간 초과!" : "“" + visible + (visible.length() < said.length() ? "" : "”"), b.getFontMetrics(), (int) bw - 90);
            int n = Math.min(2, lines.size());
            double y0 = by + bh / 2 - (n - 1) * 28 + 15;
            for (int i = 0; i < n; i++) {
                String line = lines.get(i);
                if (i == n - 1 && lines.size() > n) line = Motion.fit(b, line + "…", (int) bw - 90);
                b.drawString(line, (float) (630 - b.getFontMetrics().stringWidth(line) / 2.0), (float) (y0 + i * 56));
            }
        }
        b.dispose();
        pocketWatch(d, 1140, by + bh / 2, used, hasSpeech, seconds, in);
        d.dispose();
    }

    /** 남은 발언 시간: 말풍선 옆 회중시계. 바늘 대신 금색 고리가 줄어들고, 5초 남으면 빨개진다. 설명이 오면 멈춘다. */
    private static void pocketWatch(Graphics2D d, double cx, double cy, float used, boolean done, int seconds, float alpha) {
        Graphics2D g = (Graphics2D) d.create();
        g.setComposite(java.awt.AlphaComposite.SrcOver.derive(alpha));
        double left = Math.max(0, 1 - used);
        boolean hurry = !done && left * seconds <= 5;
        double r = 56;
        g.setColor(new Color(0x8A6A3A));
        g.fill(new java.awt.geom.Ellipse2D.Double(cx - 10, cy - r - 22, 20, 16));   // 꼭지
        g.setColor(new Color(0, 0, 0, 110));
        g.fill(new java.awt.geom.Ellipse2D.Double(cx - r + 4, cy - r + 6, r * 2, r * 2));
        g.setColor(new Color(0x8A6A3A));
        g.fill(new java.awt.geom.Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        g.setColor(StageArt.PAPER);
        g.fill(new java.awt.geom.Ellipse2D.Double(cx - r + 8, cy - r + 8, r * 2 - 16, r * 2 - 16));
        g.setStroke(new BasicStroke(7, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(hurry ? new Color(0xC8604F) : StageArt.GOLD);
        double ar = r - 18;
        g.draw(new java.awt.geom.Arc2D.Double(cx - ar, cy - ar, ar * 2, ar * 2, 90, 360 * left, java.awt.geom.Arc2D.OPEN));
        String sec = String.valueOf((int) Math.ceil(left * seconds));
        g.setFont(StageArt.font(30));
        g.setColor(hurry ? StageArt.RED : StageArt.INK);
        g.drawString(sec, (float) (cx - g.getFontMetrics().stringWidth(sec) / 2.0), (float) cy + 11);
        g.dispose();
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
