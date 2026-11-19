
package client;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.function.Consumer;

import javax.swing.*;
import javax.swing.border.EmptyBorder;

public class WaitingRoomPanel extends JPanel {

    private final JLabel titleLabel = new JLabel("대기실");
    private final JLabel infoLabel =
        new JLabel("방 정보를 기다리는 중...");
    private final JLabel hostLabel = new JLabel("방장: -");
    // 게임 시작 카운트다운 표시
    private final JLabel countdownLabel =
        new JLabel(" ", SwingConstants.CENTER);

    private final DefaultListModel<String> playerModel =
        new DefaultListModel<>();

    private final JTextArea chatArea = new JTextArea();
    private final JTextField chatField = new JTextField();
    private final JButton startButton =
        new JButton("게임 시작");

    // 추후 서버 통신과 연결할 기능
    private Consumer<String> onChat;
    private Runnable onLeave;
    private Runnable onStart;

    public WaitingRoomPanel() {

        setLayout(new BorderLayout(12, 12));
        setBorder(new EmptyBorder(18, 18, 18, 18));

        // 상단 방 정보
        titleLabel.setFont(
            new Font("SansSerif", Font.BOLD, 25)
        );

        countdownLabel.setFont(
        	new Font("SansSerif", Font.BOLD, 22)
        );

        JPanel top = new JPanel(
            new BorderLayout(0, 6)
        );

        top.add(titleLabel, BorderLayout.NORTH);
        top.add(countdownLabel, BorderLayout.CENTER);
        top.add(infoLabel, BorderLayout.SOUTH);

        add(top, BorderLayout.NORTH);

        // 왼쪽 참가자 목록
        JPanel players = new JPanel(
            new BorderLayout(5, 5)
        );

        players.setPreferredSize(
            new Dimension(190, 0)
        );

        players.add(
            new JLabel("참가자 목록"),
            BorderLayout.NORTH
        );

        players.add(
            new JScrollPane(new JList<>(playerModel)),
            BorderLayout.CENTER
        );

        players.add(hostLabel, BorderLayout.SOUTH);
        add(players, BorderLayout.WEST);

        // 오른쪽 채팅창
        JPanel chat = new JPanel(
            new BorderLayout(5, 5)
        );

        chat.add(
            new JLabel("방 채팅"),
            BorderLayout.NORTH
        );

        chatArea.setEditable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);

        chat.add(
            new JScrollPane(chatArea),
            BorderLayout.CENTER
        );

        // 채팅 입력창과 전송 버튼
        JButton sendButton = new JButton("전송");

        JPanel sendBox = new JPanel(
            new BorderLayout(6, 0)
        );

        sendBox.add(chatField, BorderLayout.CENTER);
        sendBox.add(sendButton, BorderLayout.EAST);

        chat.add(sendBox, BorderLayout.SOUTH);
        add(chat, BorderLayout.CENTER);

        sendButton.addActionListener(e -> sendChat());

        // Enter 키로 채팅 전송
        chatField.addActionListener(e -> sendChat());

        // 하단 버튼
        JButton leaveButton = new JButton("방 나가기");

        // 방장 여부를 확인하기 전에는 비활성화
        startButton.setEnabled(false);

        JPanel bottom = new JPanel(
            new FlowLayout(FlowLayout.RIGHT)
        );

        bottom.add(startButton);
        bottom.add(leaveButton);

        add(bottom, BorderLayout.SOUTH);

        // 나가기 버튼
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

        // 게임 시작 버튼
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
    }

    // 서버의 ROOM_INFO 메시지를 화면에 반영
    public void setRoomInfo(
            String title,
            int maxPlayers,
            int rounds,
            int seconds,
            String mode,
            String host) {

        titleLabel.setText("대기실 - " + title);

        infoLabel.setText(
            "최대 " + maxPlayers + "명 | "
            + rounds + "라운드 | "
            + seconds + "초 | 모드: " + mode
        );

        hostLabel.setText("방장: " + host);
    }

    // 서버의 PLAYERS 메시지를 화면에 반영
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

    // 방장인 경우에만 게임 시작 버튼 활성화
    public void setHost(boolean host) {
        startButton.setEnabled(host);
    }
    

    // 서버 카운트다운 메시지 처리
    public void updateCountdown(int seconds) {

    	// 0은 카운트다운 취소
    	if (seconds == 0) {

    		countdownLabel.setText(
    		"게임 시작이 취소되었습니다.");
    	} 
    	else if (seconds > 0) {

    		countdownLabel.setText(
            "게임 시작까지 " + seconds + "초"
         );
     }
 }

 // 카운트다운 완료 표시
 public void finishCountdown() {
     countdownLabel.setText("카운트다운 완료");
 }


    // 일반 채팅 표시
    public void addChat(String nickname, String message) {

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

    // 방에서 나갔을 때 초기화
    public void resetRoom() {

        titleLabel.setText("대기실");
        infoLabel.setText("방 정보를 기다리는 중...");
        hostLabel.setText("방장: -");
        countdownLabel.setText(" ");

        playerModel.clear();
        chatArea.setText("");
        chatField.setText("");

        setHost(false);
    }

    // 채팅 전송 처리
    private void sendChat() {

        String message = chatField.getText().trim();

        if (message.isEmpty()) {
            return;
        }

        if (message.length() > 100) {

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

    // 서버 없이 GUI만 확인하는 미리보기
    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            JFrame frame = new JFrame(
                "Who's Liar - 대기실 미리보기"
            );

            WaitingRoomPanel room = new WaitingRoomPanel();

            // 미리보기 전용 임시 데이터
            room.setRoomInfo(
                "테스트 방", 6, 3, 30, "NORMAL", "테스트A"
            );

            room.setPlayers(
                "테스트A,테스트B,테스트C"
            );

            room.setHost(true);

            room.addSystemMessage(
                "테스트용 대기실입니다. 실제 서버에는 연결되지 않았습니다."
            );

            // 미리보기 버튼 동작
            room.setActions(
                msg -> room.addChat("테스트A", msg),

                () -> JOptionPane.showMessageDialog(
                    room, "방 나가기 클릭 (미리보기)"
                ),

                () -> JOptionPane.showMessageDialog(
                    room, "게임 시작 클릭 (미리보기)"
                )
            );

            frame.setContentPane(room);
            frame.setSize(850, 550);
            frame.setLocationRelativeTo(null);

            frame.setDefaultCloseOperation(
                JFrame.DISPOSE_ON_CLOSE
            );

            frame.setVisible(true);
        });
    }
}
