package test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import common.Protocol;
import server.Game;
import server.Server;

/*
 * 게임 한 판 통합 테스트 (3주차, 최예린)
 *
 * 실제 서버를 띄우고 3명이 2라운드 게임을 끝까지 진행한다. 로비에 있는 4번째 사람으로 방 목록 자동 갱신도 확인한다.
 *   1라운드: 모두 라이어에게 투표 → 라이어가 띄어쓰기를 다르게 해서 정답을 맞힘 → 라이어 승리 (+2)
 *   2라운드: 모두 라이어에게 투표 → 라이어가 틀린 답 → 시민 승리 (시민 각 +1)
 * 확인하는 것
 *   - 예린: 게임 시작/종료 시 방 상태, 로비 자동 갱신, 제시어·라이어 배정, 투표 집계, 정답 판정, 점수
 *   - 역할 비밀 유지: 라이어는 결과가 나오기 전까지 제시어를 어떤 메시지로도 받지 않는다
 *
 * 실행: 다른 서버를 끈 상태에서  java -cp out test.GameFlowTest   (약 40초 걸림)
 * 주의: accounts.txt에 테스트 계정(gf1~gf4, 비밀번호 test1234)이 추가된다.
 */
public class GameFlowTest {

    private static final String PW = "test1234";
    private static int pass = 0, fail = 0;

    public static void main(String[] args) throws Exception {
        Game.setTestMode(true);   // 단계 시간을 짧게 (실제 시간이면 테스트가 10분 넘게 걸림)
        Server server = new Server();
        Thread st = new Thread(server::start, "test-server");
        st.setDaemon(true);
        st.start();
        Thread.sleep(500);
        try {
            run();
        } finally {
            server.stop();
        }
        System.out.println("\n결과: 통과 " + pass + " / 실패 " + fail);
        System.exit(fail == 0 ? 0 : 1);
    }

