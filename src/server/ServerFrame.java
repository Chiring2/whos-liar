package server;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import common.Protocol;

/**
 * 서버 GUI. (수업 예제 JavaChatServer의 로그 창 + 시작 버튼 구조에 접속자 목록과 종료 버튼을 더함)
 *
 *  - 시작 버튼: 새 Server를 만들고 별도 스레드에서 start() 실행 (accept()가 화면을 멈추지 않게)
 *  - 종료 버튼: server.stop() → 서버 소켓을 닫고 모든 접속을 끊음
 *  - 로그 창: Server.log()로 찍히는 내용
 *  - 접속자 목록: 로그인한 닉네임
 *
 * Server는 다른 스레드(접속 스레드들)에서 화면 갱신을 요청하므로,
 * 화면을 바꾸는 코드는 전부 SwingUtilities.invokeLater로 이벤트 스레드(EDT)에서 실행한다.
 *
 * 실행: java -cp out server.ServerFrame
 */
public class ServerFrame extends JFrame implements ServerListener {

    private static final long serialVersionUID = 1L;

    private final JTextArea logArea = new JTextArea();
    private final DefaultListModel<String> userModel = new DefaultListModel<>();
    private final JLabel userTitle = new JLabel("접속자 (0명)");
    private final JLabel statusLabel = new JLabel("정지됨");
    private final JButton startButton = new JButton("서버 시작");
    private final JButton stopButton = new JButton("서버 종료");

    private Server server; // 시작할 때마다 새로 만든다 (계정 파일도 다시 읽음)

    public ServerFrame() {
        setTitle("Who's Liar 서버");
        setSize(720, 480);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        // ----- 위: 포트, 상태, 버튼 -----
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
        top.add(new JLabel("포트 " + Protocol.PORT));
        top.add(new JLabel("|"));
        top.add(new JLabel("상태:"));
        statusLabel.setFont(statusLabel.getFont().deriveFont(Font.BOLD));
        top.add(statusLabel);
        top.add(startButton);
        top.add(stopButton);

        // ----- 가운데 왼쪽: 로그 창 -----
        logArea.setEditable(false);
        logArea.setLineWrap(true);
        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setBorder(BorderFactory.createTitledBorder("서버 로그"));

        // ----- 가운데 오른쪽: 접속자 목록 -----
        JList<String> userList = new JList<>(userModel);
        JPanel userPanel = new JPanel(new BorderLayout(0, 4));
        userPanel.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        userPanel.add(userTitle, BorderLayout.NORTH);
        userPanel.add(new JScrollPane(userList), BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, logScroll, userPanel);
        split.setResizeWeight(0.75); // 창을 늘리면 로그 창이 더 많이 늘어나게
        split.setDividerLocation(520);

        add(top, BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);

        // ----- 버튼 동작 -----
        startButton.addActionListener(e -> startServer());
        stopButton.addActionListener(e -> stopServer());

        // 창을 닫을 때 서버도 정상 종료 (접속자들에게 연결 종료가 전달되게)
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                stopServer();
            }
        });

        Server.setListener(this);
        onRunningChanged(false);
    }

    private void startServer() {
        startButton.setEnabled(false); // 시작 중 두 번 누르기 방지
        server = new Server();
        // accept()는 접속이 올 때까지 멈추므로 화면 스레드가 아닌 별도 스레드에서 실행
        Thread t = new Thread(server::start, "server-accept");
        t.setDaemon(true);
        t.start();
    }

    private void stopServer() {
        if (server != null) {
            server.stop();
        }
    }

    // ===================== ServerListener (다른 스레드에서 호출됨) =====================

    @Override
    public void onLog(String line) {
        SwingUtilities.invokeLater(() -> {
            logArea.append(line + "\n");
            logArea.setCaretPosition(logArea.getDocument().getLength()); // 항상 마지막 줄 보이게
        });
    }

    @Override
    public void onOnlineChanged(List<String> nicknames) {
        SwingUtilities.invokeLater(() -> {
            userModel.clear();
            for (String n : nicknames) {
                userModel.addElement(n);
            }
            userTitle.setText("접속자 (" + nicknames.size() + "명)");
        });
    }

    @Override
    public void onRunningChanged(boolean running) {
        SwingUtilities.invokeLater(() -> {
            statusLabel.setText(running ? "실행 중" : "정지됨");
            statusLabel.setForeground(running ? new Color(0, 128, 0) : Color.GRAY);
            startButton.setEnabled(!running);
            stopButton.setEnabled(running);
            if (!running) {
                userModel.clear();
                userTitle.setText("접속자 (0명)");
            }
        });
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ServerFrame().setVisible(true));
    }
}
