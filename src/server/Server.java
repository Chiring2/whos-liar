package server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import common.Protocol;

/**
 * Who's Liar 서버의 시작점.
 * - 포트 5000에서 접속을 계속 받고(accept), 접속 하나마다 ClientHandler 스레드를 만든다.
 * - 접속자 목록과 방 목록을 가지고 있다.
 *
 * 실행: java -cp out server.Server
 */
public class Server {

    // 로그인한 사용자 목록 (닉네임 → 핸들러)
    // 여러 스레드가 동시에 넣고 빼므로 ConcurrentHashMap 사용 (수업의 Vector/ArrayList 역할)
    private final ConcurrentHashMap<String, ClientHandler> online = new ConcurrentHashMap<>();

    // 방 목록 (방 번호 → 방)  ※ 2주차에 사용
    private final ConcurrentHashMap<Integer, Room> rooms = new ConcurrentHashMap<>();

    // 방 번호 발급용  ※ 2주차에 사용
    private final AtomicInteger nextRoomId = new AtomicInteger(0);

    // 접속 순서 번호 (로그용)
    private final AtomicInteger connectionCount = new AtomicInteger(0);

    // 계정 관리 (최예린). 서버 전체에서 하나만 만들어 모든 ClientHandler가 같이 쓴다
    private final AccountManager accountManager = new AccountManager("accounts.txt");

    public static void main(String[] args) {
        new Server().start();
    }

    /** 서버 소켓을 열고 접속을 계속 받는다. */
    public void start() {
        try (ServerSocket serverSocket = new ServerSocket(Protocol.PORT)) {
            log("서버 시작. 포트: " + Protocol.PORT);

            while (true) {
                Socket socket = serverSocket.accept(); // 접속이 올 때까지 대기
                int no = connectionCount.incrementAndGet();
                log("새 접속 #" + no + " from " + socket.getRemoteSocketAddress());

                // 접속 하나당 스레드 하나
                ClientHandler handler = new ClientHandler(socket, this, no);
                new Thread(handler, "client-" + no).start();
            }
        } catch (IOException e) {
            log("서버 소켓 오류: " + e.getMessage());
        }
    }

    // ===================== 접속자 관리 =====================

    /**
     * 로그인한 사용자를 접속자 목록에 등록한다.
     * putIfAbsent는 "확인 + 등록"을 한 번에 처리하므로,
     * 같은 닉네임 두 접속이 거의 동시에 와도 하나만 성공한다.
     *
     * @return 등록 성공이면 true, 이미 같은 닉네임이 접속 중이면 false
     */
    public boolean addOnline(String nickname, ClientHandler handler) {
        boolean added = online.putIfAbsent(nickname, handler) == null;
        if (added) {
            log(nickname + " 로그인. 현재 접속자 " + online.size() + "명");
        }
        return added;
    }

    /**
     * 접속자 목록에서 뺀다.
     * remove(key, value)로 "내 핸들러일 때만" 지워서, 혹시 모를 다른 접속의 등록을 지우지 않게 한다.
     */
    public void removeOnline(String nickname, ClientHandler handler) {
        if (online.remove(nickname, handler)) {
            log(nickname + " 접속 종료. 현재 접속자 " + online.size() + "명");
        }
    }

    public int getOnlineCount() {
        return online.size();
    }

    public AccountManager getAccountManager() {
        return accountManager;
    }

    // ===================== 전송 =====================

    /** 정해진 대상들에게 같은 메시지를 보낸다. (방 안 전체, 로비 전체 등) */
    public void broadcast(Collection<ClientHandler> targets, String msg) {
        for (ClientHandler h : targets) {
            h.send(msg);
        }
    }

    /** 로그인한 모든 사람에게 보낸다. */
    public void broadcastAll(String msg) {
        broadcast(online.values(), msg);
    }

    // ===================== 방 (2주차) =====================

    /** /ROOM_LIST 응답용 문자열. 방이 없으면 빈 문자열 → "/ROOM_LIST|" */
    public String getRoomListString() {
        StringBuilder sb = new StringBuilder();
        for (Room room : rooms.values()) {
            if (sb.length() > 0) {
                sb.append(";");
            }
            sb.append(room.toListString());
        }
        return sb.toString();
    }

    // TODO(2주차) createRoom(...), findRoom(id), removeRoom(id) 등 추가

    // ===================== 로그 =====================

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    /** 여러 스레드가 동시에 찍어도 줄이 섞이지 않게 synchronized */
    public static synchronized void log(String msg) {
        System.out.println("[" + LocalTime.now().format(TIME) + "] " + msg);
    }
}
