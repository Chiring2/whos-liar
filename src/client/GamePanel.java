
package client;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import common.Protocol;

public class GamePanel extends JPanel {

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
    private final JProgressBar timerBar = new JProgressBar();
    private Timer phaseTimer;
    private int remainingSeconds;

    public GamePanel() {
        setLayout(new BorderLayout(Theme.GAP, Theme.GAP));
        Theme.stylePanel(this);
        setBorder(Theme.padding(Theme.PADDING));

        JLabel title = new JLabel("누가 라이어인가?");
        Theme.styleTitle(title);
        modeLabel.setFont(Theme.BUTTON_FONT);
        roundLabel.setFont(Theme.BUTTON_FONT);
        roundLabel.setForeground(Theme.PRIMARY);

        JPanel info = new JPanel(new FlowLayout(FlowLayout.CENTER, Theme.GAP, 0));
        info.setOpaque(false);
        info.add(modeLabel);
        info.add(roundLabel);

        timerLabel.setFont(Theme.TIMER_FONT);
        timerLabel.setForeground(Theme.TEXT);
        timerLabel.setBackground(Theme.DANGER);
        timerLabel.setHorizontalAlignment(SwingConstants.CENTER);
        timerBar.setPreferredSize(new Dimension(160, 5));
        timerBar.setForeground(Theme.PRIMARY);
        timerBar.setBackground(Theme.BORDER);
        timerBar.setBorderPainted(false);
        timerBar.getAccessibleContext().setAccessibleName("남은 시간");
        JPanel clock = new JPanel(new BorderLayout(0, 3));
        clock.setOpaque(false);
        clock.add(timerLabel, BorderLayout.CENTER);
        clock.add(timerBar, BorderLayout.SOUTH);

        JPanel header = new JPanel(new BorderLayout(Theme.GAP, Theme.GAP));
        Theme.styleSurface(header);
        header.setBackground(Theme.NAVY);
        header.add(title, BorderLayout.WEST);
        header.add(info, BorderLayout.CENTER);
        header.add(clock, BorderLayout.EAST);

        phaseLabel.setFont(Theme.BODY_FONT);
        phaseLabel.setForeground(Theme.MUTED);
        myRoleLabel.setFont(Theme.BUTTON_FONT);
        myRoleLabel.setForeground(Theme.PRIMARY);
        JPanel status = new JPanel(new FlowLayout(FlowLayout.CENTER, Theme.PADDING, 0));
        status.setOpaque(false);
        status.add(phaseLabel);
        status.add(myRoleLabel);
        header.add(status, BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);

        JTable table = new JTable(scoreModel);
        table.setEnabled(false);
        table.setRowHeight(32);
        table.setFillsViewportHeight(true);
        table.setShowVerticalLines(false);
        table.getTableHeader().setReorderingAllowed(false);
        DefaultTableCellRenderer cells = new DefaultTableCellRenderer();
        cells.setHorizontalAlignment(SwingConstants.CENTER);
        table.setDefaultRenderer(Object.class, cells);
        add(sidePanel("점수판", table, 180), BorderLayout.WEST);

        Theme.styleSurface(stagePanel);
        showStageText("서버에서 라운드 시작을 기다리고 있습니다.");
        add(stagePanel, BorderLayout.CENTER);

        roundLogArea.setEditable(false);
        roundLogArea.setLineWrap(true);
        roundLogArea.setWrapStyleWord(true);
        Theme.styleTextArea(roundLogArea);
        roundLogArea.setBackground(PaperFormPanel.PAPER);
        roundLogArea.setForeground(PaperFormPanel.INK);
        add(sidePanel("사건 기록", roundLogArea, 225), BorderLayout.EAST);
    }

    private JPanel sidePanel(String heading, JComponent content, int width) {
        JPanel panel = new JPanel(new BorderLayout(0, Theme.GAP));
        Theme.styleSurface(panel);
        panel.setPreferredSize(new Dimension(width, 0));
        JLabel title = new JLabel(heading);
        Theme.styleSection(title);
        JScrollPane scroll = new JScrollPane(content);
        Theme.styleScroll(scroll);
        panel.add(title, BorderLayout.NORTH);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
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

        timerBar.setMaximum(Math.max(1, remainingSeconds));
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

        boolean urgent = remainingSeconds > 0 && remainingSeconds <= 5;
        timerLabel.setOpaque(urgent);
        timerBar.setForeground(urgent ? Theme.DANGER : Theme.PRIMARY);
        timerBar.setValue(remainingSeconds);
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

        Theme.styleSection(label);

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

        timerLabel.setOpaque(false);
        timerBar.setForeground(Theme.PRIMARY);
        timerBar.setValue(0);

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

            Theme.install();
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
            frame.setSize(Theme.WINDOW_WIDTH, Theme.WINDOW_HEIGHT);
            frame.setResizable(false);
            frame.setLocationRelativeTo(null);

            frame.setDefaultCloseOperation(
                JFrame.DISPOSE_ON_CLOSE
            );

            frame.setVisible(true);
        });
    }
}
