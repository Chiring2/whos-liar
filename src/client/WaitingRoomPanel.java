
package client;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.function.Consumer;

import javax.swing.*;
import javax.swing.border.EmptyBorder;

import common.Protocol;

public class WaitingRoomPanel extends JPanel {

    // 대기실 정보
    private final JLabel titleLabel =
        new JLabel("대기실");

    private final JLabel infoLabel =
        new JLabel("방 정보를 기다리는 중...");

    private final JLabel hostLabel =
        new JLabel("방장: -");

    private final JLabel countdownLabel =
        new JLabel(" ", SwingConstants.CENTER);

    // 현재 방 정보
    private String currentRoomId = "";
    private String currentRoomTitle = "";
    private String currentMode = Protocol.MODE_NORMAL;

    // 참가자 및 채팅
    private final DefaultListModel<String> playerModel =
        new DefaultListModel<>();

    // 이모지를 같이 그리려고 글꼴을 글자마다 바꿀 수 있는 JTextPane을 쓴다
    private final JTextPane chatArea = new JTextPane();

    // (6주차) 화면 표시용: 참가자 목록에 방장 표시와 인원 수를 보여 주려고 기억해 둔다
    private final JList<String> playerList =
        new JList<>(playerModel);

    private final JLabel playersTitle =
        new JLabel("참가자");

    private String hostName = "";
    private int maxPlayers = 0;
    private final JTextField chatField = new JTextField();

    private final JButton startButton =
        new JButton("게임 시작");

    // 이모티콘 영역
    private final EmojiBar emojiBar;

    // 게임 시작 버튼 상태
    private boolean isHost = false;
    private boolean countdownLocked = false;

    // 서버 통신과 연결할 동작
    private Consumer<String> onChat;
    private Runnable onLeave;
    private Runnable onStart;

    // 독립 실행용 생성자
    public WaitingRoomPanel() {

        this(new EmojiBar.Cooldown());
    }

