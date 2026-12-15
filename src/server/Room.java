package server;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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

    // 방 목록에 보이는 값(인원, 상태)이 바뀌면 부르는 함수 (3주차, 로비 자동 갱신)
    // Server.createRoom()이 넣어 준다. 실제 전송은 서버가 별도 스레드에서 하므로 잠금 안에서 불러도 안전하다
    private volatile Runnable onListChange;

    // 게임이 끝난 뒤 최종 순위 화면에서 대기실로 돌아오기를 기다리는 시간
    public static final long RESULT_WAIT_MILLIS = 15_000;

    // 아직 최종 순위 화면에 있는 사람. 비어야 새 게임을 시작할 수 있다
    private final Set<Player> viewingResult = new HashSet<>();
    private long resultDeadline;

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
        notifyListChange();   // 인원이 바뀌었으니 로비 목록 갱신
        return null;
    }

    /*
     * AI 봇 입장 (6주차, 현규). 방장이 /BOT_ADD로 넣은 봇이라 비밀번호는 보지 않는다.
     * 봇은 방장이 될 수 없으므로 host는 건드리지 않는다 (방장이 있는 방에만 봇을 넣을 수 있다).
     */
    public synchronized String joinBot(Player p) {
        if (closed || host == null) {
            return ERR_CLOSED;
        }
        if (state != RoomState.WAIT) {
            return ERR_PLAYING;
        }
        if (players.size() >= maxPlayers) {
            return ERR_FULL;
        }
        if (!players.contains(p)) {
            players.add(p);
            notifyListChange();
        }
        return null;
    }

    // 방에 있는 봇 목록 (봇 빼기·정리용 복사본)
    public synchronized List<Player> getBots() {
        List<Player> bots = new ArrayList<>();
        for (Player p : players) {
            if (p.isBot()) {
                bots.add(p);
            }
        }
        return bots;
    }

    // 사람(봇이 아닌 참가자) 수
    public synchronized int getHumanCount() {
        int n = 0;
        for (Player p : players) {
            if (!p.isBot()) {
                n++;
            }
        }
        return n;
    }

    // 사람이 쓰는 프로필 번호와 겹치지 않는 사진을 고르려고 쓴다
    public synchronized List<String> getNicknames() {
        List<String> names = new ArrayList<>();
        for (Player p : players) {
            names.add(p.getNickname());
        }
        return names;
    }

    /*
     * 방에서 나간다. 방장이 나가면 남은 사람 중 가장 먼저 들어온 사람에게 방장을 넘긴다.
     * @return 나간 뒤 사람이 0명이 되면 true (방을 삭제해야 함. 봇만 남았으면 봇도 정리해야 함)
     */
    public synchronized boolean leave(Player p) {
        players.remove(p);
        viewingResult.remove(p);   // 결과 화면에서 바로 나간 사람 때문에 시작이 막히지 않게

        // 사람이 한 명도 안 남으면(봇만 남아도) 방을 닫는다. 남은 봇은 ClientHandler가 정리한다 (6주차)
        Player firstHuman = null;
        for (Player q : players) {
            if (!q.isBot()) {
                firstHuman = q;
                break;
            }
        }
        if (firstHuman == null) {
            host = null;
            closed = true;    // 이제부터 join()은 실패 → 삭제 직전에 누가 들어오는 일을 막는다
            return true;
        }

        if (host == p) {
            host = firstHuman;   // 입장 순서상 가장 오래 있던 사람. 봇은 방장이 될 수 없다 (6주차)
        }
        notifyListChange();   // 0명이 된 경우는 Server.removeRoom()이 알리므로 여기서는 남은 사람이 있을 때만
        return false;
    }

    // ===================== 게임 상태 (3주차) =====================

    /*
     * 게임 시작: 대기 중 → 게임 중. 이때부터 join()은 "게임 중인 방입니다"로 거부된다.
     * @return 바꿨으면 true. 이미 게임 중이거나 삭제된 방이면 false (시작이 두 번 되는 것을 막음)
     */
    public synchronized boolean startGame() {
        if (closed || state != RoomState.WAIT) {
            return false;
        }
        state = RoomState.PLAY;
        notifyListChange();   // 로비에 "게임 중"으로 보이게
        return true;
    }

    // 게임 종료: 게임 중 → 대기 중. 다시 입장할 수 있지만, 최종 순위를 보는 사람이 남아 있으면 새 게임은 막는다
    public synchronized void endGame() {
        endGame(RESULT_WAIT_MILLIS);
    }

    // 테스트에서 결과 화면 대기 15초를 기다리지 않으려고 대기 시간을 받는 버전을 따로 둔다
    public synchronized void endGame(long waitMillis) {
        if (state == RoomState.PLAY) {
            state = RoomState.WAIT;
            // 게임이 끝나는 순간 모두 최종 순위 화면에 있으므로 전원을 넣고, 돌아올 때마다 뺀다
            viewingResult.clear();
            viewingResult.addAll(players);
            resultDeadline = System.currentTimeMillis() + waitMillis;
            notifyListChange();
        }
    }

    // ===================== 결과 화면 복귀 (3주차 테스트 후 추가) =====================

    // /BACK_TO_ROOM: 최종 순위 화면에서 대기실로 돌아왔다
    public synchronized void backToRoom(Player p) {
        viewingResult.remove(p);
    }

    /*
     * 모두 대기실로 돌아왔는지. 방장이 게임을 시작하기 전에 확인한다.
     * 한 사람이 자리를 비워 방이 영영 시작 못 하는 일이 없도록, 정해진 시간이 지나면 남은 사람도 돌아온 것으로 본다.
     * (클라이언트도 같은 시간이 지나면 저절로 대기실로 이동한다)
     */
    public synchronized boolean isEveryoneBack() {
        if (!viewingResult.isEmpty() && System.currentTimeMillis() >= resultDeadline) {
            viewingResult.clear();
        }
        return viewingResult.isEmpty();
    }

    // 시작 거부 안내("N명이 아직 결과 화면")에 쓰려고 둔다
    public synchronized int countViewingResult() {
        isEveryoneBack();   // 시간이 지났으면 먼저 비운 뒤 센다
        return viewingResult.size();
    }

    public void setOnListChange(Runnable r) {
        onListChange = r;
    }

    private void notifyListChange() {
        Runnable r = onListChange;
        if (r != null) {
            r.run();
        }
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

    // /ROOM_LIST 한 칸 형식: 방번호,제목,현재/최대,상태,비번여부,모드
    public synchronized String toListString() {
        return id + "," + title + "," + players.size() + "/" + maxPlayers + ","
                + state + "," + (password.isEmpty() ? "N" : "Y") + "," + mode;
    }

    // /ROOM_INFO 값: 제목|최대인원|라운드|제한시간|모드|방장  예) 같이 해요|6|3|30|NORMAL|예린
    public synchronized String getRoomInfoString() {
        String hostName = (host == null) ? "" : host.getNickname();
        return String.join(common.Protocol.SEP,
                title, String.valueOf(maxPlayers), String.valueOf(rounds),
                String.valueOf(turnLimit), mode, hostName);
    }

    // /PLAYERS 값: 입장 순서대로 "닉1,닉2,..."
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

    public int getRounds() {
        return rounds;
    }

    public int getTurnLimit() {
        return turnLimit;
    }

    public String getMode() {
        return mode;
    }

    // 참가자 목록의 복사본 (입장 순서). 복사본이라 받은 쪽이 바꿔도 방에는 영향이 없다
    public synchronized List<Player> getPlayers() {
        return new ArrayList<>(players);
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
