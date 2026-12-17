package client.anim;

import common.Protocol;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * 투표 결과: 데모처럼 테이블 전체샷에서 사람마다 빨간 득표 칩이 하나씩 올라간다.
 * 한 사람 표를 몰아서 올리면 금방 티가 나서 한 바퀴에 한 표씩 돌아가며 올린다.
 */
public final class VoteResultScene extends TableScene {
    static final int FIRST_VOTE_MS = 600;
    static final int VOTE_GAP_MS = 550;
    private static final int HOLD_MS = 2200;

    // 지금 서버는 /VOTE_RESULT 바로 뒤에 /REVEAL을 보내서, 정체 공개 장면이 이어서 그리도록 시작 시각을 남겨 둔다
    private static long lastStart;
    private static String lastCounts = "";

    private final String counts;
    private final String mode;
    private final boolean revote;
    private final Tally tally;
    private long started;
    private long clock = -1;   // 정체 공개 장면이 빌려 그릴 때의 시간

    public VoteResultScene(String counts, String mode, boolean revote) {
        super(playersOf(counts), TableScene.lastMe());
        this.counts = counts == null ? "" : counts;
        this.mode = mode;
        this.revote = revote;
        this.tally = new Tally(this.counts);
    }

    // 테이블 자리는 입장 순서여야 해서 /PLAYERS로 받아 둔 목록을 먼저 쓴다
    private static String playersOf(String counts) {
        List<String> roster = CharacterArt.roster();
        if (!roster.isEmpty()) return String.join(",", roster);
        return new Tally(counts == null ? "" : counts).names();
    }

    public String counts() { return counts; }
    public String mode() { return mode; }
    public boolean revote() { return revote; }

    @Override public void start() {
        started = System.nanoTime();
        lastStart = started;
        lastCounts = counts;
    }

    @Override public boolean coversStage() { return true; }
    // 서버는 개표 뒤 정체 공개까지 TALLY_SECONDS(5초)를 기다린다. 그보다 먼저 끝나면 장면이 사라지며 아래 예전 투표 결과 칸이 잠깐 보여서,
    // 다음 장면이 올 때까지 마지막 화면을 그대로 둔다 (12/17)
    private static final int WAIT_NEXT_MS = 9000;

    @Override public boolean isDone() { return elapsed() > Math.max(tally.duration() + HOLD_MS, WAIT_NEXT_MS); }

    private long elapsed() { return clock >= 0 ? clock : (System.nanoTime() - started) / 1_000_000; }

    long duration() { return tally.duration(); }
    List<String> leaders() { return tally.leaders(); }

    void paintAt(Graphics2D g, int w, int h, long t) {
        clock = t;
        paint(g, w, h);
        clock = -1;
    }

    /** 방금 같은 결과를 재생했으면 지난 시간(ms), 아니면 0. */
    static long playedFor(String counts) {
        if (lastStart == 0 || !lastCounts.equals(counts)) return 0;
        return (System.nanoTime() - lastStart) / 1_000_000;
    }

    private boolean finished() { return elapsed() >= tally.duration(); }

    @Override protected CharacterArt.Face face(String name) {
        return finished() && tally.leaders().contains(name) ? CharacterArt.Face.POINTED : CharacterArt.Face.NORMAL;
    }

    // 데모처럼 3표 이상이거나 최다 득표가 확정되면 명패가 빨개진다
    @Override protected Color plateColor(String name) {
        int have = tally.shownFor(name, elapsed());
        return have >= 3 || (finished() && tally.leaders().contains(name)) ? StageArt.RED : null;
    }

    @Override protected void paintOnStage(Graphics2D d) {
        long t = elapsed();
        for (String name : roster()) {
            int have = tally.shownFor(name, t);
            if (have == 0) continue;
            long since = t - tally.lastHit(name, t);
            if (name.equals(me)) StageArt.chip(d, have + "표", 736, 712, since);
            else {
                Seat s = seatOf(name);
                if (s != null) StageArt.chip(d, have + "표", s.x() + 30 * s.s(), s.top(), since);
            }
        }
        StageArt.caption(d, revote ? "재투표 개표" : "개표 결과", 150, 70, 22, StageArt.MUTED, t / 300.0);
        if (finished()) {
            String note = tally.total() == 0 ? "아무도 투표하지 않았다"
                    : tally.tied() ? (Protocol.MODE_SPY.equals(mode) && !revote ? "동점 · 동점자끼리 다시 투표한다" : "동점") : "";
            if (!note.isEmpty()) StageArt.tag(d, note, 630, 140, 18, StageArt.RED, StageArt.PAPER, (t - tally.duration()) / 300.0);
        }
    }

    /** 득표 데이터와 표가 올라가는 순서. */
    static final class Tally {
        private record Entry(String name, int votes) {}
        private final List<Entry> entries = new ArrayList<>();
        private final List<String> order = new ArrayList<>();
        private int max;

        Tally(String counts) {
            for (String part : counts.split(",")) {
                int colon = part.lastIndexOf(':');
                if (colon <= 0) continue;
                try {
                    entries.add(new Entry(part.substring(0, colon).trim(), Integer.parseInt(part.substring(colon + 1).trim())));
                } catch (NumberFormatException ignored) {
                    // 숫자가 아닌 칸은 그리지 않는다 (투표 화면 쪽에서 이미 로그를 남긴다)
                }
            }
            List<String> roster = CharacterArt.roster();
            entries.sort((a, b) -> {
                int ia = roster.indexOf(a.name), ib = roster.indexOf(b.name);
                if (ia < 0 || ib < 0) return a.name.compareTo(b.name);
                return Integer.compare(ia, ib);
            });
            for (Entry e : entries) max = Math.max(max, e.votes);
            for (int round = 1; round <= max; round++)
                for (Entry e : entries)
                    if (e.votes >= round) order.add(e.name);
        }

        String names() {
            List<String> names = new ArrayList<>();
            for (Entry e : entries) names.add(e.name);
            return String.join(",", names);
        }

        int total() { return order.size(); }
        long duration() { return FIRST_VOTE_MS + (long) VOTE_GAP_MS * order.size(); }

        private long hitAt(int k) { return FIRST_VOTE_MS + (long) VOTE_GAP_MS * k; }

        int shownFor(String name, long t) {
            int have = 0;
            for (int k = 0; k < order.size() && hitAt(k) <= t; k++) if (order.get(k).equals(name)) have++;
            return have;
        }

        long lastHit(String name, long t) {
            long last = 0;
            for (int k = 0; k < order.size() && hitAt(k) <= t; k++) if (order.get(k).equals(name)) last = hitAt(k);
            return last;
        }

        boolean tied() { return leaders().size() > 1; }

        List<String> leaders() {
            List<String> names = new ArrayList<>();
            for (Entry e : entries) if (max > 0 && e.votes == max) names.add(e.name);
            return names;
        }
    }
}