    // 실제 게임에서는 공통 이모티콘 제한 객체 사용
    public WaitingRoomPanel(
            EmojiBar.Cooldown cooldown) {

        // (6주차) 느와르 테마. 배치와 동작은 그대로 두고 색·글꼴·테두리만 Theme에 맞췄다.
        setLayout(new BorderLayout(Theme.GAP, Theme.GAP));
        setBorder(Theme.padding(Theme.PADDING));
        Theme.stylePanel(this);

        // 상단 방 정보 (게임 화면 상단 바와 같은 어두운 띠)
        Theme.styleTitle(titleLabel);
        Theme.styleHint(infoLabel);

        countdownLabel.setFont(Theme.TIMER_FONT);
        countdownLabel.setForeground(Theme.PRIMARY);

        JPanel titleBox =
            new JPanel(new BorderLayout(0, 4));

        titleBox.setOpaque(false);
        titleBox.add(titleLabel, BorderLayout.NORTH);
        titleBox.add(infoLabel, BorderLayout.SOUTH);

        JLabel logo = new JLabel("WHO'S LIAR");
        logo.setFont(Theme.titleFont(Font.PLAIN, 15));
        logo.setForeground(Theme.MUTED);

        JPanel top =
            new JPanel(new BorderLayout(Theme.GAP, 0));

        Theme.styleSurface(top);
        top.setBackground(Theme.NAVY);

        top.add(titleBox, BorderLayout.WEST);
        top.add(countdownLabel, BorderLayout.CENTER);
        top.add(logo, BorderLayout.EAST);

        add(top, BorderLayout.NORTH);

        // 왼쪽 참가자 목록
        JPanel players =
            new JPanel(new BorderLayout(0, 8));

        Theme.styleSurface(players);

        players.setPreferredSize(
            new Dimension(230, 0)
        );

        Theme.styleSection(playersTitle);

        players.add(
            playersTitle,
            BorderLayout.NORTH
        );

        playerList.setFixedCellHeight(40);
        playerList.setBackground(Theme.SURFACE);
        playerList.setCellRenderer(new PlayerRenderer());

        JScrollPane playerScroll =
            new JScrollPane(playerList);

        Theme.styleScroll(playerScroll);
        playerScroll.setBorder(BorderFactory.createEmptyBorder());

        players.add(
            playerScroll,
            BorderLayout.CENTER
        );

        Theme.styleHint(hostLabel);

        players.add(hostLabel, BorderLayout.SOUTH);

        add(players, BorderLayout.WEST);

        // 오른쪽 채팅창 (사건 기록과 같은 종이색)
        JPanel chat =
            new JPanel(new BorderLayout(0, 8));

        Theme.styleSurface(chat);

        JLabel chatTitle = new JLabel("작전 회의");
        Theme.styleSection(chatTitle);

        chat.add(
            chatTitle,
            BorderLayout.NORTH
        );

        chatArea.setEditable(false);
        chatArea.setBackground(PaperFormPanel.PAPER);
        chatArea.setBorder(new EmptyBorder(12, 14, 12, 14));

        JScrollPane chatScroll =
            new JScrollPane(chatArea);

        Theme.styleScroll(chatScroll);
        chatScroll.getViewport().setBackground(PaperFormPanel.PAPER);

        chat.add(
            chatScroll,
            BorderLayout.CENTER
        );

        // 채팅 입력창 및 전송 버튼
        JButton sendButton =
            Theme.button("전송", Theme.ButtonType.PRIMARY);

        Theme.styleInput(chatField);

        JPanel sendBox =
            new JPanel(new BorderLayout(6, 0));

        sendBox.setOpaque(false);
        sendBox.add(chatField, BorderLayout.CENTER);
        sendBox.add(sendButton, BorderLayout.EAST);

        // 이모티콘 클릭 시 즉시 전송
        emojiBar = new EmojiBar(
            cooldown,
            this::sendEmoji
        );

        JPanel chatControls =
            new JPanel(new BorderLayout(0, 6));

        chatControls.setOpaque(false);

        chatControls.add(
            emojiBar,
            BorderLayout.NORTH
        );

        chatControls.add(
            sendBox,
            BorderLayout.SOUTH
        );

        chat.add(
            chatControls,
            BorderLayout.SOUTH
        );

        add(chat, BorderLayout.CENTER);

        // 버튼 및 Enter 키로 채팅 전송
        sendButton.addActionListener(e -> sendChat());
        chatField.addActionListener(e -> sendChat());

        // 하단 버튼
        JButton leaveButton =
            Theme.button("방 나가기", Theme.ButtonType.SECONDARY);

        Theme.styleButton(startButton, Theme.ButtonType.PRIMARY);
        startButton.setPreferredSize(new Dimension(140, 44));
        leaveButton.setPreferredSize(new Dimension(120, 44));

        startButton.setEnabled(false);

        JPanel bottom =
            new JPanel(new FlowLayout(FlowLayout.RIGHT, Theme.GAP, 0));

        bottom.setOpaque(false);

        bottom.add(startButton);
        bottom.add(leaveButton);

        add(bottom, BorderLayout.SOUTH);

        // 방 나가기
        leaveButton.addActionListener(e -> {

            if (onLeave != null) {

                onLeave.run();

            } else {

                JOptionPane.showMessageDialog(
                    this,
                    "방 나가기는 서버 연동 후 사용할 수 있습니다."
                );
            }
        });

        // 게임 시작
        startButton.addActionListener(e -> {

            if (onStart != null) {
                onStart.run();
            }
        });
    }

    // 서버 전송 기능 연결
    public void setActions(
            Consumer<String> chatAction,
            Runnable leaveAction,
            Runnable startAction) {

        onChat = chatAction;
        onLeave = leaveAction;
        onStart = startAction;

        emojiBar.setActive(
            onChat != null && !currentRoomId.isEmpty()
        );
    }

    // 현재 방 번호 저장
    public void setRoomId(String roomId) {

        currentRoomId = roomId == null
            ? ""
            : roomId.trim();

        updateRoomTitle();

        emojiBar.setActive(
            onChat != null && !currentRoomId.isEmpty()
        );
    }

