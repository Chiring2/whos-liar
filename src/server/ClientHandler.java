package server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

import common.Protocol;

/*
 * 클라이언트 한 명을 담당하는 스레드
 * - readLine()으로 메시지를 한 줄씩 받아서 handle()에서 명령어별로 처리한다.
 * - 연결이 끊기면(예외 또는 null) finally에서 disconnect()로 정리한다.
 */
public class ClientHandler implements Runnable {

    private final Socket socket;
    private final Server server;
    private final int no;           // 접속 번호 (로그용)

    private BufferedReader in;
    private PrintWriter out;

    private volatile String nickname;   // 로그인 전에는 null
    // 방 브로드캐스트·방장 위임처럼 다른 스레드도 읽으므로 volatile
    private volatile Room currentRoom;  // 로비에 있으면 null  ※ 2주차
    private volatile Player player;     // 방에 들어가면 생성    ※ 2주차

    private volatile boolean closed = false; // disconnect()가 두 번 실행되지 않게 (서버 종료 시 다른 스레드가 바꿈)

    // 서버가 띄운 AI 봇의 접속이면 true (6주차). /BOT_LOGIN에 성공했을 때만 켜진다
    private volatile boolean bot = false;

    public ClientHandler(Socket socket, Server server, int no) {
        this.socket = socket;
        this.server = server;
        this.no = no;
    }

