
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
        new JLabel("라운드: - / -", SwingConstants.CENTER);

    private final JLabel phaseLabel =
        new JLabel("현재 단계: 준비 중", SwingConstants.CENTER);

    // 본인의 역할 및 제시어
    private final JLabel myRoleLabel =
        new JLabel("역할 및 제시어를 기다리는 중...",
                   SwingConstants.CENTER);

    // 공용 타이머
    private final JLabel timerLabel =
        new JLabel("남은 시간: -", SwingConstants.RIGHT);

    // 라운드 기록
    private final JTextArea roundLogArea = new JTextArea();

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

    // 게임 단계별 중앙 화면
    private final JPanel stagePanel =
        new JPanel(new BorderLayout());

    // 타이머
    private Timer phaseTimer;
    private int remainingSeconds;

    // 생성자
    public GamePanel() {

        setLayout(new BorderLayout(8, 8));
        setBorder(new EmptyBorder(12, 12, 12, 12));

        // ==============================
        // 상단 게임 정보
        // ==============================

        JLabel titleLabel =
            new JLabel("WHO'S LIAR? - 게임");

        titleLabel.setFont(
            new Font("SansSerif", Font.BOLD, 22)
        );

        roundLabel.setFont(
            new Font("SansSerif", Font.BOLD, 16)
        );

        phaseLabel.setFont(
            new Font("SansSerif", Font.PLAIN, 15)
        );

        myRoleLabel.setFont(
            new Font("SansSerif", Font.BOLD, 16)
        );

        timerLabel.setFont(
            new Font("SansSerif", Font.BOLD, 17)
        );

        timerLabel.setPreferredSize(
            new Dimension(150, 35)
        );

        // 제목과 타이머
        JPanel titleRow =
            new JPanel(new BorderLayout(10, 0));

        titleRow.add(titleLabel, BorderLayout.WEST);
        titleRow.add(timerLabel, BorderLayout.EAST);

        // 라운드, 단계, 역할 정보
        JPanel roundInfo =
            new JPanel(new GridLayout(3, 1, 0, 4));

        roundInfo.add(roundLabel);
        roundInfo.add(phaseLabel);
        roundInfo.add(myRoleLabel);

        JPanel header =
            new JPanel(new BorderLayout(0, 8));

        header.add(titleRow, BorderLayout.NORTH);
        header.add(roundInfo, BorderLayout.CENTER);

        add(header, BorderLayout.NORTH);

        // ==============================
        // 왼쪽 점수판
        // ==============================

        JTable scoreTable = new JTable(scoreModel);

        scoreTable.setRowHeight(32);
        scoreTable.setEnabled(false);

        scoreTable.getTableHeader()
            .setReorderingAllowed(false);

        JPanel scorePanel =
            new JPanel(new BorderLayout(5, 5));

        // 기존 230px에서 175px로 축소
        scorePanel.setPreferredSize(
            new Dimension(175, 0)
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

        // ==============================
        // 중앙 게임 화면
        // ==============================

        // 기존 20px에서 8px로 축소
        stagePanel.setBorder(
            new EmptyBorder(8, 8, 8, 8)
        );

        showStageText(
            "서버에서 라운드 시작을 기다리고 있습니다."
        );

        add(stagePanel, BorderLayout.CENTER);

        // ==============================
        // 오른쪽 라운드 기록
        // ==============================

        roundLogArea.setEditable(false);
        roundLogArea.setLineWrap(true);
        roundLogArea.setWrapStyleWord(true);

        roundLogArea.setFont(
            new Font("SansSerif", Font.PLAIN, 14)
        );

        JPanel logPanel =
            new JPanel(new BorderLayout(5, 5));

        // 기존 275px에서 210px로 축소
        logPanel.setPreferredSize(
            new Dimension(210, 0)
        );

        logPanel.add(
            new JLabel("라운드 기록"),
            BorderLayout.NORTH
        );

        logPanel.add(
            new JScrollPane(roundLogArea),
            BorderLayout.CENTER
        );

        add(logPanel, BorderLayout.EAST);
    }

    // ==============================
    // 역할 및 제시어 표시
    // ==============================

    public void setMyRole(String role, String wordOrCategory) {

        if ("LIAR".equals(role)) {

            myRoleLabel.setText(
                "라이어 · 카테고리: " + wordOrCategory
            );

        } else if ("CITIZEN".equals(role)) {

            myRoleLabel.setText(
                "제시어: " + wordOrCategory
            );

        } else {

            myRoleLabel.setText(
                "역할 정보를 확인할 수 없습니다."
            );
        }
    }

    // ==============================
    // 라운드 기록
    // ==============================

    // 새 라운드 시작 시 기록 초기화
    public void clearRoundLog() {
        roundLogArea.setText("");
    }

    // 발언, 채팅, 시스템 메시지 추가
    public void appendRoundLog(String text) {

        roundLogArea.append(text + "\n");

        roundLogArea.setCaretPosition(
            roundLogArea.getDocument().getLength()
        );
    }

    // ==============================
    // 라운드 정보 및 점수판
    // ==============================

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

    public void updateScores(String scores) {

        scoreModel.setRowCount(0);

        if (scores == null || scores.trim().isEmpty()) {
            return;
        }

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

    // ==============================
    // 게임 단계 타이머
    // ==============================

    public void startPhase(
            String phaseName,
            int seconds) {

        stopPhaseTimer();

        phaseLabel.setText(
            "현재 단계: " + phaseName
        );

        remainingSeconds = Math.max(0, seconds);

        updateTimerLabel();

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

    private void updateTimerLabel() {

        timerLabel.setText(
            "남은 시간: " + remainingSeconds + "초"
        );
    }

    public void stopPhaseTimer() {

        if (phaseTimer != null) {

            phaseTimer.stop();
            phaseTimer = null;
        }
    }

    // ==============================
    // 게임 화면 전환
    // ==============================

    public void showStageContent(JPanel content) {

        stagePanel.removeAll();

        stagePanel.add(
            content,
            BorderLayout.CENTER
        );

        stagePanel.revalidate();
        stagePanel.repaint();
    }

    public void showStageText(String message) {

        stagePanel.removeAll();

        JLabel label = new JLabel(
            message,
            SwingConstants.CENTER
        );

        label.setFont(
            new Font("SansSerif", Font.PLAIN, 17)
        );

        stagePanel.add(label, BorderLayout.CENTER);

        stagePanel.revalidate();
        stagePanel.repaint();
    }

    // ==============================
    // 게임 초기화
    // ==============================

    public void resetGame() {

        stopPhaseTimer();

        roundLabel.setText("라운드: - / -");
        phaseLabel.setText("현재 단계: 준비 중");
        timerLabel.setText("남은 시간: -");

        myRoleLabel.setText(
            "역할 및 제시어를 기다리는 중..."
        );

        scoreModel.setRowCount(0);
        clearRoundLog();

        showStageText(
            "서버에서 라운드 시작을 기다리고 있습니다."
        );
    }

    // ==============================
    // 게임 화면 미리보기
    // ==============================

    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            JFrame frame = new JFrame(
                "Who's Liar - 게임 화면 미리보기"
            );

            GamePanel panel = new GamePanel();

            panel.setRound(
                1,
                3,
                "테스트A:0,테스트B:1,테스트C:2"
            );

            panel.startPhase("카드 선택", 5);

            // 카드 선택 화면
            CardSelectionPanel cards =
                new CardSelectionPanel();

            cards.startSelection(3, number -> {

                cards.markTaken(number, "테스트A");

                cards.showMyRole(
                    "CITIZEN",
                    "사과"
                );

                panel.setMyRole(
                    "CITIZEN",
                    "사과"
                );
            });

            // 다른 참가자가 선택한 카드
            cards.markTaken(2, "테스트B");

            panel.showStageContent(cards);

            frame.setContentPane(panel);
            frame.setSize(1100, 700);
            frame.setLocationRelativeTo(null);

            frame.setDefaultCloseOperation(
                JFrame.DISPOSE_ON_CLOSE
            );

            frame.setVisible(true);
        });
    }
}
