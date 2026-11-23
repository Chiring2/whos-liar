
package client;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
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
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;

import common.Protocol;

public class RoundOutcomePanel extends JPanel {

    private final JLabel titleLabel =
        new JLabel("라운드 결과 대기 중", SwingConstants.CENTER);

    private final JLabel statusLabel =
        new JLabel(" ", SwingConstants.CENTER);

    private final JTextArea detailArea = new JTextArea();

    // 라이어 정답 입력
    private final JTextField guessField = new JTextField();
    private final JButton guessButton = new JButton("정답 제출");
    private final JPanel guessPanel =
        new JPanel(new BorderLayout(8, 0));

    private Consumer<String> onGuess;
    private Timer guessTimeout;
    private boolean canGuess = false;

    public RoundOutcomePanel() {

        setLayout(new BorderLayout(12, 12));
        setBorder(new EmptyBorder(18, 18, 18, 18));

        titleLabel.setFont(
            new Font("SansSerif", Font.BOLD, 25)
        );

        statusLabel.setFont(
            new Font("SansSerif", Font.BOLD, 18)
        );

        JPanel heading = new JPanel(
            new BorderLayout(0, 10)
        );

        heading.add(titleLabel, BorderLayout.NORTH);
        heading.add(statusLabel, BorderLayout.SOUTH);

        add(heading, BorderLayout.NORTH);

        // 결과 표시 영역
        detailArea.setEditable(false);
        detailArea.setLineWrap(true);
        detailArea.setWrapStyleWord(true);

        detailArea.setFont(
            new Font("SansSerif", Font.PLAIN, 19)
        );

        detailArea.setBorder(
            new EmptyBorder(12, 12, 12, 12)
        );

        add(
            new JScrollPane(detailArea),
            BorderLayout.CENTER
        );

        // 정답 입력 영역
        guessPanel.add(guessField, BorderLayout.CENTER);
        guessPanel.add(guessButton, BorderLayout.EAST);
        guessPanel.setVisible(false);

        add(guessPanel, BorderLayout.SOUTH);

        guessButton.addActionListener(e -> submitGuess());
        guessField.addActionListener(e -> submitGuess());
    }

    // 서버에 정답을 전송할 동작 연결
    public void setGuessAction(Consumer<String> action) {
        onGuess = action;
    }

    // 정체 공개
    // /REVEAL|닉네임|득표수|정체
    public void showReveal(
            String accused,
            int votes,
            String identity,
            String voteCounts) {

        stopGuess();

        titleLabel.setText("정체 공개");

        if ("NONE".equals(accused)) {

            statusLabel.setText(
                "지목된 사람이 없습니다. (동점 또는 무투표)"
            );

        } else if ("LIAR".equals(identity)) {

            statusLabel.setText(
                accused + " (" + votes + "표) - 라이어!"
            );

        } else if ("CITIZEN".equals(identity)) {

            statusLabel.setText(
                accused + " (" + votes + "표) - 시민!"
            );

        } else {

            statusLabel.setText(
                "정체 정보를 확인할 수 없습니다."
            );
        }

        // 투표 결과도 함께 표시
        detailArea.setText(
            "[참가자별 득표수]\n"
            + formatCounts(voteCounts)
        );

        guessPanel.setVisible(false);

        revalidate();
        repaint();
    }

    // 라이어 정답 기회
    // /GUESS_START|라이어닉네임|제한시간
    public void showGuess(
            String liarNickname,
            String myNickname,
            int seconds) {

        stopGuess();

        titleLabel.setText("라이어 정답 기회");

        // 라이어 본인에게만 입력 권한 부여
        canGuess = liarNickname.equals(myNickname)
                && seconds > 0;

        guessField.setText("");
        guessField.setEnabled(canGuess);
        guessButton.setEnabled(canGuess);
        guessPanel.setVisible(canGuess);

        if (canGuess) {

            statusLabel.setText(
                "당신은 라이어입니다. 정답을 한 번 입력하세요!"
            );

            detailArea.setText(
                "제시어를 맞히면 라이어가 승리합니다.\n"
                + "남은 시간은 게임 화면 오른쪽 위에서 확인하세요."
            );

            SwingUtilities.invokeLater(
                () -> guessField.requestFocusInWindow()
            );

            // 제한 시간 경과 시 정답 입력 비활성화
            guessTimeout = new Timer(
                seconds * 1000,
                e -> {
                    canGuess = false;
                    guessField.setEnabled(false);
                    guessButton.setEnabled(false);

                    statusLabel.setText(
                        "정답 입력 시간이 종료되었습니다."
                    );
                }
            );

            guessTimeout.setRepeats(false);
            guessTimeout.start();

        } else {

            statusLabel.setText(
                liarNickname + "님이 정답을 입력하는 중입니다."
            );

            detailArea.setText(
                "라이어의 정답 결과를 기다려 주세요."
            );
        }

        revalidate();
        repaint();
    }

