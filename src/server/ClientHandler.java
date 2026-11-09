package server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;

import common.Protocol;

/**
 * 클라이언트 한 명을 담당하는 스레드. (수업 예제의 UserService / ServerThread 역할)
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
    private Room currentRoom;           // 로비에 있으면 null  ※ 2주차
    private Player player;              // 방에 들어가면 생성    ※ 2주차

    private boolean closed = false;     // disconnect()가 두 번 실행되지 않게

    public ClientHandler(Socket socket, Server server, int no) {
        this.socket = socket;
        this.server = server;
        this.no = no;
    }

    @Override
    public void run() {
        try {
            // 입출력 모두 UTF-8 지정 (한글 깨짐 방지)
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), Protocol.ENCODING));
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), Protocol.ENCODING), true);

            String line;
            while ((line = in.readLine()) != null) {   // 상대가 연결을 끊으면 null
                if (line.isEmpty()) {
                    continue;
                }
                Server.log(who() + " → " + maskPassword(line));
                handle(line);
            }
        } catch (IOException e) {
            Server.log(who() + " 연결 오류: " + e.getMessage());
        } finally {
            disconnect();
        }
    }

    // ===================== 메시지 처리 =====================

    /** 받은 한 줄을 명령어별로 나눠 처리한다. (메시지 파서) */
    private void handle(String line) {
        String cmd = Protocol.command(line);

        // 로그인 전에는 /LOGIN 외의 명령을 처리하지 않는다
        if (nickname == null && !cmd.equals(Protocol.LOGIN)) {
            sendError("로그인이 필요합니다");
            return;
        }

        switch (cmd) {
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
                // 지금은 방이 없으니 "/ROOM_LIST|" 가 간다. 방 기능은 2주차에 채움
                send(Protocol.make(Protocol.ROOM_LIST, server.getRoomListString()));
                break;

            // TODO(2주차) ROOM_CREATE, ROOM_JOIN, ROOM_LEAVE, CHAT ...
            // TODO(3주차) CARD_PICK, SPEAK, VOTE, GUESS ...

            default:
                sendError("알 수 없는 명령입니다: " + cmd);
                break;
        }
    }

    /**
     * 로그인 처리 순서: 이미 로그인 확인 → 형식 검사 → 계정 확인(AccountManager) → 중복 접속 확인
     * 중복 접속 확인을 마지막에 두는 이유: 비밀번호가 맞은 사람만 접속자 목록에 등록하기 위해
     */
    private void handleLogin(String rawNick, String pw) {
        if (nickname != null) {
            sendError("이미 로그인했습니다");
            return;
        }

        String nick = rawNick.trim(); // 앞뒤 공백은 서버가 제거 후 검증

        // 1) 형식 검사
        String formatError = checkFormat(nick, pw);
        if (formatError != null) {
            send(Protocol.make(Protocol.LOGIN_FAIL, formatError));
            return;
        }

        // 2) 계정 확인 (예린 담당 AccountManager)
        String accountError = checkAccount(nick, pw);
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
    }

    /** 프로토콜 명세서의 닉네임·비밀번호 규칙 검사. 문제 없으면 null, 있으면 사유 */
    private String checkFormat(String nick, String pw) {
        if (nick.length() < 2 || nick.length() > 8) {
            return "닉네임은 2~8자여야 합니다";
        }
        if (!nick.matches(Protocol.NICK_PATTERN)) {
            return "닉네임은 한글·영문·숫자만 쓸 수 있습니다";
        }
        if (nick.equals(Protocol.NONE)) {
            return "사용할 수 없는 닉네임입니다";
        }
        if (pw.isEmpty() || pw.length() < 4 || pw.length() > 20) {
            return "비밀번호는 4~20자여야 합니다";
        }
        if (pw.contains("|")) {
            return "비밀번호에 | 는 쓸 수 없습니다";
        }
        return null;
    }

    /**
     * 계정 확인. 문제 없으면 null, 있으면 사유.
     * 처음 쓰는 닉네임이면 등록, 기존 닉네임이면 비밀번호 검증 (AccountManager, 최예린)
     */
    private String checkAccount(String nick, String pw) {
        return server.getAccountManager().checkAccount(nick, pw);
    }

    // ===================== 전송 =====================

    /**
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

    /** 연결 종료 정리. 여러 번 불려도 한 번만 실행된다. */
    public void disconnect() {
        synchronized (this) {
            if (closed) {
                return;
            }
            closed = true;
        }

        // TODO(2주차) 방에 있으면 방에서 나가기 처리 (방장 위임, 0명이면 방 삭제)
        // TODO(3주차) 게임 중이면 이탈 처리 (라이어가 나가면 시민 승리 등)

        if (nickname != null) {
            server.removeOnline(nickname, this);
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

    public Room getCurrentRoom() {
        return currentRoom;
    }

    public void setCurrentRoom(Room room) {
        this.currentRoom = room;
    }

    public Player getPlayer() {
        return player;
    }

    public void setPlayer(Player player) {
        this.player = player;
    }

    /**
     * 로그에 비밀번호가 그대로 남지 않게 가린다.
     * 예) "/LOGIN|현규|1234" → "/LOGIN|현규|****"
     */
    private static String maskPassword(String line) {
        if (!Protocol.command(line).equals(Protocol.LOGIN)) {
            return line;
        }
        String[] v = Protocol.split(line, 3);
        return v.length < 3 ? line : Protocol.make(Protocol.LOGIN, v[1], "****");
    }

    /** 로그에 찍을 이름: 로그인 전이면 접속 번호, 후면 닉네임 */
    private String who() {
        return nickname != null ? nickname : "#" + no;
    }
}
