package test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import common.Protocol;
import server.Game;
import server.Server;
import test.GameFlowTest.C;

/*
 * 바보·스파이 모드 통합 테스트 (4주차, 조현규)
 *
 * 실제 서버를 띄우고 확인한다.
 *   [1] 방 만들기·시작 조건: 최대 3명 스파이 방 거부, 스파이 방 3명이면 시작 거부
 *   [2] 바보 방(3명)과 스파이 방(4명)을 동시에 진행해 방끼리 타이머·투표·점수가 섞이지 않는지
 *       바보 1R: 라이어만 다른 단어를 CITIZEN으로 받음 → 라이어 지목 → 정답 → 라이어 승리, 받은 단어 공개
 *       바보 2R: 아무도 투표 안 함 → 동점 안내 → 라이어 승리
 *       스파이 1R: 스파이 지목 → 스파이 공개 → 라이어 공개(GUESS_START) → 정답 → 스파이 적발 (시민 +1, 라이어 +1, 스파이 0)
 *       스파이 2R: 아무도 투표 안 함 → 전원 재투표 → 또 무투표 → 무효 (전원 0)
 *       스파이 3R: 라이어 2표·시민 2표 동점 → 동점자만 재투표(후보 아닌 사람 투표 거부) → 시민 지목 → 라이어 +2, 스파이 +1
 *   [3] 스파이 모드 퇴장: 5명 중 스파이가 나가면 계속, 그다음 1명 더 나가 3명이 되면 게임 종료
 *
 * 실행: 다른 서버를 끈 상태에서  java -cp out test.ModeFlowTest   (약 1분 30초)
 * 주의: accounts.txt에 테스트 계정(mf로 시작)이 추가된다.
 */
public class ModeFlowTest {

    private static int pass = 0, fail = 0;
    private static final long WAIT = 12000;   // 단계 하나를 기다리는 최대 시간 (Game 제한 시간 5초 + 여유)

    public static void main(String[] args) throws Exception {
        Game.setTestMode(true);   // 단계 시간을 짧게 (실제 시간이면 테스트가 10분 넘게 걸림)
        Server server = new Server();
        Thread st = new Thread(server::start, "test-server");
        st.setDaemon(true);
        st.start();
        Thread.sleep(500);
        try {
            startRules();
            concurrentGames();
            spyLeave();
        } finally {
            server.stop();
        }
        System.out.println("\n결과: 통과 " + pass + " / 실패 " + fail);
        System.exit(fail == 0 ? 0 : 1);
    }

    // ===================== [1] 방 만들기·시작 조건 =====================
    private static void startRules() throws Exception {
        System.out.println("\n[1] 스파이 모드 방 만들기·시작 조건");
        C a = C.login("mfr1"), b = C.login("mfr2"), c = C.login("mfr3");
        a.send("/ROOM_CREATE|스파이3|3|1|10|SPY|");
        check("1-1. 최대 3명 스파이 방은 거부", a.expectContains(Protocol.ERROR, "4명 이상", 3000));
        String roomId = create(a, "스파이방", 4, 1, "SPY");
        join(b, roomId);
        join(c, roomId);
        a.drain();
        a.send("/GAME_START");
        check("1-2. 스파이 방 3명이면 시작 거부", a.expectContains(Protocol.ERROR, "4명 이상", 3000));
        a.close();
        b.close();
        c.close();
        Thread.sleep(300);
    }

    // ===================== [2] 바보 방과 스파이 방 동시 진행 =====================
    private static void concurrentGames() throws Exception {
        System.out.println("\n[2] 바보 방(3명)과 스파이 방(4명) 동시 진행");
        Thread fool = new Thread(() -> run(ModeFlowTest::foolGame), "fool");
        Thread spy = new Thread(() -> run(ModeFlowTest::spyGame), "spy");
        fool.start();
        spy.start();
        fool.join();
        spy.join();
    }

