package client.anim;

import common.Protocol;
import java.awt.*;
import java.awt.geom.*;
import java.util.ArrayList;
import java.util.List;

/**
 * 정체 공개(LIAR 도장), 라이어 정답 맞히기, 라운드 결과.
 * 데모의 결과 장면처럼 지목된 사람 한 명을 크게 비추고 위에 큰 자막을 띄우는 같은 틀이라 한 파일에 모았다.
 */
public final class VerdictScene implements Scene {
    public interface Stage {}
    public record Reveal(String accused, int votes, String role, String counts) implements Stage {}
    public record Guess(String liar, String me, int seconds) implements Stage {}
    public record Result(String winner, String liar, String word, String scores, String liarWord, String spy, String guess) implements Stage {}

    private static final int DIP_MS = 250;      // 전체샷 → 클로즈업 사이 잠깐 까매지는 시간

    private final Stage stage;
    private final VoteResultScene tally;
    private HiddenLiar hidden;
    // 이번 라운드 정체 공개로 이미 드러난 사람. 라이어가 지목된 뒤 제시어를 맞혀 이긴 경우엔 숨은 라이어를 찾는 연출이 어색해서 나눈다 (12/17)
    private static String revealed = "";
    private final boolean liarCaught;
    private long started;
    private long closeupAt;   // 득표 칩을 먼저 보여 주면 그만큼 뒤에 클로즈업이 나온다

    public VerdictScene(Stage stage) {
        this.stage = stage;
        if (stage instanceof Reveal r) revealed = r.accused();
        liarCaught = stage instanceof Result r && r.liar() != null && r.liar().equals(revealed);
        if (stage instanceof Result) revealed = "";
        this.tally = stage instanceof Reveal r && r.counts() != null ? new VoteResultScene(r.counts(), "", false) : null;
    }

    public Stage stage() { return stage; }

    @Override public void start() {
        started = System.nanoTime();
        closeupAt = 0;
        if (stage instanceof Reveal r && tally != null) {
            // 투표 결과 장면이 끝까지 재생됐으면 바로 클로즈업으로, 중간에 끊겼으면 남은 표만 마저 올린다.
            // 서버는 정체 공개를 6초만 보여 주므로 표 세기는 길어야 2초만 더 보고 넘어간다(사람이 많으면 다 못 올린다)
            long full = tally.duration() + 300;
            long played = VoteResultScene.playedFor(r.counts());
            if (played < full) {
                closeupAt = Math.min(full, played + MAX_TALLY_MS);
                started -= played * 1_000_000L;
            }
        }
    }

    // 정답 맞히기는 라이어가 아래 칸에 답을 써야 해서 조작 칸을 남긴다
    @Override public boolean coversStage() { return !(stage instanceof Guess); }

    @Override public boolean isDone() {
        long t = elapsed();
        if (stage instanceof Guess guess) return t > guess.seconds() * 1000L + 1500;
        if (stage instanceof Result) return t > 7000;
        return t > closeupAt + 6500;
    }

    private long elapsed() { return (System.nanoTime() - started) / 1_000_000; }

    @Override public void paint(Graphics2D g, int w, int h) {
        long t = elapsed();
        if (stage instanceof Reveal r) paintReveal(g, w, h, r, t);
        else if (stage instanceof Guess guess) paintGuess(g, w, h, guess, t);
        else if (stage instanceof Result result) paintResult(g, w, h, result, t);
    }

    // ---------- 정체 공개 ----------

    private void paintReveal(Graphics2D g, int w, int h, Reveal r, long t) {
        long ct = t - closeupAt;
        boolean nobody = Protocol.NONE.equals(r.accused());
        if (tally != null && (ct < 0 || nobody)) {
            tally.paintAt(g, w, h, t);
            if (ct < 0) {
                dip(g, w, h, -ct);
                return;
            }
        }
        if (nobody) {
            paintNobody(g, w, h, ct);
            return;
        }

        paintSilhouette(g, w, h, r, ct);
        dip(g, w, h, ct);
    }

