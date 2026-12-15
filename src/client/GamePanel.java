
package client;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;

import javax.swing.*;

import common.Protocol;
import client.anim.Animator;
import client.anim.Scene;

public class GamePanel extends JPanel {

    // 게임 모드 및 라운드 정보
    private final JLabel modeLabel =
        new JLabel(" ", SwingConstants.CENTER);

    private final JLabel roundLabel =
        new JLabel("라운드 - / -", SwingConstants.CENTER);

    private final JLabel phaseLabel =
        new JLabel(
            "준비 중",
            SwingConstants.CENTER
        );

    // 본인의 역할 및 제시어
    private final JLabel myRoleLabel =
        new JLabel(
            " ",
            SwingConstants.CENTER
        );

    // 공용 타이머
    private final JLabel timerLabel =
        new JLabel("-", SwingConstants.LEFT);

    // 라운드 기록
    private final JTextPane roundLogArea = new JTextPane();


    // 게임 단계별 중앙 화면
    private final JPanel stagePanel =
        new JPanel(new BorderLayout());

    // 타이머
    private final JProgressBar timerBar = new JProgressBar();
    private final Animator animator = new Animator(this::updateTimerLabel);

    // 12/11 데모처럼 연출 무대가 가운데를 크게 쓰고, 조작 칸(stagePanel)은 무대 바로 아래 띠로 내려간다
    private final JPanel center = new JPanel(new FillLayout());
    // 띠는 오른쪽 사건 기록과 같은 종이 한 장으로 그린다 (12/16)
    private final JPanel controls = new JPanel(new BorderLayout()) {
        @Override protected void paintComponent(java.awt.Graphics g0) {
            java.awt.Graphics2D g = PaperDesk.smooth(g0);
            StagePaper.paint(g, getWidth(), getHeight());
            g.dispose();
        }
    };

    /** 무대 아래 좁은 띠에 들어갈 때 기록 칸 같은 큰 부분을 접는 조작 화면. */
    public interface Compact {
        void setCompact(boolean on);
    }

    public GamePanel() {
        setLayout(new BorderLayout(Theme.GAP, Theme.GAP));
        Theme.stylePanel(this);
        setBorder(Theme.padding(Theme.GAP));

        // 위쪽 바 없이 무대를 위까지 쓰고, 시간·라운드·단계·제시어는 오른쪽 종이 맨 위에 둔다
        modeLabel.setFont(Theme.SMALL_FONT);
        modeLabel.setForeground(PaperDesk.INK_SUB);
        roundLabel.setFont(Theme.font(java.awt.Font.BOLD, 13));
        roundLabel.setForeground(PaperDesk.INK_BRASS);
        JPanel info = new JPanel(new BorderLayout());
        info.setOpaque(false);
        info.add(roundLabel, BorderLayout.WEST);
        info.add(modeLabel, BorderLayout.EAST);

        timerLabel.setFont(Theme.titleFont(java.awt.Font.BOLD, 30));
        timerLabel.setForeground(PaperDesk.INK);
        timerLabel.setHorizontalAlignment(SwingConstants.LEFT);
        timerBar.setPreferredSize(new Dimension(160, 4));
        timerBar.setForeground(PaperDesk.BRASS);
        timerBar.setBackground(PaperDesk.LINE);
        timerBar.setBorderPainted(false);
        timerBar.getAccessibleContext().setAccessibleName("남은 시간");
        JPanel clock = new JPanel(new BorderLayout(0, 4));
        clock.setOpaque(false);
        clock.add(timerLabel, BorderLayout.CENTER);
        clock.add(timerBar, BorderLayout.SOUTH);

        phaseLabel.setFont(Theme.font(java.awt.Font.BOLD, 15));
        phaseLabel.setForeground(PaperDesk.INK);
        phaseLabel.setHorizontalAlignment(SwingConstants.LEFT);
        myRoleLabel.setFont(Theme.font(java.awt.Font.BOLD, 14));
        myRoleLabel.setForeground(PaperDesk.INK_BRASS);
        // 단계와 제시어를 한 줄에 두어 종이 위쪽을 짧게 한다
        myRoleLabel.setHorizontalAlignment(SwingConstants.RIGHT);
        JPanel status = new JPanel(new BorderLayout(8, 0));
        status.setOpaque(false);
        status.add(phaseLabel, BorderLayout.WEST);
        status.add(myRoleLabel, BorderLayout.EAST);

        JPanel header = new JPanel(new BorderLayout(0, 6));
        header.setOpaque(false);
        header.add(info, BorderLayout.NORTH);
        header.add(clock, BorderLayout.CENTER);
        header.add(status, BorderLayout.SOUTH);

        Theme.styleSurface(stagePanel);
        showStageText("서버에서 라운드 시작을 기다리고 있습니다.");
        center.setOpaque(false);
        center.add(animator);
        center.add(stagePanel);
        // 채팅·투표는 무대를 보면서 해야 해서 오른쪽 좁은 기둥 대신 무대 바로 아래에 둔다
        controls.setOpaque(false);
        controls.setVisible(false);
        JPanel centerColumn = new JPanel(new BorderLayout(0, Theme.GAP));
        centerColumn.setOpaque(false);
        centerColumn.add(center, BorderLayout.CENTER);
        centerColumn.add(controls, BorderLayout.SOUTH);
        add(centerColumn, BorderLayout.CENTER);
        // 장면이 끝나 Animator가 숨으면 조작 칸을 다시 가운데로 돌려놓는다
        animator.addComponentListener(new ComponentAdapter() {
            @Override public void componentShown(ComponentEvent e) { placeStage(); }
            @Override public void componentHidden(ComponentEvent e) { placeStage(); }
        });

        roundLogArea.setEditable(false);
        roundLogArea.setFont(Theme.BODY_FONT);
        roundLogArea.setCaretColor(PaperFormPanel.INK);
        roundLogArea.setForeground(PaperFormPanel.INK);
        sideSheet = new SideSheet(header, roundLogArea);
        sideSheet.setPreferredSize(new Dimension(300, 0));
        add(sideSheet, BorderLayout.EAST);
    }

