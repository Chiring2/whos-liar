
package client;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.function.Consumer;

import javax.swing.*;

import common.Protocol;

public class RoundOutcomePanel extends JPanel implements GamePanel.Compact {

    // 결과 화면 제목 및 안내
    private final JLabel titleLabel =
        new JLabel("라운드 결과 대기 중", SwingConstants.CENTER);

    private final JLabel statusLabel =
        new JLabel(" ", SwingConstants.CENTER);

    private final JTextArea detailArea =
        new JTextArea();
    private final JLabel detailTitle = new JLabel("사건 기록");
    private final JTextArea scoresArea = new JTextArea();
    private final JPanel scoresPanel = new JPanel(new BorderLayout(0, Theme.GAP));

    // 라이어 정답 입력
    private final JTextField guessField =
        new JTextField();

    private final JButton guessButton =
        new JButton("정답 제출");

    private final JPanel guessPanel =
        new JPanel(new BorderLayout(8, 0));

    private Consumer<String> onGuess;
    private Timer guessTimeout;

    private boolean canGuess = false;

    // 스파이 적발 상태
    private boolean spyCaught = false;
    private String revealedSpy = "";

    // 동점 및 무투표 상태
    private boolean noAccused = false;
    private boolean noVotes = false;

    private JPanel record;
    private JPanel heading;
    private boolean compact = false;

    public RoundOutcomePanel() {

        setLayout(new BorderLayout(Theme.GAP, Theme.GAP));
        Theme.stylePanel(this);
        setBorder(Theme.padding(Theme.GAP));
        Theme.styleTitle(titleLabel);
        statusLabel.setFont(Theme.BUTTON_FONT);
        statusLabel.setForeground(Theme.PRIMARY);

        heading =
            new JPanel(new BorderLayout(0, 10));

        Theme.styleSurface(heading);
        heading.setBackground(Theme.NAVY);
        heading.add(titleLabel, BorderLayout.NORTH);
        heading.add(statusLabel, BorderLayout.SOUTH);

        add(heading, BorderLayout.NORTH);

        // 결과 표시 영역
        record = new JPanel(new BorderLayout(0, Theme.GAP));
        buildSection(record, detailTitle, detailArea);
        record.setBackground(PaperFormPanel.PAPER);
        detailTitle.setForeground(PaperFormPanel.INK_BRASS);
        detailArea.setBackground(PaperFormPanel.PAPER);
        detailArea.setForeground(PaperFormPanel.INK);
        buildSection(scoresPanel, new JLabel("획득 점수"), scoresArea);
        scoresPanel.setPreferredSize(new Dimension(182, 0));
        scoresPanel.setVisible(false);
        add(record, BorderLayout.CENTER);
        add(scoresPanel, BorderLayout.EAST);

        // 정답 입력 영역
        Theme.styleInput(guessField);
        Theme.styleButton(guessButton, Theme.ButtonType.PRIMARY);
        guessField.getAccessibleContext().setAccessibleName("라이어 정답");
        guessPanel.setOpaque(false);
        ((BorderLayout) guessPanel.getLayout()).setHgap(14);
        guessPanel.add(guessField, BorderLayout.CENTER);
        guessPanel.add(guessButton, BorderLayout.EAST);

        guessPanel.setVisible(false);

        add(guessPanel, BorderLayout.SOUTH);

        // 버튼과 Enter 키로 정답 제출
        guessButton.addActionListener(e -> submitGuess());
        guessField.addActionListener(e -> submitGuess());
    }

    private static void buildSection(JPanel section, JLabel title, JTextArea text) {
        Theme.styleSurface(section);
        Theme.styleSection(title);
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        Theme.styleTextArea(text);
        text.setBorder(null);
        JScrollPane scroll = new JScrollPane(text);
        Theme.styleScroll(scroll);
        scroll.setBorder(null);
        section.add(title, BorderLayout.NORTH);
        section.add(scroll, BorderLayout.CENTER);
    }