    // 방 번호와 제목 표시
    private void updateRoomTitle() {

        String idText = currentRoomId.isEmpty()
            ? ""
            : " [" + currentRoomId + "번 방]";

        String titleText = currentRoomTitle.isEmpty()
            ? ""
            : " - " + currentRoomTitle;

        titleLabel.setText(
            "대기실" + idText + titleText
        );
    }

    // 서버의 ROOM_INFO 메시지 처리
    public void setRoomInfo(
            String title,
            int maxPlayers,
            int rounds,
            int seconds,
            String mode,
            String host) {

        currentRoomTitle = title;
        currentMode = mode;

        updateRoomTitle();

        int minPlayers =
            Protocol.MODE_SPY.equals(currentMode)
                ? 4 : 3;

        infoLabel.setText(
            "최대 " + maxPlayers + "명 | "
            + rounds + "라운드 | "
            + seconds + "초 | 모드: "
            + getModeName(currentMode)
            + " | 시작: " + minPlayers + "명 이상"
        );

        hostLabel.setText("방장: " + host);

        hostName = host == null ? "" : host;
        this.maxPlayers = maxPlayers;

        updatePlayersTitle();
        playerList.repaint();
    }

    // 참가자 수 표시 (예: 참가자 4 / 6)
    private void updatePlayersTitle() {

        playersTitle.setText(
            maxPlayers > 0
                ? "참가자 " + playerModel.size() + " / " + maxPlayers
                : "참가자"
        );
    }

    // (6주차) 참가자 한 줄: 번호 + 닉네임, 방장이면 황동색 '방장' 표시
    private class PlayerRenderer extends DefaultListCellRenderer {

