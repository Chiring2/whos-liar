package server;

import java.util.ArrayList;
import java.util.List;

/*
 * 방 하나. 참가자, 방장, 설정값, 상태를 가진다. (2주차, 최예린)
 *
 * 입장·퇴장·게임 시작이 여러 클라이언트 스레드에서 동시에 일어날 수 있으므로
 * 참가자 목록·방장·상태를 읽거나 바꾸는 메서드는 모두 synchronized로 만든다.
 * (예: 마지막 한 자리에 두 명이 동시에 들어오면 한 명만 성공해야 한다)
 *
 * 설정값 검사(인원 3~8, 라운드 1~10 등)는 ClientHandler가 먼저 하고 방을 만든다.
 * Room은 "들어올 수 있는지, 나가면 누가 방장인지"처럼 방 상태에 대한 판단만 한다.
 */
public class Room {

    // join() 실패 사유. 클라이언트에 /ROOM_JOIN_FAIL|사유 로 그대로 보낸다
    public static final String ERR_FULL = "인원 초과";
    public static final String ERR_PLAYING = "게임 중인 방입니다";
    public static final String ERR_WRONG_PW = "비밀번호가 틀렸습니다";
    public static final String ERR_CLOSED = "존재하지 않는 방입니다";

    private final int id;
    private final String title;
    private final int maxPlayers;   // 3~8
    private final int rounds;       // 1~10
    private final int turnLimit;    // 10~60초
    private final String mode;      // NORMAL / FOOL / SPY
    private final String password;  // 공개방이면 ""

    private final List<Player> players = new ArrayList<>(); // 입장 순서대로. 0번이 가장 먼저 들어온 사람
    private Player host;
    private RoomState state = RoomState.WAIT;

    // 마지막 사람이 나가서 삭제될 방이면 true. 삭제되는 사이에 누가 들어오는 것을 막는다
    private boolean closed = false;

    public Room(int id, String title, int maxPlayers, int rounds, int turnLimit, String mode, String password) {
        this.id = id;
        this.title = title;
        this.maxPlayers = maxPlayers;
        this.rounds = rounds;
        this.turnLimit = turnLimit;
        this.mode = mode;
        this.password = password;
    }

    // ===================== 입장 · 퇴장 =====================

    /*
     * 방에 들어간다. 첫 번째로 들어온 사람이 방장이 된다.
     * 확인 순서: 삭제된 방인지 → 게임 중인지 → 만석인지 → 비밀번호가 맞는지
     * @return 성공 null / 실패면 클라이언트에 보낼 사유 (ERR_* 상수)
     */
    public synchronized String join(Player p, String pw) {
        if (closed) {
            return ERR_CLOSED;
        }
        if (state != RoomState.WAIT) {
            return ERR_PLAYING;
        }
        if (players.size() >= maxPlayers) {
            return ERR_FULL;
        }
        if (!password.isEmpty() && !password.equals(pw)) {
            return ERR_WRONG_PW;
        }
        if (players.contains(p)) {
            return null;    // 같은 사람이 두 번 들어오는 경우는 이미 들어온 것으로 본다
        }

        players.add(p);
        if (host == null) {
            host = p;
        }
        return null;
    }

    /*
     * 방에서 나간다. 방장이 나가면 남은 사람 중 가장 먼저 들어온 사람에게 방장을 넘긴다.
     * @return 나간 뒤 0명이 되면 true (방을 삭제해야 함)
     */
    public synchronized boolean leave(Player p) {
        players.remove(p);

        if (players.isEmpty()) {
            host = null;
            closed = true;    // 이제부터 join()은 실패 → 삭제 직전에 누가 들어오는 일을 막는다
            return true;
        }

        if (host == p) {
            host = players.get(0);   // 입장 순서상 가장 오래 있던 사람
        }
        return false;
    }

    // ===================== 전송 =====================

    /*
     * 방 안 전체에 같은 메시지를 보낸다.
     * 참가자 목록을 잠깐 복사해 두고, 실제 전송은 잠금을 푼 뒤에 한다.
     * (잠근 채로 보내면 느린 클라이언트 하나 때문에 이 방의 입장·퇴장이 모두 기다리게 되므로)
     */
    public void broadcast(String msg) {
        List<Player> targets;
        synchronized (this) {
            targets = new ArrayList<>(players);
        }
        for (Player p : targets) {
            p.send(msg);
        }
    }

    // ===================== 프로토콜 문자열 =====================

    /** /ROOM_LIST 한 칸 형식: 방번호,제목,현재/최대,상태,비번여부  예) 1,같이 해요,3/6,WAIT,N */
    public synchronized String toListString() {
        return id + "," + title + "," + players.size() + "/" + maxPlayers + ","
                + state + "," + (password.isEmpty() ? "N" : "Y");
    }

    /** /ROOM_INFO 값: 제목|최대인원|라운드|제한시간|모드|방장  예) 같이 해요|6|3|30|NORMAL|예린 */
    public synchronized String getRoomInfoString() {
        String hostName = (host == null) ? "" : host.getNickname();
        return String.join(common.Protocol.SEP,
                title, String.valueOf(maxPlayers), String.valueOf(rounds),
                String.valueOf(turnLimit), mode, hostName);
    }

    /** /PLAYERS 값: 입장 순서대로 "닉1,닉2,..." */
    public synchronized String getPlayersString() {
        List<String> names = new ArrayList<>();
        for (Player p : players) {
            names.add(p.getNickname());
        }
        return String.join(common.Protocol.LIST_SEP, names);
    }

    // ===================== getter =====================

    public int getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public int getMaxPlayers() {
        return maxPlayers;
    }

    public synchronized Player getHost() {
        return host;
    }

    public synchronized int getPlayerCount() {
        return players.size();
    }

    public synchronized RoomState getState() {
        return state;
    }
}
