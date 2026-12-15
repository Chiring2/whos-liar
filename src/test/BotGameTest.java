package test;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import common.Protocol;
import server.Game;
import server.Room;
import server.Server;
import test.GameFlowTest.C;

/*
 * AI 봇 통합 테스트 (6주차, 조현규)
 *
 * 실제 서버를 띄우고 사람 클라이언트가 /BOT_ADD로 봇을 넣어 게임을 끝까지 한다.
 * 봇 두뇌는 api_key.txt가 없으면 예린의 대체 두뇌(SimpleBrain)를 쓰므로 키 없이도 돌아간다.
 *
 * 확인하는 것
 *   [1] 봇 추가·빼기: 방장만, 빈 자리까지만, 이름 봇탐정N, 사진 번호, 봇 아닌 사람은 못 뺌
 *   [2] 보안: 토큰 없는 /BOT_LOGIN 거절, 사람은 봇탐정으로 시작하는 닉네임 가입 불가
 *   [3] 사람 1명 + 봇 2명으로 2라운드 게임: 봇이 카드·설명·자유 토론·투표를 스스로 함
 *   [4] 게임 후: 봇은 전적이 안 남고, 대기실로 스스로 돌아와 다음 게임을 막지 않음
 *   [5] 방장이 나가면 방장은 사람에게만 넘어감
 *   [6] 사람 1명 + 봇 7명 (최대 8명, 스파이 모드) 한 판
 *   [7] 사람이 다 나가면 봇도 정리되고 방이 사라짐
 *
 * 실행: 다른 서버를 끈 상태에서  java -cp out test.BotGameTest   (약 2~3분)
 * 테스트용 계정 파일(bt_accounts.txt, bt_friends.txt)은 끝나면 지운다.
 */
public class BotGameTest {

    private static int pass = 0, fail = 0;
    private static Server server;

    public static void main(String[] args) throws Exception {
        Game.setTestMode(true);
        new File("bt_accounts.txt").delete();
        new File("bt_friends.txt").delete();
        server = new Server("bt_accounts.txt", "bt_friends.txt");
        Thread st = new Thread(server::start, "test-server");
        st.setDaemon(true);
        st.start();
        Thread.sleep(500);
        try {
            run();
        } finally {
            server.stop();
            new File("bt_accounts.txt").delete();
            new File("bt_friends.txt").delete();
        }
        System.out.println("\n결과: 통과 " + pass + " / 실패 " + fail);
        System.exit(fail == 0 ? 0 : 1);
    }

