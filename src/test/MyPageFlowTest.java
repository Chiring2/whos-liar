package test;

import java.util.Random;
import java.util.Set;

import common.Protocol;
import server.Game;
import server.Server;
import test.GameFlowTest.C;

/*
 * 마이페이지 서버 연결 테스트 (5주차, 조현규)
 *
 * 실제 서버를 띄우고 확인한다.
 *   [1] 마이페이지 요청은 로비에서만 (방 안이면 거부)
 *   [2] 친구 요청 → 접속 중인 상대에게 바로 알림 → 수락하면 양쪽 목록 갱신, 잘못된 요청 거부
 *   [3] 오프라인인 사람에게 보낸 요청이 다음 로그인 때 친구 목록으로 옴
 *   [4] 친구가 나가거나 들어오면 접속 상태(ON/OFF) 갱신, 서로 요청하면 바로 친구
 *   [5] 닉네임 변경: 비밀번호·중복·접속 중 검사, 접속자 목록과 친구 목록이 새 닉네임으로 바뀜
 *   [6] 전적·프로필
 *   [7] 게임 중 서버 종료 → 게임·카운트다운·로비 갱신 스레드가 남지 않음
 *
 * 실행: 다른 서버를 끈 상태에서  java -cp out test.MyPageFlowTest   (약 15초)
 * 주의: accounts.txt에 테스트 계정(mp로 시작)이 추가된다.
 * 친구·프로필은 아직 임시 MyPageStore(메모리)라 서버를 새로 켤 때마다 비어 있다.
 */
public class MyPageFlowTest {

    private static int pass = 0, fail = 0;
    private static final long WAIT = 3000;

