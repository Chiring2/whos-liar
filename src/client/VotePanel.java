
package client;

import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;

public class VotePanel extends JPanel {

    private final JLabel statusLabel = new JLabel(
        "투표 대기 중", SwingConstants.CENTER
    );

    private final JLabel selectionLabel = new JLabel(
        " ", SwingConstants.CENTER
    );

    private final JPanel candidatesPanel = new JPanel(
        new GridLayout(0, 2, 12, 12)
    );

    private final JTextArea resultsArea = new JTextArea();
    private final JScrollPane resultsScroll =
        new JScrollPane(resultsArea);

    private Consumer<String> onVote;
    private boolean voting = false;
    private String selectedCandidate = "";
    private int completedVotes = 0;
    private int totalVoters = 0;
    private Timer closeTimer;

    public VotePanel() {

        setLayout(new BorderLayout(12, 12));
        setBorder(new EmptyBorder(18, 18, 18, 18));

        statusLabel.setFont(
            new Font("SansSerif", Font.BOLD, 22)
        );

        JPanel top = new JPanel(
            new BorderLayout(0, 8)
        );

        top.add(statusLabel, BorderLayout.NORTH);
        top.add(selectionLabel, BorderLayout.SOUTH);

        add(top, BorderLayout.NORTH);

        // 투표 후보 버튼 영역
        add(
            new JScrollPane(candidatesPanel),
            BorderLayout.CENTER
        );

        // 득표수 결과 영역
        resultsArea.setEditable(false);
        resultsArea.setFont(
            new Font("SansSerif", Font.BOLD, 18)
        );

        resultsScroll.setVisible(false);

        add(resultsScroll, BorderLayout.SOUTH);
    }

    // /VOTE_START|초|ANON
    public void startVote(
            int seconds,
            String playerNames,
            String myNickname,
            Consumer<String> action) {

        reset();

        onVote = action;
        voting = seconds > 0;

        if (voting) {

            closeTimer = new Timer(
                seconds * 1000,
                e -> finishVote()
            );

            closeTimer.setRepeats(false);
            closeTimer.start();
        }

        statusLabel.setText(
            "라이어로 의심되는 사람에게 투표하세요."
        );

        totalVoters = playerNames == null ? 0 : playerNames.split(",").length;
        updateVoteInfo();

        // 참가자별 투표 버튼 생성
        if (playerNames != null) {

            for (String entry : playerNames.split(",")) {

                String candidate = entry.trim();

                // 빈 닉네임과 자기 자신은 제외
                if (candidate.isEmpty()
                        || candidate.equals(myNickname)) {
                    continue;
                }

                JButton button = new JButton(candidate);

                button.setFont(
                    new Font("SansSerif", Font.BOLD, 18)
                );

                button.addActionListener(e -> {

                    if (voting && onVote != null) {

                        onVote.accept(candidate);

                        selectedCandidate = candidate;
                        updateVoteInfo();
                    }
                });

                candidatesPanel.add(button);
            }
        }

        candidatesPanel.revalidate();
        candidatesPanel.repaint();
    }

    // /VOTE_STATUS|완료수|전체수
    public void updateStatus(int completed, int total) {

        if (!voting) {
            return;
        }

        completedVotes = completed;
        totalVoters = total;
        statusLabel.setText("라이어로 의심되는 사람에게 투표하세요.");
        updateVoteInfo();
    }

    private void updateVoteInfo() {
        String selection = selectedCandidate.isEmpty()
            ? "아직 투표하지 않았습니다."
            : "내 선택: " + selectedCandidate + " (재투표 가능)";

        selectionLabel.setText(
            "투표 현황: " + completedVotes + " / " + totalVoters
            + "명 완료 (익명)  |  " + selection
        );
    }

    // /VOTE_RESULT|닉네임:표수,...
    public void showResults(String result) {

        finishVote();

        statusLabel.setText("투표 결과 (득표수)");
        selectionLabel.setText("투표가 종료되었습니다.");

        StringBuilder text = new StringBuilder();

        if (result != null) {

            for (String entry : result.split(",")) {

                int index = entry.lastIndexOf(':');

                if (index <= 0) {
                    continue;
                }

                String nickname =
                    entry.substring(0, index).trim();

                String count =
                    entry.substring(index + 1).trim();

                try {

                    int votes = Integer.parseInt(count);

                    text.append(nickname)
                        .append(" : ")
                        .append(votes)
                        .append("표\n");

                } catch (NumberFormatException ignored) {
                    // 형식 오류 항목은 건너뛰기
                }
            }
        }

        resultsArea.setText(
            text.length() == 0
                ? "득표 정보가 없습니다."
                : text.toString()
        );

        resultsScroll.setVisible(true);

        revalidate();
        repaint();
    }

    // 투표 시간 종료
    public void finishVote() {

        voting = false;

        if (closeTimer != null) {
            closeTimer.stop();
            closeTimer = null;
        }

        for (java.awt.Component component
                : candidatesPanel.getComponents()) {

            component.setEnabled(false);
        }

        statusLabel.setText(
            "투표 시간이 종료되었습니다."
        );
    }

    // 다음 라운드 초기화
    public void reset() {

        finishVote();

        onVote = null;
        selectedCandidate = "";
        completedVotes = 0;
        totalVoters = 0;
        candidatesPanel.removeAll();

        statusLabel.setText("투표 대기 중");
        selectionLabel.setText(" ");

        resultsArea.setText("");
        resultsScroll.setVisible(false);

        revalidate();
        repaint();
    }

    // 미리보기
    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            JFrame frame = new JFrame(
                "Who's Liar - 투표 미리보기"
            );

            VotePanel panel = new VotePanel();

            panel.startVote(
                30,
                "테스트A,테스트B,테스트C",
                "테스트A",
                name -> {

                    panel.updateStatus(1, 3);

                    // 미리보기 전용 결과
                    panel.showResults(
                        "테스트B:2,테스트C:1,테스트A:0"
                    );
                }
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