    private static void run() throws Exception {
        C h = C.login("bt1");    // 방장
        C o = C.login("bt2");    // 다른 사람

        System.out.println("\n[1] 봇 추가·빼기");
        h.send("/ROOM_CREATE|봇테스트|4|2|10|NORMAL|");
        String ok = h.expect(Protocol.ROOM_JOIN_OK, 3000);
        String roomId = ok == null ? "0" : Protocol.split(ok, 2)[1];
        o.send("/ROOM_JOIN|" + roomId + "|");
        o.expect(Protocol.ROOM_JOIN_OK, 3000);
        o.send("/BOT_ADD");
        check("1-1. 방장이 아니면 봇을 넣을 수 없음", o.expectContains(Protocol.ERROR, "방장만", 3000));
        o.send("/ROOM_LEAVE");
        o.expect(Protocol.ROOM_LEFT, 3000);
        h.drain();

        h.send("/BOT_ADD");
        check("1-2. 방장이 넣으면 봇탐정1이 들어옴", h.expectContains(Protocol.PLAYERS, "bt1,봇탐정1", 5000));
        String avatars = h.expect(Protocol.PLAYER_AVATARS, 3000);
        check("1-3. 봇도 사진 번호가 있고 방장 사진(1번)과 겹치지 않음",
                avatars != null && avatars.matches("/PLAYER_AVATARS\\|bt1:1,봇탐정1:[2-8]"));
        check("1-4. 봇 입장 알림", h.logContains("/SYSTEM|봇탐정1(AI)님이 입장했습니다.", 3000));
        h.send("/BOT_ADD");
        check("1-5. 두 번째 봇은 봇탐정2", h.expectContains(Protocol.PLAYERS, "bt1,봇탐정1,봇탐정2", 5000));
        h.send("/BOT_ADD");
        check("1-6. 세 번째 봇으로 방이 꽉 참 (4/4)", h.expectContains(Protocol.PLAYERS, "bt1,봇탐정1,봇탐정2,봇탐정3", 5000));
        h.send("/BOT_ADD");
        check("1-7. 꽉 찬 방에는 더 못 넣음", h.expectContains(Protocol.ERROR, "빈 자리", 3000));
        h.send("/BOT_REMOVE|봇탐정3");
        check("1-8. 봇 빼기", h.expectEquals("/PLAYERS|bt1,봇탐정1,봇탐정2", 5000));
        check("1-9. 뺀 봇은 접속 목록에서도 사라짐", waitUntil(() -> !server.isOnline("봇탐정3"), 3000));
        h.send("/BOT_REMOVE|bt1");
        check("1-10. 봇이 아닌 사람은 뺄 수 없음", h.expectContains(Protocol.ERROR, "봇이 없습니다", 3000));

        System.out.println("\n[2] 보안");
        C spoof = new C("spoof");
        spoof.send("/BOT_LOGIN|봇탐정9|틀린토큰|" + roomId);
        check("2-1. 토큰이 틀린 봇 로그인은 거절", spoof.expectContains(Protocol.LOGIN_FAIL, "봇 인증", 3000));
        spoof.send("/REGISTER|봇탐정5|test1234");
        check("2-2. 사람은 봇탐정으로 시작하는 닉네임으로 가입 불가", spoof.expectContains(Protocol.REGISTER_FAIL, "사용할 수 없는", 3000));
        spoof.close();

        System.out.println("\n[3] 사람 1명 + 봇 2명, 2라운드");
        h.drain();
        h.send("/GAME_START");
        check("3-1. 사람 1명 + 봇 2명(총 3명)이면 시작 가능", h.expectEquals("/COUNTDOWN|5", 3000));
        h.send("/BOT_ADD");
        check("3-1a. 시작 카운트다운 중에는 봇 추가 불가", h.logContains("/ERROR|시작 카운트다운 중에는 봇을 추가할 수 없습니다", 3000));
        Play p1 = play(h, "봇탐정1", server.findRoom(Integer.parseInt(roomId)).getNicknames(), 90_000);
        check("3-2. 게임이 끝까지 진행됨 (/GAME_OVER)", p1.gameOver);
        check("3-3. 봇이 스스로 카드를 고름 (2라운드 × 2명)", p1.botCards >= 4);
        check("3-4. 봇이 자기 차례에 설명함 (시간 초과 아님)", p1.botSpeeches >= 4);
        check("3-5. 봇이 자유 토론에서 한마디씩 함", p1.botChats >= 4);
        check("3-6. 모든 라운드에서 전원이 투표함 (득표 합 = 3)", p1.allVoted);

        System.out.println("\n[4] 게임 끝난 뒤");
        check("4-1. 사람 전적은 저장됨 (1게임)", waitUntil(() -> {
            int[] rec = server.getAccountManager().getRecord("bt1");
            return rec != null && rec[0] == 1;
        }, 3000));
        check("4-2. 봇은 계정이 없어 전적이 안 남음", server.getAccountManager().getRecord("봇탐정1") == null);
        h.send("/BACK_TO_ROOM");
        Room room = server.findRoom(Integer.parseInt(roomId));
        check("4-3. 봇도 스스로 대기실로 돌아와서 15초 안 기다리고 다음 게임 가능",
                room != null && waitUntil(room::isEveryoneBack, 4000));

        System.out.println("\n[5] 방장은 사람에게만 넘어감");
        o.send("/ROOM_JOIN|" + roomId + "|");
        o.expect(Protocol.ROOM_JOIN_OK, 3000);
        o.drain();
        h.send("/ROOM_LEAVE");
        boolean newHost = o.expectContains(Protocol.ROOM_INFO, "|NORMAL|bt2", 3000);
        if (!newHost) System.out.println("   (bt2 받은 기록: " + o.log.subList(Math.max(0, o.log.size() - 8), o.log.size()) + ")");
        check("5-1. 방장이 나가면 봇보다 늦게 온 사람(bt2)이 방장", newHost);
        o.send("/ROOM_LEAVE");
        check("5-2. 사람이 다 나가면 봇도 나가고 방이 사라짐",
                waitUntil(() -> server.findRoom(Integer.parseInt(roomId)) == null
                        && !server.isOnline("봇탐정1") && !server.isOnline("봇탐정2"), 3000));
        h.close();
        o.close();

        System.out.println("\n[6] 사람 1명 + 봇 7명 (8명 방, 스파이 모드)");
        C big = C.login("bt3");
        big.send("/ROOM_CREATE|봇잔치|8|1|10|SPY|");
        String ok2 = big.expect(Protocol.ROOM_JOIN_OK, 3000);
        String roomId2 = ok2 == null ? "0" : Protocol.split(ok2, 2)[1];
        for (int i = 0; i < 7; i++) {
            big.send("/BOT_ADD");
        }
        check("6-1. 봇 7명이 들어와 8명이 됨", waitUntil(() -> {
            Room r = server.findRoom(Integer.parseInt(roomId2));
            return r != null && r.getPlayerCount() == 8;
        }, 8000));
        big.drain();
        big.send("/BOT_ADD");
        check("6-2. 8명 방에는 봇을 더 못 넣음", big.expectContains(Protocol.ERROR, "빈 자리", 3000));
        Room r2 = server.findRoom(Integer.parseInt(roomId2));
        List<String> names = r2 == null ? List.of() : r2.getNicknames();
        boolean unique = names.stream().distinct().count() == names.size();
        check("6-3. 봇 이름이 서로 다름 " + names, unique && names.size() == 8);
        big.send("/GAME_START");
        Play p2 = play(big, null, names, 150_000);
        check("6-4. 8명 스파이 모드 게임이 끝까지 진행됨", p2.gameOver);
        check("6-5. 봇 7명이 모두 자기 차례에 설명함", p2.botSpeeches >= 7);
        check("6-6. 전원 투표 (득표 합 = 8)", p2.allVoted);

        System.out.println("\n[7] 정리");
        big.send("/ROOM_LEAVE");
        check("7-1. 사람이 나가면 봇 7명이 모두 접속 종료되고 방이 사라짐", waitUntil(() -> {
            if (server.findRoom(Integer.parseInt(roomId2)) != null) {
                return false;
            }
            for (String n : names) {
                if (n.startsWith(Protocol.BOT_PREFIX) && server.isOnline(n)) {
                    return false;
                }
            }
            return true;
        }, 5000));
        big.send("/ROOM_CREATE|다시|4|1|10|NORMAL|");
        big.expect(Protocol.ROOM_JOIN_OK, 3000);
        big.send("/BOT_ADD");
        check("7-2. 정리된 봇 이름은 다시 쓸 수 있음 (봇탐정1)", big.expectContains(Protocol.PLAYERS, "bt3,봇탐정1", 5000));
        big.close();
        check("7-3. 사람이 접속을 끊어도 봇 정리", waitUntil(() -> !server.isOnline("봇탐정1"), 5000));
    }