    private static void foolGame() throws Exception {
        List<C> ps = List.of(C.login("mff1"), C.login("mff2"), C.login("mff3"));
        String roomId = create(ps.get(0), "바보방", 3, 2, "FOOL");
        join(ps.get(1), roomId);
        join(ps.get(2), roomId);
        ps.get(0).send("/GAME_START");

        // ----- 1라운드 -----
        Map<C, String> roles = cardsAndRoles(ps);
        int citizenRole = 0;
        Map<String, Integer> wordCount = new HashMap<>();
        for (String r : roles.values()) {
            String[] v = Protocol.split(r, 3);
            if (v[1].equals(Protocol.CITIZEN)) {
                citizenRole++;
            }
            wordCount.merge(v[2], 1, Integer::sum);
        }
        check("바보 1-1. 3명 모두 CITIZEN으로 받음 (라이어도 시민처럼)", citizenRole == 3);
        C liar = null;
        String word = null, liarWord = null;
        for (Map.Entry<C, String> e : roles.entrySet()) {
            String w = Protocol.split(e.getValue(), 3)[2];
            if (wordCount.get(w) == 1) {
                liar = e.getKey();
                liarWord = w;
            } else {
                word = w;
            }
        }
        check("바보 1-2. 한 명(라이어)만 다른 단어를 받음", liar != null && word != null && wordCount.size() == 2);
        if (liar == null) {
            return;
        }
        turnsAndFreeChat(ps);
        for (C p : ps) {
            p.expect(Protocol.VOTE_START, WAIT);
            p.send("/VOTE|" + (p == liar ? other(ps, liar).nick : liar.nick));
        }
        C a = ps.get(0);
        check("바보 1-3. 라이어 지목 → 정체 LIAR 공개", a.expectContains(Protocol.REVEAL, "|" + liar.nick + "|", WAIT)
                && lastLine(a, Protocol.REVEAL).endsWith("|LIAR"));
        liar.expect(Protocol.GUESS_START, WAIT);
        liar.send("/GUESS|" + word);
        String rr = a.expect(Protocol.ROUND_RESULT, WAIT);
        String[] v = rr == null ? new String[0] : Protocol.split(rr, 8);
        check("바보 1-4. 시민 단어를 맞혀 라이어 승리", v.length == 8 && v[1].equals(Protocol.LIAR) && v[2].equals(liar.nick));
        check("바보 1-5. 결과 끝 칸에 라이어가 받은 단어(" + liarWord + "), 스파이 칸은 빈 값",
                v.length == 8 && v[5].equals(liarWord) && v[6].isEmpty());
        check("바보 1-6. 라이어는 결과 전까지 시민 단어를 못 받음", !receivedBefore(liar, "|" + word, Protocol.ROUND_RESULT));
        check("바보 1-7. 시스템 메시지로도 받은 단어 공개", a.logContains("받은 단어는 " + liarWord, 3000));

        // ----- 2라운드: 무투표 -----
        cardsAndRoles(ps);
        turnsAndFreeChat(ps);
        a.expect(Protocol.VOTE_START, WAIT);
        check("바보 2-1. 무투표 → 정체 공개 NONE", a.expectContains(Protocol.REVEAL, "/REVEAL|NONE|", WAIT));
        check("바보 2-2. 동점 안내 메시지", a.expectContains(Protocol.SYSTEM, "동점이라 라이어를 찾지 못했습니다 (라이어 승리)", WAIT));
        check("바보 2-3. 라이어 승리", a.expectContains(Protocol.ROUND_RESULT, "/ROUND_RESULT|LIAR|", WAIT));
        check("바보 2-4. 게임 종료", a.expect(Protocol.GAME_OVER, WAIT) != null);
        for (C p : ps) {
            p.close();
        }
    }

