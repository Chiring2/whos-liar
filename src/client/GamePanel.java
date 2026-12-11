
package client;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import common.Protocol;

public class GamePanel extends JPanel {

    // 공통 글자 색상
    private static final Color TEXT_COLOR =
        new Color(35, 48, 66);

    private static final Color ROLE_COLOR =
        new Color(41, 85, 135);

    // 게임 모드 및 라운드 정보
    private final JLabel modeLabel =
        new JLabel("게임 모드: -", SwingConstants.CENTER);

    private final JLabel roundLabel =
        new JLabel("라운드: - / -", SwingConstants.CENTER);

    private final JLabel phaseLabel =
        new JLabel(
            "현재 단계: 준비 중",
            SwingConstants.CENTER
        );

    // 본인의 역할 및 제시어
    private final JLabel myRoleLabel =
        new JLabel(
            "역할 및 제시어를 기다리는 중...",
            SwingConstants.CENTER
        );

    // 공용 타이머
    private final JLabel timerLabel =
        new JLabel("남은 시간: -", SwingConstants.RIGHT);

    // 라운드 기록
    private final JTextArea roundLogArea =
        new JTextArea();

    // 점수판
    private final DefaultTableModel scoreModel =
        new DefaultTableModel(
            new String[]{"참가자", "누적 점수"}, 0
        ) {

            @Override
            public boolean isCellEditable(
                    int row,
                    int column) {

                return false;
            }
        };

    // 게임 단계별 중앙 화면
    private final JPanel stagePanel =
        new JPanel(new BorderLayout());

    // 타이머
    private Timer phaseTimer;
    private int remainingSeconds;

    public GamePanel() {

        setLayout(new BorderLayout(10, 10));
        setBorder(new EmptyBorder(14, 14, 14, 14));

        // 게임 제목
        JLabel titleLabel =
            new JLabel("WHO'S LIAR? - 게임");

        titleLabel.setFont(
            new Font("SansSerif", Font.BOLD, 22)
        );

        titleLabel.setForeground(TEXT_COLOR);

        // 모드 및 라운드 정보
        modeLabel.setFont(
            new Font("SansSerif", Font.BOLD, 16)
        );

        roundLabel.setFont(
            new Font("SansSerif", Font.BOLD, 16)
        );

        modeLabel.setForeground(TEXT_COLOR);
        roundLabel.setForeground(TEXT_COLOR);

        phaseLabel.setFont(
            new Font("SansSerif", Font.PLAIN, 15)
        );

        // 역할 및 제시어 강조
        myRoleLabel.setFont(
            new Font("SansSerif", Font.BOLD, 17)
        );

        myRoleLabel.setForeground(ROLE_COLOR);

        // 타이머
        timerLabel.setFont(
            new Font("SansSerif", Font.BOLD, 18)
        );

        timerLabel.setPreferredSize(
            new Dimension(160, 32)
        );

        timerLabel.setForeground(TEXT_COLOR);

        // 제목과 타이머
        JPanel titleRow =
            new JPanel(new BorderLayout(10, 0));

        titleRow.add(
            titleLabel,
            BorderLayout.WEST
        );

        titleRow.add(
            timerLabel,
            BorderLayout.EAST
        );

        // 모드와 라운드를 한 줄로 배치
        JPanel modeRow =
            new JPanel(
                new FlowLayout(
                    FlowLayout.CENTER, 20, 0
                )
            );

        modeRow.add(modeLabel);
        modeRow.add(roundLabel);

        // 현재 단계 및 역할 정보
        JPanel roundInfo =
            new JPanel(new GridLayout(3, 1, 0, 4));

        roundInfo.add(modeRow);
        roundInfo.add(phaseLabel);
        roundInfo.add(myRoleLabel);

        JPanel header =
            new JPanel(new BorderLayout(0, 8));

        header.add(titleRow, BorderLayout.NORTH);
        header.add(roundInfo, BorderLayout.CENTER);

        add(header, BorderLayout.NORTH);

        // 왼쪽 점수판
        JTable scoreTable =
            new JTable(scoreModel);

        scoreTable.setRowHeight(30);
        scoreTable.setEnabled(false);
        scoreTable.setFillsViewportHeight(true);

        scoreTable.setFont(
            new Font("SansSerif", Font.PLAIN, 14)
        );

        scoreTable.getTableHeader()
            .setReorderingAllowed(false);

        scoreTable.getTableHeader().setFont(
            new Font("SansSerif", Font.BOLD, 13)
        );

        // 점수판 데이터 가운데 정렬
        DefaultTableCellRenderer centerRenderer =
            new DefaultTableCellRenderer();

        centerRenderer.setHorizontalAlignment(
            SwingConstants.CENTER
        );

        scoreTable.getColumnModel()
            .getColumn(0)
            .setCellRenderer(centerRenderer);

        scoreTable.getColumnModel()
            .getColumn(1)
            .setCellRenderer(centerRenderer);

        JPanel scorePanel =
            new JPanel(new BorderLayout(5, 5));

        scorePanel.setPreferredSize(
            new Dimension(175, 0)
        );

        JLabel scoreTitle =
            new JLabel("점수판", SwingConstants.CENTER);

        scoreTitle.setFont(
            new Font("SansSerif", Font.BOLD, 15)
        );

        scoreTitle.setForeground(TEXT_COLOR);

        scorePanel.add(
            scoreTitle,
            BorderLayout.NORTH
        );

        scorePanel.add(
            new JScrollPane(scoreTable),
            BorderLayout.CENTER
        );

        add(scorePanel, BorderLayout.WEST);

        // 중앙 게임 화면
        stagePanel.setBorder(
            new EmptyBorder(8, 8, 8, 8)
        );

        showStageText(
            "서버에서 라운드 시작을 기다리고 있습니다."
        );

        add(stagePanel, BorderLayout.CENTER);

        // 오른쪽 라운드 기록
        roundLogArea.setEditable(false);
        roundLogArea.setLineWrap(true);
        roundLogArea.setWrapStyleWord(true);

        roundLogArea.setFont(
            new Font("SansSerif", Font.PLAIN, 14)
        );

        roundLogArea.setBorder(
            new EmptyBorder(6, 6, 6, 6)
        );

        JPanel logPanel =
            new JPanel(new BorderLayout(5, 5));

        logPanel.setPreferredSize(
            new Dimension(225, 0)
        );

        JLabel logTitle =
            new JLabel(
                "라운드 기록",
                SwingConstants.CENTER
            );

        logTitle.setFont(
            new Font("SansSerif", Font.BOLD, 15)
        );

        logTitle.setForeground(TEXT_COLOR);

        logPanel.add(
            logTitle,
            BorderLayout.NORTH
        );

        logPanel.add(
            new JScrollPane(roundLogArea),
            BorderLayout.CENTER
        );

        add(logPanel, BorderLayout.EAST);
    }