    // ===================== 사람 한 명이 게임을 진행하며 봇 행동을 센다 =====================

    static class Play {
        boolean gameOver;
        int botCards, botSpeeches, botChats;
        boolean allVoted = true;
    }

    /*
     * 사람(c)은 카드를 바로 고르고, 자기 차례에 설명하고, voteFor(없으면 첫 후보)에게 투표한다.
     * 받은 메시지로 봇이 한 일을 센다.
     */
    private static Play play(C c, String voteFor, List<String> start, long ms) throws Exception {
        Play p = new Play();
        List<String> players = new ArrayList<>(start);
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            String line = c.expectAny(end - System.currentTimeMillis(),
                    Protocol.PLAYERS, Protocol.CARD_START, Protocol.CARD_TAKEN, Protocol.TURN, Protocol.SPEECH,
                    Protocol.CHAT, Protocol.VOTE_START, Protocol.VOTE_RESULT, Protocol.GUESS_START, Protocol.GAME_OVER);
            if (line == null) {
                break;
            }
            String[] v = line.split("\\|", -1);
            switch (Protocol.command(line)) {
                case Protocol.PLAYERS:
                    players.clear();
                    for (String n : v[1].split(",")) {
                        if (!n.isEmpty()) players.add(n);
                    }
                    break;
                case Protocol.CARD_START:
                    c.send("/CARD_PICK|1");
                    break;
                case Protocol.CARD_TAKEN:
                    if (v[2].startsWith(Protocol.BOT_PREFIX)) p.botCards++;
                    break;
                case Protocol.TURN:
                    if (v[1].equals(c.nick)) c.send("/SPEAK|" + c.nick + "의 설명입니다");
                    break;
                case Protocol.SPEECH:
                    if (v[1].startsWith(Protocol.BOT_PREFIX) && !v[2].equals("시간 초과")) p.botSpeeches++;
                    break;
                case Protocol.CHAT:
                    if (v[1].startsWith(Protocol.BOT_PREFIX)) p.botChats++;
                    break;
                case Protocol.VOTE_START: {
                    String target = voteFor;
                    if (target == null || !players.contains(target)) {
                        for (String n : players) {
                            if (!n.equals(c.nick)) { target = n; break; }
                        }
                    }
                    if (v.length > 3 && !v[3].isEmpty() && !v[3].contains(target)) {
                        target = v[3].split(",")[0];   // 재투표면 후보 중에서
                    }
                    c.send("/VOTE|" + target);
                    break;
                }
                case Protocol.VOTE_RESULT: {
                    int sum = 0;
                    for (String item : v[1].split(",")) {
                        int colon = item.lastIndexOf(':');
                        if (colon > 0) sum += Integer.parseInt(item.substring(colon + 1));
                    }
                    if (sum != players.size()) {
                        System.out.println("   (득표 합 " + sum + " / 인원 " + players.size() + ": " + line + ")");
                        p.allVoted = false;
                    }
                    break;
                }
                case Protocol.GUESS_START:
                    if (v[1].equals(c.nick)) c.send("/GUESS|모르겠어요");
                    break;
                case Protocol.GAME_OVER:
                    p.gameOver = true;
                    return p;
                default:
                    break;
            }
        }
        return p;
    }

    // ===================== 도우미 =====================

    private interface Cond {
        boolean ok() throws Exception;
    }

    private static boolean waitUntil(Cond cond, long ms) throws Exception {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (cond.ok()) return true;
            Thread.sleep(50);
        }
        return cond.ok();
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
}