    public static void main(String[] args) throws Exception {
        Game.setTestMode(true);
        Server server = new Server();
        Thread st = new Thread(server::start, "test-server");
        st.setDaemon(true);
        st.start();
        Thread.sleep(500);

        // 닉네임 변경 테스트는 다시 돌려도 겹치지 않게 뒤에 숫자를 붙인다
        String suffix = String.valueOf(1000 + new Random().nextInt(9000));

        C a = C.login("mpA"), b = C.login("mpB");
        register("mpC");   // 가입만 하고 아직 접속하지 않은 사람
        register("mpD");   // 끝까지 접속하지 않는 사람 (닉네임 중복 검사용)

        // ----- [1] 로비에서만 -----
        System.out.println("\n[1] 로비에서만");
        a.send("/ROOM_CREATE|마이|4|1|10|NORMAL|");
        a.expect(Protocol.ROOM_JOIN_OK, WAIT);
        a.drain();
        a.send("/FRIEND_LIST");
        check("1-1. 방 안에서 마이페이지 요청 거부", a.expectContains(Protocol.ERROR, "로비에서만", WAIT));
        a.send("/ROOM_LEAVE");
        Thread.sleep(300);
        a.drain();
        a.send("/FRIEND_LIST");
        check("1-2. 로비로 나오면 받아 줌", a.expect(Protocol.FRIEND_LIST, WAIT) != null);

        // ----- [2] 친구 요청과 수락 -----
        System.out.println("\n[2] 친구 요청과 수락");
        b.drain();
        a.send("/FRIEND_ADD|mpB");
        check("2-1. 보낸 사람에게 FRIEND_ADD_OK", a.expectContains(Protocol.FRIEND_ADD_OK, "mpB", WAIT));
        check("2-2. 접속 중인 상대에게 바로 FRIEND_REQUEST", b.expectContains(Protocol.FRIEND_REQUEST, "mpA", WAIT));
        check("2-3. 상대의 받은 요청 목록에 추가", b.expectContains(Protocol.FRIEND_LIST, "|mpA", WAIT));
        a.send("/FRIEND_ADD|mpB");
        check("2-4. 같은 요청 두 번은 거부", a.expectContains(Protocol.ERROR, "이미 친구 요청을 보냈습니다", WAIT));
        a.send("/FRIEND_ADD|mpA");
        check("2-5. 자기 자신에게 요청 거부", a.expectContains(Protocol.ERROR, "자기 자신", WAIT));
        a.send("/FRIEND_ADD|없는사람" + suffix.substring(0, 2));
        check("2-6. 없는 닉네임 거부", a.expectContains(Protocol.ERROR, "존재하지 않는", WAIT));
        a.drain();
        b.send("/FRIEND_ACCEPT|mpA");
        check("2-7. 수락한 사람 목록: mpA 접속 중, 받은 요청 비어 있음",
                b.expectContains(Protocol.FRIEND_LIST, "/FRIEND_LIST|mpA:ON|", WAIT) && lastLine(b).endsWith("|"));
        check("2-8. 요청한 사람 목록에도 mpB 접속 중", a.expectContains(Protocol.FRIEND_LIST, "mpB:ON", WAIT));
        a.send("/FRIEND_ADD|mpB");
        check("2-9. 이미 친구면 거부", a.expectContains(Protocol.ERROR, "이미 친구입니다", WAIT));

        // ----- [3] 오프라인 요청 -----
        System.out.println("\n[3] 오프라인인 사람에게 요청");
        a.send("/FRIEND_ADD|mpC");
        check("3-1. 오프라인이어도 요청을 보낼 수 있음", a.expectContains(Protocol.FRIEND_ADD_OK, "mpC", WAIT));
        C c = C.login("mpC");
        check("3-2. 다음 로그인 때 받은 요청이 친구 목록으로 옴", c.expectContains(Protocol.FRIEND_LIST, "|mpA", WAIT));
        c.send("/FRIEND_REJECT|mpA");
        check("3-3. 거절하면 받은 요청에서 빠짐", c.expectContains(Protocol.FRIEND_LIST, "/FRIEND_LIST||", WAIT));

        // ----- [4] 접속 상태와 서로 요청 -----
        System.out.println("\n[4] 접속 상태 갱신과 서로 요청");
        a.drain();
        b.close();
        check("4-1. 친구가 나가면 OFF로 갱신", a.expectContains(Protocol.FRIEND_LIST, "mpB:OFF", WAIT));
        b = C.login("mpB");
        check("4-2. 친구가 들어오면 ON으로 갱신", a.expectContains(Protocol.FRIEND_LIST, "mpB:ON", WAIT));
        a.send("/FRIEND_ADD|mpC");
        a.expect(Protocol.FRIEND_ADD_OK, WAIT);
        c.drain();
        c.send("/FRIEND_ADD|mpA");
        check("4-3. 서로 요청하면 바로 친구", c.expectContains(Protocol.FRIEND_LIST, "mpA:ON", WAIT)
                && a.expectContains(Protocol.FRIEND_LIST, "mpC:ON", WAIT));

        // ----- [5] 닉네임 변경 -----
        System.out.println("\n[5] 닉네임 변경");
        String newNick = "mpB" + suffix;
        b.send("/NICK_CHANGE|" + newNick + "|wrong99");
        check("5-1. 비밀번호가 틀리면 거부", b.expectContains(Protocol.NICK_CHANGE_FAIL, "비밀번호", WAIT));
        b.send("/NICK_CHANGE|mpA|test1234");
        check("5-2. 접속 중인 닉네임으로는 거부", b.expectContains(Protocol.NICK_CHANGE_FAIL, "접속 중", WAIT));
        b.send("/NICK_CHANGE|mpD|test1234");
        check("5-3. 접속하지 않은 다른 계정 닉네임으로도 거부", b.expectContains(Protocol.NICK_CHANGE_FAIL, "이미 사용 중", WAIT));
        b.send("/NICK_CHANGE|a|test1234");
        check("5-4. 형식이 틀리면 거부", b.expectContains(Protocol.NICK_CHANGE_FAIL, "2~8자", WAIT));
        a.drain();
        b.send("/NICK_CHANGE|" + newNick + "|test1234");
        check("5-5. 성공하면 NICK_CHANGE_OK", b.expectContains(Protocol.NICK_CHANGE_OK, newNick, WAIT));
        check("5-6. 친구 목록에 새 닉네임으로 보임", a.expectContains(Protocol.FRIEND_LIST, newNick + ":ON", WAIT)
                && !lastLine(a).contains("mpB:"));
        C dup = new C(newNick);
        dup.send("/LOGIN|" + newNick + "|test1234");
        check("5-7. 새 닉네임이 접속자 목록에 있음 (다른 접속은 들어올 수 없음)",
                dup.expectAny(WAIT, Protocol.LOGIN_FAIL, Protocol.LOGIN_OK) != null && !dup.logContains(Protocol.LOGIN_OK, 200));
        dup.close();
        C oldName = C.login("mpB");   // 임시 버전은 계정 파일을 옮기지 않으므로 옛 닉네임으로 들어올 수 있다
        check("5-8. 옛 닉네임은 접속자 목록에서 빠짐", oldName != null);
        oldName.close();

        // ----- [6] 전적·프로필 -----
        System.out.println("\n[6] 전적·프로필");
        a.drain();
        a.send("/RECORD_REQ");
        String rec = a.expect(Protocol.RECORD, WAIT);
        check("6-1. 전적 요청 → /RECORD|게임수|승리수|라이어승리수", rec != null && Protocol.split(rec, 4).length == 4);
        a.send("/AVATAR|3");
        check("6-2. 프로필 번호 저장", a.expectContains(Protocol.AVATAR_OK, "|3", WAIT));
        a.send("/AVATAR|9");
        check("6-3. 범위 밖 번호 거부", a.expectContains(Protocol.ERROR, "1~8", WAIT));

        // ----- [7] 게임 중 서버 종료 -----
        System.out.println("\n[7] 게임 중 서버 종료");
        a.send("/ROOM_CREATE|종료|3|3|10|NORMAL|");
        String ok = a.expect(Protocol.ROOM_JOIN_OK, WAIT);
        String id = Protocol.split(ok, 2)[1];
        b.send("/ROOM_JOIN|" + id + "|");
        c.send("/ROOM_JOIN|" + id + "|");
        Thread.sleep(500);
        a.send("/GAME_START");
        a.expect(Protocol.CARD_START, 10000);   // 카운트다운 5초 → 게임 시작
        check("7-1. 게임 스레드가 돌고 있음", threadAlive("Game-"));
        server.stop();
        Thread.sleep(1500);
        check("7-2. 서버 종료 후 게임 스레드 없음", !threadAlive("Game-"));
        check("7-3. 카운트다운 스레드 없음", !threadAlive("Countdown-"));
        check("7-4. 로비 갱신 스레드 없음", !threadAlive("lobby-notifier"));
        check("7-5. 클라이언트 처리 스레드 없음", !threadAlive("client-"));

        System.out.println("\n결과: 통과 " + pass + " / 실패 " + fail);
        System.exit(fail == 0 ? 0 : 1);
    }

    private static void register(String nick) throws Exception {
        C c = new C(nick);
        c.send("/REGISTER|" + nick + "|test1234");
        c.expectAny(WAIT, Protocol.REGISTER_OK, Protocol.REGISTER_FAIL);
        c.close();
        Thread.sleep(200);
    }

    private static boolean threadAlive(String prefix) {
        Set<Thread> all = Thread.getAllStackTraces().keySet();
        for (Thread t : all) {
            if (t.isAlive() && t.getName().startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static String lastLine(C c) {
        synchronized (c.log) {
            return c.log.isEmpty() ? "" : c.log.get(c.log.size() - 1);
        }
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