    // 라운드 결과
    // /ROUND_RESULT|승리팀|라이어|제시어|점수변경
    public void showRoundResult(
            String winner,
            String liar,
            String word,
            String scoreChanges) {

        stopGuess();
        guessPanel.setVisible(false);

        titleLabel.setText("라운드 결과");

        if ("LIAR".equals(winner)) {

            statusLabel.setText("라이어 승리!");

        } else if ("CITIZEN".equals(winner)) {

            statusLabel.setText("시민 승리!");

        } else {

            statusLabel.setText(
                "라운드가 종료되었습니다."
            );
        }

        detailArea.setText(
            "라이어: " + liar + "\n"
            + "제시어: " + word + "\n\n"
            + "[이번 라운드 획득 점수]\n"
            + formatCounts(scoreChanges)
        );

        revalidate();
        repaint();
    }

    // 닉네임:숫자 목록을 보기 좋게 변환
    private String formatCounts(String value) {

        if (value == null || value.trim().isEmpty()) {
            return "표시할 정보가 없습니다.";
        }

        StringBuilder result = new StringBuilder();

        for (String item : value.split(",")) {

            int index = item.lastIndexOf(':');

            if (index <= 0) {
                continue;
            }

            String name =
                item.substring(0, index).trim();

            String number =
                item.substring(index + 1).trim();

            if (!name.isEmpty()) {

                result.append(name)
                      .append(" : ")
                      .append(number)
                      .append('\n');
            }
        }

        return result.length() == 0
            ? "표시할 정보가 없습니다."
            : result.toString();
    }

    // 정답 제출
    private void submitGuess() {

        if (!canGuess || onGuess == null) {
            return;
        }

        String answer = guessField.getText().trim();

        if (answer.isEmpty()) {

            JOptionPane.showMessageDialog(
                this,
                "정답을 입력해주세요."
            );
            return;
        }

        if (answer.length() > Protocol.MAX_TEXT) {

            JOptionPane.showMessageDialog(
                this,
                "정답은 100자 이내로 입력해주세요."
            );
            return;
        }

        // 중복 제출 방지
        canGuess = false;

        guessField.setEnabled(false);
        guessButton.setEnabled(false);

        statusLabel.setText(
            "정답 제출 완료 - 결과를 기다리는 중"
        );

        stopGuessTimer();

        // 실제 게임에서는 서버로 /GUESS 전송
        onGuess.accept(answer);
    }

    // 정답 입력 타이머 종료
    private void stopGuessTimer() {

        if (guessTimeout != null) {
            guessTimeout.stop();
            guessTimeout = null;
        }
    }

    // 정답 입력 비활성화
    private void stopGuess() {

        stopGuessTimer();
        canGuess = false;

        guessField.setEnabled(false);
        guessButton.setEnabled(false);
    }

    // 다음 라운드 시작 시 초기화
    public void reset() {

        stopGuess();

        guessPanel.setVisible(false);
        guessField.setText("");

        titleLabel.setText("라운드 결과 대기 중");
        statusLabel.setText(" ");
        detailArea.setText("");

        revalidate();
        repaint();
    }

    // 서버 없이 화면 미리보기
    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            JFrame frame = new JFrame(
                "Who's Liar - 라운드 결과 미리보기"
            );

            RoundOutcomePanel panel =
                new RoundOutcomePanel();

            // 미리보기용 정답 제출
            panel.setGuessAction(answer ->
                JOptionPane.showMessageDialog(
                    panel,
                    "미리보기 정답: " + answer
                )
            );

            JButton reveal =
                new JButton("정체 공개");

            JButton guess =
                new JButton("정답 입력");

            JButton result =
                new JButton("라운드 결과");

            reveal.addActionListener(e ->
                panel.showReveal(
                    "테스트B",
                    2,
                    "LIAR",
                    "테스트B:2,테스트C:1,테스트A:0"
                )
            );

            // 미리보기에서는 30초
            guess.addActionListener(e ->
                panel.showGuess(
                    "테스트B",
                    "테스트B",
                    30
                )
            );

            result.addActionListener(e ->
                panel.showRoundResult(
                    "CITIZEN",
                    "테스트B",
                    "사과",
                    "테스트A:+1,테스트B:+0,테스트C:+1"
                )
            );

            JPanel controls = new JPanel(
                new FlowLayout()
            );

            controls.add(reveal);
            controls.add(guess);
            controls.add(result);

            frame.setLayout(new BorderLayout());

            frame.add(panel, BorderLayout.CENTER);
            frame.add(controls, BorderLayout.SOUTH);

            frame.setSize(850, 550);
            frame.setLocationRelativeTo(null);

            frame.setDefaultCloseOperation(
                JFrame.DISPOSE_ON_CLOSE
            );

            frame.setVisible(true);

            reveal.doClick();
        });
    }
}
