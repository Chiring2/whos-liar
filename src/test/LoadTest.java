package test;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import common.Protocol;

/*
 * 부하 테스트 클라이언트 (4주차, 최예린)
 *
 * 가상 클라이언트 (방 수 × 방 인원)명이 동시에 접속 → 회원가입 → 로그인 → 방 만들기/입장 → 채팅을 하고,
 * 단계별 응답 시간과 오류 수를 표로 찍고 CSV로 남긴다.
 *
 * 응답 시간 = 요청을 보낸 순간부터 그 요청에 대한 서버 응답 줄을 받은 순간까지 (System.nanoTime)
 *   접속      new Socket 연결 완료까지
 *   회원가입  /REGISTER → /REGISTER_OK (이미 있는 계정이면 /REGISTER_FAIL도 정상으로 본다: 두 번째 실행부터는 가입돼 있으므로)
 *   로그인    /LOGIN → /LOGIN_OK
 *   방만들기  /ROOM_CREATE → /ROOM_JOIN_OK
 *   입장      /ROOM_JOIN → /ROOM_JOIN_OK
 *   채팅      /CHAT → 방 전체에 퍼진 내 채팅(/CHAT|내닉네임|내용)이 나에게 돌아올 때까지
 * 오류 = 실패 응답, /ERROR, 제한 시간(기본 10초) 안에 응답 없음, 연결 끊김
 *
 * 가상 클라이언트 하나를 스레드 하나로 만든 이유: 실제 GUI 클라이언트도 접속 하나에 수신 스레드 하나라서
 * 서버 입장에서는 진짜 사용자 300명이 붙은 것과 같은 상황이 된다.
 * 모든 클라이언트가 출발선(CountDownLatch)에서 같이 출발한다: 한 명씩 들어오면 "동시 접속" 부하가 안 생긴다.
 *
 * 실행: (서버를 먼저 켜고) java -cp out test.LoadTest [방수] [방인원] [서버주소] [1인당채팅수] [유지초]
 *   예) java -cp out test.LoadTest 100           방 100개 × 3명 = 300명
 *       java -cp out test.LoadTest 150 4         방 150개 × 4명 = 600명
 * 결과: 화면 표 + loadtest_summary.csv (실행할 때마다 아래에 이어서 쓴다)
 */
public class LoadTest {

    private static final String PASSWORD = "load1234";
    private static final int TIMEOUT_MS = 10_000;

    private static final String[] OPS = { "접속", "회원가입", "로그인", "방만들기", "입장", "채팅" };

    // 단계 → 응답 시간(ms) 목록. 여러 스레드가 동시에 넣으므로 synchronizedList
    private static final Map<String, List<Double>> times = new LinkedHashMap<>();
    private static final Map<String, AtomicInteger> errors = new LinkedHashMap<>();
    // 오류 내용별 개수. 원인을 알아야 고칠 수 있어서 숫자만이 아니라 사유도 모은다
    private static final Map<String, AtomicInteger> errorReasons = new ConcurrentHashMap<>();
    private static final AtomicInteger finished = new AtomicInteger();

    public static void main(String[] args) throws Exception {
        int rooms = args.length > 0 ? Integer.parseInt(args[0]) : 100;
        int perRoom = args.length > 1 ? Integer.parseInt(args[1]) : 3;
        String host = args.length > 2 ? args[2] : "localhost";
        int chats = args.length > 3 ? Integer.parseInt(args[3]) : 5;
        int holdSec = args.length > 4 ? Integer.parseInt(args[4]) : 10;
        if (perRoom < 3 || perRoom > 8) {
            System.out.println("방 인원은 3~8명이어야 합니다 (서버 방 설정 범위)");
            return;
        }
        for (String op : OPS) {
            times.put(op, Collections.synchronizedList(new ArrayList<>()));
            errors.put(op, new AtomicInteger());
        }

        int total = rooms * perRoom;
        System.out.printf("부하 테스트: 방 %d개 × %d명 = %d명, 서버 %s, 1인당 채팅 %d번, 유지 %d초%n",
                rooms, perRoom, total, host, chats, holdSec);

        CountDownLatch startLine = new CountDownLatch(1);
        CountDownLatch allDone = new CountDownLatch(total);
        List<Thread> threads = new ArrayList<>();
        for (int r = 0; r < rooms; r++) {
            RoomSlot slot = new RoomSlot(perRoom);
            for (int k = 0; k < perRoom; k++) {
                // 닉네임 규칙(영문·숫자 2~8자)에 맞게 lt + 번호
                String nick = "lt" + (r * perRoom + k);
                VirtualClient vc = new VirtualClient(nick, host, slot, k == 0, r, chats, holdSec, startLine, allDone);
                Thread t = new Thread(vc, "vc-" + nick);
                t.setDaemon(true);
                threads.add(t);
                t.start();
            }
        }

        long begin = System.nanoTime();
        startLine.countDown();
        // 진행 상황: 1초마다 끝난 클라이언트 수를 찍는다 (멈춘 것처럼 보이지 않게)
        while (!allDone.await(1, TimeUnit.SECONDS)) {
            System.out.printf("  진행 %d / %d명 완료%n", finished.get(), total);
        }
        double elapsed = (System.nanoTime() - begin) / 1e9;

        printAndSave(rooms, perRoom, total, elapsed);
    }