    private static void run() throws Exception {
        C a = C.login("gf1"), b = C.login("gf2"), c = C.login("gf3");
        C lobby = C.login("gf4");   // 로비에만 있는 사람. /ROOM_LIST를 직접 요청하지 않는다
        List<C> players = List.of(a, b, c);

        System.out.println("\n[1] 로비 방 목록 자동 갱신");
        lobby.drain();
        a.send("/ROOM_CREATE|게임테스트|4|2|10|NORMAL|");
        String ok = a.expect(Protocol.ROOM_JOIN_OK, 3000);
        String roomId = ok == null ? "0" : Protocol.split(ok, 2)[1];
        check("1-1. 방을 만들면 로비에 저절로 새 목록이 옴", lobby.expectContains(Protocol.ROOM_LIST, roomId + ",게임테스트,1/4,WAIT", 3000));
        b.send("/ROOM_JOIN|" + roomId + "|");
        c.send("/ROOM_JOIN|" + roomId + "|");
        check("1-2. 누가 들어오면 로비 인원이 저절로 바뀜 (3/4)", lobby.expectContains(Protocol.ROOM_LIST, ",게임테스트,3/4,WAIT", 3000));

        System.out.println("\n[2] 게임 시작 → 방 상태 게임 중");
        a.send("/GAME_START");
        check("2-1. 카운트다운 시작", a.expectEquals("/COUNTDOWN|5", 3000));
        check("2-2. 1라운드 시작", a.expectContains(Protocol.ROUND, "/ROUND|1|2|", 8000));
        check("2-3. 로비에 저절로 '게임 중(PLAY)'으로 바뀜", lobby.expectContains(Protocol.ROOM_LIST, ",게임테스트,3/4,PLAY", 3000));
        lobby.send("/ROOM_JOIN|" + roomId + "|");
        check("2-4. 게임 중인 방은 입장 거부", lobby.expectEquals("/ROOM_JOIN_FAIL|게임 중인 방입니다", 3000));
        a.send("/GAME_START");
        // 응답을 큐에서 꺼내면 그 사이 온 카드 선택 메시지까지 버려지므로, 받은 기록(log)에서만 찾는다
        check("2-5. 게임 중에 시작 버튼을 또 누르면 거부", a.logContains("/ERROR|", 3000));

        Map<C, Integer> expected = new HashMap<>();
        for (C p : players) {
            expected.put(p, 0);
        }
        for (int round = 1; round <= 2; round++) {
            boolean liarGuessesRight = (round == 1);
            System.out.println("\n[" + (round + 2) + "] " + round + "라운드" + (liarGuessesRight ? " (라이어가 정답)" : " (라이어가 오답)"));
            int s = round + 2;

            // ----- 카드 선택: 각자 다른 카드 -----
            for (int i = 0; i < players.size(); i++) {
                C p = players.get(i);
                p.expect(Protocol.CARD_START, 6000);
                p.send("/CARD_PICK|" + (i + 1));
            }
            // ----- 역할 받기 -----
            C liar = null;
            String word = null, category = null;
            int liarCount = 0, roleCount = 0;
            for (C p : players) {
                String role = p.expect(Protocol.ROLE, 4000);
                if (role == null) {
                    continue;
                }
                roleCount++;
                String[] v = Protocol.split(role, 3);
                p.roleLine = role;
                if (v[1].equals(Protocol.LIAR)) {
                    liar = p;
                    liarCount++;
                    category = v[2];
                } else {
                    word = v[2];
                }
            }
            check(s + "-1. 3명 모두 자기 역할을 하나씩 받음", roleCount == 3);
            check(s + "-2. 라이어는 정확히 1명", liarCount == 1);
            boolean sameWord = true;
            for (C p : players) {
                if (p != liar && !p.roleLine.equals("/ROLE|CITIZEN|" + word)) {
                    sameWord = false;
                }
            }
            check(s + "-3. 시민 2명은 같은 제시어(" + word + ")를 받음", sameWord && word != null);
            check(s + "-4. 라이어는 카테고리(" + category + ")만 받음", liar != null && category != null && !category.equals(word));
            if (liar == null || word == null) {
                return;
            }
            liar.watchFrom = liar.log.size();   // 이 시점부터 라이어가 받는 메시지에 제시어가 섞이는지 감시

            // ----- 차례대로 발언 -----
            for (int t = 0; t < 3; t++) {
                String turn = a.expect(Protocol.TURN, 6000);
                if (turn == null) {
                    break;
                }
                String who = Protocol.split(turn, 3)[1];
                for (C p : players) {
                    if (p.nick.equals(who)) {
                        p.send("/SPEAK|" + who + "의 설명입니다");
                    }
                }
            }
            // ----- 투표: 라이어는 다른 사람에게, 시민은 라이어에게 -----
            for (C p : players) {
                p.expect(Protocol.VOTE_START, 12000);
            }
            C other = (liar == a) ? b : a;
            for (C p : players) {
                p.send("/VOTE|" + (p == liar ? other.nick : liar.nick));
            }
            check(s + "-5. 라이어가 2표로 지목되고 정체가 공개됨",
                    a.expectEquals("/REVEAL|" + liar.nick + "|2|LIAR", 8000));

            // ----- 라이어 정답 -----
            check(s + "-6. 라이어에게 정답 기회", a.expectContains(Protocol.GUESS_START, "|" + liar.nick + "|", 6000));
            String guess = liarGuessesRight ? spaced(word) : "완전히틀린답";
            liar.send("/GUESS|" + guess);

            String result = a.expect(Protocol.ROUND_RESULT, 6000);
            boolean leaked = false;
            int end = liar.log.size();
            for (int i = liar.watchFrom; i < end; i++) {
                String line = liar.log.get(i);
                if (!line.startsWith(Protocol.ROUND_RESULT) && line.contains(word)) {
                    leaked = true;
                    System.out.println("    누설된 메시지: " + line);
                }
            }
            check(s + "-7. 결과 전까지 라이어는 어떤 메시지로도 제시어를 받지 않음", !leaked);

            if (liarGuessesRight) {
                check(s + "-8. 띄어쓰기를 다르게 쓴 정답(\"" + guess + "\")도 정답 → 라이어 승리",
                        result != null && result.startsWith("/ROUND_RESULT|LIAR|" + liar.nick + "|" + word + "|"));
                check(s + "-9. 라이어 +2, 시민 +0", result != null && result.contains(liar.nick + ":+2")
                        && result.contains(other.nick + ":+0"));
                expected.put(liar, expected.get(liar) + 2);
            } else {
                check(s + "-8. 틀린 답 → 시민 승리",
                        result != null && result.startsWith("/ROUND_RESULT|CITIZEN|" + liar.nick + "|" + word + "|"));
                check(s + "-9. 시민 +1, 라이어 +0", result != null && result.contains(liar.nick + ":+0")
                        && result.contains(other.nick + ":+1"));
                for (C p : players) {
                    if (p != liar) {
                        expected.put(p, expected.get(p) + 1);
                    }
                }
            }
            check(s + "-10. 결과 마지막 칸에 라이어가 적은 답", result != null && result.endsWith("|" + guess));
            for (C p : players) {
                p.expect(Protocol.ROUND_RESULT, 1000);   // 각자 큐에서 결과까지 넘기기
            }
        }

        System.out.println("\n[5] 게임 종료");
        String over = a.expect(Protocol.GAME_OVER, 8000);
        List<String> want = new ArrayList<>();
        for (C p : players) {
            want.add(p.nick + ":" + expected.get(p));
        }
        boolean allScores = over != null;
        for (String w : want) {
            allScores &= over != null && over.contains(w);
        }
        check("5-1. 최종 점수가 라운드 결과의 합과 같음 " + want, allScores);
        check("5-2. 최종 순위가 점수 높은 순", over != null && sortedDesc(Protocol.split(over, 2)[1]));
        check("5-3. 끝나면 로비에 저절로 '대기 중(WAIT)'으로 돌아옴", lobby.expectContains(Protocol.ROOM_LIST, ",게임테스트,3/4,WAIT", 4000));
        lobby.send("/ROOM_JOIN|" + roomId + "|");
        check("5-4. 게임이 끝난 방에는 다시 입장 가능", lobby.expectEquals("/ROOM_JOIN_OK|" + roomId, 3000));

        for (C p : List.of(a, b, c, lobby)) {
            p.close();
        }
    }

