
package client;

import java.awt.CardLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.concurrent.ExecutionException;

import javax.swing.*;

import common.Protocol;

public class MainFrame extends JFrame {

    private CardLayout cardLayout = new CardLayout();
    private JPanel mainPanel = new JPanel(cardLayout);

    private LoginPanel loginPanel;
    private LobbyPanel lobbyPanel;
    private ClientConnection connection;

    public MainFrame() {
        setTitle("Who's Liar");
        setSize(800, 600);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        connection = new ClientConnection(
            this::handleServerMessage,
            this::handleDisconnect
        );

        loginPanel = new LoginPanel(this);
        lobbyPanel = new LobbyPanel(this);

        mainPanel.add(loginPanel, "LOGIN");
        mainPanel.add(lobbyPanel, "LOBBY");

        add(mainPanel);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                connection.close();
            }
        });

        showLogin();
        setVisible(true);
    }

    public void showLogin() {
        cardLayout.show(mainPanel, "LOGIN");
    }

    public void showLobby() {
        cardLayout.show(mainPanel, "LOBBY");
    }

    // 로그인 요청: 별도 스레드에서 서버 연결
    public void login(String nickname, String password) {
        loginPanel.setBusy(true);

        new SwingWorker<Void, Void>() {

            @Override
            protected Void doInBackground() throws Exception {
                connection.connect("localhost");

                connection.send(Protocol.make(
                    Protocol.LOGIN, nickname, password
                ));

                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    connection.close();
                    loginPanel.setBusy(false);

                    JOptionPane.showMessageDialog(
                        MainFrame.this,
                        "로그인 연결이 중단되었습니다."
                    );
                } catch (ExecutionException e) {
                    connection.close();
                    loginPanel.setBusy(false);

                    JOptionPane.showMessageDialog(
                        MainFrame.this,
                        "서버 연결 실패: "
                        + e.getCause().getMessage()
                    );
                }
            }
        }.execute();
    }

    // 서버 응답 처리
    private void handleServerMessage(String message) {

        String command = Protocol.command(message);
        String[] values = Protocol.split(message, 2);
        String detail = values.length > 1 ? values[1] : "";

        switch (command) {

            case Protocol.LOGIN_OK:
                loginPanel.setBusy(false);
                showLobby();
                requestRoomList();
                break;

            case Protocol.LOGIN_FAIL:
                connection.close();
                loginPanel.setBusy(false);

                JOptionPane.showMessageDialog(
                    this, "로그인 실패: " + detail
                );
                break;

            case Protocol.ROOM_LIST:
                lobbyPanel.updateRoomList(detail);
                break;

            case Protocol.ERROR:
                JOptionPane.showMessageDialog(
                    this, "서버 오류: " + detail
                );
                break;

            default:
                System.out.println("서버 메시지: " + message);
                break;
        }
    }

    // 서버 연결이 끊어진 경우
    private void handleDisconnect(String reason) {
        loginPanel.setBusy(false);
        lobbyPanel.clearRooms();
        showLogin();

        JOptionPane.showMessageDialog(this, reason);
    }

    // 방 목록 요청
    public void requestRoomList() {
        try {
            connection.send(Protocol.ROOM_LIST);
        } catch (IOException e) {
            JOptionPane.showMessageDialog(
                this,
                "방 목록 요청 실패: " + e.getMessage()
            );
        }
    }

    // 로그아웃
    public void logout() {
        connection.close();
        lobbyPanel.clearRooms();
        loginPanel.setBusy(false);
        showLogin();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MainFrame());
    }
}
