package test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import common.Protocol;
import server.Server;

/*
 * 방 만들기·입장·나가기 통합 테스트 (2주차, 최예린)
 *
 * 실제 서버를 띄우고, 클라이언트 여러 개를 소켓으로 붙여서 프로토콜 메시지를 주고받으며 확인한다.
 * GUI 없이 정상 동작과 예외 상황(만석, 비밀번호, 방장 위임, 동시 입장 등)을 한 번에 점검할 수 있다.
 *
 * 실행: 다른 서버를 끈 상태에서  java -cp out test.RoomTest
 * 주의: 서버를 실행한 폴더의 accounts.txt에 테스트 계정(rt1~rt9, 비밀번호 test1234)이 추가된다.
 */
public class RoomTest {

    private static final String PW = "test1234";
    private static int pass = 0, fail = 0;

    public static void main(String[] args) throws Exception {
        Server server = new Server();
        Thread serverThread = new Thread(server::start, "test-server");
        serverThread.setDaemon(true);
        serverThread.start();
        Thread.sleep(500);   // 서버 소켓이 열릴 때까지 잠깐 대기

        try {
            run();
        } finally {
            server.stop();
        }
        System.out.println("\n결과: 통과 " + pass + " / 실패 " + fail);
        System.exit(fail == 0 ? 0 : 1);
    }