    private SideSheet sideSheet;


    // 현재 게임 모드 표시
    public void setMode(String mode) {

        modeLabel.setText(
            WaitingRoomPanel.getModeName(mode) + " 모드"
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

        sideSheet.clearLog();
    }

    // 발언, 채팅 및 시스템 메시지 누적
    public void appendRoundLog(String text) {

        sideSheet.appendLog(text);
    }

    // 라운드 정보 표시
    public void setRound(
            int current,
            int total,
            String scores) {

        roundLabel.setText(
            "라운드 " + current + " / " + total
        );

        updateScores(scores);

        showStageText(
            "이번 라운드가 시작됩니다."
        );
    }

    // 참가자별 누적 점수 표시
    public void updateScores(String scores) {

        sideSheet.clearScores();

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

                    sideSheet.addScore(nickname, value);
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

        phaseLabel.setText(phaseName);

        timerBar.setMaximum(Math.max(1, seconds));
        animator.countdown(seconds);
    }

    // 남은 시간 표시
    private void updateTimerLabel(int remainingSeconds) {

        timerLabel.setText(remainingSeconds + "초");

        // 5초 남으면 숫자와 막대를 빨갛게
        boolean urgent = remainingSeconds > 0 && remainingSeconds <= 5;
        timerLabel.setForeground(urgent ? Theme.DANGER : PaperDesk.INK);
        timerBar.setForeground(urgent ? Theme.DANGER : PaperDesk.BRASS);
        timerBar.setValue(remainingSeconds);
    }


    public void playScene(Scene scene) {
        animator.play(scene);
        placeStage();
    }

    /** 보이는 자식 하나가 가운데를 다 채운다. */
    private static final class FillLayout implements java.awt.LayoutManager {
        @Override public void addLayoutComponent(String name, java.awt.Component comp) {}
        @Override public void removeLayoutComponent(java.awt.Component comp) {}
        @Override public Dimension preferredLayoutSize(java.awt.Container parent) { return new Dimension(600, 400); }
        @Override public Dimension minimumLayoutSize(java.awt.Container parent) { return new Dimension(200, 200); }
        @Override public void layoutContainer(java.awt.Container parent) {
            for (java.awt.Component c : parent.getComponents()) c.setBounds(0, 0, parent.getWidth(), parent.getHeight());
        }
    }

    /**
     * 연출이 있으면 가운데는 무대, 조작 칸은 무대 아래 띠. 결과 연출(coversStage)이면 조작 칸은 숨긴다.
     * 연출이 없으면(아직 빈 장면) 예전처럼 조작 칸이 가운데를 쓴다.
     */
    private void placeStage() {
        Scene scene = animator.currentScene();
        boolean staged = scene != null && animator.isVisible();
        // Animator는 단계 시간도 세므로 화면에서 빼지 않고 늘 가운데에 둔다 (빼면 시계가 멈춘다)
        if (staged) {
            if (stagePanel.getParent() != controls) controls.add(stagePanel, BorderLayout.CENTER);
            controls.setVisible(!scene.coversStage());
            stagePanel.setOpaque(false);
            stagePanel.setBorder(null);
        } else {
            if (stagePanel.getParent() != center) center.add(stagePanel);
            controls.setVisible(false);
            Theme.styleSurface(stagePanel);
        }
        boolean compact = false;
        for (java.awt.Component c : stagePanel.getComponents()) {
            if (c instanceof Compact panel) {
                panel.setCompact(staged);
                compact = true;
            }
        }
        // 접을 수 있는 화면은 낮은 띠로, 카드 고르기처럼 못 접는 화면은 조금 더 높게
        controls.setPreferredSize(new Dimension(0, compact ? 140 : 260));
        center.revalidate();
        center.repaint();
        controls.revalidate();
        controls.repaint();
    }

    public Scene currentScene() {
        return animator.currentScene();
    }

    public void stopPhaseTimer() {
        animator.stopCountdown();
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
        placeStage();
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

        animator.reset();

        modeLabel.setText(" ");
        roundLabel.setText("라운드 - / -");
        phaseLabel.setText("준비 중");
        timerLabel.setText("-");

        timerLabel.setForeground(PaperDesk.INK);
        timerBar.setForeground(PaperDesk.BRASS);
        timerBar.setValue(0);

        myRoleLabel.setText(
            " "
        );

        sideSheet.clearScores();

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
