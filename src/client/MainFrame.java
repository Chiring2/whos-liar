package client;

import java.awt.CardLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.concurrent.ExecutionException;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import common.Protocol;

public class MainFrame extends JFrame {

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel mainPanel = new JPanel(cardLayout);

    private final LoginPanel loginPanel;
    private final RegisterPanel registerPanel;
    private final LobbyPanel lobbyPanel;
    private final ClientConnection connection;

    private String serverHost = "localhost"; // 접속할 서버 주소 (로그인 화면에서 입력)
    private String pendingAction = "";   // LOGIN / REGISTER / ""
    private String pendingNickname = "";
    private String currentScreen = "LOGIN";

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
        registerPanel = new RegisterPanel(this);
        lobbyPanel = new LobbyPanel(this);

        mainPanel.add(loginPanel, "LOGIN");
        mainPanel.add(registerPanel, "REGISTER");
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
        currentScreen = "LOGIN";
        cardLayout.show(mainPanel, "LOGIN");
    }

    public void showRegister() {
        currentScreen = "REGISTER";
        cardLayout.show(mainPanel, "REGISTER");
    }

    public void showLobby() {
        currentScreen = "LOBBY";
        cardLayout.show(mainPanel, "LOBBY");
    }

    /** 로그인 화면에서 입력한 서버 주소를 저장한다. 비어 있으면 localhost */
    public void setServerHost(String host) {
        String h = host == null ? "" : host.trim();
        serverHost = h.isEmpty() ? "localhost" : h;
    }

    public void login(String nickname, String password) {
        sendAuth(Protocol.LOGIN, nickname, password);
    }

    public void register(String nickname, String password) {
        sendAuth(Protocol.REGISTER, nickname, password);
    }

    // 네트워크 연결·전송은 EDT가 아닌 SwingWorker에서 실행한다.
    private void sendAuth(String command, String nickname, String password) {
        pendingAction = command;
        pendingNickname = nickname;
        final String host = serverHost; // 백그라운드 스레드에서 쓸 값을 지금 복사해 둔다

        boolean registering = Protocol.REGISTER.equals(command);
        if (registering) {
            registerPanel.setBusy(true);
        } else {
            loginPanel.setBusy(true);
        }

        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                if (!connection.isConnected()) {
                    connection.connect(host);
                }
                connection.send(Protocol.make(command, nickname, password));
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    requestFailed("요청이 중단되었습니다.");
                } catch (ExecutionException e) {
                    requestFailed("서버 연결 실패: " + e.getCause().getMessage());
                }
            }
        }.execute();
    }

    private void requestFailed(String reason) {
        connection.close();
        loginPanel.setBusy(false);
        registerPanel.setBusy(false);
        pendingAction = "";
        JOptionPane.showMessageDialog(this, reason);
    }

    private void handleServerMessage(String message) {
        String command = Protocol.command(message);
        String[] values = Protocol.split(message, 2);
        String detail = values.length > 1 ? values[1] : "";

        switch (command) {
            case Protocol.LOGIN_OK:
                pendingAction = "";
                loginPanel.setBusy(false);
                showLobby();
                requestRoomList();
                break;

            case Protocol.LOGIN_FAIL:
                requestFailed("로그인 실패: " + detail);
                break;

            case Protocol.REGISTER_OK:
                connection.close();
                pendingAction = "";
                registerPanel.setBusy(false);
                registerPanel.clearFields();
                loginPanel.setNickname(pendingNickname);
                showLogin();
                JOptionPane.showMessageDialog(this,
                    "회원가입이 완료되었습니다. 로그인해주세요.");
                break;

            case Protocol.REGISTER_FAIL:
                requestFailed("회원가입 실패: " + detail);
                break;

            case Protocol.ROOM_LIST:
                lobbyPanel.updateRoomList(detail);
                break;

            case Protocol.ERROR:
                if (pendingAction.isEmpty()) {
                    // 로그인한 뒤의 오류(방 입장 실패 등): 연결은 유지하고 안내만 한다
                    JOptionPane.showMessageDialog(this, "서버 오류: " + detail);
                } else {
                    // 로그인·회원가입 중의 오류: 요청을 실패로 처리하고 연결을 닫는다
                    requestFailed("서버 오류: " + detail);
                }
                break;

            default:
                System.out.println("서버 메시지: " + message);
                break;
        }
    }

    private void handleDisconnect(String reason) {
        // 소켓 연결이 예기치 않게 종료된 경우
        loginPanel.setBusy(false);
        registerPanel.setBusy(false);
        String previousAction = pendingAction;
        pendingAction = "";
        lobbyPanel.clearRooms();
        if (Protocol.REGISTER.equals(previousAction)) {
            showRegister();
        } else {
            showLogin();
        }
        JOptionPane.showMessageDialog(this, reason);
    }

    public void requestRoomList() {
        try {
            connection.send(Protocol.ROOM_LIST);
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this,
                "방 목록 요청 실패: " + e.getMessage());
        }
    }

    public void logout() {
        connection.close();
        pendingAction = "";
        lobbyPanel.clearRooms();
        loginPanel.setBusy(false);
        showLogin();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(MainFrame::new);
    }
}