    private static void spyGame() throws Exception {
        List<C> ps = List.of(C.login("mfs1"), C.login("mfs2"), C.login("mfs3"), C.login("mfs4"));
        C a = ps.get(0);
        String roomId = create(a, "스파이게임", 4, 3, "SPY");
        for (int i = 1; i < 4; i++) {
            join(ps.get(i), roomId);
        }
        a.send("/GAME_START");

        // ----- 1라운드: 스파이 지목 -----
        Roles r = spyRoles(ps, "스파이 1");
        if (r == null) {
            return;
        }
        turnsAndFreeChat(ps);
        for (C p : ps) {
            p.expect(Protocol.VOTE_START, WAIT);
            p.send("/VOTE|" + (p == r.spy ? r.liar.nick : r.spy.nick));
        }
        check("스파이 1-4. 스파이 지목 → 정체 SPY 공개", a.expectContains(Protocol.REVEAL, "|" + r.spy.nick + "|", WAIT)
                && lastLine(a, Protocol.REVEAL).endsWith("|SPY"));
        check("스파이 1-5. 이어서 라이어 공개 + 정답 기회", a.expectContains(Protocol.GUESS_START, "|" + r.liar.nick + "|", WAIT));
        r.liar.send("/GUESS|" + r.word);
        String rr = a.expect(Protocol.ROUND_RESULT, WAIT);
        String[] v = rr == null ? new String[0] : Protocol.split(rr, 8);
        boolean scoreOk = v.length == 8;
        for (C p : ps) {
            int expect = (p == r.liar) ? 1 : (p == r.spy) ? 0 : 1;
            scoreOk &= v.length == 8 && v[4].contains(p.nick + ":+" + expect);
        }
        check("스파이 1-6. 승리팀 SPY(스파이 적발), 끝 칸에 스파이 공개", v.length == 8 && v[1].equals(Protocol.SPY) && v[6].equals(r.spy.nick));
        check("스파이 1-7. 점수: 시민 각 +1, 라이어(정답) +1, 스파이 0", scoreOk);

        // ----- 2라운드: 무투표 → 재투표도 무투표 → 무효 -----
        r = spyRoles(ps, "스파이 2");
        if (r == null) {
            return;
        }
        turnsAndFreeChat(ps);
        a.expect(Protocol.VOTE_START, WAIT);
        check("스파이 2-1. 무투표 → 동점 재투표 안내", a.expectContains(Protocol.SYSTEM, "동점이라 자유 채팅 후", WAIT));
        check("스파이 2-2. 추가 자유 채팅", a.expect(Protocol.FREE_CHAT, WAIT) != null);
        String vs = a.expect(Protocol.VOTE_START, WAIT);
        check("스파이 2-3. 재투표 후보 = 0표 동점인 전원", vs != null && Protocol.split(vs, 4).length == 4
                && Protocol.split(vs, 4)[3].split(",").length == 4);
        check("스파이 2-4. 재투표도 무투표 → 무효 안내", a.expectContains(Protocol.SYSTEM, "재투표도 동점이라", WAIT));
        rr = a.expect(Protocol.ROUND_RESULT, WAIT);
        check("스파이 2-5. 승리팀 VOID, 전원 +0", rr != null && rr.startsWith("/ROUND_RESULT|VOID|")
                && !rr.contains(":+1") && !rr.contains(":+2"));

        // ----- 3라운드: 라이어·시민 2:2 동점 → 동점자 재투표 → 시민 지목 -----
        r = spyRoles(ps, "스파이 3");
        if (r == null) {
            return;
        }
        C citizen = null;
        for (C p : ps) {
            if (p != r.liar && p != r.spy) {
                citizen = p;   // 동점 상대가 될 시민
                break;
            }
        }
        C others = null;
        for (C p : ps) {
            if (p != r.liar && p != r.spy && p != citizen) {
                others = p;
            }
        }
        turnsAndFreeChat(ps);
        // 라이어 2표(시민·나머지 시민), 시민 2표(라이어·스파이)
        Map<C, C> first = new HashMap<>();
        first.put(citizen, r.liar);
        first.put(others, r.liar);
        first.put(r.liar, citizen);
        first.put(r.spy, citizen);
        for (C p : ps) {
            p.expect(Protocol.VOTE_START, WAIT);
            p.send("/VOTE|" + first.get(p).nick);
        }
        check("스파이 3-1. 2:2 동점 → 재투표 안내", a.expectContains(Protocol.SYSTEM, "동점이라 자유 채팅 후", WAIT));
        a.expect(Protocol.FREE_CHAT, WAIT);
        for (C p : ps) {
            p.expect(Protocol.VOTE_START, WAIT);
        }
        String revote = lastLine(a, Protocol.VOTE_START);
        String cand = revote == null ? "" : Protocol.split(revote, 4)[3];
        check("스파이 3-2. 재투표 후보는 동점자 2명뿐", cand.split(",").length == 2
                && cand.contains(r.liar.nick) && cand.contains(citizen.nick));
        others.drain();
        others.send("/VOTE|" + r.spy.nick);
        check("스파이 3-3. 후보가 아닌 사람에게 투표하면 거부", others.expectContains(Protocol.ERROR, "재투표 후보가 아닙니다", 3000));
        for (C p : ps) {
            p.send("/VOTE|" + (p == citizen ? r.liar.nick : citizen.nick));
        }
        check("스파이 3-4. 시민 지목 → 정체 CITIZEN", a.expectContains(Protocol.REVEAL, "|" + citizen.nick + "|", WAIT)
                && lastLine(a, Protocol.REVEAL).endsWith("|CITIZEN"));
        rr = a.expect(Protocol.ROUND_RESULT, WAIT);
        v = rr == null ? new String[0] : Protocol.split(rr, 8);
        check("스파이 3-5. 라이어 승리: 라이어 +2, 스파이 +1, 시민 0", v.length == 8 && v[1].equals(Protocol.LIAR)
                && v[4].contains(r.liar.nick + ":+2") && v[4].contains(r.spy.nick + ":+1")
                && v[4].contains(citizen.nick + ":+0") && v[4].contains(others.nick + ":+0"));
        check("스파이 3-6. 게임 종료", a.expect(Protocol.GAME_OVER, WAIT) != null);
        for (C p : ps) {
            p.close();
        }
    }

