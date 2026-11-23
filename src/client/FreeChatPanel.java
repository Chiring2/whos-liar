
package client;

import java.awt.BorderLayout;
import java.awt.Font;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;

import common.Protocol;

public class FreeChatPanel extends JPanel {

    private final JLabel statusLabel =
        new JLabel("자유 채팅 대기 중");

    private final JTextArea chatArea = new JTextArea();
    private final JTextField chatField = new JTextField();
    private final JButton sendButton = new JButton("전송");

    private Consumer<String> onSend;
    private Timer closeTimer;
    private boolean active = false;

    public FreeChatPanel() {

        setLayout(new BorderLayout(10, 10));
        setBorder(new EmptyBorder(15, 15, 15, 15));

        statusLabel.setFont(
            new Font("SansSerif", Font.BOLD, 20)
        );

        add(statusLabel, BorderLayout.NORTH);

        // 채팅 기록
        chatArea.setEditable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        chatArea.setFont(
            new Font("SansSerif", Font.PLAIN, 16)
        );

        add(
            new JScrollPane(chatArea),
            BorderLayout.CENTER
        );

        // 채팅 입력
        JPanel inputPanel = new JPanel(
            new BorderLayout(8, 0)
        );

        inputPanel.add(chatField, BorderLayout.CENTER);
        inputPanel.add(sendButton, BorderLayout.EAST);

        add(inputPanel, BorderLayout.SOUTH);

        sendButton.addActionListener(e -> sendChat());
        chatField.addActionListener(e -> sendChat());

        setInputEnabled(false);
    }

    // /FREE_CHAT|초
    public void startChat(
            int seconds,
            Consumer<String> action) {

        reset();

        onSend = action;
        active = seconds > 0;

        statusLabel.setText(
            "자유 채팅 - 제시어를 직접 말하지 않고 대화하세요."
        );

        setInputEnabled(active);

        if (active) {

            chatField.requestFocusInWindow();

            closeTimer = new Timer(
                seconds * 1000,
                e -> finishChat()
            );

            closeTimer.setRepeats(false);
            closeTimer.start();
        }
    }

    // /CHAT|닉네임|내용
    public void addChat(
            String nickname,
            String message) {

        chatArea.append(
            "[" + nickname + "] " + message + "\n"
        );

        chatArea.setCaretPosition(
            chatArea.getDocument().getLength()
        );
    }

    // 자유 채팅 종료
    public void finishChat() {

        active = false;

        if (closeTimer != null) {
            closeTimer.stop();
            closeTimer = null;
        }

        setInputEnabled(false);
        statusLabel.setText("자유 채팅 종료");
    }

    // 다음 라운드 준비
    public void reset() {

        finishChat();

        onSend = null;
        chatArea.setText("");
        chatField.setText("");

        statusLabel.setText("자유 채팅 대기 중");
    }

    private void setInputEnabled(boolean enabled) {

        chatField.setEnabled(enabled);
        sendButton.setEnabled(enabled);
    }

    // 채팅 서버 전송
    private void sendChat() {

        if (!active || onSend == null) {
            return;
        }

        String message = chatField.getText().trim();

        if (message.isEmpty()) {
            return;
        }

        if (message.length() > Protocol.MAX_TEXT) {

            JOptionPane.showMessageDialog(
                this,
                "채팅은 100자 이내로 입력해주세요."
            );

            return;
        }

        // 실제 채팅 기록은 서버 응답 후 추가
        onSend.accept(message);

        chatField.setText("");
    }

    // 미리보기
    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            JFrame frame = new JFrame(
                "Who's Liar - 자유 채팅 미리보기"
            );

            FreeChatPanel panel = new FreeChatPanel();

            // 미리보기에서는 30초 제공
            panel.startChat(
                30,
                msg -> panel.addChat("테스트A", msg)
            );

            panel.addChat(
                "테스트B",
                "저는 조금 헷갈려요."
            );

            frame.setContentPane(panel);
            frame.setSize(850, 550);
            frame.setLocationRelativeTo(null);

            frame.setDefaultCloseOperation(
                JFrame.DISPOSE_ON_CLOSE
            );

            frame.setVisible(true);
        });
    }
}
