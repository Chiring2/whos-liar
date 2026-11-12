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
    // 방 브로드캐스트·방장 위임처럼 다른 스레드도 읽으므로 volatile
    private volatile Room currentRoom;  // 로비에 있으면 null  ※ 2주차
    private volatile Player player;     // 방에 들어가면 생성    ※ 2주차

    private volatile boolean closed = false; // disconnect()가 두 번 실행되지 않게 (서버 종료 시 다른 스레드가 바꿈)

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
            while ((line = readLimitedLine(in)) != null) {   // 상대가 연결을 끊으면 null
                if (line.isEmpty()) {
                    continue;
                }
                Server.log(who() + " → " + maskPassword(line));
                handle(line);
            }
        } catch (LineTooLongException e) {
            // 아주 긴 한 줄로 서버 메모리를 쓰게 하는 것을 막기 위해 연결을 끊는다
            Server.log(who() + " 너무 긴 메시지 → 연결 종료");
            sendError("메시지가 너무 깁니다 (최대 " + Protocol.MAX_LINE + "자)");
        } catch (IOException e) {
            // 서버 종료 버튼으로 이미 끊은 경우(closed)는 정상 종료라 오류로 찍지 않는다
            if (!closed) {
                Server.log(who() + " 연결 오류: " + e.getMessage());
            }
        } finally {
            disconnect();
        }
    }

    // ===================== 한 줄 읽기 =====================

    /** 한 줄이 MAX_LINE을 넘었을 때 */
    private static class LineTooLongException extends IOException {
        LineTooLongException() {
            super("메시지가 너무 깁니다");
        }
    }

    /**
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

    /** 받은 한 줄을 명령어별로 나눠 처리한다. (메시지 파서) */
    private void handle(String line) {
        String cmd = Protocol.command(line);

        // 로그인 전에는 /LOGIN, /REGISTER 외의 명령을 처리하지 않는다
        if (nickname == null && !cmd.equals(Protocol.LOGIN) && !cmd.equals(Protocol.REGISTER)) {
            sendError("로그인이 필요합니다");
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

        // 2) 계정 등록 (예린 담당 AccountManager): 이미 있는 닉네임이면 실패
        String registerError = server.getAccountManager().register(nick, pw);
        if (registerError != null) {
            send(Protocol.make(Protocol.REGISTER_FAIL, registerError));
            return;
        }

        send(Protocol.REGISTER_OK);
    }

    /**
     * 로그인 처리 순서: 이미 로그인 확인 → 빈 값 확인 → 계정 확인(AccountManager) → 중복 접속 확인
     * 중복 접속 확인을 마지막에 두는 이유: 비밀번호가 맞은 사람만 접속자 목록에 등록하기 위해
     * (가입하지 않은 닉네임은 AccountManager가 "존재하지 않는 닉네임입니다"로 거절. 자동 등록 없음)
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

        // 2) 계정 확인 (예린 담당 AccountManager): 없는 닉네임, 틀린 비밀번호면 실패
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
    }

    /** 회원가입 규칙 검사 (2주차 회의 기준). 문제 없으면 null, 있으면 사유 */
    private String checkRegisterFormat(String nick, String pw) {
        if (nick.length() < 2 || nick.length() > 8) {
            return "닉네임은 2~8자여야 합니다";
        }
        if (!nick.matches(Protocol.NICK_PATTERN)) {
            return "닉네임은 한글·영문·숫자만 쓸 수 있습니다";
        }
        if (nick.equals(Protocol.NONE)) {
            return "사용할 수 없는 닉네임입니다";
        }
        if (!pw.matches(Protocol.PW_PATTERN)) {
            return "비밀번호는 영문·숫자만 4~12자여야 합니다";
        }
        return null;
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

        server.removeHandler(this); // 서버의 전체 접속 목록에서 빼기 (서버 종료 시 끊을 대상)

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
        String cmd = Protocol.command(line);
        // 비밀번호가 들어 있는 메시지: 로그인, 회원가입
        if (!cmd.equals(Protocol.LOGIN) && !cmd.equals(Protocol.REGISTER)) {
            return line;
        }
        String[] v = Protocol.split(line, 3);
        return v.length < 3 ? line : Protocol.make(cmd, v[1], "****");
    }

    /** 로그에 찍을 이름: 로그인 전이면 접속 번호, 후면 닉네임 */
    private String who() {
        return nickname != null ? nickname : "#" + no;
    }
}