    /**
     * 정체 공개: 검은 실루엣과 물음표로 뜸을 들이다가 불이 켜지며 무표정한 얼굴이 드러나고,
     * 잠깐 숨을 고른 뒤 도장과 함께 표정이 바뀐다. 라이어·스파이는 한쪽 입꼬리만 올려 비웃고, 시민은 억울한 얼굴이다.
     */
    private void paintSilhouette(Graphics2D g, int w, int h, Reveal r, long ct) {
        Graphics2D d = closeup(g, w, h, Math.max(0, ct - LIGHT_ON_MS));
        boolean lit = ct >= LIGHT_ON_MS;
        boolean caught = !Protocol.CITIZEN.equals(r.role());
        if (lit) StageArt.thud(d, ct - REVEAL_STAMP_MS - 250);

        // 사람만 따로 그려야 그 위만 검게 칠할 수 있다
        // d의 변환에는 화면 배율(윈도우 125%·150%)과 창 안에서 무대 위치가 들어 있다. 그대로 쓰고 g에 다시 그리면
        // 배율·위치가 두 번 적용돼 사람이 오른쪽 아래로 밀려 안 보인다. 그래서 g 기준의 상대 변환으로 그리고,
        // 흐려지지 않게 그림은 실제 화면 픽셀 크기로 만든다 (12/16 고침)
        AffineTransform base = g.getTransform();
        double zx = Math.max(1, Math.abs(base.getScaleX())), zy = Math.max(1, Math.abs(base.getScaleY()));
        AffineTransform rel;
        try {
            rel = base.createInverse();
        } catch (NoninvertibleTransformException e) {
            rel = new AffineTransform();
        }
        rel.concatenate(d.getTransform());
        rel.preConcatenate(AffineTransform.getScaleInstance(zx, zy));
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(Math.max(1, (int) Math.ceil(w * zx)), Math.max(1, (int) Math.ceil(h * zy)), java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D f = img.createGraphics();
        f.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        f.setTransform(rel);
        boolean judged = ct >= REVEAL_STAMP_MS;
        CharacterArt.Face face = !judged ? CharacterArt.Face.NORMAL : caught ? CharacterArt.Face.SMIRK : CharacterArt.Face.POINTED;
        StageArt.closeFigure(f, CharacterArt.numberOf(r.accused()), face, false, false);
        double shadow = lit ? 1 - Math.min(1, (ct - LIGHT_ON_MS) / 500.0) : 1;
        if (shadow > 0) {
            f.setTransform(new AffineTransform());
            f.setComposite(AlphaComposite.SrcAtop.derive((float) shadow));
            f.setColor(new Color(0x0E0C0A));
            f.fillRect(0, 0, img.getWidth(), img.getHeight());
        }
        f.dispose();
        if (shadow < 1) {
            Graphics2D p = (Graphics2D) g.create();
            p.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            p.scale(1 / zx, 1 / zy);
            p.drawImage(img, 0, 0, null);
            p.dispose();
        }
        if (!lit) anonymous(d);   // 머리 모양이나 모자로 누군지 티 나지 않게 불이 켜지기 전엔 모두 같은 그림자
        StageArt.closeTable(d);

        if (!lit) {
            float a = (float) (.55 + .45 * Math.sin(ct / 260.0));   // 물음표가 천천히 깜빡인다
            Graphics2D q = (Graphics2D) d.create();
            q.setComposite(AlphaComposite.SrcOver.derive(Math.max(0, a)));
            q.setColor(StageArt.GOLD);
            q.setFont(StageArt.font(150));
            q.drawString("?", 630 - q.getFontMetrics().stringWidth("?") / 2f, 345);   // 그림자 머리 위에 띄운다
            q.dispose();
            StageArt.caption(d, "지목된 사람은...", 630, 160, 42, StageArt.PAPER, (ct - 200) / 400.0);
        } else {
            StageArt.caption(d, r.accused() + " 님의 정체는...", 630, 160, 42, StageArt.PAPER, (ct - LIGHT_ON_MS) / 300.0);
            StageArt.tag(d, r.accused() + " · " + r.votes() + "표", 630, 770, 20, StageArt.RED, StageArt.PAPER, 1);
            if (caught && ct > REVEAL_STAMP_MS) {   // 들킨 쪽이면 화면 가장자리가 붉게 숨 쉰다
                double p = .5 + .5 * Math.sin((ct - REVEAL_STAMP_MS) / 300.0);
                Graphics2D v = (Graphics2D) d.create();
                v.setPaint(new RadialGradientPaint(new Point2D.Double(630, 415), 760f, new float[]{.55f, 1f},
                        new Color[]{new Color(158, 59, 46, 0), new Color(158, 59, 46, (int) (70 + 50 * p))}));
                v.fill(new Rectangle2D.Double(-400, -200, 2060, 1230));
                v.dispose();
            }
            StageArt.stamp(d, stampText(r.role()), roleColor(r.role()), 900, 470, 100, ct - REVEAL_STAMP_MS);   // 표정이 가려지지 않게 얼굴 옆에
            StageArt.tag(d, revealLine(r.role()), 630, 186, 26, roleColor(r.role()), StageArt.PAPER, (ct - REVEAL_STAMP_MS - 900) / 400.0);
        }
        d.dispose();
        if (!lit) {   // 불 켜지기 전엔 전체를 어둡게 눌러 둔다
            g.setColor(new Color(0, 0, 0, 120));
            g.fillRect(0, 0, w, h);
        }
    }

    /** 누구인지 알 수 없는 사람 그림자: 둥근 머리와 어깨만. */
    private static void anonymous(Graphics2D d) {
        Graphics2D a = (Graphics2D) d.create();
        a.setColor(new Color(0x0E0C0A));
        // 크기는 실제 캐릭터들(모자 없는 머리)의 평균에 맞춰서 불이 켜질 때 모양이 튀지 않게 한다
        a.fill(new Ellipse2D.Double(630 - 78, 366, 156, 200));
        a.fill(new Rectangle2D.Double(630 - 34, 540, 68, 50));
        Path2D body = new Path2D.Double();
        body.moveTo(630 - 150, 780);
        body.lineTo(630 - 132, 640);
        body.curveTo(630 - 124, 600, 630 - 80, 578, 630, 576);
        body.curveTo(630 + 80, 578, 630 + 124, 600, 630 + 132, 640);
        body.lineTo(630 + 150, 780);
        body.closePath();
        a.fill(body);
        a.dispose();
    }

    // 서버가 정체 공개를 6초 보여 주므로 그 안에 불 켜기 → 뜸 → 도장이 끝나야 한다
    private static final int LIGHT_ON_MS = 1000;
    private static final int REVEAL_STAMP_MS = 2200;
    private static final int MAX_TALLY_MS = 2000;

    private void paintNobody(Graphics2D g, int w, int h, long ct) {
        // 동점·무투표면 한 사람을 비출 수 없어서 전체샷을 어둡게 누르고 자막만 띄운다
        Graphics2D d = (Graphics2D) g.create();
        d.setColor(new Color(11, 10, 8, (int) (170 * Math.min(1, Math.max(0, ct) / 500.0))));
        d.fillRect(0, 0, w, h);
        d.transform(StageArt.fit(w, h));
        List<String> leaders = tally == null ? List.of() : tally.leaders();
        StageArt.tag(d, leaders.size() > 1 ? "동점 · " + leaders.size() + "명" : "지목된 사람 없음", 630, 250, 22, StageArt.MUTED, StageArt.INK, (ct - 200) / 400.0);
        StageArt.caption(d, "용의자를 정하지 못했습니다", 630, 350, 42, StageArt.PAPER, (ct - 350) / 400.0);
        StageArt.tag(d, "라이어가 빠져나갔다 · 라이어 승리", 630, 384, 24, StageArt.RED, StageArt.PAPER, (ct - 1100) / 400.0);
        d.dispose();
    }

    // ---------- 라이어 정답 맞히기 ----------

    private void paintGuess(Graphics2D g, int w, int h, Guess guess, long t) {
        long totalMs = Math.max(1, guess.seconds()) * 1000L;
        double left = 1 - Math.min(1, t / (double) totalMs);
        boolean hurry = left * guess.seconds() <= 5;
        boolean mine = guess.liar().equals(guess.me());

        Graphics2D d = closeup(g, w, h, t);
        StageArt.closeFigure(d, CharacterArt.numberOf(guess.liar()), hurry ? CharacterArt.Face.POINTED : CharacterArt.Face.NORMAL, false, false);
        StageArt.closeTable(d);
        StageArt.tag(d, guess.liar(), 630, 770, 20, StageArt.RED, StageArt.PAPER, 1);
        StageArt.stamp(d, "LIAR", StageArt.RED, 850, 600, 46, 10_000);

        StageArt.tag(d, "라이어의 마지막 기회", 630, 64, 22, StageArt.GOLD, StageArt.INK, t / 400.0);
        String line = mine ? "제시어를 맞히면 역전!" : guess.liar() + " 님이 제시어를 맞히는 중" + ".".repeat((int) (t / 400 % 3) + 1);
        StageArt.caption(d, line, 630, 160, 40, StageArt.PAPER, (t - 150) / 400.0);
        if (mine) StageArt.caption(d, "아래 칸에 정답을 입력하세요", 630, 204, 22, StageArt.MUTED, (t - 300) / 400.0);

        // 남은 시간 고리. 5초 남으면 빨갛게 바뀌고 숨 쉬듯 커진다
        double cx = 1080, cy = 470, r = 62 + (hurry ? Math.sin(t / 120.0) * 3 : 0);
        d.setStroke(new BasicStroke(12, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        d.setColor(new Color(0x3A322B));
        d.draw(new Ellipse2D.Double(cx - 62, cy - 62, 124, 124));
        d.setColor(hurry ? new Color(0xC8604F) : StageArt.GOLD);
        d.draw(new Arc2D.Double(cx - r, cy - r, r * 2, r * 2, 90, 360 * left, Arc2D.OPEN));
        String sec = String.valueOf((int) Math.ceil(left * guess.seconds()));
        d.setFont(StageArt.font(40));
        d.drawString(sec, (float) (cx - d.getFontMetrics().stringWidth(sec) / 2.0), (float) cy + 14);
        d.dispose();
        dip(g, w, h, t);
    }

    // ---------- 라운드 결과 ----------

    private void paintResult(Graphics2D g, int w, int h, Result r, long t) {
        boolean hasLiar = r.liar() != null && !r.liar().isEmpty() && !Protocol.NONE.equals(r.liar());
        boolean liarWon = Protocol.LIAR.equals(r.winner());
        if (hasLiar && liarWon && !liarCaught) {
            // 바로 앞에서 시민 클로즈업을 봤으니 같은 틀을 또 쓰지 않고 테이블로 돌아가 숨어 있던 사람을 찾아낸다
            if (hidden == null) hidden = new HiddenLiar(r.liar());
            hidden.paintAt(g, w, h, r, t);
            dip(g, w, h, t);
            return;
        }
        boolean citizenWon = Protocol.CITIZEN.equals(r.winner());
        if (hasLiar && liarCaught && (liarWon || citizenWon)) {
            // 지목된 라이어는 정답 기회를 받았으니, 맞혔든 틀렸든 라이어가 적은 답과 제시어를 맞대어 보여 준다
            paintAnswerMatch(g, w, h, r, t, liarWon);
            dip(g, w, h, t);
            return;
        }
        Color color = switch (r.winner()) {
            case Protocol.CITIZEN -> StageArt.GREEN;
            case Protocol.LIAR -> StageArt.RED;
            case Protocol.SPY -> StageArt.BLUE;
            default -> StageArt.MUTED;
        };

        Graphics2D d = closeup(g, w, h, t);
        if (hasLiar) {
            // 지목된 라이어가 제시어를 맞혀 이기면 비웃는 얼굴, 시민이 이기면 억울한 얼굴
            CharacterArt.Face face = liarWon ? CharacterArt.Face.SMIRK : CharacterArt.Face.POINTED;
            StageArt.closeFigure(d, CharacterArt.numberOf(r.liar()), face, false, false);
        }
        StageArt.closeTable(d);
        if (hasLiar) {
            StageArt.tag(d, r.liar(), 630, 770, 20, StageArt.RED, StageArt.PAPER, 1);
            StageArt.stamp(d, "LIAR", StageArt.RED, 850, 600, 46, 10_000);
        }

        StageArt.tag(d, winnerText(r.winner()), 630, 60, 26, color, Protocol.CITIZEN.equals(r.winner()) ? StageArt.INK : StageArt.PAPER, t / 400.0);
        String headline = !hasLiar ? "이번 라운드는 무효입니다"
                : liarWon ? r.liar() + " 님이 제시어를 맞혔습니다"
                : "라이어는 " + r.liar() + " 님이었습니다";
        StageArt.caption(d, headline, 630, 160, 38, StageArt.PAPER, (t - 200) / 400.0);
        keyCard(d, r.word() == null ? "" : r.word(), 300, 470, t - 700);

        List<String> extra = new ArrayList<>();
        if (r.liarWord() != null && !r.liarWord().isEmpty()) extra.add("라이어가 받은 단어 · " + r.liarWord());
        if (r.spy() != null && !r.spy().isEmpty()) extra.add("스파이 · " + r.spy());
        for (int i = 0; i < extra.size(); i++) StageArt.caption(d, extra.get(i), 300, 590 + i * 30, 18, StageArt.MUTED, (t - 1300) / 400.0);

        paintScores(d, r.scores(), t);
        d.dispose();
        dip(g, w, h, t);
    }

    /**
     * 지목된 라이어의 정답 결과(12/17): 라이어가 적은 답과 제시어 쪽지를 나란히 놓고 2.1초에 정답/오답 도장.
     * 맞히면 비웃는 얼굴로 라이어 역전승, 틀리면 억울한 얼굴로 시민 승리.
     */
    private void paintAnswerMatch(Graphics2D g, int w, int h, Result r, long t, boolean correct) {
        final long judge = 2100;
        boolean judged = t >= judge;
        String word = r.word() == null ? "" : r.word();
        // 시간 안에 못 적으면 서버가 빈 값을 보낸다. 맞힌 경우는 공백만 다를 수 있어 제시어로 보여 준다
        String answer = correct ? word : (r.guess() == null || r.guess().isEmpty() ? "" : r.guess());
        Graphics2D d = closeup(g, w, h, t);
        StageArt.thud(d, t - judge);
        CharacterArt.Face face = !judged ? CharacterArt.Face.NORMAL : correct ? CharacterArt.Face.SMIRK : CharacterArt.Face.POINTED;
        StageArt.closeFigure(d, CharacterArt.numberOf(r.liar()), face, false, false);
        StageArt.closeTable(d);
        if (correct) StageArt.tag(d, "라이어 역전승", 630, 60, 26, StageArt.RED, StageArt.PAPER, t / 400.0);
        else StageArt.tag(d, winnerText(r.winner()), 630, 60, 26, StageArt.GREEN, StageArt.INK, (t - judge) / 300.0);
        String after = correct ? r.liar() + " 님이 제시어를 맞혔습니다"
                : answer.isEmpty() ? r.liar() + " 님은 답을 적지 못했습니다" : r.liar() + " 님이 제시어를 틀렸습니다";
        StageArt.caption(d, judged ? after : r.liar() + " 님의 답은...", 630, 160, 38, StageArt.PAPER, (judged ? t - judge : t - 200) / 300.0);
        answerSlip(d, r.liar() + " 님의 답", answer.isEmpty() ? "(시간 초과)" : answer, !answer.isEmpty(), 300, 560, t - 500);
        keyCard(d, word, 960, 560, t - 1300);
        // 채점하듯 정답·오답 모두 빨간 도장. 누가 이겼는지는 위쪽 띠 색으로 구분한다
        StageArt.stamp(d, correct ? "정답" : "오답", StageArt.RED, 390, 615, 34, t - judge);
        // 점수 줄이 길어지면 오른쪽 제시어 쪽지에 닿아서 조금 위로 올린다
        Graphics2D sc = (Graphics2D) d.create();
        sc.translate(0, -110);
        paintScores(sc, r.scores(), t - 1300);
        sc.dispose();
        d.dispose();
    }

    /** 라이어가 직접 적은 답. typed면 글자가 한 자씩 써진다. */
    private static void answerSlip(Graphics2D d, String title, String word, boolean typed, double cx, double cy, long since) {
        if (since < 0) return;
        Graphics2D c = (Graphics2D) d.create();
        c.translate(cx, cy);
        c.rotate(Math.toRadians(-3));
        c.setComposite(AlphaComposite.SrcOver.derive((float) Math.min(1, since / 250.0)));
        c.setFont(StageArt.font(34));
        double width = Math.max(200, c.getFontMetrics().stringWidth(word) + 80);
        c.setColor(new Color(0, 0, 0, 115));
        c.fill(new Rectangle2D.Double(-width / 2 + 5, -50 + 5, width, 100));
        c.setColor(new Color(0xE9DDC2));
        c.fill(new Rectangle2D.Double(-width / 2, -50, width, 100));
        c.setColor(new Color(0xC9B897));
        c.draw(new Line2D.Double(-width / 2 + 18, 34, width / 2 - 18, 34));
        c.setFont(StageArt.font(15));
        c.setColor(new Color(0x6B5B48));
        c.drawString(title, (float) (-width / 2 + 18), -20);
        int shown = typed ? (int) Math.min(word.length(), Math.max(0, since - 300) / 180) : word.length();
        String part = word.substring(0, shown);
        c.setFont(StageArt.font(34));
        c.setColor(new Color(0x2B3E5C));
        c.drawString(part, -c.getFontMetrics().stringWidth(word) / 2f, 28);
        c.dispose();
    }

    /** 데모 테이블 가운데 놓인 제시어 쪽지. 뒤집히며 단어가 나온다. */
    private static void keyCard(Graphics2D d, String word, double cx, double cy, long since) {
        if (since < 0) return;
        double flip = Math.min(1, since / 600.0);
        boolean front = flip >= .5;
        Graphics2D c = (Graphics2D) d.create();
        c.translate(cx, cy);
        c.rotate(Math.toRadians(2));
        c.scale(Math.max(.02, Math.abs(Math.cos(Math.PI * flip))), 1);
        c.setFont(StageArt.font(34));
        double width = Math.max(180, c.getFontMetrics().stringWidth(word) + 70);
        c.setColor(new Color(0, 0, 0, 115));
        c.fill(new Rectangle2D.Double(-width / 2 + 5, -48 + 5, width, 96));
        c.setColor(front ? StageArt.PAPER : new Color(0x5A4A30));
        c.fill(new Rectangle2D.Double(-width / 2, -48, width, 96));
        if (front) {
            c.setFont(StageArt.font(15));
            c.setColor(new Color(0x6B5B48));
            c.drawString("제시어", (float) (-width / 2 + 20), -18);
            c.setFont(StageArt.font(34));
            c.setColor(StageArt.INK);
            c.drawString(word, -c.getFontMetrics().stringWidth(word) / 2f, 30);
        } else {
            c.setFont(StageArt.font(34));
            c.setColor(StageArt.GOLD);
            c.drawString("?", -9, 12);
        }
        c.dispose();
    }

    private static void paintScores(Graphics2D d, String scores, long t) {
        List<String[]> gained = new ArrayList<>();
        if (scores != null) {
            for (String part : scores.split(",")) {
                int colon = part.lastIndexOf(':');
                if (colon <= 0) continue;
                String delta = part.substring(colon + 1).trim();
                if (!delta.isEmpty() && !delta.equals("+0") && !delta.equals("0")) gained.add(new String[]{part.substring(0, colon).trim(), delta});
            }
        }
        StageArt.caption(d, "이번 라운드 점수", 1010, 330, 18, StageArt.MUTED, (t - 1200) / 400.0);
        if (gained.isEmpty()) {
            StageArt.caption(d, "점수 변화 없음", 1010, 370, 20, StageArt.MUTED, (t - 1400) / 400.0);
            return;
        }
        for (int i = 0; i < Math.min(gained.size(), 7); i++) {
            long since = t - 1400 - i * 180L;
            StageArt.tag(d, gained.get(i)[0] + "  " + gained.get(i)[1], 1010, 348 + i * 44, 19, StageArt.GOLD, StageArt.INK, since / 250.0);
        }
    }

    /**
     * 라이어 승리: 불 꺼진 테이블을 빛이 한 사람씩 훑다가 진짜 라이어에게서 멈춘다.
     * 빛이 멈추면 라이어는 비웃고 나머지는 당황한 얼굴로 바뀐다.
     */
    private static final class HiddenLiar extends TableScene {
        private static final int SWEEP_MS = 1900;   // 이때 빛이 라이어에게 멈춘다
        private static final double ZOOM = 1.7;
        private final String liar;
        private final List<String> path = new ArrayList<>();
        private long t;

        HiddenLiar(String liar) {
            super(String.join(",", CharacterArt.roster().isEmpty() ? List.of(liar) : CharacterArt.roster()), TableScene.lastMe());
            this.liar = liar;
            // 왼쪽 자리부터 오른쪽으로 훑고, 라이어를 지나쳤으면 되돌아와 멈춘다
            List<String> order = new ArrayList<>(roster());
            order.sort((a, b) -> Double.compare(headOf(a).getX(), headOf(b).getX()));
            path.addAll(order);
            if (!order.isEmpty() && !order.get(order.size() - 1).equals(liar)) path.add(liar);
        }

        private boolean landed() { return t >= SWEEP_MS; }

        @Override protected CharacterArt.Face face(String name) {
            if (!landed()) return CharacterArt.Face.NORMAL;
            return name.equals(liar) ? CharacterArt.Face.SMIRK : CharacterArt.Face.POINTED;
        }

        @Override protected Color plateColor(String name) {
            return landed() && name.equals(liar) ? StageArt.RED : null;
        }

        void paintAt(Graphics2D g, int w, int h, Result r, long t) {
            this.t = t;
            g.setColor(new Color(11, 10, 8));
            g.fillRect(0, 0, w, h);
            // 빛이 멈추면 카메라가 라이어 쪽으로 다가간다. 자막과 제시어 쪽지는 화면에 고정한다
            Point2D head = headOf(liar);
            AffineTransform fit = StageArt.fit(w, h);
            Point2D from = fit.transform(head, null), to = fit.transform(new Point2D.Double(630, 400), null);
            double k = landed() ? StageArt.ease((t - SWEEP_MS) / 800.0) : 0;
            double zoom = 1 + ((liar.equals(me) ? 1.15 : ZOOM) - 1) * k;   // 내가 라이어면 뒷모습이라 많이 당기지 않는다
            Graphics2D z = (Graphics2D) g.create();
            z.translate(from.getX() + (to.getX() - from.getX()) * k, from.getY() + (to.getY() - from.getY()) * k);
            z.scale(zoom, zoom);
            z.translate(-from.getX(), -from.getY());
            paint(z, w, h);
            z.transform(fit);
            paintDark(z);
            double big = scaleOf(liar);
            StageArt.stamp(z, "LIAR", StageArt.RED, head.getX() + 105 * big, head.getY() + 30 * big, 26 * big + 10, t - SWEEP_MS - 500);

            Graphics2D d = (Graphics2D) g.create();
            d.transform(fit);
            StageArt.tag(d, "라이어 승리", 630, 26, 24, StageArt.RED, StageArt.PAPER, (t - SWEEP_MS - 600) / 400.0);
            if (!landed()) StageArt.caption(d, "진짜 라이어는...", 630, 112, 40, StageArt.PAPER, (t - 150) / 400.0);
            else StageArt.caption(d, "라이어는 " + liar + " 님이었습니다", 630, 112, 40, StageArt.PAPER, (t - SWEEP_MS) / 300.0);

            // 제시어는 쪽지로 띄우고, 얻은 점수는 그 사람 머리 옆에 붙인다
            keyCard(d, r.word() == null ? "" : r.word(), 230, 640, t - SWEEP_MS - 1000);
            List<String> extra = new ArrayList<>();
            if (r.liarWord() != null && !r.liarWord().isEmpty()) extra.add("라이어가 받은 단어 · " + r.liarWord());
            if (r.spy() != null && !r.spy().isEmpty()) extra.add("스파이 · " + r.spy());
            for (int i = 0; i < extra.size(); i++) StageArt.caption(d, extra.get(i), 230, 720 + i * 26, 17, StageArt.MUTED, (t - SWEEP_MS - 1500) / 400.0);
            if (r.scores() != null) {
                int i = 0;
                for (String part : r.scores().split(",")) {
                    int colon = part.lastIndexOf(':');
                    if (colon <= 0) continue;
                    String name = part.substring(0, colon).trim(), delta = part.substring(colon + 1).trim();
                    if (delta.isEmpty() || delta.equals("+0") || delta.equals("0") || !roster().contains(name)) continue;
                    Point2D p = headOf(name);
                    double sc = scaleOf(name);
                    StageArt.tag(z, delta, p.getX() - 70 * sc, p.getY() - 75 * sc, 18, StageArt.GOLD, StageArt.INK, (t - SWEEP_MS - 1500 - i++ * 200) / 300.0);
                }
            }
            z.dispose();
            d.dispose();
        }

        private Point2D headOf(String name) {
            if (name.equals(me)) return new Point2D.Double(630, 610);   // 내 자리는 뒷모습이라 등 위쪽을 비춘다
            Seat s = seatOf(name);
            return s == null ? new Point2D.Double(630, 300) : new Point2D.Double(s.x(), s.headY());
        }

        private double scaleOf(String name) {
            if (name.equals(me)) return 1.8;
            Seat s = seatOf(name);
            return s == null ? 1 : s.s();
        }

        /** 빛이 닿는 동그라미만 남기고 나머지를 어둡게 덮는다. */
        private void paintDark(Graphics2D d) {
            if (path.isEmpty()) return;
            Point2D spot;
            double radius;
            if (landed()) {
                spot = headOf(liar);
                radius = 105 * scaleOf(liar);
            } else {
                double pos = Math.max(0, t - 300) / (double) (SWEEP_MS - 300) * Math.max(0, path.size() - 1);
                int i = Math.max(0, Math.min(path.size() - 2, (int) pos));
                String from = path.get(i), to = path.get(Math.min(path.size() - 1, i + 1));
                double f = Math.max(0, Math.min(1, pos - i));
                double k = StageArt.ease(f) * .6 + f * .4;   // 자리마다 살짝 머뭇거린다
                Point2D a = headOf(from), b = headOf(to);
                spot = new Point2D.Double(a.getX() + (b.getX() - a.getX()) * k, a.getY() + (b.getY() - a.getY()) * k);
                radius = 105 * (scaleOf(from) + (scaleOf(to) - scaleOf(from)) * k);
            }
            double grow = landed() ? 1 + .25 * (1 - StageArt.ease((t - SWEEP_MS) / 400.0)) : 1;
            float r = (float) (radius * grow * 1.35);
            int dark = (int) (215 * Math.min(1, t / 300.0));
            Color none = new Color(11, 10, 8, 0), full = new Color(11, 10, 8, dark);
            Graphics2D g = (Graphics2D) d.create();
            Rectangle2D all = new Rectangle2D.Double(-400, -200, 2060, 1230);
            Area rest = new Area(all);
            rest.subtract(new Area(new Ellipse2D.Double(spot.getX() - r, spot.getY() - r, r * 2, r * 2)));
            g.setColor(full);
            g.fill(rest);
            g.setPaint(new RadialGradientPaint(spot, r, new float[]{0f, .6f, 1f}, new Color[]{none, none, full}));
            g.fill(new Ellipse2D.Double(spot.getX() - r, spot.getY() - r, r * 2, r * 2));
            // 위 조명에서 내려오는 희미한 빛줄기
            Path2D beam = new Path2D.Double();
            beam.moveTo(618, 40);
            beam.lineTo(642, 40);
            beam.lineTo(spot.getX() + r * .55, spot.getY());
            beam.lineTo(spot.getX() - r * .55, spot.getY());
            beam.closePath();
            g.setPaint(new GradientPaint(630, 40, new Color(240, 212, 150, 34), (float) spot.getX(), (float) spot.getY(), new Color(240, 212, 150, 6)));
            g.fill(beam);
            g.dispose();
        }
    }

    // ---------- 공통 ----------

    /** 클로즈업 배경을 깔고 데모 좌표로 그릴 수 있는 Graphics를 돌려준다. */
    private static Graphics2D closeup(Graphics2D g, int w, int h, long t) {
        StageArt.closeBackdrop(g, w, h);
        Graphics2D d = (Graphics2D) g.create();
        // 데모의 클로즈업은 살짝 크게 시작해 제자리로 들어온다
        double zoom = 1 + .06 * (1 - StageArt.ease(t / 700.0));
        AffineTransform fit = StageArt.fit(w, h);
        d.translate(w / 2.0, h / 2.0);
        d.scale(zoom, zoom);
        d.translate(-w / 2.0, -h / 2.0);
        d.transform(fit);
        return d;
    }

    /** 장면이 바뀌는 순간 화면이 잠깐 까매졌다 밝아진다. untilMs는 바뀌는 순간까지 남은(음수면 지난) 시간. */
    private static void dip(Graphics2D g, int w, int h, long msFromCut) {
        double a = 1 - Math.min(1, Math.abs(msFromCut) / (double) DIP_MS);
        if (a <= 0) return;
        g.setColor(new Color(11, 10, 8, (int) (255 * a)));
        g.fillRect(0, 0, w, h);
    }

    private static Color roleColor(String role) {
        if (Protocol.LIAR.equals(role)) return StageArt.RED;
        if (Protocol.SPY.equals(role)) return StageArt.BLUE;
        return StageArt.GREEN;
    }

    private static String stampText(String role) {
        if (Protocol.LIAR.equals(role)) return "LIAR";
        if (Protocol.SPY.equals(role)) return "SPY";
        return "시민";
    }

    private static String revealLine(String role) {
        if (Protocol.LIAR.equals(role)) return "라이어를 찾았다!";
        if (Protocol.SPY.equals(role)) return "스파이였다! 이제 라이어가 정체를 드러낸다";
        return "무고한 시민이었다 · 라이어는 아직 숨어 있다";
    }

    private static String winnerText(String winner) {
        return switch (winner) {
            case Protocol.CITIZEN -> "라이어 검거 · 시민 승리";
            case Protocol.LIAR -> "라이어 승리";
            case Protocol.SPY -> "스파이 적발";
            case Protocol.VOID -> "라운드 무효";
            default -> "라운드 종료";
        };
    }
}
