package test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.Charset;

import common.Protocol;

/**
 * GUI 없이 서버를 테스트하는 콘솔 클라이언트.
 * 키보드로 친 줄을 그대로 서버에 보내고, 서버에서 온 줄을 화면에 찍는다.
 * (보내기는 main 스레드, 받기는 별도 스레드 — 수업 채팅 예제와 같은 구조)
 *
 * 실행: java -cp out test.TestClient
 * 입력 예) /LOGIN|현규|1234   /ROOM_LIST   /CHAT|안녕   (끝내려면 /quit)
 */
public class TestClient {

    public static void main(String[] args) throws IOException {
        String host = args.length > 0 ? args[0] : "localhost";

        Socket socket = new Socket(host, Protocol.PORT);
        BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), Protocol.ENCODING));
        PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), Protocol.ENCODING), true);
        // 키보드는 서버와 달리 콘솔 인코딩을 따라야 한글이 안 깨진다
        // (윈도우 명령 프롬프트는 MS949, IntelliJ 콘솔은 UTF-8 → 둘 다 stdout.encoding에 들어 있음)
        String enc = System.getProperty("stdout.encoding");
        Charset keyboardCharset = (enc != null && Charset.isSupported(enc)) ? Charset.forName(enc) : Charset.defaultCharset();
        BufferedReader keyboard = new BufferedReader(new InputStreamReader(System.in, keyboardCharset));

        System.out.println("서버 연결됨: " + host + ":" + Protocol.PORT + "  (/quit 입력 시 종료)");

        // 서버 메시지 수신 스레드
        Thread receiver = new Thread(() -> {
            try {
                String line;
                while ((line = in.readLine()) != null) {
                    System.out.println("  [서버] " + line);
                }
                System.out.println("서버 연결이 끊겼습니다.");
            } catch (IOException e) {
                // 종료 시 소켓이 닫히면서 발생 - 무시
            }
        });
        receiver.setDaemon(true);
        receiver.start();

        // 키보드 입력 → 서버 전송
        String input;
        while ((input = keyboard.readLine()) != null) {
            if (input.equals("/quit")) {
                break;
            }
            out.println(input);
        }
        socket.close();
    }
}
