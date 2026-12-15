package server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import common.Protocol;

/*
 * Who's Liar 서버의 시작점.
 * - 포트 5000에서 접속을 계속 받고(accept), 접속 하나마다 ClientHandler 스레드를 만든다.
 * - 접속자 목록과 방 목록을 가지고 있다.
 *
 * 실행: GUI  → java -cp out server.ServerFrame   (로그 창, 접속자 목록, 시작/종료 버튼)
 *       콘솔 → java -cp out server.Server
 */
public class Server {

    // 화면에 알려 줄 대상 (GUI로 실행할 때만 설정됨, 콘솔 실행이면 null)
    private static volatile ServerListener listener;

    // 서버 소켓과 실행 상태. stop()에서 다른 스레드가 닫을 수 있도록 필드로 둔다
    private volatile ServerSocket serverSocket;
    private volatile boolean running = false;

    // 로그인 전 접속까지 포함한 모든 접속. 서버 종료 시 전부 끊기 위해 보관
    private final Set<ClientHandler> handlers = ConcurrentHashMap.newKeySet();

    // 로그인한 사용자 목록 (닉네임 → 핸들러)
    // 여러 스레드가 동시에 넣고 빼므로 ConcurrentHashMap 사용 
    private final ConcurrentHashMap<String, ClientHandler> online = new ConcurrentHashMap<>();

    // 방 목록 (방 번호 → 방)  ※ 2주차에 사용
    private final ConcurrentHashMap<Integer, Room> rooms = new ConcurrentHashMap<>();

    // 방 번호 발급용. issueRoomId()로만 받는다 (첫 방이 1번)  ※ 2주차에 사용
    private final AtomicInteger nextRoomId = new AtomicInteger(0);

    // 접속 순서 번호 (로그용)
    private final AtomicInteger connectionCount = new AtomicInteger(0);

    // 계정 관리, 서버 전체에서 하나만 만들어 모든 ClientHandler가 같이 쓴다 (5주차부터 친구·프로필도)
    private final AccountManager accountManager;