    // "사과" → "사 과" 처럼 글자 사이에 띄어쓰기를 넣는다 (정답 판정이 띄어쓰기를 무시하는지 확인용)
    private static String spaced(String w) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < w.length(); i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(w.charAt(i));
        }
        return sb.toString();
    }

    private static boolean sortedDesc(String scores) {
        int prev = Integer.MAX_VALUE;
        for (String part : scores.split(",")) {
            int v = Integer.parseInt(part.substring(part.lastIndexOf(':') + 1));
            if (v > prev) {
                return false;
            }
            prev = v;
        }
        return true;
    }

    private static void check(String name, boolean ok) {
        if (ok) {
            pass++;
            System.out.println("[통과] " + name);
        } else {
            fail++;
            System.out.println("[실패] " + name);
        }
    }

    // ===================== 테스트용 클라이언트 =====================
    // 받은 줄을 큐(기다리며 꺼내기용)와 로그(누설 검사용) 두 곳에 모두 남긴다
    static class C {
        final String nick;
        final Socket socket;
        final PrintWriter out;
        final LinkedBlockingQueue<String> inbox = new LinkedBlockingQueue<>();
        final List<String> log = Collections.synchronizedList(new ArrayList<>());
        String roleLine;
        int watchFrom;

        C(String nick) throws IOException {
            this.nick = nick;
            socket = new Socket("localhost", Protocol.PORT);
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), Protocol.ENCODING), true);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), Protocol.ENCODING));
            Thread t = new Thread(() -> {
                try {
                    String line;
                    while ((line = in.readLine()) != null) {
                        log.add(line);
                        inbox.add(line);
                    }
                } catch (IOException ignored) {
                }
            });
            t.setDaemon(true);
            t.start();
        }

        static C login(String nick) throws Exception {
            C c = new C(nick);
            c.send("/REGISTER|" + nick + "|" + PW);
            c.expectAny(3000, Protocol.REGISTER_OK, Protocol.REGISTER_FAIL);
            c.send("/LOGIN|" + nick + "|" + PW);
            if (c.expect(Protocol.LOGIN_OK, 3000) == null) {
                throw new IllegalStateException(nick + " 로그인 실패");
            }
            return c;
        }

        void send(String msg) {
            out.println(msg);
        }

        String expect(String cmd, long ms) throws InterruptedException {
            return expectAny(ms, cmd);
        }

        String expectAny(long ms, String... cmds) throws InterruptedException {
            long end = System.currentTimeMillis() + ms;
            while (true) {
                long left = end - System.currentTimeMillis();
                if (left <= 0) {
                    return null;
                }
                String line = inbox.poll(left, TimeUnit.MILLISECONDS);
                if (line == null) {
                    return null;
                }
                for (String cmd : cmds) {
                    if (Protocol.command(line).equals(cmd)) {
                        return line;
                    }
                }
            }
        }

        boolean expectEquals(String whole, long ms) throws InterruptedException {
            long end = System.currentTimeMillis() + ms;
            String cmd = Protocol.command(whole);
            while (System.currentTimeMillis() < end) {
                String line = expect(cmd, end - System.currentTimeMillis());
                if (line == null) {
                    return false;
                }
                if (line.equals(whole)) {
                    return true;
                }
            }
            return false;
        }

        boolean expectContains(String cmd, String part, long ms) throws InterruptedException {
            long end = System.currentTimeMillis() + ms;
            while (System.currentTimeMillis() < end) {
                String line = expect(cmd, end - System.currentTimeMillis());
                if (line == null) {
                    return false;
                }
                if (line.contains(part)) {
                    return true;
                }
            }
            return false;
        }

        // 큐는 건드리지 않고, 지금까지 받은 기록에 이 내용이 생길 때까지 기다린다
        boolean logContains(String part, long ms) throws InterruptedException {
            long end = System.currentTimeMillis() + ms;
            while (System.currentTimeMillis() < end) {
                synchronized (log) {
                    for (String line : log) {
                        if (line.contains(part)) {
                            return true;
                        }
                    }
                }
                Thread.sleep(50);
            }
            return false;
        }

        void drain() throws InterruptedException {
            Thread.sleep(300);
            inbox.clear();
        }

        void close() {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }
}
