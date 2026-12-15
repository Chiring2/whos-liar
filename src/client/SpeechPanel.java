
package client;

import java.awt.BorderLayout;
import java.awt.Font;
import java.util.function.Consumer;

import javax.swing.*;
import javax.swing.border.EmptyBorder;

import common.Protocol;

public class SpeechPanel extends JPanel implements GamePanel.Compact {

    // 현재 발언자 표시
    private final JLabel speakerLabel =
        new JLabel("발언 차례를 기다리는 중",
                   SwingConstants.CENTER);

    // 발언 기록
    private final JTextPane speechArea = new JTextPane();

    // 발언 입력
    private final JTextField speechField = new JTextField();
    private final JButton sendButton = new JButton("발언하기");

    // 현재 턴 상태
    private boolean myTurn = false;
    private boolean submitted = false;

    // 서버 요청 연결
    private Consumer<String> onSpeak;

    private JScrollPane scrollPane;
    private final JLabel title = new JLabel("차례 발언", SwingConstants.CENTER);
    private final JPanel inputPanel = new JPanel(new BorderLayout(14, 0));
    private boolean compact = false;

    public SpeechPanel() {

        setOpaque(false);

        // 중앙 발언 기록
        speechArea.setEditable(false);
        speechArea.setBackground(PaperFormPanel.PAPER);
        speechArea.setForeground(PaperFormPanel.INK);
        speechArea.setBorder(new EmptyBorder(12, 14, 12, 14));

        scrollPane =
            new JScrollPane(speechArea);

        Theme.styleScroll(scrollPane);
        scrollPane.getViewport().setBackground(PaperFormPanel.PAPER);

        // 하단 입력창
        inputPanel.setOpaque(false);
        inputPanel.add(
            speechField, BorderLayout.CENTER
        );

        inputPanel.add(
            sendButton, BorderLayout.EAST
        );

        buildFull();

        // 발언 전송
        sendButton.addActionListener(e -> sendSpeech());

        // Enter 키 전송
        speechField.addActionListener(e -> sendSpeech());

        // 처음에는 입력 불가능
        setInputEnabled(false);
    }
    // 무대 아래 띠에서는 설명이 무대에 크게 나오니 기록 칸을 접고 종이 띠 모양(제목 + 입력 줄)으로 바꾼다
    @Override public void setCompact(boolean on) {
        if (compact == on) return;
        compact = on;
        if (on) {
            StagePaper.sub(speakerLabel);
            StagePaper.input(speechField);
            StagePaper.button(sendButton);
            StagePaper.layout(this, StagePaper.heading(title, speakerLabel), StagePaper.body(inputPanel));
            colorSpeaker();
        } else {
            buildFull();
        }
        revalidate();
        repaint();
    }

    // 띠가 아닐 때(연출 없이 가운데를 쓸 때)의 원래 배치
    private void buildFull() {
        removeAll();
        setLayout(new BorderLayout(Theme.GAP, Theme.GAP));
        setBorder(Theme.padding(Theme.GAP));
        Theme.styleSection(title);
        title.setHorizontalAlignment(SwingConstants.CENTER);
        speakerLabel.setFont(Theme.BODY_FONT);
        speakerLabel.setForeground(Theme.MUTED);
        speakerLabel.setHorizontalAlignment(SwingConstants.CENTER);
        Theme.styleInput(speechField);
        Theme.styleButton(sendButton, Theme.ButtonType.PRIMARY);
        JPanel heading = new JPanel(new BorderLayout(0, 4));
        heading.setOpaque(false);
        heading.add(title, BorderLayout.NORTH);
        heading.add(speakerLabel, BorderLayout.CENTER);
        add(heading, BorderLayout.NORTH);
        add(scrollPane, BorderLayout.CENTER);
        add(inputPanel, BorderLayout.SOUTH);
    }

    // 종이 띠에서는 내 차례 안내만 황동색으로 눈에 띄게 한다
    private void colorSpeaker() {
        if (!compact) return;
        if (myTurn && !submitted) StagePaper.accent(speakerLabel);
        else StagePaper.sub(speakerLabel);
    }


    // 서버 요청 기능 등록
    public void setSpeakAction(Consumer<String> action) {
        onSpeak = action;
    }

    // /TURN|닉네임|제한시간 수신 시 사용
    public void setTurn(
            String speaker,
            String myNickname) {

        myTurn = speaker.equals(myNickname);
        submitted = false;

        speechField.setText("");

        if (myTurn) {

            speakerLabel.setText(
                "지금은 내 발언 차례입니다!"
            );

            setInputEnabled(true);
            speechField.requestFocusInWindow();

        } else {

            speakerLabel.setText(
                "현재 발언자: " + speaker
            );

            setInputEnabled(false);
        }
        colorSpeaker();
    }

    // /SPEECH|닉네임|내용 수신 시 사용
    public void addSpeech(
            String nickname,
            String message) {

        EmojiBar.appendStyled(speechArea, nickname + "  ", Theme.font(Font.BOLD, 15),
            PaperFormPanel.INK_BRASS, true);
        EmojiBar.appendStyled(speechArea, message + "\n", Theme.font(Font.PLAIN, 15),
            PaperFormPanel.INK, false);

        speechArea.setCaretPosition(
            speechArea.getDocument().getLength()
        );
    }

    // 발언 전송
    private void sendSpeech() {

        if (!myTurn || submitted) {
            return;
        }

        String message = speechField.getText().trim();

        if (message.isEmpty()) {

            GameDialog.notice(
                this, "발언 안내",
                "발언 내용을 입력해주세요."
            );

            return;
        }

        if (message.length() > Protocol.MAX_TEXT) {

            GameDialog.notice(
                this, "발언 안내",
                "발언은 100자 이내로 입력해주세요."
            );

            return;
        }

        if (onSpeak == null) {
            return;
        }

        // 중복 발언 방지
        submitted = true;
        setInputEnabled(false);

        // 실제 화면 반영은 서버의 /SPEECH 수신 후 수행
        onSpeak.accept(message);
    }

    // 입력창 활성화·비활성화
    private void setInputEnabled(boolean enabled) {

        speechField.setEnabled(enabled);
        sendButton.setEnabled(enabled);
    }

    // 새 라운드 시작 시 초기화
    public void reset() {

        speakerLabel.setText(
            "발언 차례를 기다리는 중"
        );

        speechArea.setText("");
        speechField.setText("");

        myTurn = false;
        submitted = false;

        setInputEnabled(false);
    }

    // 서버 없이 GUI 테스트
    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            Theme.install();
            JFrame frame = new JFrame(
                "Who's Liar - 발언 화면 미리보기"
            );

            SpeechPanel panel = new SpeechPanel();

            // 테스트용 발언 기록
            panel.addSpeech(
                "테스트B",
                "둥글고 맛있어요."
            );

            panel.addSpeech(
                "테스트C",
                "과일과 관련이 있어요."
            );

            // 테스트A의 발언 차례
            panel.setTurn("테스트A", "테스트A");

            // 테스트용 발언 전송
            panel.setSpeakAction(message -> {

                panel.addSpeech(
                    "테스트A",
                    message
                );
            });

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
