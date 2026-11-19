package server;

import java.util.concurrent.ConcurrentHashMap;

import common.Protocol;

/*
 * 게임 시작 카운트다운 (2주차 6일차, 조현규)
 * - 방장의 /GAME_START가 승인되면 start(room)으로 시작한다. (정원이 차도 자동 시작은 하지 않음)
 * - 방 전체에 1초마다 /COUNTDOWN|5 → 4 → 3 → 2 → 1 을 보낸다.
 * - 도중에 누가 나가면 cancel(room)으로 멈추고 /COUNTDOWN|0 을 보낸다 (0 = 취소).
 * - 끝까지 가면 게임을 시작한다 (실제 게임 진행은 3주차).
 *
 * Room.java(예린 담당)를 고치지 않으려고, 방별 카운트다운은 이 클래스 안의 Map에 보관한다.
 * 한 방에 카운트다운은 하나만 돌 수 있다.
 */
public class Countdown implements Runnable {

    public static final int SECONDS = 5;

    // 방 → 지금 돌고 있는 카운트다운. 여러 스레드가 동시에 넣고 빼므로 ConcurrentHashMap
    private static final ConcurrentHashMap<Room, Countdown> running = new ConcurrentHashMap<>();

    private final Room room;
    private volatile boolean cancelled = false;
    private Thread thread;

    private Countdown(Room room) {
        this.room = room;
    }

    /*
     * 카운트다운 시작.
     * @return 시작했으면 true, 이 방에서 이미 돌고 있으면 false
     */
    public static boolean start(Room room) {
        Countdown cd = new Countdown(room);
        // putIfAbsent: "이미 있는지 확인 + 등록"을 한 번에 → 두 번 눌러도 하나만 시작
        if (running.putIfAbsent(room, cd) != null) {
            return false;
        }
        cd.thread = new Thread(cd, "Countdown-" + room.getId());
        cd.thread.setDaemon(true);   // 서버가 꺼질 때 이 스레드 때문에 안 꺼지는 일이 없게
        cd.thread.start();
        return true;
    }

    /*
     * 이 방의 카운트다운을 취소한다. 돌고 있지 않으면 아무것도 안 한다.
     * 누가 방을 나갈 때(ClientHandler.leaveCurrentRoom) 부른다.
     */
    public static void cancel(Room room) {
        Countdown cd = running.remove(room);
        if (cd == null) {
            return;
        }
        cd.cancelled = true;
        cd.thread.interrupt();   // sleep 중이면 바로 깨우기
        room.broadcast(Protocol.make(Protocol.COUNTDOWN, "0"));
        ClientHandler.broadcastSystem(room, "참가자가 나가서 게임 시작이 취소되었습니다.");
        Server.log(room.getId() + "번 방 카운트다운 취소");
    }

    // 이 방에서 카운트다운이 돌고 있는지
    public static boolean isRunning(Room room) {
        return running.containsKey(room);
    }

    @Override
    public void run() {
        try {
            for (int sec = SECONDS; sec >= 1; sec--) {
                if (cancelled) {
                    return;
                }
                room.broadcast(Protocol.make(Protocol.COUNTDOWN, String.valueOf(sec)));
                Thread.sleep(1000);
            }
        } catch (InterruptedException e) {
            return;   // cancel()이 깨운 경우
        }

        // 끝나는 순간에 cancel()이 같이 불릴 수 있으므로, Map에서 "내가" 빠지는 데 성공한 경우만 시작
        if (!running.remove(room, this)) {
            return;
        }
        onFinished();
    }

    // 카운트다운이 끝났을 때
    private void onFinished() {
        Server.log(room.getId() + "번 방 게임 시작");
        // TODO(3주차) 방 상태를 PLAY로 바꾸고 첫 라운드 시작 (/ROUND → /CARD_START ...)
        //   지금은 게임 진행이 없어서 상태를 PLAY로 바꾸면 방이 계속 "게임 중"으로 남으므로 알림만 보낸다.
        ClientHandler.broadcastSystem(room, "게임을 시작합니다! (게임 진행은 3주차에 추가 예정)");
    }
}