    // 로비 방 목록 갱신 전용 스레드 (3주차, 최예린). 데몬이라 서버가 꺼질 때 같이 끝난다
    private final ExecutorService lobbyNotifier = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "lobby-notifier");
        t.setDaemon(true);
        return t;
    });
    private final AtomicBoolean lobbyUpdatePending = new AtomicBoolean(false);

    public Server() {
        this("accounts.txt", "friends.txt");
    }

    // 테스트가 실제 accounts.txt, friends.txt를 건드리지 않게 파일 이름을 받는 생성자를 따로 둔다
    public Server(String accountsFile, String friendsFile) {
        accountManager = new AccountManager(accountsFile, friendsFile);
    }

    public static void main(String[] args) {
        new Server().start();
    }

    /*
     * 서버 소켓을 열고 접속을 계속 받는다. stop()이 불릴 때까지 돌아오지 않는다.
     * GUI에서는 화면이 멈추지 않도록 별도 스레드에서 실행한다. (ServerFrame 참고)
     */
    public void start() {
        try {
            // 접속 대기 줄 50(기본) → 1000: 수백 명이 한꺼번에 접속하면 줄이 넘쳐 1~2초씩 늦어졌다 (4주차 예린 부하 테스트)
            serverSocket = new ServerSocket(Protocol.PORT, 1000);
        } catch (IOException e) {
            // 포트 5000을 이미 다른 프로그램(또는 이미 켜진 서버)이 쓰는 경우 등
            log("서버 시작 실패 (포트 " + Protocol.PORT + "): " + e.getMessage());
            notifyRunning(); // 화면의 시작 버튼을 다시 켜기 위해 '꺼짐' 상태를 알림
            return;
        }

        running = true;
        notifyRunning();
        log("서버 시작. 포트: " + Protocol.PORT);

        try {
            while (running) {
                Socket socket = serverSocket.accept(); // 접속이 올 때까지 대기
                int no = connectionCount.incrementAndGet();
                log("새 접속 #" + no + " from " + socket.getRemoteSocketAddress());

                // 접속 하나당 스레드 하나
                ClientHandler handler = new ClientHandler(socket, this, no);
                handlers.add(handler);
                new Thread(handler, "client-" + no).start();
            }
        } catch (IOException e) {
            // stop()이 서버 소켓을 닫으면 accept()에서 예외가 나며 반복이 끝난다 → 정상 종료
            if (running) {
                log("서버 소켓 오류: " + e.getMessage());
            }
        } finally {
            running = false;
            closeServerSocket();
            notifyRunning();
        }
    }

    // 서버를 끈다. 서버 소켓을 닫아 accept() 대기를 깨우고, 모든 접속을 끊는다.
    public void stop() {
        if (!running) {
            return;
        }
        running = false;
        closeServerSocket();

        // 반복 중에 목록이 바뀌어도 되도록 복사본으로 돌린다
        for (ClientHandler h : new ArrayList<>(handlers)) {
            h.disconnect();
        }
        // 로비 갱신 스레드도 끝낸다 (5주차 점검). 서버 화면에서 껐다 켜면 Server를 새로 만들므로,
        // 끝내지 않으면 껐다 켤 때마다 이전 서버의 스레드가 하나씩 남는다
        lobbyNotifier.shutdownNow();
        log("서버 종료. 모든 접속을 끊었습니다.");
    }

    public boolean isRunning() {
        return running;
    }

    private void closeServerSocket() {
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException e) {
            // 이미 닫힌 경우 무시
        }
    }

    // 접속이 끝난 핸들러를 목록에서 뺀다. (ClientHandler.disconnect에서 호출)
    public void removeHandler(ClientHandler handler) {
        handlers.remove(handler);
    }

    // ===================== 접속자 관리 =====================

    /*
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
            notifyOnline();
        }
        return added;
    }

    /*
     * 접속자 목록에서 뺀다.
     * remove(key, value)로 "내 핸들러일 때만" 지워서, 혹시 모를 다른 접속의 등록을 지우지 않게 한다.
     */
    public void removeOnline(String nickname, ClientHandler handler) {
        if (online.remove(nickname, handler)) {
            log(nickname + " 접속 종료. 현재 접속자 " + online.size() + "명");
            notifyOnline();
        }
    }

    // ===================== 닉네임 변경 (5주차) =====================

    /*
     * 닉네임을 바꾸기 전에 새 닉네임을 접속자 목록에 먼저 잡아 둔다.
     * 계정을 바꾸는 사이에 다른 사람이 새 닉네임으로 로그인하거나 바꾸는 것을 막기 위해서다.
     * 이때는 옛 닉네임과 새 닉네임이 모두 이 핸들러를 가리킨다.
     * @return 새 닉네임이 이미 접속 중이면 false
     */
    public boolean reserveNickname(String newNick, ClientHandler handler) {
        return online.putIfAbsent(newNick, handler) == null;
    }

    // 닉네임 변경 성공: 옛 닉네임을 목록에서 뺀다
    public void finishRename(String oldNick, String newNick, ClientHandler handler) {
        online.remove(oldNick, handler);
        log(oldNick + " → " + newNick + " 닉네임 변경");
        notifyOnline();
    }

    // 닉네임 변경 실패: 잡아 둔 새 닉네임을 다시 뺀다
    public void cancelRename(String newNick, ClientHandler handler) {
        online.remove(newNick, handler);
    }

    // ===================== 친구 알림 (5주차) =====================

    public boolean isOnline(String nickname) {
        return online.containsKey(nickname);
    }

    // /FRIEND_LIST|닉:ON,닉:OFF,…|받은요청1,받은요청2,…
    public String friendListMessage(String nickname) {
        List<String> parts = new ArrayList<>();
        for (String f : accountManager.friendsOf(nickname)) {
            parts.add(f + Protocol.SCORE_SEP + (isOnline(f) ? Protocol.ON : Protocol.OFF));
        }
        return Protocol.make(Protocol.FRIEND_LIST, String.join(Protocol.LIST_SEP, parts),
                String.join(Protocol.LIST_SEP, accountManager.requestsTo(nickname)));
    }

    // 접속 중이면 친구 목록을 새로 보낸다. 오프라인이면 다음에 로그인할 때 받는다
    public void sendFriendList(String nickname) {
        ClientHandler h = online.get(nickname);
        if (h != null) {
            h.send(friendListMessage(nickname));
        }
    }

    // 이 사람의 접속 상태나 닉네임이 바뀌었을 때, 접속 중인 친구들의 친구 목록을 갱신한다
    public void notifyFriendsOf(String nickname) {
        if (!running) {
            return;   // 서버를 끄는 중이면 어차피 모두 끊기므로 보내지 않는다
        }
        for (String f : accountManager.friendsOf(nickname)) {
            sendFriendList(f);
        }
    }

    public ClientHandler findOnline(String nickname) {
        return online.get(nickname);
    }

    public int getOnlineCount() {
        return online.size();
    }

    public AccountManager getAccountManager() {
        return accountManager;
    }

    // ===================== AI 봇 (6주차, 현규) =====================
    /*
     * 방장이 /BOT_ADD를 보내면 서버가 이 컴퓨터 안에서 봇(bot.BotClient)을 하나 띄워 localhost로 접속시킨다.
     * 봇은 사람과 같은 소켓·같은 메시지로 게임을 하고, 계정이 없어서 전적·친구에 남지 않는다.
     *
     * 1) reserveBot(): 이름(봇탐정N)과 사진 번호를 정해 "들어올 예정" 목록에 넣는다
     * 2) launchBot(): 봇 스레드 시작 → 봇이 /BOT_LOGIN|이름|토큰|방번호 를 보낸다
     * 3) ClientHandler가 토큰과 예정 목록을 확인하고(takePendingBot) 방에 넣는다
     * 토큰은 서버가 켜질 때마다 새로 만드는 비밀 값이라, 사람이 /BOT_LOGIN을 흉내 내도 들어올 수 없다.
     */
    private final String botToken = java.util.UUID.randomUUID().toString();
    private final java.util.Map<String, Integer> pendingBots = new java.util.HashMap<>();      // 봇 이름 → 들어갈 방 번호 (this로 잠금)
    private final ConcurrentHashMap<String, Integer> botAvatars = new ConcurrentHashMap<>();   // 봇 이름 → 사진 번호
    private static final int MAX_BOT_NO = 99;   // 봇탐정1 ~ 봇탐정99 (닉네임 8자 제한 안)

    public boolean isBotToken(String token) {
        return botToken.equals(token);
    }

    /*
     * 봇 한 명 자리 잡기. 방이 꽉 찼으면(들어올 예정인 봇 포함) null.
     * 여러 번 빠르게 눌러도 같은 이름·자리를 두 번 주지 않도록 서버 잠금 안에서 정한다.
     */
    public synchronized String reserveBot(Room room) {
        int pendingHere = 0;
        java.util.Set<Integer> used = new java.util.HashSet<>();
        for (java.util.Map.Entry<String, Integer> e : pendingBots.entrySet()) {
            if (e.getValue() == room.getId()) {
                pendingHere++;
                used.add(avatarOf(e.getKey()));
            }
        }
        if (room.getPlayerCount() + pendingHere >= room.getMaxPlayers()) {
            return null;
        }

        String name = null;
        for (int n = 1; n <= MAX_BOT_NO; n++) {
            String candidate = Protocol.BOT_PREFIX + n;
            if (!online.containsKey(candidate) && !pendingBots.containsKey(candidate)) {
                name = candidate;
                break;
            }
        }
        if (name == null) {
            return null;
        }

        // 사진: 방 사람들(과 들어올 봇)이 안 쓰는 번호 중 무작위, 다 쓰였으면 아무거나
        for (String nick : room.getNicknames()) {
            used.add(avatarOf(nick));
        }
        List<Integer> free = new ArrayList<>();
        for (int a = 1; a <= Protocol.AVATAR_COUNT; a++) {
            if (!used.contains(a)) {
                free.add(a);
            }
        }
        java.util.Random random = java.util.concurrent.ThreadLocalRandom.current();
        int avatar = free.isEmpty()
                ? random.nextInt(Protocol.AVATAR_COUNT) + 1
                : free.get(random.nextInt(free.size()));

        pendingBots.put(name, room.getId());
        botAvatars.put(name, avatar);
        return name;
    }

    // 봇이 /BOT_LOGIN 했을 때: 예정 목록에 이 이름·방으로 있으면 꺼내고 true
    public synchronized boolean takePendingBot(String name, int roomId) {
        Integer expected = pendingBots.get(name);
        if (expected == null || expected != roomId) {
            return false;
        }
        pendingBots.remove(name);
        return true;
    }

    // 봇이 접속하지 못했거나 나갔을 때 이름·사진을 돌려놓는다
    public synchronized void releaseBot(String name) {
        pendingBots.remove(name);
        botAvatars.remove(name);
    }

    // 봇 스레드를 띄운다. 접속에 실패하면 자리를 돌려놓는다
    public void launchBot(String name, int roomId) {
        bot.BotClient client = new bot.BotClient(name, botToken, roomId, () -> releaseBot(name));
        Thread t = new Thread(client, "bot-" + name);
        t.setDaemon(true);   // 서버가 꺼질 때 봇 때문에 프로그램이 안 끝나는 일이 없게
        t.start();
        log("봇 " + name + " 띄움 → " + roomId + "번 방");
    }

    // 프로필 사진 번호: 봇이면 봇에게 정한 번호, 사람이면 계정에 저장된 번호
    public int avatarOf(String nickname) {
        Integer bot = botAvatars.get(nickname);
        return bot != null ? bot : accountManager.getAvatar(nickname);
    }

    // ===================== 전송 =====================

    // 정해진 대상들에게 같은 메시지를 보낸다. 
    public void broadcast(Collection<ClientHandler> targets, String msg) {
        for (ClientHandler h : targets) {
            h.send(msg);
        }
    }

    // 로그인한 모든 사람에게 보낸다. 
    public void broadcastAll(String msg) {
        broadcast(online.values(), msg);
    }

    // ===================== 방 (2주차) =====================

    // /ROOM_LIST 응답용 문자열. 방이 없으면 빈 문자열 → "/ROOM_LIST|" */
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

    // 새 방 번호를 발급한다. 
    public int issueRoomId() {
        return nextRoomId.incrementAndGet();
    }

    /*
     * 방을 만들고 만든 사람을 첫 참가자(방장)로 넣은 뒤 방 목록에 등록한다. (2주차, 최예린)
     * 방장을 먼저 넣고 나서 목록에 올리는 이유: 목록에 0명짜리 방이 잠깐이라도 보이면
     * 다른 사람이 먼저 들어와 방장이 바뀔 수 있기 때문
     */
    public Room createRoom(String title, int maxPlayers, int rounds, int turnLimit,
                           String mode, String password, Player creator) {
        Room room = new Room(issueRoomId(), title, maxPlayers, rounds, turnLimit, mode, password);
        room.join(creator, password);   // 새 방이라 실패할 일이 없음 (0명, 대기 중, 비밀번호 같음)
        room.setOnListChange(this::roomListChanged);   // 이후 인원·상태가 바뀌면 로비 갱신 (3주차)
        rooms.put(room.getId(), room);
        roomListChanged();   // 로비에 새 방 보이게
        log(room.getId() + "번 방 생성: " + title + " (방장 " + creator.getNickname() + ")");
        return room;
    }

    /*
     * 로비 방 목록 자동 갱신 (3주차, 최예린)
     * 방이 생기거나, 인원이 바뀌거나, 게임이 시작·종료되거나, 방이 사라지면 Room/Server가 이 함수를 부른다.
     * 로비에 있는 사람(로그인했고 방에 안 들어간 사람)에게 새 /ROOM_LIST를 보낸다.
     *
     * 실제 전송은 전용 스레드 하나가 맡는다.
     *  - 부르는 쪽이 방을 잠근 채로 불러도, 목록을 만들 때 다른 방들을 잠그므로 그 자리에서 하면
     *    두 방이 서로를 기다리며 멈출 수 있다 (교착 상태). 다른 스레드로 넘기면 이 문제가 없다.
     *  - 짧은 시간에 여러 번 불려도 아직 안 보낸 갱신이 있으면 하나로 합쳐서 한 번만 보낸다.
     */
    public void roomListChanged() {
        if (!running) {
            return;   // 서버를 끄는 중에는 보내지 않는다 (갱신 스레드가 이미 끝났을 수 있음)
        }
        if (lobbyUpdatePending.compareAndSet(false, true)) {
            lobbyNotifier.execute(() -> {
                lobbyUpdatePending.set(false);   // 보내기 직전에 내려서, 보내는 중에 생긴 변화는 다음 번에 다시 보냄
                String msg = Protocol.make(Protocol.ROOM_LIST, getRoomListString());
                for (ClientHandler h : online.values()) {
                    if (h.getCurrentRoom() == null) {
                        h.send(msg);
                    }
                }
            });
        }
    }

    // 방 번호로 방을 찾는다. 없으면 null
    public Room findRoom(int id) {
        return rooms.get(id);
    }

    // 방 목록에서 뺀다. 마지막 사람이 나갔을 때 ClientHandler.leaveCurrentRoom()이 부른다
    public void removeRoom(int id) {
        if (rooms.remove(id) != null) {
            roomListChanged();   // 로비에서 방이 사라지게
        }
    }

    // ===================== 로그 =====================

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    /*
     * 로그를 콘솔에 찍고, GUI가 있으면 화면에도 보낸다.
     * 여러 스레드가 동시에 찍어도 줄이 섞이지 않게 synchronized
     */
    public static synchronized void log(String msg) {
        String line = "[" + LocalTime.now().format(TIME) + "] " + msg;
        System.out.println(line);
        ServerListener l = listener;
        if (l != null) {
            l.onLog(line);
        }
    }

    // ===================== 화면 알림 (서버 GUI) =====================

    // 서버 화면을 등록한다. (ServerFrame에서 호출)
    public static void setListener(ServerListener l) {
        listener = l;
    }

    // 접속자 목록이 바뀌었음을 화면에 알린다. 닉네임을 가나다순으로 정렬해서 보낸다 
    private void notifyOnline() {
        ServerListener l = listener;
        if (l != null) {
            List<String> names = new ArrayList<>(online.keySet());
            Collections.sort(names);
            l.onOnlineChanged(names);
        }
    }

    private void notifyRunning() {
        ServerListener l = listener;
        if (l != null) {
            l.onRunningChanged(running);
        }
    }
}