    // ===================== 가상 클라이언트 =====================

    // 같은 방에 들어갈 가상 클라이언트끼리 방 번호와 "모두 입장함"을 공유한다
    private static class RoomSlot {
        final CountDownLatch created = new CountDownLatch(1);
        final CountDownLatch joined;
        final int size;
        volatile String roomId;   // 방장이 받은 번호. 만들기에 실패하면 null 그대로

        RoomSlot(int perRoom) {
            size = perRoom;
            joined = new CountDownLatch(perRoom);
        }
    }

    private static class VirtualClient implements Runnable {
        private final String nick, host;
        private final RoomSlot slot;
        private final boolean isHost;
        private final int roomNo, chats, holdSec;
        private final CountDownLatch startLine, allDone;
        private Socket socket;
        private BufferedReader in;
        private PrintWriter out;

        VirtualClient(String nick, String host, RoomSlot slot, boolean isHost, int roomNo, int chats, int holdSec,
                      CountDownLatch startLine, CountDownLatch allDone) {
            this.nick = nick;
            this.host = host;
            this.slot = slot;
            this.isHost = isHost;
            this.roomNo = roomNo;
            this.chats = chats;
            this.holdSec = holdSec;
            this.startLine = startLine;
            this.allDone = allDone;
        }

        @Override
        public void run() {
            boolean joinedCounted = false;
            try {
                startLine.await();
                if (!connect()) {
                    return;
                }
                // 이미 가입된 닉네임이면 실패 응답이 오지만 그 계정으로 로그인하면 되므로 오류로 세지 않는다
                request("회원가입", Protocol.make(Protocol.REGISTER, nick, PASSWORD),
                        Protocol.REGISTER_OK, AccountManagerMessages.DUPLICATE);
                if (request("로그인", Protocol.make(Protocol.LOGIN, nick, PASSWORD), Protocol.LOGIN_OK, null) == null) {
                    return;
                }

                if (isHost) {
                    String line = request("방만들기",
                            Protocol.make(Protocol.ROOM_CREATE, "부하" + roomNo, String.valueOf(slot.size),
                                    "1", "30", Protocol.MODE_NORMAL, ""),
                            Protocol.ROOM_JOIN_OK, null);
                    if (line != null) {
                        slot.roomId = Protocol.split(line, 2)[1];
                    }
                    slot.created.countDown();
                    if (line == null) {
                        return;
                    }
                } else {
                    if (!slot.created.await(TIMEOUT_MS * 3L, TimeUnit.MILLISECONDS) || slot.roomId == null) {
                        fail("입장", "방장이 방을 못 만듦");
                        return;
                    }
                    if (request("입장", Protocol.make(Protocol.ROOM_JOIN, slot.roomId, ""), Protocol.ROOM_JOIN_OK, null) == null) {
                        return;
                    }
                }
                slot.joined.countDown();
                joinedCounted = true;
                // 다른 사람이 아직 안 들어왔는데 채팅하면 "방 전체" 전송 부하가 작게 잡힌다. 모두 들어올 때까지 기다린다
                slot.joined.await(TIMEOUT_MS * 3L, TimeUnit.MILLISECONDS);

                for (int i = 1; i <= chats; i++) {
                    String text = nick + " 채팅 " + i;
                    request("채팅", Protocol.make(Protocol.CHAT, text),
                            Protocol.make(Protocol.CHAT, nick, text), null);
                }

                // 접속을 바로 끊으면 동시 접속 인원이 금방 줄어든다. 서버 메모리를 "모두 붙어 있는 상태"로 재려고 잠시 유지
                drainFor(holdSec * 1000L);
                out.println(Protocol.ROOM_LEAVE);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                if (!joinedCounted) {
                    slot.joined.countDown();   // 실패한 사람 때문에 같은 방 사람들이 계속 기다리지 않게
                }
                if (isHost) {
                    slot.created.countDown();
                }
                close();
                finished.incrementAndGet();
                allDone.countDown();
            }
        }

        private boolean connect() {
            long t0 = System.nanoTime();
            try {
                socket = new Socket();
                socket.connect(new InetSocketAddress(host, Protocol.PORT), TIMEOUT_MS);
                socket.setSoTimeout(TIMEOUT_MS);
                in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
                record("접속", t0);
                return true;
            } catch (IOException e) {
                fail("접속", e.getClass().getSimpleName());
                return false;
            }
        }

