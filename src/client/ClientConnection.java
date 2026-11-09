
package client;

import java.io.*;
import java.net.*;
import java.util.function.Consumer;

import javax.swing.SwingUtilities;

import common.Protocol;

public class ClientConnection {

    private Socket socket;
    private PrintWriter out;

    // 서버에서 메시지가 왔을 때 실행할 함수
    private final Consumer<String> onMessage;

    // 서버 연결이 끊겼을 때 실행할 함수
    private final Consumer<String> onDisconnect;

    private volatile boolean closed = true;

    public ClientConnection(
            Consumer<String> onMessage,
            Consumer<String> onDisconnect) {

        this.onMessage = onMessage;
        this.onDisconnect = onDisconnect;
    }

    // 서버 연결
    public synchronized void connect(String host)
            throws IOException {

        if (!closed) {
            throw new IOException("이미 연결되어 있습니다.");
        }

        Socket newSocket = new Socket();

        try {
            // 서버 연결 (최대 3초 대기)
            newSocket.connect(
                new InetSocketAddress(host, Protocol.PORT),
                3000
            );

            // 서버에서 메시지 읽기
            BufferedReader in = new BufferedReader(
                new InputStreamReader(
                    newSocket.getInputStream(),
                    Protocol.ENCODING
                )
            );

            // 서버에 메시지 보내기
            PrintWriter writer = new PrintWriter(
                new OutputStreamWriter(
                    newSocket.getOutputStream(),
                    Protocol.ENCODING
                ),
                true
            );

            socket = newSocket;
            out = writer;
            closed = false;

            // 메시지 수신 전용 스레드
            Thread receiver = new Thread(
                () -> receiveMessages(in),
                "ServerReceiver"
            );

            receiver.setDaemon(true);
            receiver.start();

        } catch (IOException e) {
            newSocket.close();
            throw e;
        }
    }

    // 서버에 메시지 전송
    public synchronized void send(String message)
            throws IOException {

        if (closed || out == null) {
            throw new IOException("서버에 연결되지 않았습니다.");
        }

        out.println(message);

        if (out.checkError()) {
            throw new IOException("메시지 전송에 실패했습니다.");
        }
    }

    // 서버 메시지 수신
    private void receiveMessages(BufferedReader in) {

        String reason = "서버 연결이 종료되었습니다.";

        try {
            String message;

            while (!closed && (message = in.readLine()) != null) {

                final String received = message;

                // Swing GUI는 EDT에서 갱신
                SwingUtilities.invokeLater(
                    () -> onMessage.accept(received)
                );
            }

        } catch (IOException e) {
            reason = "서버 통신 오류: " + e.getMessage();

        } finally {
            boolean unexpected = !closed;
            close();

            if (unexpected) {
                final String result = reason;

                SwingUtilities.invokeLater(
                    () -> onDisconnect.accept(result)
                );
            }
        }
    }

    // 서버 연결 종료
    public synchronized void close() {

        closed = true;

        if (socket != null) {
            try {
                socket.close();
            } catch (IOException e) {
                // 이미 종료된 연결은 무시
            }
        }

        socket = null;
        out = null;
    }

    public boolean isConnected() {
        return !closed;
    }
}
