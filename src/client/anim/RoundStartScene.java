package client.anim;

import java.awt.*;
import java.awt.geom.*;
import java.util.List;

import client.Theme;

/*
 * 라운드 시작 연출 (6주차 애니메이션, 조현규 → 12/16 예린이 테이블 장면으로 다시 그림)
 * 어둑한 테이블 전체샷 위로 "ROUND 1"이 떠오르고 황동 줄이 양쪽으로 그어진다.
 * 점수는 오른쪽 종이에 이미 있어서 여기서는 다시 보여 주지 않는다.
 * 서버는 /ROUND 뒤 2초(Game.ROUND_INTRO_MILLIS) 기다렸다가 카드 선택을 시작한다.
 */
public final class RoundStartScene extends TableScene {

    private static final long LENGTH = 2400;   // 서버 대기(2초)보다 조금 길게. 그 사이 카드 장면이 오면 바로 바뀐다

    private final int round;
    private final int total;
    private long start;

    public int round() { return round; }
    public int total() { return total; }

    public RoundStartScene(int round, int total, String scores) {
        this(round, total, scores, TableScene.lastMe());
    }

    // 첫 라운드엔 아직 테이블 장면이 없어서 내 닉네임을 따로 받아야 내 자리가 앞쪽에 온다
    public RoundStartScene(int round, int total, String scores, String me) {
        super(playersOf(scores), me);
        this.round = round;
        this.total = total;
    }

    // 자리는 입장 순서여야 해서 /PLAYERS로 받아 둔 목록을 먼저 쓴다
    private static String playersOf(String scores) {
        List<String> roster = CharacterArt.roster();
        if (!roster.isEmpty()) return String.join(",", roster);
        StringBuilder names = new StringBuilder();
        if (scores != null) for (String item : scores.split(",")) {
            int colon = item.lastIndexOf(':');
            if (colon > 0) names.append(names.length() == 0 ? "" : ",").append(item, 0, colon);
        }
        return names.toString();
    }

    @Override public void start() { start = System.nanoTime(); }
    @Override public boolean isDone() { return elapsed() > LENGTH; }
    @Override public boolean coversStage() { return true; }

    private long elapsed() { return (System.nanoTime() - start) / 1_000_000; }

    @Override public void paint(Graphics2D g, int w, int h) {
        super.paint(g, w, h);
        long t = elapsed();
        float out = (float) (1 - Math.max(0, Math.min(1, (t - (LENGTH - 400)) / 400.0)));

        // 테이블은 어둡게 눌러 두고 가운데 글자만 밝게
        g.setColor(new Color(11, 10, 8, (int) (175 * out)));
        g.fillRect(0, 0, w, h);

        Graphics2D d = (Graphics2D) g.create();
        d.transform(StageArt.fit(w, h));
        d.setComposite(AlphaComposite.SrcOver.derive(out));
        double in = StageArt.ease(t / 600.0);
        String title = "ROUND " + round;
        d.setFont(Theme.titleFont(Font.BOLD, 96));
        FontMetrics fm = d.getFontMetrics();
        float tx = (float) (630 - fm.stringWidth(title) / 2.0);
        float ty = (float) (420 + 24 * (1 - in));
        Graphics2D s = (Graphics2D) d.create();
        s.setComposite(AlphaComposite.SrcOver.derive((float) (in * out * .5)));
        s.setColor(Color.BLACK);
        s.drawString(title, tx + 3, ty + 5);
        s.dispose();
        d.setComposite(AlphaComposite.SrcOver.derive((float) (in * out)));
        d.setColor(StageArt.PAPER);
        d.drawString(title, tx, ty);

        // 황동 줄이 가운데에서 양쪽으로 그어진다
        double line = StageArt.ease((t - 350) / 500.0);
        double half = (fm.stringWidth(title) / 2.0 + 60) * line;
        d.setComposite(AlphaComposite.SrcOver.derive(out));
        d.setColor(StageArt.GOLD);
        d.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        if (half > 0) {
            d.draw(new Line2D.Double(630 - half, 448, 630 + half, 448));
            d.draw(new Line2D.Double(630 - half, 318, 630 + half, 318));
        }
        d.setComposite(AlphaComposite.SrcOver.derive(out));
        String sub = total > 0 ? "총 " + total + "라운드 중 " + round + "번째" : "";
        StageArt.caption(d, sub, 630, 492, 24, new Color(0xD9C9A8), (t - 500) / 400.0);
        if (total > 0 && round == total) StageArt.tag(d, "마지막 라운드", 630, 262, 20, StageArt.RED, StageArt.PAPER, (t - 700) / 400.0);
        d.dispose();
    }
}