    // ===================== [3] 스파이 모드 퇴장 =====================
    private static void spyLeave() throws Exception {
        System.out.println("\n[3] 스파이 모드 퇴장 (5명)");
        List<C> ps = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            ps.add(C.login("mfl" + i));
        }
        C a = ps.get(0);
        String roomId = create(a, "퇴장테스트", 5, 2, "SPY");
        for (int i = 1; i < 5; i++) {
            join(ps.get(i), roomId);
        }
        a.send("/GAME_START");
        Roles r = spyRoles(ps, "퇴장");
        if (r == null) {
            return;
        }
        // 방장(a)이 스파이면 결과를 볼 사람이 없어지므로, 남아서 지켜볼 사람은 라이어·스파이가 아닌 사람
        C watcher = null;
        for (C p : ps) {
            if (p != r.liar && p != r.spy) {
                watcher = p;
                break;
            }
        }
        watcher.drain();
        r.spy.close();
        Thread.sleep(500);
        check("퇴장 1. 스파이가 나가도 4명이면 게임 계속 (다음 발언 차례가 옴)", watcher.expect(Protocol.TURN, WAIT) != null
                && !watcher.logContains("게임을 종료합니다", 500));
        C leaver = null;
        for (C p : ps) {
            if (p != r.liar && p != r.spy && p != watcher) {
                leaver = p;
                break;
            }
        }
        leaver.close();
        check("퇴장 2. 1명 더 나가 3명이 되면 '4명 미만' 안내", watcher.expectContains(Protocol.SYSTEM, "4명 미만이라 게임을 종료", WAIT));
        check("퇴장 3. 게임 종료", watcher.expect(Protocol.GAME_OVER, WAIT) != null);
        for (C p : ps) {
            p.close();
        }
    }

    // ===================== 공통 단계 =====================

    static class Roles {
        C liar, spy;
        String word, category;
    }

    // 스파이 모드 역할 받기 + 검사
    private static Roles spyRoles(List<C> ps, String label) throws InterruptedException {
        Map<C, String> roles = cardsAndRoles(ps);
        Roles r = new Roles();
        int liars = 0, spies = 0;
        List<String> citizenWords = new ArrayList<>();
        for (Map.Entry<C, String> e : roles.entrySet()) {
            String[] v = Protocol.split(e.getValue(), 3);
            if (v[1].equals(Protocol.LIAR)) {
                r.liar = e.getKey();
                r.category = v[2];
                liars++;
            } else if (v[1].equals(Protocol.SPY)) {
                r.spy = e.getKey();
                r.word = v[2];
                spies++;
            } else {
                citizenWords.add(v[2]);
            }
        }
        boolean sameWord = r.word != null;
        for (String w : citizenWords) {
            sameWord &= w.equals(r.word);
        }
        check(label + "-1. 라이어 1명, 스파이 1명", liars == 1 && spies == 1 && roles.size() == ps.size());
        check(label + "-2. 스파이는 시민과 같은 제시어를 받음", sameWord);
        check(label + "-3. 라이어는 카테고리만 받음", r.category != null && !r.category.equals(r.word));
        return (r.liar == null || r.spy == null) ? null : r;
    }

    // 카드 선택(각자 다른 카드) 후 각자 받은 /ROLE
    private static Map<C, String> cardsAndRoles(List<C> ps) throws InterruptedException {
        for (int i = 0; i < ps.size(); i++) {
            C p = ps.get(i);
            p.expect(Protocol.CARD_START, WAIT + 8000);
            p.send("/CARD_PICK|" + (i + 1));
        }
        Map<C, String> roles = new HashMap<>();
        for (C p : ps) {
            String role = p.expect(Protocol.ROLE, WAIT);
            if (role != null) {
                roles.put(p, role);
                p.watchFrom = p.log.size();
            }
        }
        return roles;
    }

    // 차례마다 바로 발언하고 자유 채팅이 시작될 때까지
    private static void turnsAndFreeChat(List<C> ps) throws InterruptedException {
        C a = ps.get(0);
        for (int t = 0; t < ps.size(); t++) {
            String turn = a.expect(Protocol.TURN, WAIT);
            if (turn == null) {
                break;
            }
            String who = Protocol.split(turn, 3)[1];
            for (C p : ps) {
                if (p.nick.equals(who)) {
                    p.send("/SPEAK|설명");
                }
            }
        }
        a.expect(Protocol.FREE_CHAT, WAIT);
    }

    // ===================== 도구 =====================

    private static String create(C host, String title, int max, int rounds, String mode) throws InterruptedException {
        host.send("/ROOM_CREATE|" + title + "|" + max + "|" + rounds + "|10|" + mode + "|");
        String ok = host.expect(Protocol.ROOM_JOIN_OK, 3000);
        return ok == null ? "0" : Protocol.split(ok, 2)[1];
    }

    private static void join(C c, String roomId) throws InterruptedException {
        c.send("/ROOM_JOIN|" + roomId + "|");
        c.expect(Protocol.ROOM_JOIN_OK, 3000);
    }

    private static C other(List<C> ps, C not) {
        for (C p : ps) {
            if (p != not) {
                return p;
            }
        }
        return null;
    }

    // 지금까지 받은 이 명령의 마지막 줄
    private static String lastLine(C c, String cmd) {
        synchronized (c.log) {
            for (int i = c.log.size() - 1; i >= 0; i--) {
                if (Protocol.command(c.log.get(i)).equals(cmd)) {
                    return c.log.get(i);
                }
            }
        }
        return "";
    }

    // 역할을 받은 뒤부터 until 명령이 오기 전까지 part가 섞인 메시지를 받았는지
    private static boolean receivedBefore(C c, String part, String until) {
        synchronized (c.log) {
            for (int i = c.watchFrom; i < c.log.size(); i++) {
                String line = c.log.get(i);
                if (Protocol.command(line).equals(until)) {
                    return false;
                }
                if (line.contains(part) && !Protocol.command(line).equals(Protocol.GUESS)) {
                    return true;
                }
            }
        }
        return false;
    }

    interface Body {
        void run() throws Exception;
    }

    private static void run(Body body) {
        try {
            body.run();
        } catch (Exception e) {
            check("예외 없이 진행: " + e, false);
        }
    }

    private static synchronized void check(String name, boolean ok) {
        if (ok) {
            pass++;
            System.out.println("[통과] " + name);
        } else {
            fail++;
            System.out.println("[실패] " + name);
        }
    }
}