        @Override
        public Component getListCellRendererComponent(
                JList<?> list, Object value, int index,
                boolean selected, boolean focus) {

            String name = String.valueOf(value);
            boolean host = name.equals(hostName);

            JLabel label = (JLabel) super.getListCellRendererComponent(
                list, value, index, false, false);

            label.setText(
                "<html><span style='color:#A8977F'>"
                + String.format("%02d", index + 1)
                + "</span>&nbsp;&nbsp;" + escape(name)
                + (host ? "&nbsp;&nbsp;<span style='color:#C9A45C'>방장</span>" : "")
                + "</html>"
            );

            label.setFont(Theme.font(Font.BOLD, 15));
            label.setForeground(Theme.TEXT);
            label.setBackground(Theme.SURFACE);
            label.setOpaque(true);
            label.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER),
                new EmptyBorder(0, 6, 0, 6)));

            return label;
        }
    }

    private static String escape(String text) {

        return text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;");
    }

    // 현재 방의 게임 모드
    public String getCurrentMode() {

        return currentMode;
    }

    // 게임 모드 한글 변환
    public static String getModeName(String mode) {

        if (Protocol.MODE_FOOL.equals(mode)) {
            return "바보";
        }

        if (Protocol.MODE_SPY.equals(mode)) {
            return "스파이";
        }

        if (Protocol.MODE_NORMAL.equals(mode)) {
            return "일반";
        }

        return "알 수 없음";
    }

    // 참가자 목록 갱신
    public void setPlayers(String names) {

        playerModel.clear();

        if (names == null || names.isEmpty()) {
            updatePlayersTitle();
            return;
        }

        for (String name : names.split(",")) {

            if (!name.trim().isEmpty()) {
                playerModel.addElement(name.trim());
            }
        }

        updatePlayersTitle();
    }

    // 방장 여부 저장
    public void setHost(boolean host) {

        isHost = host;
        updateStartButton();
    }

    // 방장이고 카운트다운 중이 아닐 때만 시작 가능
    private void updateStartButton() {

        startButton.setEnabled(
            isHost && !countdownLocked
        );
    }

    // 서버 카운트다운 메시지 처리
    public void updateCountdown(int seconds) {

        countdownLocked = seconds > 0;

        updateStartButton();

        if (seconds == 0) {

            countdownLabel.setText(
                "게임 시작이 취소되었습니다."
            );

        } else if (seconds > 0) {

            countdownLabel.setText(
                "게임 시작까지 " + seconds + "초"
            );
        }
    }

    // 카운트다운 완료
    public void finishCountdown() {

        countdownLocked = true;
        updateStartButton();

        countdownLabel.setText(
            "카운트다운 완료"
        );

        emojiBar.setActive(false);
    }

    // 대기실 복귀 시 초기화
    public void clearCountdown() {

        countdownLocked = false;
        updateStartButton();

        countdownLabel.setText(" ");

        emojiBar.setActive(
            onChat != null && !currentRoomId.isEmpty()
        );
    }

    // 일반 채팅 및 이모티콘 표시
    public void addChat(
            String nickname,
            String message) {

        EmojiBar.appendStyled(
            chatArea, nickname + "  ",
            Theme.font(Font.BOLD, 15),
            PaperFormPanel.INK_BRASS, true
        );

        EmojiBar.appendStyled(
            chatArea, message + "\n",
            Theme.font(Font.PLAIN, 15),
            PaperFormPanel.INK, false
        );

        chatArea.setCaretPosition(
            chatArea.getDocument().getLength()
        );
    }

    // 시스템 알림 표시
    public void addSystemMessage(String message) {

        EmojiBar.appendStyled(
            chatArea, "— " + message + "\n",
            Theme.font(Font.PLAIN, 13),
            PaperFormPanel.INK_SUB, false
        );

        chatArea.setCaretPosition(
            chatArea.getDocument().getLength()
        );
    }

    // 방 퇴장 시 초기화
    public void resetRoom() {

        currentRoomId = "";
        currentRoomTitle = "";
        currentMode = Protocol.MODE_NORMAL;

        updateRoomTitle();

        infoLabel.setText("방 정보를 기다리는 중...");
        hostLabel.setText("방장: -");

        hostName = "";
        maxPlayers = 0;

        clearCountdown();

        playerModel.clear();
        updatePlayersTitle();
        chatArea.setText("");
        chatField.setText("");

        setHost(false);

        emojiBar.setActive(false);
    }

    // 이모티콘을 입력창 없이 즉시 전송
    private void sendEmoji(String emoji) {

        if (onChat == null
                || currentRoomId.isEmpty()) {

            return;
        }

        onChat.accept(emoji);
    }

    // 일반 채팅 전송
    private void sendChat() {

        String message =
            chatField.getText().trim();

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

        if (onChat == null) {

            JOptionPane.showMessageDialog(
                this,
                "채팅은 서버 연동 후 사용할 수 있습니다."
            );

            return;
        }

        onChat.accept(message);
        chatField.setText("");
    }

    // 서버 없이 대기실 확인
    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            JFrame frame = new JFrame(
                "Who's Liar - 대기실 미리보기"
            );

            WaitingRoomPanel room =
                new WaitingRoomPanel();

            room.setRoomId("1");

            room.setRoomInfo(
                "테스트 방",
                6,
                3,
                30,
                Protocol.MODE_SPY,
                "테스트A"
            );

            room.setPlayers(
                "테스트A,테스트B,테스트C,테스트D"
            );

            room.setHost(true);

            room.addSystemMessage(
                "테스트용 대기실입니다."
            );

            room.setActions(

                msg -> room.addChat(
                    "테스트A", msg
                ),

                () -> JOptionPane.showMessageDialog(
                    room,
                    "방 나가기 클릭 (미리보기)"
                ),

                () -> JOptionPane.showMessageDialog(
                    room,
                    "게임 시작 클릭 (미리보기)"
                )
            );

            frame.setContentPane(room);
            frame.setSize(1200, 750);
            frame.setResizable(false);
            frame.setLocationRelativeTo(null);

            frame.setDefaultCloseOperation(
                JFrame.DISPOSE_ON_CLOSE
            );

            frame.setVisible(true);
        });
    }
}