    // 현재 게임 모드 표시
    public void setMode(String mode) {

        modeLabel.setText(
            "게임 모드: "
            + WaitingRoomPanel.getModeName(mode)
        );
    }

    // 본인의 역할 및 제시어 표시
    public void setMyRole(
            String role,
            String wordOrCategory) {

        if (Protocol.LIAR.equals(role)) {

            myRoleLabel.setText(
                "라이어 · 카테고리: "
                + wordOrCategory
            );

        } else if (Protocol.SPY.equals(role)) {

            myRoleLabel.setText(
                "스파이 · 제시어: "
                + wordOrCategory
            );

        } else if (Protocol.CITIZEN.equals(role)) {

            myRoleLabel.setText(
                "제시어: " + wordOrCategory
            );

        } else {

            myRoleLabel.setText(
                "역할 정보를 확인할 수 없습니다."
            );
        }
    }

    // 새 라운드 시작 시 기록 초기화
    public void clearRoundLog() {

        roundLogArea.setText("");
    }

    // 발언, 채팅 및 시스템 메시지 누적
    public void appendRoundLog(String text) {

        roundLogArea.append(text + "\n");

        roundLogArea.setCaretPosition(
            roundLogArea.getDocument().getLength()
        );
    }

    // 라운드 정보 표시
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

        for (String entry : scores.split(",")) {

            int separator =
                entry.lastIndexOf(':');

            if (separator <= 0) {
                continue;
            }

            String nickname =
                entry.substring(0, separator).trim();

            String points =
                entry.substring(separator + 1).trim();

            try {

                int value =
                    Integer.parseInt(points);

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

    // 게임 단계별 타이머 시작
    public void startPhase(
            String phaseName,
            int seconds) {

        stopPhaseTimer();

        phaseLabel.setText(
            "현재 단계: " + phaseName
        );

        remainingSeconds =
            Math.max(0, seconds);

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

    // 남은 시간 표시
    private void updateTimerLabel() {

        timerLabel.setText(
            "남은 시간: " + remainingSeconds + "초"
        );

        // 종료 5초 전부터 강조
        if (remainingSeconds <= 5
                && remainingSeconds > 0) {

            timerLabel.setForeground(
                new Color(190, 55, 55)
            );

        } else {

            timerLabel.setForeground(TEXT_COLOR);
        }
    }

    // 기존 타이머 종료
    public void stopPhaseTimer() {

        if (phaseTimer != null) {

            phaseTimer.stop();
            phaseTimer = null;
        }
    }

    // 게임 단계에 따라 중앙 화면 교체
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

        JLabel label =
            new JLabel(message, SwingConstants.CENTER);

        label.setFont(
            new Font("SansSerif", Font.PLAIN, 17)
        );

        stagePanel.add(
            label,
            BorderLayout.CENTER
        );

        stagePanel.revalidate();
        stagePanel.repaint();
    }

    // 게임 화면 초기화
    public void resetGame() {

        stopPhaseTimer();

        modeLabel.setText("게임 모드: -");
        roundLabel.setText("라운드: - / -");
        phaseLabel.setText("현재 단계: 준비 중");
        timerLabel.setText("남은 시간: -");

        timerLabel.setForeground(TEXT_COLOR);

        myRoleLabel.setText(
            "역할 및 제시어를 기다리는 중..."
        );

        scoreModel.setRowCount(0);

        clearRoundLog();

        showStageText(
            "서버에서 라운드 시작을 기다리고 있습니다."
        );
    }

    // 서버 없이 게임 화면 확인
    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            JFrame frame = new JFrame(
                "Who's Liar - 게임 화면 미리보기"
            );

            GamePanel panel = new GamePanel();

            panel.setRound(
                1,
                3,
                "테스트A:0,테스트B:1,"
                + "테스트C:2,테스트D:0"
            );

            panel.setMode(Protocol.MODE_SPY);

            panel.startPhase("카드 선택", 30);

            panel.appendRoundLog(
                "[안내] 스파이 모드 시작"
            );

            CardSelectionPanel cards =
                new CardSelectionPanel();

            cards.startSelection(4, number -> {

                cards.markTaken(
                    number,
                    "테스트A"
                );

                cards.showMyRole(
                    Protocol.SPY,
                    "사과"
                );

                panel.setMyRole(
                    Protocol.SPY,
                    "사과"
                );
            });

            cards.markTaken(
                2,
                "테스트B"
            );

            panel.showStageContent(cards);

            frame.setContentPane(panel);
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
