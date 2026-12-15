
package client;

import java.awt.BorderLayout;
import java.util.function.Consumer;

import javax.swing.*;
import javax.swing.border.EmptyBorder;

import common.Protocol;

public class FreeChatPanel extends JPanel implements GamePanel.Compact {

    private final JLabel statusLabel =
        new JLabel(
            "자유 채팅 대기 중",
            SwingConstants.CENTER
        );

    // 이모지를 같이 그리려고 글꼴을 글자마다 바꿀 수 있는 JTextPane을 쓴다
    private final JTextPane chatArea =
        new JTextPane();

    private final JTextField chatField =
        new JTextField();

    private final JButton sendButton =
        new JButton("전송");

    private final EmojiBar emojiBar;

    private Consumer<String> onSend;

    private Timer closeTimer;

    private boolean active = false;

    private JScrollPane scroll;
    private JPanel controls;
    private JPanel inputPanel;
    private final JLabel stripTitle = new JLabel("자유 채팅");
    private final JLabel stripHint = new JLabel("제시어를 직접 말하지 않고 대화하세요.");
    private boolean compact = false;

    // 독립 실행용 생성자
    public FreeChatPanel() {

        this(new EmojiBar.Cooldown());
    }

    // 실제 게임에서는 공통 전송 제한 객체 사용
    public FreeChatPanel(
            EmojiBar.Cooldown cooldown) {

        // (6주차) 느와르 테마: 게임 화면 가운데 무대 위에 놓이므로 배경은 투명,
        // 채팅 기록은 사건 기록과 같은 종이색으로 맞췄다.
        setOpaque(false);
        setLayout(new BorderLayout(Theme.GAP, Theme.GAP));
        setBorder(new EmptyBorder(Theme.GAP, Theme.GAP, Theme.GAP, Theme.GAP));

        // 상단 안내
        statusLabel.setFont(Theme.SECTION_FONT);
        statusLabel.setForeground(Theme.TEXT);

        add(statusLabel, BorderLayout.NORTH);

        // 채팅 기록
        chatArea.setEditable(false);
        chatArea.setBackground(PaperFormPanel.PAPER);
        chatArea.setBorder(new EmptyBorder(12, 14, 12, 14));

        scroll = new JScrollPane(chatArea);
        Theme.styleScroll(scroll);
        scroll.getViewport().setBackground(PaperFormPanel.PAPER);

        add(scroll, BorderLayout.CENTER);

        // 채팅 입력창
        Theme.styleInput(chatField);
        Theme.styleButton(sendButton, Theme.ButtonType.PRIMARY);

        inputPanel =
            new JPanel(new BorderLayout(14, 0));

        inputPanel.setOpaque(false);

        inputPanel.add(
            chatField,
            BorderLayout.CENTER
        );

        inputPanel.add(
            sendButton,
            BorderLayout.EAST
        );

        // 이모티콘 클릭 시 즉시 전송
        emojiBar = new EmojiBar(
            cooldown,
            this::sendEmoji
        );

        controls =
            new JPanel(new BorderLayout(0, 6));

        controls.setOpaque(false);

        controls.add(
            emojiBar,
            BorderLayout.NORTH
        );

        controls.add(
            inputPanel,
            BorderLayout.SOUTH
        );

        add(controls, BorderLayout.SOUTH);

        // 일반 채팅 전송
        sendButton.addActionListener(e -> sendChat());

        chatField.addActionListener(e -> sendChat());

        setInputEnabled(false);
    }