    // 서버에 정답을 전송할 동작 연결
    // 무대 아래 띠에서는 결과 글은 무대가 보여 주니 안내와 정답 입력만 남긴다
    @Override public void setCompact(boolean on) {
        if (compact == on) return;
        compact = on;
        removeAll();
        if (on) {
            scoresPanel.setVisible(false);
            setOpaque(false);
            StagePaper.accent(statusLabel);
            StagePaper.input(guessField);
            StagePaper.button(guessButton);
            StagePaper.layout(this, StagePaper.heading(titleLabel, statusLabel), StagePaper.body(guessArea()));
        } else {
            setLayout(new BorderLayout(Theme.GAP, Theme.GAP));
            Theme.stylePanel(this);
            setBorder(Theme.padding(Theme.GAP));
            Theme.styleTitle(titleLabel);
            titleLabel.setHorizontalAlignment(SwingConstants.CENTER);
            statusLabel.setFont(Theme.BUTTON_FONT);
            statusLabel.setForeground(Theme.PRIMARY);
            statusLabel.setHorizontalAlignment(SwingConstants.CENTER);
            Theme.styleInput(guessField);
            Theme.styleButton(guessButton, Theme.ButtonType.PRIMARY);
            heading.removeAll();
            heading.add(titleLabel, BorderLayout.NORTH);
            heading.add(statusLabel, BorderLayout.SOUTH);
            add(heading, BorderLayout.NORTH);
            add(record, BorderLayout.CENTER);
            add(scoresPanel, BorderLayout.EAST);
            add(guessPanel, BorderLayout.SOUTH);
        }
        revalidate();
        repaint();
    }

