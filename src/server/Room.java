package server;

import java.util.ArrayList;
import java.util.List;

/**
 * 방 하나. 참가자, 방장, 설정값, 상태를 가진다.
 * 입장·퇴장·게임 시작이 여러 스레드에서 동시에 일어날 수 있으므로
 * 상태를 바꾸는 메서드는 synchronized로 만든다.
 * ※ 2주차에 채움
 */
public class Room {

    private final int id;
    private final String title;
    private final int maxPlayers;   // 3~8
    private final int rounds;       // 1~10
    private final int turnLimit;    // 10~60초
    private final String mode;      // NORMAL / FOOL / SPY
    private final String password;  // 공개방이면 ""

    private final List<Player> players = new ArrayList<>(); // 입장 순서대로
    private Player host;
    private RoomState state = RoomState.WAIT;

    public Room(int id, String title, int maxPlayers, int rounds, int turnLimit, String mode, String password) {
        this.id = id;
        this.title = title;
        this.maxPlayers = maxPlayers;
        this.rounds = rounds;
        this.turnLimit = turnLimit;
        this.mode = mode;
        this.password = password;
    }

    /** /ROOM_LIST 한 칸 형식: 방번호,제목,현재/최대,상태,비번여부  예) 1,같이 해요,3/6,WAIT,N */
    public synchronized String toListString() {
        return id + "," + title + "," + players.size() + "/" + maxPlayers + ","
                + state + "," + (password.isEmpty() ? "N" : "Y");
    }

    // TODO(2주차) synchronized join(Player p, String pw)  : 만석·게임 중·비밀번호 확인
    // TODO(2주차) synchronized leave(Player p)            : 방장 위임, 0명이면 true 반환해서 삭제
    // TODO(2주차) synchronized broadcast(String msg)      : 방 안 전체 전송
    // TODO(2주차) getRoomInfoString()                     : /ROOM_INFO 값

    public int getId() {
        return id;
    }

    public synchronized RoomState getState() {
        return state;
    }
}