    // 무대 아래 띠에서는 말풍선과 사건 기록이 대화를 보여 주니 기록 칸을 접는다
    @Override public void setCompact(boolean on) {
        if (compact == on) return;
        compact = on;
        // 띠가 낮아서 제목은 왼쪽, 이모티콘·입력 줄은 그 옆 종이 위에 나란히 둔다
        removeAll();
        emojiBar.setPaper(on);
        if (on) {
            StagePaper.sub(stripHint);
            StagePaper.input(chatField);
            StagePaper.button(sendButton);
            StagePaper.layout(this, StagePaper.heading(stripTitle, stripHint), StagePaper.body(controls));
        } else {
            setLayout(new BorderLayout(Theme.GAP, Theme.GAP));
            setBorder(new EmptyBorder(Theme.GAP, Theme.GAP, Theme.GAP, Theme.GAP));
            Theme.styleInput(chatField);
            Theme.styleButton(sendButton, Theme.ButtonType.PRIMARY);
            add(statusLabel, BorderLayout.NORTH);
            add(scroll, BorderLayout.CENTER);
            add(controls, BorderLayout.SOUTH);
        }
        revalidate();
        repaint();
    }

    // 자유 채팅 시작
    // /FREE_CHAT|제한시간
    public void startChat(
            int seconds,
            Consumer<String> action) {

        reset();

        onSend = action;
        active = seconds > 0;

        statusLabel.setText(
            "<html><center>자유 채팅<br>"
            + "<span style='font-size:11px;color:#A8977F'>"
            + "제시어를 직접 말하지 않고 대화하세요.</span>"
            + "</center></html>"
        );

        setInputEnabled(active);

        if (active) {

            SwingUtilities.invokeLater(
                () -> chatField.requestFocusInWindow()
            );

            closeTimer = new Timer(
                seconds * 1000,
                e -> finishChat()
            );

            closeTimer.setRepeats(false);
            closeTimer.start();
        }
    }

    // 채팅 및 이모티콘 수신
    public void addChat(
            String nickname,
            String message) {

        EmojiBar.appendStyled(
            chatArea, nickname + "  ",
            Theme.font(java.awt.Font.BOLD, 15),
            PaperFormPanel.INK_BRASS, true
        );

        EmojiBar.appendStyled(
            chatArea, message + "\n",
            Theme.font(java.awt.Font.PLAIN, 15),
            PaperFormPanel.INK, false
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

        statusLabel.setText(
            "자유 채팅 종료"
        );
    }

    // 다음 단계 및 라운드 준비
    public void reset() {

        finishChat();

        onSend = null;

        chatArea.setText("");
        chatField.setText("");

        statusLabel.setText(
            "자유 채팅 대기 중"
        );
    }

    // 채팅 및 이모티콘 활성화
    private void setInputEnabled(boolean enabled) {

        chatField.setEnabled(enabled);
        sendButton.setEnabled(enabled);

        emojiBar.setActive(
            enabled && onSend != null
        );
    }

    // 이모티콘 즉시 전송
    private void sendEmoji(String emoji) {

        if (!active || onSend == null) {
            return;
        }

        onSend.accept(emoji);
    }

    // 일반 채팅 전송
    private void sendChat() {

        if (!active || onSend == null) {
            return;
        }

        String message =
            chatField.getText().trim();

        if (message.isEmpty()) {
            return;
        }

        if (message.length() > Protocol.MAX_TEXT) {

            GameDialog.notice(
                this, "채팅 안내",
                "채팅은 100자 이내로 입력해주세요."
            );

            return;
        }

        // 실제 채팅 기록은 서버 응답 후 추가
        onSend.accept(message);

        chatField.setText("");
    }

    // 서버 없이 미리보기
    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            JFrame frame = new JFrame(
                "Who's Liar - 자유 채팅 미리보기"
            );

            FreeChatPanel panel =
                new FreeChatPanel();

            panel.startChat(
                30,
                msg -> panel.addChat(
                    "테스트A", msg
                )
            );

            panel.addChat(
                "테스트B",
                "저는 조금 헷갈려요."
            );

            frame.setContentPane(panel);
            frame.setSize(850, 550);
            frame.setResizable(false);
            frame.setLocationRelativeTo(null);

            frame.setDefaultCloseOperation(
                JFrame.DISPOSE_ON_CLOSE
            );

            frame.setVisible(true);
        });
    }
}
