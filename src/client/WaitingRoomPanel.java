
package client;

import java.awt.BorderLayout;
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

    private final JTextArea chatArea = new JTextArea();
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

        setLayout(new BorderLayout(12, 12));
        setBorder(new EmptyBorder(18, 18, 18, 18));

        // 상단 방 정보
        titleLabel.setFont(
            new Font("SansSerif", Font.BOLD, 25)
        );

        countdownLabel.setFont(
            new Font("SansSerif", Font.BOLD, 22)
        );

        JPanel top =
            new JPanel(new BorderLayout(0, 6));

        top.add(titleLabel, BorderLayout.NORTH);
        top.add(countdownLabel, BorderLayout.CENTER);
        top.add(infoLabel, BorderLayout.SOUTH);

        add(top, BorderLayout.NORTH);

        // 왼쪽 참가자 목록
        JPanel players =
            new JPanel(new BorderLayout(5, 5));

        players.setPreferredSize(
            new Dimension(190, 0)
        );

        players.add(
            new JLabel("참가자 목록"),
            BorderLayout.NORTH
        );

        JList<String> playerList =
            new JList<>(playerModel);

        playerList.setFixedCellHeight(26);

        players.add(
            new JScrollPane(playerList),
            BorderLayout.CENTER
        );

        players.add(hostLabel, BorderLayout.SOUTH);

        add(players, BorderLayout.WEST);

        // 오른쪽 채팅창
        JPanel chat =
            new JPanel(new BorderLayout(5, 5));

        chat.add(
            new JLabel("방 채팅"),
            BorderLayout.NORTH
        );

        chatArea.setEditable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);

        chatArea.setFont(
            new Font("SansSerif", Font.PLAIN, 15)
        );

        chatArea.setBorder(
            new EmptyBorder(6, 6, 6, 6)
        );

        chat.add(
            new JScrollPane(chatArea),
            BorderLayout.CENTER
        );

        // 채팅 입력창 및 전송 버튼
        JButton sendButton =
            new JButton("전송");

        JPanel sendBox =
            new JPanel(new BorderLayout(6, 0));

        sendBox.add(chatField, BorderLayout.CENTER);
        sendBox.add(sendButton, BorderLayout.EAST);

        // 이모티콘 클릭 시 즉시 전송
        emojiBar = new EmojiBar(
            cooldown,
            this::sendEmoji
        );

        JPanel chatControls =
            new JPanel(new BorderLayout(0, 5));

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
            new JButton("방 나가기");

        startButton.setEnabled(false);

        JPanel bottom =
            new JPanel(new FlowLayout(FlowLayout.RIGHT));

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
            return;
        }

        for (String name : names.split(",")) {

            if (!name.trim().isEmpty()) {
                playerModel.addElement(name.trim());
            }
        }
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

        chatArea.append(
            "[" + nickname + "] " + message + "\n"
        );

        chatArea.setCaretPosition(
            chatArea.getDocument().getLength()
        );
    }

    // 시스템 알림 표시
    public void addSystemMessage(String message) {

        chatArea.append(
            "[알림] " + message + "\n"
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

        clearCountdown();

        playerModel.clear();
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