        /*
         * 요청 하나를 보내고 기다리던 응답이 올 때까지 읽는다. 그 사이에 오는 다른 메시지(로비 목록 갱신, 다른 사람 채팅 등)는 건너뛴다.
         * @param okPrefix 성공 응답의 앞부분
         * @param alsoOk   실패 응답이지만 이 문구가 들어 있으면 성공으로 칠 것 (없으면 null)
         * @return 성공 응답 줄, 실패면 null
         */
        private String request(String op, String msg, String okPrefix, String alsoOk) {
            long t0 = System.nanoTime();
            out.println(msg);
            try {
                long deadline = System.currentTimeMillis() + TIMEOUT_MS;
                while (System.currentTimeMillis() < deadline) {
                    String line = in.readLine();
                    if (line == null) {
                        fail(op, "서버가 연결을 끊음");
                        return null;
                    }
                    if (line.equals(okPrefix) || line.startsWith(okPrefix + Protocol.SEP)) {
                        record(op, t0);
                        return line;
                    }
                    if (alsoOk != null && line.contains(alsoOk)) {
                        record(op, t0);
                        return line;
                    }
                    if (line.startsWith(Protocol.ERROR) || line.contains("_FAIL")) {
                        fail(op, line);
                        return null;
                    }
                }
                fail(op, "응답 시간 초과");
            } catch (SocketTimeoutException e) {
                fail(op, "응답 시간 초과");
            } catch (IOException e) {
                fail(op, e.getClass().getSimpleName());
            }
            return null;
        }

        // 기다리는 동안 서버가 보내는 메시지를 읽어 준다. 안 읽으면 소켓 버퍼가 차서 서버 쪽 전송이 막힐 수 있다
        private void drainFor(long millis) {
            long end = System.currentTimeMillis() + millis;
            try {
                socket.setSoTimeout(200);
                while (System.currentTimeMillis() < end) {
                    try {
                        if (in.readLine() == null) {
                            return;
                        }
                    } catch (SocketTimeoutException e) {
                        // 읽을 게 없으면 다시 기다린다
                    }
                }
            } catch (IOException e) {
                // 유지 중 끊김은 측정 단계가 아니므로 오류로 세지 않는다
            }
        }

        private void close() {
            try {
                if (socket != null) {
                    socket.close();
                }
            } catch (IOException e) {
                // 이미 닫힘
            }
        }
    }

    // AccountManager.ERR_DUPLICATE는 server 패키지 것이라 클라이언트 쪽 테스트에서는 문구만 따로 둔다
    private static class AccountManagerMessages {
        static final String DUPLICATE = "이미 사용 중인 닉네임";
    }

    private static void record(String op, long t0) {
        times.get(op).add((System.nanoTime() - t0) / 1e6);
    }

    private static void fail(String op, String reason) {
        errors.get(op).incrementAndGet();
        errorReasons.computeIfAbsent(op + ": " + reason, k -> new AtomicInteger()).incrementAndGet();
    }

    // ===================== 결과 =====================

    private static void printAndSave(int rooms, int perRoom, int total, double elapsed) throws IOException {
        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        System.out.printf("%n===== 결과: 방 %d개, %d명, 걸린 시간 %.1f초 =====%n", rooms, total, elapsed);
        System.out.printf("%-6s %6s %6s %9s %9s %9s %9s %9s%n", "단계", "성공", "오류", "평균ms", "중앙ms", "95%ms", "99%ms", "최대ms");

        File csv = new File("loadtest_summary.csv");
        boolean header = !csv.exists();
        int totalErrors = 0;
        try (PrintWriter w = new PrintWriter(new OutputStreamWriter(new FileOutputStream(csv, true), StandardCharsets.UTF_8))) {
            if (header) {
                w.println("시각,방수,인원,단계,성공,오류,평균ms,중앙ms,95%ms,99%ms,최대ms");
            }
            for (String op : OPS) {
                List<Double> list = new ArrayList<>(times.get(op));
                Collections.sort(list);
                int err = errors.get(op).get();
                totalErrors += err;
                double avg = list.stream().mapToDouble(Double::doubleValue).average().orElse(0);
                double p50 = pct(list, 50), p95 = pct(list, 95), p99 = pct(list, 99);
                double max = list.isEmpty() ? 0 : list.get(list.size() - 1);
                System.out.printf("%-6s %6d %6d %9.1f %9.1f %9.1f %9.1f %9.1f%n", op, list.size(), err, avg, p50, p95, p99, max);
                w.printf("%s,%d,%d,%s,%d,%d,%.1f,%.1f,%.1f,%.1f,%.1f%n", now, rooms, total, op, list.size(), err, avg, p50, p95, p99, max);
            }
        }
        System.out.println("오류 합계: " + totalErrors);
        if (!errorReasons.isEmpty()) {
            System.out.println("오류 내용:");
            errorReasons.forEach((k, v) -> System.out.println("  " + k + " → " + v.get() + "번"));
        }
        System.out.println("CSV 저장: " + csv.getAbsolutePath());
    }

    // 백분위수: 정렬된 목록에서 p%에 해당하는 값 (nearest-rank 방식)
    private static double pct(List<Double> sorted, int p) {
        if (sorted.isEmpty()) {
            return 0;
        }
        int idx = (int) Math.ceil(p / 100.0 * sorted.size()) - 1;
        return sorted.get(Math.max(0, Math.min(idx, sorted.size() - 1)));
    }
}