    /*
     * 띠 오른쪽 칸. 라이어가 아니면 입력 줄이 없어 칸이 비어 보여서,
     * 답이 적힐 빈칸을 흐리게 그려 "라이어가 여기 답을 적는 중"이라는 느낌을 준다.
     */
    private JPanel guessArea() {
        JPanel area = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g0) {
                if (guessPanel.isVisible()) return;
                Graphics2D g = PaperDesk.smooth(g0);
                int y = getHeight() / 2 + 8;
                g.setFont(Theme.font(Font.BOLD, 14));
                g.setColor(PaperDesk.INK_SUB);
                g.drawString("라이어의 답", 4, y);
                g.setColor(PaperDesk.LINE);
                g.setStroke(PaperDesk.dashed());
                g.drawLine(100, y + 4, getWidth() - 4, y + 4);
                g.dispose();
            }
        };
        area.setOpaque(false);
        area.setPreferredSize(new Dimension(0, 44));
        area.add(guessPanel, BorderLayout.CENTER);
        return area;
    }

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

        detailTitle.setText("투표 기록");
        scoresPanel.setVisible(false);
        noAccused = Protocol.NONE.equals(accused);
        noVotes = noAccused && votes == 0;

        spyCaught =
            Protocol.SPY.equals(identity)
            && !noAccused;

        revealedSpy = spyCaught ? accused : "";

        titleLabel.setText(
            spyCaught
                ? "스파이 정체 공개"
                : "정체 공개"
        );

        String explanation = "";

        if (noAccused) {

            statusLabel.setText(
                "라이어를 찾지 못했습니다."
            );

            explanation = noVotes
                ? "아무도 투표하지 않았습니다.\n라이어가 승리합니다.\n\n"
                : "동점이라 라이어를 찾지 못했습니다.\n라이어가 승리합니다.\n\n";

        } else if (spyCaught) {

            statusLabel.setText(
                accused + " (" + votes + "표) - 스파이!"
            );

        } else if (Protocol.LIAR.equals(identity)) {

            statusLabel.setText(
                accused + " (" + votes + "표) - 라이어!"
            );

        } else if (Protocol.CITIZEN.equals(identity)) {

            statusLabel.setText(
                accused + " (" + votes + "표) - 시민!"
            );

        } else {

            statusLabel.setText(
                "정체 정보를 확인할 수 없습니다."
            );
        }

        detailArea.setText(
            explanation
            + "[참가자별 득표수]\n"
            + formatCounts(voteCounts)
        );

        detailArea.setCaretPosition(0);

        guessPanel.setVisible(false);

        revalidate();
        repaint();
    }

    // 라이어 공개 및 정답 기회
    // /GUESS_START|라이어닉네임|제한시간
    public void showGuess(
            String liarNickname,
            String myNickname,
            int seconds) {

        stopGuess();

        detailTitle.setText("정답 확인");
        scoresPanel.setVisible(false);
        titleLabel.setText(
            spyCaught
                ? "라이어 공개 및 정답 기회"
                : "라이어 정답 기회"
        );

        // 스파이 적발 시 정답은 점수에만 영향을 준다.
        String rule = spyCaught
            ? "스파이 적발 결과는 유지됩니다.\n"
                + "라이어가 맞히면 +1점입니다."
            : "제시어를 맞히면 라이어가 승리합니다.";

        String revealText =
            (spyCaught
                ? "스파이: " + revealedSpy + "\n"
                : "")
            + "라이어: " + liarNickname + "\n\n";

        // 라이어만 정답을 제출할 수 있다.
        canGuess =
            liarNickname.equals(myNickname)
            && seconds > 0;

        guessField.setText("");
        guessField.setEnabled(canGuess);
        guessButton.setEnabled(canGuess);
        guessPanel.setVisible(canGuess);

        if (canGuess) {

            statusLabel.setText(
                "정답을 한 번 입력하세요!"
            );

            detailArea.setText(
                revealText
                + rule + "\n"
                + "남은 시간은 게임 화면 오른쪽 위에서 확인하세요."
            );

            SwingUtilities.invokeLater(
                () -> guessField.requestFocusInWindow()
            );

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
                revealText
                + rule + "\n"
                + "라이어의 정답 결과를 기다려 주세요."
            );
        }

        detailArea.setCaretPosition(0);

        revalidate();
        repaint();
    }

    // 기존 결과 메시지와의 호환
    public void showRoundResult(
            String winner,
            String liar,
            String word,
            String scoreChanges) {

        String[] fields = Protocol.split(
            scoreChanges == null ? "" : scoreChanges,
            3
        );

        showRoundResult(
            winner,
            liar,
            word,
            fields[0],
            fields.length >= 2 ? fields[1] : "",
            fields.length >= 3 ? fields[2] : revealedSpy
        );
    }

    // 4주차 확장 라운드 결과
    // 승리팀, 라이어, 시민 단어, 점수, 라이어 단어, 스파이
    public void showRoundResult(
            String winner,
            String liar,
            String word,
            String scoreChanges,
            String liarWord,
            String spy) {

        stopGuess();
        guessPanel.setVisible(false);

        titleLabel.setText("라운드 사건 보고서");
        detailTitle.setText("정체와 제시어");

        StringBuilder result = new StringBuilder();

        if (Protocol.LIAR.equals(winner)) {

            statusLabel.setText("라이어 승리!");

            if (noAccused) {

                result.append(
                    noVotes
                        ? "아무도 투표하지 않아 라이어가 승리했습니다.\n\n"
                        : "동점이라 라이어를 찾지 못했습니다.\n\n"
                );
            }

        } else if (Protocol.CITIZEN.equals(winner)) {

            statusLabel.setText("시민 승리!");

        } else if (Protocol.SPY.equals(winner)) {

            Integer liarPoint = findRoundScore(scoreChanges, liar);

            if (liarPoint == null) {
                statusLabel.setText(
                    "<html><center>스파이 적발!<br>"
                    + "라이어의 정답 여부를 확인할 수 없습니다.</center></html>"
                );
            } else if (liarPoint == 1) {
                statusLabel.setText(
                    "<html><center>스파이 적발!<br>"
                    + "하지만 라이어가 제시어를 맞혔습니다 (라이어 +1)</center></html>"
                );
            } else {
                statusLabel.setText(
                    "<html><center>스파이 적발!<br>"
                    + "라이어도 제시어를 맞히지 못했습니다.</center></html>"
                );
            }

        } else if (Protocol.VOID.equals(winner)) {

            // 스파이 모드 무효 라운드
            statusLabel.setText("라운드 무효");

            result.append(
                "재투표도 동점이라 이번 라운드는 무효입니다.\n"
                + "모든 참가자의 획득 점수는 0점입니다.\n"
                + "무효 라운드도 전체 라운드 수에 포함됩니다.\n\n"
            );

        } else {

            statusLabel.setText("라운드 종료");
        }

        // 라이어 공개
        if (hasValue(liar)) {

            result.append("라이어: ")
                  .append(liar)
                  .append('\n');
        }

        // 스파이 모드의 스파이 공개
        if (hasValue(spy)) {

            result.append("스파이: ")
                  .append(spy)
                  .append('\n');
        }

        // 바보 모드는 시민과 라이어의 단어를 구분해서 표시
        if (hasValue(liarWord)) {

            result.append("\n[바보 모드 제시어 공개]\n");

            result.append("시민이 받은 제시어: ")
                  .append(word)
                  .append('\n');

            result.append("라이어가 받은 제시어: ")
                  .append(liarWord)
                  .append('\n');

        } else {

            result.append("제시어: ")
                  .append(word)
                  .append('\n');
        }

        // 점수는 서버에서 계산한 값을 그대로 표시
        scoresArea.setText(formatCounts(scoreChanges));
        scoresArea.setCaretPosition(0);
        scoresPanel.setVisible(!compact);

        detailArea.setText(result.toString());
        detailArea.setCaretPosition(0);

        revalidate();
        repaint();
    }

    // 라이어 본인의 이번 라운드 획득 점수만 확인
    private Integer findRoundScore(String scoreChanges, String nickname) {

        if (scoreChanges == null || !hasValue(nickname)) {
            return null;
        }

        for (String entry : scoreChanges.split(",")) {
            int separator = entry.lastIndexOf(':');

            if (separator <= 0) {
                continue;
            }

            String name = entry.substring(0, separator).trim();

            if (!nickname.equals(name)) {
                continue;
            }

            try {
                return Integer.parseInt(
                    entry.substring(separator + 1).trim()
                );
            } catch (NumberFormatException e) {
                return null;
            }
        }

        return null;
    }

    // 빈 문자열 및 NONE 검사
    private boolean hasValue(String value) {

        return value != null
            && !value.trim().isEmpty()
            && !Protocol.NONE.equals(value);
    }

    // 닉네임:숫자 목록을 화면에 표시
    private String formatCounts(String value) {

        if (value == null || value.trim().isEmpty()) {

            return "표시할 정보가 없습니다.";
        }

        StringBuilder result =
            new StringBuilder();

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

        String answer =
            guessField.getText().trim();

        if (answer.isEmpty()) {

            GameDialog.notice(
                this, "정답 입력 안내",
                "정답을 입력해주세요."
            );

            return;
        }

        if (answer.length() > Protocol.MAX_TEXT) {

            GameDialog.notice(
                this, "정답 입력 안내",
                "정답은 100자 이내로 입력해주세요."
            );

            return;
        }

        // 정답 중복 제출 방지
        canGuess = false;

        guessField.setEnabled(false);
        guessButton.setEnabled(false);

        statusLabel.setText(
            "정답 제출 완료 - 결과를 기다리는 중"
        );

        stopGuessTimer();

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

    // 새 라운드 시작 시 초기화
    public void reset() {

        stopGuess();

        spyCaught = false;
        revealedSpy = "";

        noAccused = false;
        noVotes = false;

        guessPanel.setVisible(false);
        guessField.setText("");

        titleLabel.setText("라운드 결과 대기 중");
        statusLabel.setText(" ");
        detailArea.setText("");
        detailTitle.setText("사건 기록");
        scoresArea.setText("");
        scoresPanel.setVisible(false);

        revalidate();
        repaint();
    }

    // 서버 없이 모드별 결과 화면 확인
    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            Theme.install();
            JFrame frame = new JFrame(
                "Who's Liar - 모드별 결과 미리보기"
            );

            RoundOutcomePanel panel =
                new RoundOutcomePanel();

            JButton foolButton =
                new JButton("바보 모드");

            JButton voidButton =
                new JButton("라운드 무효");

            JButton tieButton =
                new JButton("동점");

            JButton noVoteButton =
                new JButton("무투표");

            JButton spyButton =
                new JButton("스파이 적발(정답)");

            JButton spyWrongButton =
                new JButton("스파이 적발(오답)");

            // 바보 모드 결과
            foolButton.addActionListener(e -> {

                panel.reset();

                panel.showRoundResult(
                    Protocol.CITIZEN,
                    "테스트B",
                    "사과",
                    "테스트A:+1,테스트B:+0,테스트C:+1",
                    "배",
                    ""
                );
            });

            // 재투표 동점으로 무효
            voidButton.addActionListener(e -> {

                panel.reset();

                panel.showRoundResult(
                    Protocol.VOID,
                    "테스트C",
                    "사과",
                    "테스트A:+0,테스트B:+0,"
                    + "테스트C:+0,테스트D:+0",
                    "",
                    "테스트B"
                );
            });

            // 일반 모드 동점
            tieButton.addActionListener(e -> {

                panel.reset();

                panel.showReveal(
                    Protocol.NONE,
                    1,
                    Protocol.NONE,
                    "테스트A:1,테스트B:1,테스트C:1"
                );

                panel.showRoundResult(
                    Protocol.LIAR,
                    "테스트B",
                    "사과",
                    "테스트A:+0,테스트B:+2,테스트C:+0",
                    "",
                    ""
                );
            });

            // 일반 모드 무투표
            noVoteButton.addActionListener(e -> {

                panel.reset();

                panel.showReveal(
                    Protocol.NONE,
                    0,
                    Protocol.NONE,
                    "테스트A:0,테스트B:0,테스트C:0"
                );

                panel.showRoundResult(
                    Protocol.LIAR,
                    "테스트B",
                    "사과",
                    "테스트A:+0,테스트B:+2,테스트C:+0",
                    "",
                    ""
                );
            });

            // 스파이 적발 결과
            spyButton.addActionListener(e -> {

                panel.reset();

                panel.showRoundResult(
                    Protocol.SPY,
                    "테스트C",
                    "사과",
                    "테스트A:+1,테스트B:+0,"
                    + "테스트C:+1,테스트D:+1",
                    "",
                    "테스트B"
                );
            });

            // 스파이 적발 후 라이어가 정답을 맞히지 못한 경우
            spyWrongButton.addActionListener(e -> {

                panel.reset();

                panel.showRoundResult(
                    Protocol.SPY,
                    "테스트C",
                    "사과",
                    "테스트A:+1,테스트B:+0,"
                    + "테스트C:+0,테스트D:+1",
                    "",
                    "테스트B"
                );
            });

            JPanel controls =
                new JPanel(new FlowLayout());

            controls.add(foolButton);
            controls.add(voidButton);
            controls.add(tieButton);
            controls.add(noVoteButton);
            controls.add(spyButton);
            controls.add(spyWrongButton);

            frame.setLayout(new BorderLayout());

            frame.add(panel, BorderLayout.CENTER);
            frame.add(controls, BorderLayout.SOUTH);

            frame.setSize(900, 600);
            frame.setLocationRelativeTo(null);

            frame.setDefaultCloseOperation(
                JFrame.DISPOSE_ON_CLOSE
            );

            frame.setVisible(true);

            foolButton.doClick();
        });
    }
}