    private static void run() throws Exception {
        Client a = Client.login("rt1");
        Client b = Client.login("rt2");
        Client c = Client.login("rt3");

        System.out.println("\n[1] 방 만들기");
        a.send("/ROOM_CREATE|같이 해요|3|3|30|NORMAL|");
        String ok = a.expect(Protocol.ROOM_JOIN_OK);
        check("1-1. 만든 사람에게 /ROOM_JOIN_OK", ok != null);
        String roomId = ok == null ? "0" : Protocol.split(ok, 2)[1];
        check("1-2. 방 정보에 만든 사람이 방장", a.expectEquals("/ROOM_INFO|같이 해요|3|3|30|NORMAL|rt1"));
        check("1-3. 참가자 목록에 만든 사람만", a.expectEquals("/PLAYERS|rt1"));
        check("1-4. 방 생성 시스템 메시지", a.expect(Protocol.SYSTEM) != null);

        b.send("/ROOM_LIST");
        check("1-5. 다른 사람의 방 목록에 1/3, 대기 중, 공개방으로 보임",
                b.expectContains(Protocol.ROOM_LIST, roomId + ",같이 해요,1/3,WAIT,N"));

        System.out.println("\n[2] 방 만들기 설정값 검사 (/ERROR)");
        b.send("/ROOM_CREATE|너무 많아|9|3|30|NORMAL|");
        check("2-1. 최대 인원 9명 거부", b.expect(Protocol.ERROR) != null);
        b.send("/ROOM_CREATE|라운드|5|0|30|NORMAL|");
        check("2-2. 라운드 0 거부", b.expect(Protocol.ERROR) != null);
        b.send("/ROOM_CREATE|시간|5|3|61|NORMAL|");
        check("2-3. 제한시간 61초 거부", b.expect(Protocol.ERROR) != null);
        b.send("/ROOM_CREATE|숫자아님|다섯|3|30|NORMAL|");
        check("2-4. 인원에 숫자가 아닌 값 거부", b.expect(Protocol.ERROR) != null);
        b.send("/ROOM_CREATE|안녕,하세요|5|3|30|NORMAL|");
        check("2-5. 제목에 , 포함 거부 (방 목록이 깨지므로)", b.expect(Protocol.ERROR) != null);
        b.send("/ROOM_CREATE|   |5|3|30|NORMAL|");
        check("2-6. 공백뿐인 제목 거부", b.expect(Protocol.ERROR) != null);
        b.send("/ROOM_CREATE|모드|5|3|30|HARD|");
        check("2-7. 없는 게임 모드 거부", b.expect(Protocol.ERROR) != null);
        b.send("/ROOM_CREATE|비번|5|3|30|NORMAL|12a4");
        check("2-8. 숫자 4자리가 아닌 방 비밀번호 거부", b.expect(Protocol.ERROR) != null);
        b.send("/ROOM_CREATE|짧음|5|3");
        check("2-9. 값 개수가 모자란 메시지 거부", b.expect(Protocol.ERROR) != null);

        System.out.println("\n[3] 방 입장");
        b.send("/ROOM_JOIN|" + roomId + "|");
        check("3-1. 입장한 사람에게 /ROOM_JOIN_OK", b.expectEquals("/ROOM_JOIN_OK|" + roomId));
        check("3-2. 기존 참가자에게 갱신된 참가자 목록", a.expectEquals("/PLAYERS|rt1,rt2"));
        String avatars = a.expect(Protocol.PLAYER_AVATARS);
        check("3-2b. 참가자 목록 뒤에 같은 순서로 프로필 번호 (6주차)",
                avatars != null && avatars.matches("/PLAYER_AVATARS\\|rt1:[1-8],rt2:[1-8]"));
        check("3-3. 기존 참가자에게 입장 알림", a.expectEquals("/SYSTEM|rt2님이 입장했습니다."));
        check("3-4. 입장한 사람도 방장이 rt1인 방 정보를 받음", b.expectContains(Protocol.ROOM_INFO, "|rt1"));

        b.send("/ROOM_JOIN|" + roomId + "|");
        check("3-5. 이미 방에 있는데 또 입장하면 거부", b.expect(Protocol.ROOM_JOIN_FAIL) != null);
        b.send("/ROOM_CREATE|또만들기|5|3|30|NORMAL|");
        check("3-6. 방에 있는 채로 방 만들기 거부", b.expect(Protocol.ERROR) != null);
        c.send("/ROOM_JOIN|999|");
        check("3-7. 없는 방 번호 거부", c.expectEquals("/ROOM_JOIN_FAIL|존재하지 않는 방입니다"));
        c.send("/ROOM_JOIN|abc|");
        check("3-8. 숫자가 아닌 방 번호 거부", c.expectEquals("/ROOM_JOIN_FAIL|존재하지 않는 방입니다"));

        System.out.println("\n[4] 게임 시작 권한 (방장 확인)");
        b.send("/GAME_START");
        check("4-1. 방장이 아닌 사람의 /GAME_START 거부", b.expectEquals("/ERROR|방장만 게임을 시작할 수 있습니다"));
        a.send("/GAME_START");
        check("4-2. 방장이어도 3명 미만이면 거부", a.expect(Protocol.ERROR) != null);

        System.out.println("\n[5] 방장 나가기 → 방장 위임");
        a.send("/ROOM_LEAVE");
        check("5-1. 나간 사람에게 /ROOM_LEFT", a.expectEquals("/ROOM_LEFT"));
        check("5-2. 남은 사람에게 퇴장 알림", b.expectEquals("/SYSTEM|rt1님이 퇴장했습니다."));
        check("5-2b. 새 방장(rt2)이 됐다는 알림", b.expectEquals("/SYSTEM|rt2님이 새 방장이 되었습니다."));
        check("5-3. 참가자 목록에서 빠짐", b.expectEquals("/PLAYERS|rt2"));
        check("5-4. 방장이 다음 사람(rt2)에게 넘어감", b.expectContains(Protocol.ROOM_INFO, "|rt2"));
        a.send("/ROOM_LEAVE");
        check("5-5. 방에 없는데 나가기 → /ERROR", a.expect(Protocol.ERROR) != null);

        System.out.println("\n[6] 마지막 사람이 나가면 방 삭제");
        b.send("/ROOM_LEAVE");
        b.expect(Protocol.ROOM_LEFT);
        c.drain();   // 3주차부터 로비에는 방이 바뀔 때마다 목록이 저절로 오므로, 쌓인 예전 목록을 비우고 확인
        c.send("/ROOM_LIST");
        String list = c.expect(Protocol.ROOM_LIST);
        check("6-1. 방 목록에서 사라짐", list != null && !list.contains("같이 해요"));
        c.send("/ROOM_JOIN|" + roomId + "|");
        check("6-2. 삭제된 방 번호로 입장 거부", c.expectEquals("/ROOM_JOIN_FAIL|존재하지 않는 방입니다"));

        System.out.println("\n[7] 비밀번호 방");
        a.send("/ROOM_CREATE|비밀방|4|2|20|SPY|1234");
        String ok2 = a.expect(Protocol.ROOM_JOIN_OK);
        String secretId = ok2 == null ? "0" : Protocol.split(ok2, 2)[1];
        a.drain();
        c.send("/ROOM_LIST");
        check("7-1. 방 목록에 비번여부 Y", c.expectContains(Protocol.ROOM_LIST, ",비밀방,1/4,WAIT,Y"));
        c.send("/ROOM_JOIN|" + secretId + "|");
        check("7-2. 비밀번호 없이 입장 거부", c.expectEquals("/ROOM_JOIN_FAIL|비밀번호가 틀렸습니다"));
        c.send("/ROOM_JOIN|" + secretId + "|9999");
        check("7-3. 틀린 비밀번호 거부", c.expectEquals("/ROOM_JOIN_FAIL|비밀번호가 틀렸습니다"));
        c.send("/ROOM_JOIN|" + secretId + "|1234");
        check("7-4. 맞는 비밀번호로 입장", c.expectEquals("/ROOM_JOIN_OK|" + secretId));

        System.out.println("\n[8] 연결이 갑자기 끊기면 방에서 정리됨");
        a.drain();
        c.close();
        check("8-1. 남은 사람에게 퇴장 알림", a.expectEquals("/SYSTEM|rt3님이 퇴장했습니다."));
        check("8-2. 참가자 목록에서 빠짐", a.expectEquals("/PLAYERS|rt1"));
        check("8-3. 방장이 아닌 사람이 나가면 방장 알림 없음", a.expect(Protocol.SYSTEM) == null);
        a.send("/ROOM_LEAVE");
        a.expect(Protocol.ROOM_LEFT);

        System.out.println("\n[9] 정원이 차도 자동 시작 안 함, 방장이 시작, 꽉 찬 방 입장 거부");
        Client d = Client.login("rt4");
        Client e = Client.login("rt5");
        b.send("/ROOM_CREATE|정원테스트|3|1|10|NORMAL|");
        String ok3 = b.expect(Protocol.ROOM_JOIN_OK);
        String fullId = ok3 == null ? "0" : Protocol.split(ok3, 2)[1];
        d.send("/ROOM_JOIN|" + fullId + "|");
        d.expect(Protocol.ROOM_JOIN_OK);
        e.send("/ROOM_JOIN|" + fullId + "|");
        e.expect(Protocol.ROOM_JOIN_OK);
        check("9-1. 3/3이 되어도 카운트다운이 저절로 시작되지 않음", b.expect(Protocol.COUNTDOWN) == null);
        a.send("/ROOM_JOIN|" + fullId + "|");
        check("9-2. 꽉 찬 방 입장 거부", a.expectEquals("/ROOM_JOIN_FAIL|인원 초과"));
        b.send("/GAME_START");
        check("9-3. 방장이 /GAME_START 하면 /COUNTDOWN|5 시작", b.expectEquals("/COUNTDOWN|5"));
        e.send("/ROOM_LEAVE");
        check("9-4. 카운트다운 중 누가 나가면 /COUNTDOWN|0 (취소)", b.expectEquals("/COUNTDOWN|0"));
        b.send("/ROOM_LEAVE");
        d.send("/ROOM_LEAVE");
        b.expect(Protocol.ROOM_LEFT);
        d.expect(Protocol.ROOM_LEFT);

        System.out.println("\n[10] 마지막 두 자리에 6명이 동시에 입장");
        b.send("/ROOM_CREATE|동시입장|3|1|10|NORMAL|");
        String ok4 = b.expect(Protocol.ROOM_JOIN_OK);
        String raceId = ok4 == null ? "0" : Protocol.split(ok4, 2)[1];
        List<Client> racers = new ArrayList<>();
        racers.add(a);
        racers.add(d);
        racers.add(e);
        for (int i = 6; i <= 8; i++) {
            racers.add(Client.login("rt" + i));
        }
        for (Client r : racers) {
            r.drain();
        }
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        List<Thread> threads = new ArrayList<>();
        for (Client r : racers) {
            Thread t = new Thread(() -> {
                try {
                    go.await();
                    r.send("/ROOM_JOIN|" + raceId + "|");
                    String res = r.expectAny(Protocol.ROOM_JOIN_OK, Protocol.ROOM_JOIN_FAIL);
                    if (res != null && res.startsWith(Protocol.ROOM_JOIN_OK)) {
                        success.incrementAndGet();
                    }
                } catch (InterruptedException ignored) {
                }
            });
            threads.add(t);
            t.start();
        }
        go.countDown();   // 6명이 거의 동시에 출발
        for (Thread t : threads) {
            t.join();
        }
        check("10-1. 남은 2자리에 정확히 2명만 입장 (실제 " + success.get() + "명)", success.get() == 2);
        b.send("/ROOM_LIST");
        check("10-2. 방 인원이 3/3 (초과 입장 없음)", b.expectContains(Protocol.ROOM_LIST, ",동시입장,3/3,"));

        for (Client r : racers) {
            r.close();
        }
        a.close();
        b.close();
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

    /* 서버가 보낸 줄을 큐에 모아 두고, 원하는 메시지가 올 때까지 기다려서 꺼내 보는 간단한 클라이언트 */
    static class Client {
        private static final long WAIT_MS = 2000;

        private final String name;
        private final Socket socket;
        private final PrintWriter out;
        private final LinkedBlockingQueue<String> inbox = new LinkedBlockingQueue<>();

        Client(String name) throws IOException {
            this.name = name;
            socket = new Socket("localhost", Protocol.PORT);
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), Protocol.ENCODING), true);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), Protocol.ENCODING));
            Thread reader = new Thread(() -> {
                try {
                    String line;
                    while ((line = in.readLine()) != null) {
                        inbox.add(line);
                    }
                } catch (IOException ignored) {
                }
            }, "reader-" + name);
            reader.setDaemon(true);
            reader.start();
        }

        // 가입(이미 있으면 실패해도 무시) 후 로그인
        static Client login(String nick) throws Exception {
            Client c = new Client(nick);
            c.send("/REGISTER|" + nick + "|" + PW);
            c.expectAny(Protocol.REGISTER_OK, Protocol.REGISTER_FAIL);
            c.send("/LOGIN|" + nick + "|" + PW);
            if (c.expect(Protocol.LOGIN_OK) == null) {
                throw new IllegalStateException(nick + " 로그인 실패");
            }
            return c;
        }

        void send(String msg) {
            out.println(msg);
        }

        // 명령어가 cmd인 메시지가 올 때까지 기다린다 (그 사이 다른 메시지는 버림). 시간 초과면 null
        String expect(String cmd) throws InterruptedException {
            return expectAny(cmd);
        }

        String expectAny(String... cmds) throws InterruptedException {
            long end = System.currentTimeMillis() + WAIT_MS;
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

        // 정확히 이 줄이 올 때까지 기다린다
        boolean expectEquals(String whole) throws InterruptedException {
            String cmd = Protocol.command(whole);
            long end = System.currentTimeMillis() + WAIT_MS;
            while (System.currentTimeMillis() < end) {
                String line = expect(cmd);
                if (line == null) {
                    return false;
                }
                if (line.equals(whole)) {
                    return true;
                }
            }
            return false;
        }

        // 명령어가 cmd이고 part를 포함한 줄이 올 때까지 기다린다
        boolean expectContains(String cmd, String part) throws InterruptedException {
            long end = System.currentTimeMillis() + WAIT_MS;
            while (System.currentTimeMillis() < end) {
                String line = expect(cmd);
                if (line == null) {
                    return false;
                }
                if (line.contains(part)) {
                    return true;
                }
            }
            return false;
        }

        // 쌓여 있는 메시지 비우기
        void drain() throws InterruptedException {
            Thread.sleep(200);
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