    @Override
    public void run() {
        try {
            // 짧은 메시지를 모았다가 보내지 않고 바로 보낸다 (Nagle 끄기). 채팅이 가끔 40ms쯤 늦던 원인 (4주차 예린 부하 테스트)
            socket.setTcpNoDelay(true);
            // 입출력 모두 UTF-8 지정 (한글 깨짐 방지)
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), Protocol.ENCODING));
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), Protocol.ENCODING), true);

            String line;
            while ((line = readLimitedLine(in)) != null) {   // 상대가 연결을 끊으면 null
                if (line.isEmpty()) {
                    continue;
                }
                Server.log(who() + " → " + maskPassword(line));
                handle(line);
            }
        } catch (LineTooLongException e) {
            // 아주 긴 한 줄로 서버 메모리를 쓰게 하는 것을 막기 위해 연결을 끊기
            Server.log(who() + " 너무 긴 메시지 → 연결 종료");
            sendError("메시지가 너무 깁니다 (최대 " + Protocol.MAX_LINE + "자)");
        } catch (IOException e) {
            // 서버 종료 버튼으로 이미 끊은 경우(closed)는 정상 종료라 오류로 찍지 않기
            if (!closed) {
                Server.log(who() + " 연결 오류: " + e.getMessage());
            }
        } finally {
            disconnect();
        }
    }

    // ===================== 한 줄 읽기 =====================

    // 한 줄이 MAX_LINE을 넘었을 때 
    private static class LineTooLongException extends IOException {
        LineTooLongException() {
            super("메시지가 너무 깁니다");
        }
    }

    /*
     * readLine()처럼 한 줄을 읽되, Protocol.MAX_LINE을 넘으면 LineTooLongException을 던진다.
     * (readLine()은 길이 제한이 없어서, 줄바꿈 없이 계속 보내면 서버 메모리가 계속 늘어난다) 
     * 연결이 끝났으면 null
     */
    private String readLimitedLine(BufferedReader reader) throws IOException {
        StringBuilder sb = new StringBuilder();
        int c;
        while ((c = reader.read()) != -1) {
            if (c == '\n') {
                int len = sb.length();
                if (len > 0 && sb.charAt(len - 1) == '\r') {
                    sb.setLength(len - 1);   // \r\n 줄바꿈이면 \r 제거
                }
                return sb.toString();
            }
            if (sb.length() >= Protocol.MAX_LINE) {
                throw new LineTooLongException();
            }
            sb.append((char) c);
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    // ===================== 메시지 처리 =====================

    // 받은 한 줄을 명령어별로 나눠 처리
    private void handle(String line) {
        String cmd = Protocol.command(line);

        // 로그인 전에는 /LOGIN, /REGISTER (그리고 서버가 띄운 봇의 /BOT_LOGIN) 외의 명령을 처리하지 않기
        if (nickname == null && !cmd.equals(Protocol.LOGIN) && !cmd.equals(Protocol.REGISTER)
                && !cmd.equals(Protocol.BOT_LOGIN)) {
            sendError("로그인이 필요합니다");
            return;
        }

        // 봇은 게임에 필요한 명령만 쓸 수 있다 (방 만들기, 마이페이지, 봇 추가 같은 건 사람만) (6주차)
        if (bot && !isBotCommand(cmd)) {
            sendError("봇이 쓸 수 없는 명령입니다: " + cmd);
            return;
        }

        switch (cmd) {
            case Protocol.REGISTER: {
                // /REGISTER|닉네임|비밀번호
                String[] v = Protocol.split(line, 3);
                if (v.length < 3) {
                    send(Protocol.make(Protocol.REGISTER_FAIL, "형식이 올바르지 않습니다"));
                    return;
                }
                handleRegister(v[1], v[2]);
                break;
            }

            case Protocol.LOGIN: {
                // /LOGIN|닉네임|비밀번호
                String[] v = Protocol.split(line, 3);
                if (v.length < 3) {
                    send(Protocol.make(Protocol.LOGIN_FAIL, "형식이 올바르지 않습니다"));
                    return;
                }
                handleLogin(v[1], v[2]);
                break;
            }

            case Protocol.ROOM_LIST:
                send(Protocol.make(Protocol.ROOM_LIST, server.getRoomListString()));
                break;

            // ----- AI 봇 (6주차, 현규) -----
            case Protocol.BOT_LOGIN: {
                // /BOT_LOGIN|봇닉네임|토큰|방번호  (서버 안에서 띄운 봇만 보낸다)
                String[] v = Protocol.split(line, 4);
                if (v.length < 4) {
                    send(Protocol.make(Protocol.LOGIN_FAIL, "형식이 올바르지 않습니다"));
                    return;
                }
                handleBotLogin(v[1], v[2], v[3]);
                break;
            }

            case Protocol.BOT_ADD:
                handleBotAdd();
                break;

            case Protocol.BOT_REMOVE: {
                // /BOT_REMOVE|봇닉네임
                String[] v = Protocol.split(line, 2);
                handleBotRemove(v.length < 2 ? "" : v[1].trim());
                break;
            }

            // ----- 방 관리 (2주차, 예린) -----
            case Protocol.ROOM_CREATE: {
                // /ROOM_CREATE|제목|최대인원|라운드|제한시간|모드|비밀번호  (공개방이면 비밀번호 칸이 빈 값)
                String[] v = Protocol.split(line, 7);
                if (v.length < 7) {
                    sendError("방 생성 형식이 올바르지 않습니다");
                    return;
                }
                handleRoomCreate(v[1], v[2], v[3], v[4], v[5], v[6]);
                break;
            }

            case Protocol.ROOM_JOIN: {
                // /ROOM_JOIN|방번호|비밀번호  (옛 클라이언트가 /ROOM_JOIN|1 만 보내도 공개방이면 들어가게 함)
                String[] v = Protocol.split(line, 3);
                if (v.length < 2) {
                    send(Protocol.make(Protocol.ROOM_JOIN_FAIL, "형식이 올바르지 않습니다"));
                    return;
                }
                handleRoomJoin(v[1], v.length < 3 ? "" : v[2]);
                break;
            }

            case Protocol.ROOM_LEAVE:
                handleRoomLeave();
                break;

            // ----- 방 안 채팅·게임 시작 (현규 담당) -----
            case Protocol.CHAT: {
                // /CHAT|내용  (내용에 | 가 있어도 잘리지 않게 2개로만 나눔)
                String[] v = Protocol.split(line, 2);
                handleChat(v.length < 2 ? "" : v[1]);
                break;
            }

            case Protocol.GAME_START:
                handleGameStart();
                break;

            // 최종 순위 화면에서 "대기실로 돌아가기" (3주차 테스트 후 추가, 현규)
            case Protocol.BACK_TO_ROOM:
                handleBackToRoom();
                break;

            // ----- 게임 진행 (3주차, 현규) -----
            // 값이 하나뿐이라 모두 2개로만 나눈다 (발언·정답 내용에 | 가 있어도 잘리지 않게)
            case Protocol.CARD_PICK:
            case Protocol.SPEAK:
            case Protocol.VOTE:
            case Protocol.GUESS: {
                String[] v = Protocol.split(line, 2);
                handleGameAction(cmd, v.length < 2 ? "" : v[1]);
                break;
            }

            // ----- 마이페이지 (5주차, 현규) -----
            case Protocol.RECORD_REQ:
            case Protocol.NICK_CHANGE:
            case Protocol.AVATAR:
            case Protocol.FRIEND_ADD:
            case Protocol.FRIEND_ACCEPT:
            case Protocol.FRIEND_REJECT:
            case Protocol.FRIEND_REMOVE:
            case Protocol.FRIEND_LIST:
                handleMyPage(cmd, line);
                break;

            default:
                sendError("알 수 없는 명령입니다: " + cmd);
                break;
        }
    }

    /*
     * 회원가입 처리 순서: 이미 로그인 확인 → 형식 검사(닉네임·비밀번호 규칙) → 계정 등록(AccountManager)
     * 가입만 하고 로그인은 시키지 않는다. 클라이언트는 /REGISTER_OK를 받으면 로그인 화면으로 돌아간다.
     */
    private void handleRegister(String rawNick, String pw) {
        if (nickname != null) {
            sendError("이미 로그인했습니다");
            return;
        }

        String nick = rawNick.trim(); // 앞뒤 공백은 서버가 제거 후 검증

        // 1) 형식 검사 (가입할 때만 규칙을 엄격하게 본다)
        String formatError = checkRegisterFormat(nick, pw);
        if (formatError != null) {
            send(Protocol.make(Protocol.REGISTER_FAIL, formatError));
            return;
        }

        // 2) 계정 등록 : 이미 있는 닉네임이면 실패
        String registerError = server.getAccountManager().register(nick, pw);
        if (registerError != null) {
            send(Protocol.make(Protocol.REGISTER_FAIL, registerError));
            return;
        }

        send(Protocol.REGISTER_OK);
    }

    /*
     * 로그인 처리 순서: 이미 로그인 확인 → 빈 값 확인 → 계정 확인(AccountManager) → 중복 접속 확인
     * 중복 접속 확인을 마지막에 두는 이유: 비밀번호가 맞은 사람만 접속자 목록에 등록하기 위해
     * 가입하지 않은 닉네임은 AccountManager가 "존재하지 않는 닉네임입니다"로 거절
     */
    private void handleLogin(String rawNick, String pw) {
        if (nickname != null) {
            sendError("이미 로그인했습니다");
            return;
        }

        String nick = rawNick.trim(); // 앞뒤 공백은 서버가 제거 후 검증

        // 1) 빈 값 확인. 규칙 검사는 가입할 때 이미 했으므로 여기서는 하지 않는다
        //    (규칙에 안 맞는 닉네임은 가입이 안 됐으니 어차피 "존재하지 않는 닉네임"이 된다)
        if (nick.isEmpty() || pw.isEmpty()) {
            send(Protocol.make(Protocol.LOGIN_FAIL, "닉네임과 비밀번호를 입력해 주세요"));
            return;
        }

        // 2) 계정 확인 : 없는 닉네임, 틀린 비밀번호면 실패
        String accountError = server.getAccountManager().login(nick, pw);
        if (accountError != null) {
            send(Protocol.make(Protocol.LOGIN_FAIL, accountError));
            return;
        }

        // 3) 중복 접속 확인 + 등록
        if (!server.addOnline(nick, this)) {
            send(Protocol.make(Protocol.LOGIN_FAIL, "이미 접속 중"));
            return;
        }

        nickname = nick;
        send(Protocol.make(Protocol.LOGIN_OK, nick));
        // 이걸 안 보내면 다시 로그인했을 때 클라이언트가 프로필 번호를 모른다 (5주차)
        send(Protocol.make(Protocol.AVATAR_OK, String.valueOf(server.getAccountManager().getAvatar(nick))));

        // 친구 목록과 오프라인일 때 받은 친구 요청을 보내고, 접속 중인 친구들에게 내가 접속했음을 알린다 (5주차)
        send(server.friendListMessage(nick));
        server.notifyFriendsOf(nick);
    }

    // ===================== 마이페이지 (5주차, 현규) =====================

    /*
     * 마이페이지 요청 처리. 데이터(전적, 닉네임, 프로필, 친구)는 AccountManager(예린)가 맡고,
     * 여기서는 로비 확인, 결과 응답, 상대방에게 알림 보내기를 한다.
     * 로비에서만 받는 이유: 방·게임 안에서 닉네임이 바뀌면 방 참가자 목록·점수판·투표의 이름이 어긋난다 (5주차 회의 규칙)
     */
    private void handleMyPage(String cmd, String line) {
        if (currentRoom != null) {
            sendError("마이페이지는 로비에서만 사용할 수 있습니다");
            return;
        }
        AccountManager store = server.getAccountManager();
        String[] v = Protocol.split(line, 3);
        String arg = (v.length < 2) ? "" : v[1].trim();

        switch (cmd) {
            case Protocol.RECORD_REQ: {
                // 승률은 화면에서 계산한다
                int[] r = store.getRecord(nickname);
                if (r == null) {
                    r = new int[3];
                }
                send(Protocol.make(Protocol.RECORD, String.valueOf(r[0]), String.valueOf(r[1]), String.valueOf(r[2])));
                break;
            }
            case Protocol.NICK_CHANGE:
                handleNickChange(arg, v.length < 3 ? "" : v[2]);
                break;
            case Protocol.AVATAR: {
                String error = store.setAvatar(nickname, arg);
                if (error != null) {
                    sendError(error);
                } else {
                    send(Protocol.make(Protocol.AVATAR_OK, String.valueOf(store.getAvatar(nickname))));
                }
                break;
            }
            case Protocol.FRIEND_ADD: {
                String error = store.requestFriend(nickname, arg);
                if (error != null) {
                    sendError(error);
                    break;
                }
                send(Protocol.make(Protocol.FRIEND_ADD_OK, arg));
                if (store.areFriends(nickname, arg)) {
                    // 상대도 나에게 요청해 둔 상태라 바로 친구가 됨 → 양쪽 목록 갱신
                    send(server.friendListMessage(nickname));
                    server.sendFriendList(arg);
                } else {
                    // 상대가 접속 중이면 바로 알림 + 받은 요청 목록 갱신. 오프라인이면 다음 로그인 때 목록으로 받는다
                    ClientHandler target = server.findOnline(arg);
                    if (target != null) {
                        target.send(Protocol.make(Protocol.FRIEND_REQUEST, nickname));
                        server.sendFriendList(arg);
                    }
                }
                Server.log(nickname + " → " + arg + " 친구 요청");
                break;
            }
            case Protocol.FRIEND_ACCEPT:
            case Protocol.FRIEND_REJECT:
            case Protocol.FRIEND_REMOVE: {
                String error;
                if (cmd.equals(Protocol.FRIEND_ACCEPT)) {
                    error = store.acceptFriend(nickname, arg);
                } else if (cmd.equals(Protocol.FRIEND_REJECT)) {
                    error = store.rejectFriend(nickname, arg);
                } else {
                    error = store.removeFriend(nickname, arg);
                }
                if (error != null) {
                    sendError(error);
                    break;
                }
                send(server.friendListMessage(nickname));
                if (!cmd.equals(Protocol.FRIEND_REJECT)) {
                    server.sendFriendList(arg);   // 수락·끊기는 상대 목록도 바뀐다 (거절은 상대 목록에 보이는 게 없음)
                }
                Server.log(nickname + " " + cmd + " " + arg);
                break;
            }
            case Protocol.FRIEND_LIST:
            default:
                send(server.friendListMessage(nickname));
                break;
        }
    }

    /*
     * 닉네임 변경. 순서: 새 닉네임을 접속자 목록에 먼저 잡아 두기 → 계정 쪽 변경(형식·중복·비밀번호 확인, 데이터 이전)
     *               → 성공하면 옛 닉네임을 목록에서 빼고 친구들에게 알림, 실패하면 잡아 둔 새 닉네임을 다시 뺀다
     * 새 닉네임을 먼저 잡는 이유: 계정을 바꾸는 사이에 다른 사람이 같은 닉네임으로 로그인하거나 바꾸지 못하게
     */
    private void handleNickChange(String newNick, String pw) {
        String oldNick = nickname;
        if (newNick.isEmpty() || pw.isEmpty()) {
            send(Protocol.make(Protocol.NICK_CHANGE_FAIL, "새 닉네임과 현재 비밀번호를 입력해 주세요"));
            return;
        }
        if (!newNick.equals(oldNick) && !server.reserveNickname(newNick, this)) {
            send(Protocol.make(Protocol.NICK_CHANGE_FAIL, "이미 접속 중인 닉네임입니다"));
            return;
        }
        String error = server.getAccountManager().changeNickname(oldNick, pw, newNick);
        if (error != null) {
            if (!newNick.equals(oldNick)) {
                server.cancelRename(newNick, this);
            }
            send(Protocol.make(Protocol.NICK_CHANGE_FAIL, error));
            return;
        }
        nickname = newNick;   // Player도 이 값을 쓰지만, 로비에서만 바꾸므로 방·게임에는 영향이 없다
        server.finishRename(oldNick, newNick, this);
        send(Protocol.make(Protocol.NICK_CHANGE_OK, newNick));
        server.notifyFriendsOf(newNick);   // 친구들 목록에 새 닉네임으로 보이게
    }

    // ===================== 방 만들기 · 입장 · 나가기 (2주차, 예린) =====================

    private static final int MIN_MAX_PLAYERS = 3, MAX_MAX_PLAYERS = 8;
    private static final int MIN_ROUNDS = 1, MAX_ROUNDS = 10;
    private static final int MIN_TURN = 10, MAX_TURN = 60;
    private static final int MAX_TITLE = 20;
    private static final String ROOM_PW_PATTERN = "[0-9]{4}";   // 방 비밀번호: 숫자 4자리 (공개방이면 빈 값)

    /*
     * /ROOM_CREATE 처리
     * 순서: 이미 방에 있는지 → 설정값 검사(제목, 숫자 범위, 모드, 비밀번호) → 방 생성(만든 사람이 방장)
     *       → 본인에게 /ROOM_JOIN_OK → 방 정보·참가자 목록 → 시스템 메시지
     * 설정값이 범위를 벗어나면 프로토콜 명세대로 /ERROR로 응답한다.
     */
    private void handleRoomCreate(String rawTitle, String maxStr, String roundStr,
                                  String turnStr, String mode, String pw) {
        if (currentRoom != null) {
            sendError("이미 방에 들어가 있습니다");
            return;
        }

        String title = rawTitle.trim();
        if (title.isEmpty() || title.length() > MAX_TITLE) {
            sendError("방 제목은 1~" + MAX_TITLE + "자여야 합니다");
            return;
        }
        // , 와 ; 는 방 목록(/ROOM_LIST|1,제목,3/6,...;2,...)의 구분자라서 제목에 들어가면 목록이 깨진다
        if (title.contains(Protocol.LIST_SEP) || title.contains(Protocol.ROOM_SEP)) {
            sendError("방 제목에 , ; 는 쓸 수 없습니다");
            return;
        }

        int maxPlayers = parseInRange(maxStr, MIN_MAX_PLAYERS, MAX_MAX_PLAYERS);
        int rounds = parseInRange(roundStr, MIN_ROUNDS, MAX_ROUNDS);
        int turnLimit = parseInRange(turnStr, MIN_TURN, MAX_TURN);
        if (maxPlayers < 0 || rounds < 0 || turnLimit < 0) {
            sendError("방 설정 범위: 인원 " + MIN_MAX_PLAYERS + "~" + MAX_MAX_PLAYERS
                    + "명, 라운드 " + MIN_ROUNDS + "~" + MAX_ROUNDS
                    + ", 제한시간 " + MIN_TURN + "~" + MAX_TURN + "초");
            return;
        }

        if (!mode.equals(Protocol.MODE_NORMAL) && !mode.equals(Protocol.MODE_FOOL) && !mode.equals(Protocol.MODE_SPY)) {
            sendError("게임 모드는 NORMAL, FOOL, SPY 중 하나여야 합니다");
            return;
        }
        // 스파이 모드는 4명 이상이어야 시작할 수 있으므로, 최대 인원이 그보다 적은 방은 처음부터 만들지 않는다 (4주차 회의)
        if (maxPlayers < Game.minPlayers(mode)) {
            sendError("스파이 모드는 최대 인원이 " + Game.minPlayers(mode) + "명 이상이어야 합니다");
            return;
        }

        if (!pw.isEmpty() && !pw.matches(ROOM_PW_PATTERN)) {
            sendError("방 비밀번호는 빈칸 또는 숫자 4자리여야 합니다");
            return;
        }

        Player me = new Player(this);
        Room room = server.createRoom(title, maxPlayers, rounds, turnLimit, mode, pw, me);
        currentRoom = room;
        player = me;

        sendRoomEntered(room, nickname + "님이 방을 만들었습니다.");
    }

    /*
     * /ROOM_JOIN 처리
     * 순서: 이미 방에 있는지 → 방 번호로 방 찾기 → Room.join(삭제됨·게임 중·만석·비밀번호 확인)
     *       → 성공하면 본인에게 /ROOM_JOIN_OK → 방 전체에 정보·참가자 목록 → 입장 알림
     * 정원이 다 차도 자동으로 시작하지 않는다. 게임 시작은 방장의 /GAME_START로만 (2주차 회의)
     */
    private void handleRoomJoin(String idStr, String pw) {
        if (currentRoom != null) {
            send(Protocol.make(Protocol.ROOM_JOIN_FAIL, "이미 방에 들어가 있습니다"));
            return;
        }

        Room room = null;
        try {
            room = server.findRoom(Integer.parseInt(idStr.trim()));
        } catch (NumberFormatException e) {
            // 숫자가 아닌 방 번호는 없는 방으로 처리
        }
        if (room == null) {
            send(Protocol.make(Protocol.ROOM_JOIN_FAIL, Room.ERR_CLOSED));
            return;
        }

        Player me = new Player(this);
        String joinError = room.join(me, pw);   // 확인과 추가를 Room 안에서 한 번에 (synchronized)
        if (joinError != null) {
            send(Protocol.make(Protocol.ROOM_JOIN_FAIL, joinError));
            return;
        }
        currentRoom = room;
        player = me;

        sendRoomEntered(room, nickname + "님이 입장했습니다.");
        Server.log(nickname + " → " + room.getId() + "번 방 입장 (" + room.getPlayerCount() + "/" + room.getMaxPlayers() + ")");

    }

    /*
     * 참가자 목록과 각자의 프로필 번호를 같이 보낸다. (6주차)
     * 대기실·최종 순위에서 다른 사람 사진을 그리려면 번호가 필요한데, /PLAYERS 형식을 바꾸면
     * 기존 화면들이 깨지므로 메시지를 따로 하나 더 보낸다.
     */
    private void broadcastPlayers(Room room) {
        String players = room.getPlayersString();
        room.broadcast(Protocol.make(Protocol.PLAYERS, players));

        List<String> avatars = new ArrayList<>();
        for (String nick : players.split(Protocol.LIST_SEP)) {
            if (!nick.isEmpty()) {
                avatars.add(nick + Protocol.SCORE_SEP + server.avatarOf(nick));   // 봇이면 봇 사진 번호 (6주차)
            }
        }
        room.broadcast(Protocol.make(Protocol.PLAYER_AVATARS, String.join(Protocol.LIST_SEP, avatars)));
    }

    /*
     * 방 만들기·입장에 성공했을 때 보내는 메시지 묶음.
     * 순서가 중요하다: 클라이언트는 /ROOM_JOIN_OK를 받으면 대기실 화면을 새로 비우므로
     * 그 뒤에 방 정보·참가자 목록·시스템 메시지를 보내야 화면에 남는다.
     */
    private void sendRoomEntered(Room room, String systemText) {
        send(Protocol.make(Protocol.ROOM_JOIN_OK, String.valueOf(room.getId())));
        room.broadcast(Protocol.make(Protocol.ROOM_INFO, room.getRoomInfoString()));
        broadcastPlayers(room);
        broadcastSystem(room, systemText);
    }

    /*
     * /ROOM_LEAVE 처리. 실제 정리는 연결이 끊겼을 때와 같은 leaveCurrentRoom()을 쓰고,
     * 나간 본인에게만 /ROOM_LEFT를 보낸다 (클라이언트는 이걸 받고 로비로 돌아감).
     */
    private void handleRoomLeave() {
        if (currentRoom == null) {
            sendError("방에 들어가 있지 않습니다");
            return;
        }
        leaveCurrentRoom();
        send(Protocol.ROOM_LEFT);
    }

    // 문자열을 정수로 바꿔서 범위 안이면 그 값, 숫자가 아니거나 범위 밖이면 -1
    private static int parseInRange(String s, int min, int max) {
        try {
            int n = Integer.parseInt(s.trim());
            return (n < min || n > max) ? -1 : n;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // ===================== 방 안 채팅 · 시스템 메시지 (2주차, 현규) =====================

    /*
     * /CHAT|내용 처리
     * 순서: 방에 있는지 → 채팅 가능한 단계인지 → 내용 정리(줄바꿈 제거, 100자 자르기) → 같은 방 전체에 전달
     * 다른 방이나 로비에는 가지 않는다.
     */
    private void handleChat(String rawText) {
        Room room = currentRoom;   // volatile을 한 번만 읽어서 중간에 바뀌어도 같은 방으로 처리
        if (room == null) {
            sendError("방에 들어가 있지 않습니다");
            return;
        }

        // 대기실(WAIT)에서는 자유롭게 채팅.
        // 게임 중(PLAY)에는 자유 채팅 단계에서만 허용한다 (발언·투표 중에 채팅으로 힌트를 주지 못하게) (3주차)
        if (room.getState() != RoomState.WAIT) {
            Game game = Game.of(room);
            if (game == null || game.getPhase() != GamePhase.FREE_CHAT) {
                sendError("지금은 채팅할 수 없습니다");
                return;
            }
        }

        String text = Protocol.clean(rawText);   // 줄바꿈 제거 + 100자로 자르기
        if (text.isEmpty()) {
            return;   // 빈 채팅은 조용히 무시
        }

        // S→방 전체: /CHAT|닉네임|내용
        room.broadcast(Protocol.make(Protocol.CHAT, nickname, text));
    }

    /*
     * 방 전체에 시스템 메시지(/SYSTEM|내용)를 보낸다.
     * 입장(예린 /ROOM_JOIN), 퇴장(leaveCurrentRoom), 단계 전환(3주차)에서 같이 쓴다.
     */
    public static void broadcastSystem(Room room, String text) {
        room.broadcast(Protocol.make(Protocol.SYSTEM, text));
    }

    // ===================== 방 나가기 공통 처리 (2주차, 현규) =====================

    /*
     * 지금 있는 방에서 나간다. 연결이 끊겼을 때(disconnect)와 /ROOM_LEAVE에서 같이 쓰려고 만든 메서드.
     * 1) 시작 카운트다운 중이면 취소 (/COUNTDOWN|0)
     * 2) 방에서 빼기 (방장 위임, 0명 확인은 Room.leave가 함)
     * 3) 0명이 되면 방 삭제, 아니면 남은 사람에게 퇴장 알림 + 참가자 목록·방 정보(방장이 바뀌었을 수 있음) 다시 보내기
     *
     * 나간 본인에게 /ROOM_LEFT를 보내는 건 /ROOM_LEAVE 쪽에서 한다 (disconnect는 보낼 대상이 없으니까).
     */
    public void leaveCurrentRoom() {
        Room room = currentRoom;
        Player me = player;
        if (room == null || me == null) {
            return;   // 로비에 있으면 할 일 없음
        }

        // 먼저 내 상태를 로비로 바꿔서, 나가는 중에 오는 채팅이 이 방으로 처리되지 않게 한다
        currentRoom = null;
        player = null;

        Countdown.cancel(room);   // 카운트다운 중에 누가 나가면 취소 (프로토콜 문서 /COUNTDOWN 참고)

        // 게임 중이면 게임에서도 빼기 (3명 미만이면 게임 종료, 라이어면 그 라운드 시민 승리) (3주차)
        Game game = Game.of(room);
        if (game != null) {
            game.onPlayerLeft(me);
        }

        // Room.leave(Player): 방장 위임까지 처리하고, 0명이 되면 true
        // 나가기 전후의 방장을 비교해서 방장이 바뀌었는지 알아낸다 (2주차 테스트 후 추가, 예린)
        // 세 줄을 방 잠금 안에서 한 번에 해야, 그 사이 다른 사람이 나가서 방장이 또 바뀌는 일이 섞이지 않는다
        Player oldHost, newHost;
        boolean empty;
        synchronized (room) {
            oldHost = room.getHost();
            empty = room.leave(me);
            newHost = room.getHost();
        }

        if (empty) {
            server.removeRoom(room.getId());
            Server.log(room.getId() + "번 방 삭제 (사람 0명)");
            // 사람이 다 나가면 남은 봇도 정리한다. 봇이 나갈 때는 이미 방이 닫혀 있어 다시 여기로 오지 않는다 (6주차)
            if (!bot) {
                for (Player b : room.getBots()) {
                    b.getHandler().disconnect();
                }
            }
            return;
        }

        broadcastSystem(room, nickname + "님이 퇴장했습니다.");
        // 방장이 나가서 다른 사람이 방장이 됐으면 방 전체에 알린다 (본인이 방장이 된 걸 알 수 있게)
        if (newHost != null && newHost != oldHost) {
            broadcastSystem(room, newHost.getNickname() + "님이 새 방장이 되었습니다.");
        }
        // 참가자 목록 "닉1,닉2,..." (입장 순서)
        broadcastPlayers(room);
        // 방 정보 "제목|최대인원|라운드|제한시간|모드|방장" (방장이 바뀌었을 수 있으니 다시 보냄)
        room.broadcast(Protocol.make(Protocol.ROOM_INFO, room.getRoomInfoString()));
    }

    // ===================== 결과 화면 → 대기실 복귀 (3주차 테스트 후 추가, 현규) =====================

    /*
     * /BACK_TO_ROOM 처리. 최종 순위 화면을 다 본 사람을 예린 Room의 "결과 화면 대기 목록"에서 뺀다.
     * 방에 없거나 이미 빠진 사람이 보내도 할 일이 없을 뿐이라 /ERROR는 보내지 않는다
     * (클라이언트는 보낸 뒤 바로 대기실로 넘어가므로, 오류 창이 뜨면 오히려 헷갈린다).
     */
    private void handleBackToRoom() {
        Room room = currentRoom;
        Player me = player;
        if (room == null || me == null) {
            return;
        }
        room.backToRoom(me);
        Server.log(room.getId() + "번 방 " + nickname + " 대기실 복귀 (남은 결과 화면 " + room.countViewingResult() + "명)");
    }

    // ===================== 게임 시작 검증 (2주차 6일차, 현규) =====================

    /*
     * /GAME_START 처리. 방장인지, 최소 인원(일반·바보 3명, 스파이 4명) 이상인지, 대기 중(WAIT)인지, 모두 대기실로 돌아왔는지 확인한 뒤
     * 통과하면 시작 카운트다운(/COUNTDOWN 5→1)을 돌린다. 하나라도 안 맞으면 /ERROR.
     */
    private void handleGameStart() {
        Room room = currentRoom;
        Player me = player;
        if (room == null || me == null) {
            sendError("방에 들어가 있지 않습니다");
            return;
        }

        // Room 안의 값을 한 번에 읽기 위해 방을 잠그고 검사한다 (그 사이 누가 나가거나 방장이 바뀌지 않게)
        synchronized (room) {
            if (room.getHost() != me) {
                sendError("방장만 게임을 시작할 수 있습니다");
                return;
            }
            // 일반·바보 3명, 스파이 4명 (4주차)
            int min = Game.minPlayers(room.getMode());
            if (room.getPlayerCount() < min) {
                sendError(min + "명 이상 모여야 시작할 수 있습니다");
                return;
            }
            if (room.getState() != RoomState.WAIT) {
                sendError("이미 게임 중입니다");
                return;
            }
            // 게임이 막 끝나 최종 순위를 보고 있는 사람이 있으면 시작하지 않는다 (15초 지나면 예린 Room이 자동으로 통과시킴)
            if (!room.isEveryoneBack()) {
                sendError("아직 결과 화면에 있는 사람이 있습니다");
                return;
            }
            if (!Countdown.start(room)) {
                sendError("이미 시작 카운트다운 중입니다");
                return;
            }
        }
        Server.log(room.getId() + "번 방 시작 카운트다운 (방장 " + nickname + ")");
    }

    // ===================== 게임 진행 요청 (3주차, 현규) =====================

    /*
     * /CARD_PICK, /SPEAK, /VOTE, /GUESS를 이 방의 Game에 넘긴다.
     * 단계·차례·중복 같은 검사는 Game이 하고, 거절 사유를 돌려주면 /ERROR로 보낸다.
     */
    private void handleGameAction(String cmd, String value) {
        Room room = currentRoom;
        Player me = player;
        Game game = Game.of(room);
        if (room == null || me == null || game == null) {
            sendError("게임 중이 아닙니다");
            return;
        }

        String error;
        switch (cmd) {
            case Protocol.CARD_PICK:
                error = game.onCardPick(me, value);
                break;
            case Protocol.SPEAK:
                error = game.onSpeak(me, value);
                break;
            case Protocol.VOTE:
                error = game.onVote(me, value);
                break;
            default: // Protocol.GUESS
                error = game.onGuess(me, value);
                break;
        }
        if (error != null) {
            sendError(error);
        }
    }

    // ===================== AI 봇 (6주차, 현규) =====================

    // 봇이 보낼 수 있는 명령: 게임 진행과 자유 채팅, 결과 화면 복귀뿐
    private static boolean isBotCommand(String cmd) {
        switch (cmd) {
            case Protocol.CHAT:
            case Protocol.CARD_PICK:
            case Protocol.SPEAK:
            case Protocol.VOTE:
            case Protocol.GUESS:
            case Protocol.BACK_TO_ROOM:
                return true;
            default:
                return false;
        }
    }

    /*
     * /BOT_ADD 처리 (방장만, 대기실에서)
     * 빈 자리가 있으면 서버가 봇 이름·사진을 정하고 봇을 띄운다. 실제 입장은 봇이 /BOT_LOGIN 했을 때.
     */
    private void handleBotAdd() {
        Room room = currentRoom;
        Player me = player;
        if (room == null || me == null) {
            sendError("방에 들어가 있지 않습니다");
            return;
        }
        synchronized (room) {
            if (room.getHost() != me) {
                sendError("방장만 봇을 추가할 수 있습니다");
                return;
            }
            if (room.getState() != RoomState.WAIT) {
                sendError("게임 중에는 봇을 추가할 수 없습니다");
                return;
            }
            if (Countdown.isRunning(room)) {
                sendError("시작 카운트다운 중에는 봇을 추가할 수 없습니다");
                return;
            }
        }
        String name = server.reserveBot(room);
        if (name == null) {
            sendError("빈 자리가 없어 봇을 추가할 수 없습니다");
            return;
        }
        server.launchBot(name, room.getId());
    }

    /*
     * /BOT_REMOVE|봇닉네임 처리 (방장만, 대기실에서)
     * 봇의 접속을 끊으면 사람이 나갈 때와 같은 정리(퇴장 알림, 참가자 목록 갱신)가 된다.
     */
    private void handleBotRemove(String name) {
        Room room = currentRoom;
        Player me = player;
        if (room == null || me == null) {
            sendError("방에 들어가 있지 않습니다");
            return;
        }
        synchronized (room) {
            if (room.getHost() != me) {
                sendError("방장만 봇을 뺄 수 있습니다");
                return;
            }
            if (room.getState() != RoomState.WAIT) {
                sendError("게임 중에는 봇을 뺄 수 없습니다");
                return;
            }
        }
        ClientHandler target = server.findOnline(name);
        if (target == null || !target.isBot() || target.getCurrentRoom() != room) {
            sendError("이 방에 그 봇이 없습니다");
            return;
        }
        target.disconnect();
    }

    /*
     * /BOT_LOGIN|봇닉네임|토큰|방번호 처리 (서버가 띄운 봇만)
     * 토큰(서버가 켜질 때 만든 비밀 값)과 "들어올 예정" 목록을 확인한 뒤 바로 그 방에 넣는다.
     * 계정이 없으므로 AccountManager는 거치지 않는다 → 전적·친구에 남지 않는다.
     */
    private void handleBotLogin(String name, String token, String roomIdStr) {
        if (nickname != null) {
            sendError("이미 로그인했습니다");
            return;
        }
        if (!server.isBotToken(token)) {
            send(Protocol.make(Protocol.LOGIN_FAIL, "봇 인증에 실패했습니다"));
            return;
        }
        int roomId;
        try {
            roomId = Integer.parseInt(roomIdStr.trim());
        } catch (NumberFormatException e) {
            send(Protocol.make(Protocol.LOGIN_FAIL, "방 번호가 올바르지 않습니다"));
            return;
        }
        if (!server.takePendingBot(name, roomId)) {
            send(Protocol.make(Protocol.LOGIN_FAIL, "예정에 없는 봇입니다"));
            return;
        }
        Room room = server.findRoom(roomId);
        if (room == null || !server.addOnline(name, this)) {
            server.releaseBot(name);
            send(Protocol.make(Protocol.LOGIN_FAIL, room == null ? Room.ERR_CLOSED : "이미 접속 중"));
            return;
        }

        nickname = name;
        bot = true;
        send(Protocol.make(Protocol.LOGIN_OK, name));

        Player me = new Player(this);
        String joinError = room.joinBot(me);
        if (joinError != null) {
            // 봇을 띄우는 사이 사람이 들어와 자리가 찼거나 게임이 시작된 경우
            send(Protocol.make(Protocol.ROOM_JOIN_FAIL, joinError));
            broadcastSystem(room, name + "을(를) 넣지 못했습니다 (" + joinError + ")");
            disconnect();
            return;
        }
        currentRoom = room;
        player = me;

        sendRoomEntered(room, name + "(AI)님이 입장했습니다.");
        Server.log(name + " → " + room.getId() + "번 방 봇 입장 (" + room.getPlayerCount() + "/" + room.getMaxPlayers() + ")");
    }

    // 회원가입 규칙 검사 (2주차 회의 기준)
    private String checkRegisterFormat(String nick, String pw) {
        // 닉네임 변경에서도 같은 검사를 쓰려고 AccountManager로 옮겼다
        String nickError = AccountManager.checkNicknameFormat(nick);
        if (nickError != null) {
            return nickError;
        }
        if (!pw.matches(Protocol.PW_PATTERN)) {
            return "비밀번호는 영문·숫자만 4~12자여야 합니다";
        }
        return null;
    }

    // ===================== 전송 =====================

    /*
     * 이 클라이언트에게 한 줄 보낸다.
     * 브로드캐스트 등으로 여러 스레드가 동시에 부를 수 있으므로 synchronized
     */
    public synchronized void send(String msg) {
        if (out == null || closed) {
            return;
        }
        out.println(msg);
        if (out.checkError()) { // PrintWriter는 예외 대신 에러 플래그를 세운다
            Server.log(who() + " 전송 실패");
        }
    }

    private void sendError(String msg) {
        send(Protocol.make(Protocol.ERROR, msg));
    }

    // ===================== 종료 처리 =====================

    // 연결 종료 정리. 여러 번 불려도 한 번만 실행됨
    public void disconnect() {
        synchronized (this) {
            if (closed) {
                return;
            }
            closed = true;
        }

        // 방에 있었으면 방에서 나가기 처리 (방장 위임, 0명이면 방 삭제, 남은 사람에게 퇴장 알림)
        // 예외가 나도 아래 접속자 목록 정리와 소켓 닫기는 꼭 하도록 try로 감싼다
        try {
            leaveCurrentRoom();
        } catch (RuntimeException e) {
            Server.log(who() + " 방 퇴장 처리 중 오류: " + e);
        }
        // TODO(3주차) 게임 중이면 이탈 처리 (라이어가 나가면 시민 승리 등)

        server.removeHandler(this); // 서버의 전체 접속 목록에서 빼기 (서버 종료 시 끊을 대상)

        if (nickname != null) {
            server.removeOnline(nickname, this);
            if (bot) {
                server.releaseBot(nickname);   // 봇 이름·사진을 다음 봇이 쓸 수 있게 돌려놓기 (6주차)
            } else {
                server.notifyFriendsOf(nickname);   // 친구들 목록에서 오프라인으로 (5주차)
            }
        } else {
            Server.log(who() + " 로그인 전 접속 종료");
        }

        try {
            socket.close();
        } catch (IOException e) {
            // 이미 닫힌 경우 무시
        }
    }

    // ===================== getter / 기타 =====================

    public String getNickname() {
        return nickname;
    }

    public boolean isBot() {
        return bot;
    }

    public Room getCurrentRoom() {
        return currentRoom;
    }

    public void setCurrentRoom(Room room) {
        this.currentRoom = room;
    }

    public Player getPlayer() {
        return player;
    }

    // 게임이 끝날 때 Game이 전적을 저장할 AccountManager를 찾으려고 쓴다 (4주차, 최예린)
    public Server getServer() {
        return server;
    }

    public void setPlayer(Player player) {
        this.player = player;
    }

    /*
     * 로그에 비밀번호가 그대로 남지 않게 가린다.
     * 예) "/LOGIN|현규|1234" → "/LOGIN|현규|****"
     */
    private static String maskPassword(String line) {
        String cmd = Protocol.command(line);
        // 비밀번호가 들어 있는 메시지: 로그인, 회원가입
        if (!cmd.equals(Protocol.LOGIN) && !cmd.equals(Protocol.REGISTER)) {
            return line;
        }
        String[] v = Protocol.split(line, 3);
        return v.length < 3 ? line : Protocol.make(cmd, v[1], "****");
    }

    // 로그에 찍을 이름: 로그인 전이면 접속 번호, 후면 닉네임 
    private String who() {
        return nickname != null ? nickname : "#" + no;
    }
}
