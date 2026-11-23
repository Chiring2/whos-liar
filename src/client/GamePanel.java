
package client;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

public class GamePanel extends JPanel {

    // 상단 게임 정보
    private final JLabel roundLabel =
        new JLabel("라운드: - / -");

    private final JLabel phaseLabel =
        new JLabel("현재 단계: 준비 중");

    private final JLabel timerLabel =
        new JLabel("남은 시간: -", SwingConstants.RIGHT);

    // 점수판
    private final DefaultTableModel scoreModel =
        new DefaultTableModel(
            new String[]{"참가자", "누적 점수"}, 0
        ) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

    // 게임 단계별 화면
    private final JPanel stagePanel =
        new JPanel(new BorderLayout());

    // 타이머
    private Timer phaseTimer;
    private int remainingSeconds;

    public GamePanel() {

        setLayout(new BorderLayout(12, 12));
        setBorder(new EmptyBorder(18, 18, 18, 18));

        // 게임 제목
        JLabel titleLabel =
            new JLabel("WHO'S LIAR? - 게임");

        titleLabel.setFont(
            new Font("SansSerif", Font.BOLD, 25)
        );

        // 라운드 정보
        roundLabel.setFont(
            new Font("SansSerif", Font.BOLD, 16)
        );

        phaseLabel.setFont(
            new Font("SansSerif", Font.PLAIN, 15)
        );

        // 타이머
        timerLabel.setFont(
            new Font("SansSerif", Font.BOLD, 18)
        );

        timerLabel.setPreferredSize(
            new Dimension(180, 40)
        );

        JPanel roundInfo =
            new JPanel(new GridLayout(2, 1, 0, 4));

        roundInfo.add(roundLabel);
        roundInfo.add(phaseLabel);

        // 상단 영역
        JPanel header =
            new JPanel(new BorderLayout(20, 0));

        header.add(titleLabel, BorderLayout.WEST);
        header.add(roundInfo, BorderLayout.CENTER);
        header.add(timerLabel, BorderLayout.EAST);

        add(header, BorderLayout.NORTH);

        // 점수판 테이블
        JTable scoreTable = new JTable(scoreModel);

        scoreTable.setRowHeight(32);
        scoreTable.setEnabled(false);

        scoreTable.getTableHeader()
            .setReorderingAllowed(false);

        JPanel scorePanel =
            new JPanel(new BorderLayout(5, 5));

        scorePanel.setPreferredSize(
            new Dimension(230, 0)
        );

        scorePanel.add(
            new JLabel("점수판"),
            BorderLayout.NORTH
        );

        scorePanel.add(
            new JScrollPane(scoreTable),
            BorderLayout.CENTER
        );

        add(scorePanel, BorderLayout.WEST);

        // 중앙 게임 화면
        stagePanel.setBorder(
            new EmptyBorder(20, 20, 20, 20)
        );

        showStageText(
            "서버에서 라운드 시작을 기다리고 있습니다."
        );

        add(stagePanel, BorderLayout.CENTER);
    }

    // 서버의 /ROUND 메시지 처리에 사용할 메서드
    public void setRound(
            int current,
            int total,
            String scores) {

        roundLabel.setText(
            "라운드: " + current + " / " + total
        );

        updateScores(scores);

        showStageText(
            "이번 라운드가 시작됩니다."
        );
    }

    // 참가자별 누적 점수 표시
    public void updateScores(String scores) {

        scoreModel.setRowCount(0);

        if (scores == null || scores.trim().isEmpty()) {
            return;
        }

        // 닉네임:점수,닉네임:점수 형식
        for (String entry : scores.split(",")) {

            int separator = entry.lastIndexOf(':');

            if (separator <= 0) {
                continue;
            }

            String nickname =
                entry.substring(0, separator).trim();

            String points =
                entry.substring(separator + 1).trim();

            try {

                int value = Integer.parseInt(points);

                if (!nickname.isEmpty()) {

                    scoreModel.addRow(
                        new Object[]{nickname, value}
                    );
                }

            } catch (NumberFormatException e) {

                System.out.println(
                    "점수 형식 확인 필요: " + entry
                );
            }
        }
    }

    // 단계별 타이머 시작
    public void startPhase(
            String phaseName,
            int seconds) {

        stopPhaseTimer();

        phaseLabel.setText(
            "현재 단계: " + phaseName
        );

        remainingSeconds = Math.max(0, seconds);

        updateTimerLabel();

        // 1초마다 화면의 시간 감소
        if (remainingSeconds > 0) {

            phaseTimer = new Timer(1000, e -> {

                remainingSeconds =
                    Math.max(0, remainingSeconds - 1);

                updateTimerLabel();

                if (remainingSeconds == 0) {
                    stopPhaseTimer();
                }
            });

            phaseTimer.start();
        }
    }

    // 타이머 화면 갱신
    private void updateTimerLabel() {

        timerLabel.setText(
            "남은 시간: " + remainingSeconds + "초"
        );
    }

    // 기존 타이머 종료
    public void stopPhaseTimer() {

        if (phaseTimer != null) {

            phaseTimer.stop();
            phaseTimer = null;
        }
    }

    // 이후 카드 선택·투표 화면을 표시할 영역
    public void showStageContent(JPanel content) {

        stagePanel.removeAll();

        stagePanel.add(
            content,
            BorderLayout.CENTER
        );

        stagePanel.revalidate();
        stagePanel.repaint();
    }

    // 중앙 안내 문구 표시
    public void showStageText(String message) {

        stagePanel.removeAll();

        JLabel label = new JLabel(
            message,
            SwingConstants.CENTER
        );

        label.setFont(
            new Font("SansSerif", Font.PLAIN, 18)
        );

        stagePanel.add(label, BorderLayout.CENTER);

        stagePanel.revalidate();
        stagePanel.repaint();
    }

    // 게임 종료 후 화면 초기화
    public void resetGame() {

        stopPhaseTimer();

        roundLabel.setText("라운드: - / -");
        phaseLabel.setText("현재 단계: 준비 중");
        timerLabel.setText("남은 시간: -");

        scoreModel.setRowCount(0);

        showStageText(
            "서버에서 라운드 시작을 기다리고 있습니다."
        );
    }

    // 서버 없이 게임 화면만 확인하는 미리보기
    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            JFrame frame = new JFrame(
                "Who's Liar - 게임 화면 미리보기"
            );

            GamePanel panel = new GamePanel();

            // 테스트용 라운드 및 점수
            panel.setRound(
                1,
                3,
                "테스트A:0,테스트B:1,테스트C:2"
            );

            // 테스트용 카드 선택 타이머
            panel.startPhase("카드 선택", 5);


         // 게임 화면 안에서 카드 선택 미리보기
         CardSelectionPanel cards = new CardSelectionPanel();

         cards.startSelection(3, number -> {

             cards.markTaken(number, "테스트A");

             cards.showMyRole(
                 "CITIZEN",
                 "사과"
             );
         });

         // 2번 카드는 다른 참가자가 선택
         cards.markTaken(2, "테스트B");

         // 게임 화면 중앙에 카드 선택 UI 표시
         panel.showStageContent(cards);


            frame.setContentPane(panel);

            frame.setSize(1000, 650);
            frame.setLocationRelativeTo(null);

            frame.setDefaultCloseOperation(
                JFrame.DISPOSE_ON_CLOSE
            );

            frame.setVisible(true);
        });
    }
}
