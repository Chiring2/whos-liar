
package client;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Composite;
import java.awt.FontMetrics;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import javax.swing.*;

import client.anim.CharacterArt;
import common.Protocol;

public class VotePanel extends JPanel implements GamePanel.Compact {

    // 투표 안내 및 현황
    private final JLabel statusLabel =
        new JLabel("투표 대기 중", SwingConstants.CENTER);

    private final JLabel voteInfoLabel =
        new JLabel(" ", SwingConstants.CENTER);

    private final JLabel selectionLabel =
        new JLabel(" ", SwingConstants.CENTER);

    // 가운데 정렬되는 투표 후보
    private final JPanel candidatesPanel =
        new JPanel(new GridBagLayout());

    // 투표 결과 영역
    private final JTextArea resultsArea =
        new JTextArea();

    private final JScrollPane resultsScroll =
        new JScrollPane(resultsArea);

    private Consumer<String> onVote;

    private boolean voting = false;
    private boolean revote = false;
    private boolean compact = false;
    private JPanel topPanel;
    private JScrollPane candidatesScroll;

    private String selectedCandidate = "";
    private final List<String> pickable = new ArrayList<>();

    private int completedVotes = 0;
    private int totalVoters = 0;

    private Timer closeTimer;

    public VotePanel() {

        setLayout(new BorderLayout(Theme.GAP, Theme.GAP));
        Theme.stylePanel(this);
        setBorder(Theme.padding(Theme.GAP));

        // 상단 투표 안내
        Theme.styleTitle(statusLabel);
        voteInfoLabel.setFont(Theme.BODY_FONT);
        selectionLabel.setFont(Theme.BODY_FONT);
        selectionLabel.setForeground(Theme.PRIMARY);

        topPanel = new JPanel();
        topPanel.setOpaque(false);

        topPanel.setLayout(
            new BoxLayout(topPanel, BoxLayout.Y_AXIS)
        );

        statusLabel.setAlignmentX(
            Component.CENTER_ALIGNMENT
        );

        voteInfoLabel.setAlignmentX(
            Component.CENTER_ALIGNMENT
        );

        selectionLabel.setAlignmentX(
            Component.CENTER_ALIGNMENT
        );

        topPanel.add(statusLabel);
        topPanel.add(Box.createVerticalStrut(10));
        topPanel.add(voteInfoLabel);
        topPanel.add(Box.createVerticalStrut(6));
        topPanel.add(selectionLabel);

        add(topPanel, BorderLayout.NORTH);

        // 중앙 투표 후보 영역
        candidatesScroll =
            new JScrollPane(candidatesPanel);

        Theme.stylePanel(candidatesPanel);
        candidatesScroll.setBorder(null);

        candidatesScroll.getVerticalScrollBar()
            .setUnitIncrement(16);

        add(
            candidatesScroll,
            BorderLayout.CENTER
        );

        // 하단 득표수 표시
        resultsArea.setEditable(false);
        resultsArea.setLineWrap(true);
        resultsArea.setWrapStyleWord(true);
        resultsArea.setRows(5);

        Theme.styleTextArea(resultsArea);
        Theme.styleScroll(resultsScroll);

        resultsScroll.setVisible(false);

        add(resultsScroll, BorderLayout.SOUTH);
    }

    // 일반 투표 시작
    public void startVote(
            int seconds,
            String playerNames,
            String myNickname,
            Consumer<String> action) {

        startVoting(
            seconds,
            playerNames,
            playerNames,
            myNickname,
            false,
            action
        );
    }

    // 동점자 재투표 시작
    public void startRevote(
            int seconds,
            String playerNames,
            String candidateNames,
            String myNickname,
            Consumer<String> action) {

        startVoting(
            seconds,
            playerNames,
            candidateNames,
            myNickname,
            true,
            action
        );
    }

    // 일반 투표와 재투표 공통 처리
    private void startVoting(
            int seconds,
            String playerNames,
            String candidateNames,
            String myNickname,
            boolean isRevote,
            Consumer<String> action) {

        reset();

        onVote = action;
        revote = isRevote;
        voting = seconds > 0;

        totalVoters =
            parseNames(playerNames).size();

        updateTitle();
        updateVoteInfo();

        // 자기 자신을 제외한 후보 목록
        List<String> candidates =
            new ArrayList<>(
                parseNames(candidateNames)
            );

        candidates.remove(myNickname);
        pickable.clear();
        pickable.addAll(candidates);

        // 두 열로 배치하고 홀수이면 마지막 버튼을 중앙 배치
        for (int i = 0; i < candidates.size(); i++) {

            final String candidate =
                candidates.get(i);

            SuspectCard button = new SuspectCard(candidate, i + 1);
            button.setCompact(compact, 96);
            button.setEnabled(voting);

            button.addActionListener(e -> pick(candidate));

            GridBagConstraints position =
                new GridBagConstraints();

            position.gridx = i % 2;
            position.gridy = i / 2;

            position.insets =
                new Insets(6, 6, 6, 6);

            position.anchor =
                GridBagConstraints.CENTER;

            position.fill =
                GridBagConstraints.NONE;

            // 마지막 후보가 한 명이면 가운데 정렬
            if (i == candidates.size() - 1
                    && candidates.size() % 2 == 1) {

                position.gridx = 0;
                position.gridwidth = 2;
            }

            candidatesPanel.add(
                button,
                position
            );
        }

        if (candidates.isEmpty()) {

            candidatesPanel.add(
                new JLabel(
                    "선택 가능한 후보가 없습니다.",
                    SwingConstants.CENTER
                )
            );
        }

        layoutCards();

        // 제한 시간 종료 시 투표 비활성화
        if (voting) {

            closeTimer = new Timer(
                seconds * 1000,
                e -> finishVote()
            );

            closeTimer.setRepeats(false);
            closeTimer.start();

        } else {

            finishVote();
        }

        revalidate();
        repaint();
    }

    // 무대 아래 종이 띠에서는 안내를 왼쪽 제목 칸에, 후보는 사진 카드 한 줄로 놓는다 (득표수는 무대가 보여 준다, 12/16 시안 B)
    @Override public void setCompact(boolean on) {
        if (compact == on) return;
        compact = on;
        removeAll();
        if (on) {
            resultsScroll.setVisible(false);
            setOpaque(false);
            candidatesPanel.setOpaque(false);
            candidatesScroll.setOpaque(false);
            candidatesScroll.getViewport().setOpaque(false);
            StagePaper.sub(voteInfoLabel);
            StagePaper.accent(selectionLabel);
            StagePaper.layout(this, StagePaper.heading(statusLabel, voteInfoLabel, selectionLabel),
                StagePaper.body(candidatesScroll));
        } else {
            setLayout(new BorderLayout(Theme.GAP, Theme.GAP));
            setBorder(Theme.padding(Theme.GAP));
            Theme.stylePanel(this);
            Theme.stylePanel(candidatesPanel);
            candidatesScroll.setOpaque(true);
            candidatesScroll.getViewport().setOpaque(true);
            Theme.styleTitle(statusLabel);
            voteInfoLabel.setFont(Theme.BODY_FONT);
            voteInfoLabel.setForeground(Theme.TEXT);
            selectionLabel.setFont(Theme.BODY_FONT);
            selectionLabel.setForeground(Theme.PRIMARY);
            for (JLabel label : new JLabel[] { statusLabel, voteInfoLabel, selectionLabel }) {
                label.setHorizontalAlignment(SwingConstants.CENTER);
                label.setAlignmentX(Component.CENTER_ALIGNMENT);
            }
            topPanel.removeAll();
            topPanel.add(statusLabel);
            topPanel.add(Box.createVerticalStrut(10));
            topPanel.add(voteInfoLabel);
            topPanel.add(Box.createVerticalStrut(6));
            topPanel.add(selectionLabel);
            add(topPanel, BorderLayout.NORTH);
            add(candidatesScroll, BorderLayout.CENTER);
            add(resultsScroll, BorderLayout.SOUTH);
        }
        layoutCards();
        revalidate();
        repaint();
    }

    // 띠에서는 모두 한 줄. 사람이 많으면 카드를 조금 줄여 가로 스크롤이 안 생기게 한다
    private void layoutCards() {
        GridBagLayout layout = (GridBagLayout) candidatesPanel.getLayout();
        Component[] cards = candidatesPanel.getComponents();
        int columns = compact ? Math.max(1, cards.length) : 2;
        int photoWidth = cards.length <= 5 ? 96 : cards.length == 6 ? 84 : 74;
        for (int i = 0; i < cards.length; i++) {
            if (!(cards[i] instanceof SuspectCard card)) continue;
            card.setCompact(compact, photoWidth);
            GridBagConstraints position = layout.getConstraints(card);
            position.gridx = i % Math.max(1, columns);
            position.gridy = i / Math.max(1, columns);
            position.gridwidth = !compact && i == cards.length - 1 && cards.length % 2 == 1 ? 2 : 1;
            if (position.gridwidth == 2) position.gridx = 0;
            position.insets = compact ? new Insets(2, 6, 2, 6) : new Insets(6, 6, 6, 6);
            layout.setConstraints(card, position);
        }
    }

    // 후보 카드의 번호와 내 지목 도장
    private static final class SuspectCard extends PaperCard {
        private final String fileNumber;
        private final String name;
        private final double tilt;
        private boolean compact;

        SuspectCard(String candidate, int number) {
            super(candidate);
            name = candidate;
            tilt = number % 2 == 0 ? 1.5 : -1.5;
            putClientProperty("html.disable", true);
            fileNumber = String.format("용의자  %02d", number);

            setHorizontalAlignment(SwingConstants.LEFT);
            setToolTipText(candidate);
            setCompact(false, 0);
        }

        void setCompact(boolean on, int width) {
            compact = on;
            setPreferredSize(on ? new Dimension(width, width + 26) : new Dimension(232, 90));
            setFont(Theme.font(Font.BOLD, on ? 15 : 18));
            setBorder(on ? BorderFactory.createEmptyBorder(4, 12, 4, 50)
                         : BorderFactory.createEmptyBorder(25, 16, 8, 62));
        }

        @Override protected void paintComponent(Graphics graphics) {
            if (compact) {
                paintTag(graphics);
                return;
            }
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setFont(Theme.SMALL_FONT);
                g.setColor(isEnabled() ? PaperFormPanel.INK_SUB : Theme.MUTED);
                g.drawString(fileNumber, 16, 23);
                if (isSelected()) {
                    g.setColor(Theme.DANGER);
                    g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, Theme.RADIUS, Theme.RADIUS);
                    g.translate(getWidth() - 35, getHeight() / 2);
                    g.rotate(Math.toRadians(-9));
                    g.fillRoundRect(-22, -14, 44, 28, 4, 4);
                    g.setColor(Theme.TEXT);
                    g.drawRect(-19, -11, 38, 22);
                    g.setFont(Theme.BUTTON_FONT);
                    g.drawString("지목", -g.getFontMetrics().stringWidth("지목") / 2, 5);
                }
            } finally {
                g.dispose();
            }
        }

        /*
         * 종이 띠의 사진 카드: 테이블 캐릭터와 같은 증명사진 + 이름, 고르면 빨간 펜 동그라미.
         * 카드를 번갈아 살짝 기울여 책상에 늘어놓은 사진처럼 보이게 했다.
         */
        private void paintTag(Graphics graphics) {
            Graphics2D g = PaperDesk.smooth(graphics);
            int w = getWidth(), h = getHeight();
            boolean live = isEnabled();
            int cw = w - 8, ch = h - 8, x = 4, y = 4;
            g.rotate(Math.toRadians(tilt), w / 2.0, h / 2.0);
            g.setColor(new Color(0, 0, 0, 45));
            g.fillRect(x + 2, y + 3, cw, ch);
            g.setColor(new Color(0xF6EFE0));
            g.fillRect(x, y, cw, ch);
            boolean hot = live && (getModel().isRollover() || hasFocus()) && !isSelected();
            g.setColor(hot ? PaperDesk.INK_BRASS : PaperDesk.PAPER_EDGE);
            g.setStroke(new BasicStroke(hot ? 2f : 1f));
            g.drawRect(x, y, cw, ch);

            int photo = cw - 12;
            Composite keep = g.getComposite();
            if (!live && !isSelected()) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, .55f));
            CharacterArt.paintPhoto(g, CharacterArt.numberOf(name), CharacterArt.Face.NORMAL, x + 6, y + 6, photo);
            g.setFont(Theme.font(Font.BOLD, cw < 80 ? 12 : 13));
            g.setColor(PaperDesk.INK);
            FontMetrics fm = g.getFontMetrics();
            String label = name;
            while (label.length() > 1 && fm.stringWidth(label + "…") > cw - 6) label = label.substring(0, label.length() - 1);
            if (!label.equals(name)) label += "…";
            g.drawString(label, x + (cw - fm.stringWidth(label)) / 2f, y + ch - 6);
            g.setComposite(keep);

            if (isSelected()) {   // 펜으로 두른 듯 조금 일그러진 빨간 동그라미
                Path2D ring = new Path2D.Double();
                double cx = w / 2.0, cy = h / 2.0, rx = cw / 2.0 + 1, ry = ch / 2.0 + 1;
                for (int i = 0; i <= 390; i += 10) {
                    double a = Math.toRadians(i - 100), wobble = 1 - .05 + .05 * Math.sin(i / 35.0);
                    double px = cx + rx * wobble * Math.cos(a), py = cy + ry * wobble * Math.sin(a);
                    if (i == 0) ring.moveTo(px, py); else ring.lineTo(px, py);
                }
                g.setColor(new Color(0x9E3B2E));
                g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(ring);
            }
            g.dispose();
        }
    }

    // 닉네임 목록의 빈 값과 중복 제거
    private Set<String> parseNames(String names) {

        Set<String> result =
            new LinkedHashSet<>();

        if (names == null || names.trim().isEmpty()) {
            return result;
        }

        for (String entry : names.split(",")) {

            String nickname = entry.trim();

            if (!nickname.isEmpty()) {
                result.add(nickname);
            }
        }

        return result;
    }

    // 일반 투표와 재투표 안내
    private void updateTitle() {

        if (revote) {

            statusLabel.setText(
                "동점 용의자 재지목"
            );

        } else {

            statusLabel.setText(
                "용의자 지목"
            );
        }
    }

    // 서버의 VOTE_STATUS 처리
    public void updateStatus(
            int completed,
            int total) {

        completedVotes = completed;
        totalVoters = total;

        updateVoteInfo();
    }

    // 투표 완료 인원 및 본인의 선택 표시
    private void updateVoteInfo() {

        voteInfoLabel.setText(
            "투표 현황: "
            + completedVotes + " / "
            + totalVoters + "명 완료 (익명)"
        );

        if (!voting) {
            return;
        }

        if (selectedCandidate.isEmpty()) {

            selectionLabel.setText(
                revote ? "동점자 중 한 명을 지목하세요." : "라이어로 의심되는 사람을 지목하세요."
            );

        } else {

            selectionLabel.setText(
                "내 선택: " + selectedCandidate
                + " (변경 가능)"
            );
        }
    }

    // 후보 카드를 눌렀을 때
    private void pick(String candidate) {
        if (!voting || onVote == null || !pickable.contains(candidate)) {
            return;
        }
        selectedCandidate = candidate;
        for (Component item : candidatesPanel.getComponents()) {
            if (item instanceof SuspectCard card) card.setSelected(candidate.equals(card.name));
        }
        updateVoteInfo();
        onVote.accept(candidate);
    }

    // 현재 재투표 단계인지 확인
    public boolean isRevote() {

        return revote;
    }

    // 기존 호출 방식과 호환
    public void showResults(String result) {

        showResults(
            result,
            revote
                ? Protocol.MODE_SPY
                : Protocol.MODE_NORMAL
        );
    }

    // 게임 모드별 투표 결과 표시
    public void showResults(
            String result,
            String mode) {

        finishVote();

        statusLabel.setText(
            revote
                ? "재투표 결과 (득표수)"
                : "투표 결과 (득표수)"
        );

        StringBuilder text =
            new StringBuilder();

        int totalVotes = 0;
        int maxVotes = -1;
        int topCount = 0;
        int validEntries = 0;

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

                    int votes =
                        Integer.parseInt(count);

                    if (nickname.isEmpty() || votes < 0) {
                        continue;
                    }

                    validEntries++;
                    totalVotes += votes;

                    // 최다 득표자 수 확인
                    if (votes > maxVotes) {

                        maxVotes = votes;
                        topCount = 1;

                    } else if (votes == maxVotes) {

                        topCount++;
                    }

                    text.append(nickname)
                        .append(" : ")
                        .append(votes)
                        .append("표\n");

                } catch (NumberFormatException e) {

                    System.out.println(
                        "잘못된 득표수: " + entry
                    );
                }
            }
        }

        // 동점 및 무투표 안내
        if (validEntries > 0) {

            boolean noVotes =
                totalVotes == 0;

            boolean tie =
                !noVotes && topCount > 1;

            if (noVotes || tie) {

                String explanation =
                    getTieMessage(mode, noVotes);

                selectionLabel.setText(
                    "<html><center>"
                    + explanation
                    + "</center></html>"
                );

                text.insert(
                    0,
                    explanation + "\n\n"
                );
            }
        }

        resultsArea.setText(
            text.length() == 0
                ? "득표 정보가 없습니다."
                : text.toString()
        );

        resultsArea.setCaretPosition(0);
        resultsScroll.setVisible(!compact);

        revalidate();
        repaint();
    }

    // 모드별 동점 및 무투표 안내
    private String getTieMessage(
            String mode,
            boolean noVotes) {

        if (Protocol.MODE_SPY.equals(mode)) {

            if (revote) {

                return noVotes
                    ? "재투표에서도 아무도 투표하지 않았습니다."
                    : "재투표도 동점입니다.";

            } else {

                return noVotes
                    ? "무투표입니다. 추가 자유 채팅 후 재투표를 진행합니다."
                    : "동점입니다. 추가 자유 채팅 후 재투표를 진행합니다.";
            }
        }

        return noVotes
            ? "아무도 투표하지 않아 라이어를 찾지 못했습니다."
            : "동점이라 라이어를 찾지 못했습니다.";
    }

    // 투표 시간 종료
    public void finishVote() {

        voting = false;

        if (closeTimer != null) {

            closeTimer.stop();
            closeTimer = null;
        }

        for (Component component
                : candidatesPanel.getComponents()) {

            component.setEnabled(false);
        }

        statusLabel.setText(
            revote
                ? "재투표 마감"
                : "투표 마감"
        );

        selectionLabel.setText(
            "투표가 종료되었습니다."
        );
    }

    // 투표 화면 초기화
    public void reset() {

        finishVote();

        onVote = null;

        revote = false;
        selectedCandidate = "";
        pickable.clear();

        completedVotes = 0;
        totalVoters = 0;

        candidatesPanel.removeAll();

        statusLabel.setText("투표 대기 중");
        voteInfoLabel.setText(" ");
        selectionLabel.setText(" ");

        resultsArea.setText("");
        resultsScroll.setVisible(false);

        revalidate();
        repaint();
    }

    // 서버 없이 투표 화면 확인
    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            Theme.install();
            JFrame frame = new JFrame(
                "Who's Liar - 투표 미리보기"
            );

            VotePanel panel = new VotePanel();

            String players =
                "테스트A,테스트B,테스트C,테스트D";

            JButton normalButton =
                new JButton("일반 투표");

            JButton revoteButton =
                new JButton("재투표");

            JButton tieButton =
                new JButton("일반 동점");

            JButton spyTieButton =
                new JButton("스파이 동점");

            JButton voidButton =
                new JButton("재투표 동점");

            JButton noVoteButton =
                new JButton("무투표");

            normalButton.addActionListener(e ->

                panel.startVote(
                    30,
                    players,
                    "테스트A",
                    name -> panel.updateStatus(1, 4)
                )
            );

            revoteButton.addActionListener(e ->

                panel.startRevote(
                    30,
                    players,
                    "테스트B,테스트C",
                    "테스트A",
                    name -> panel.updateStatus(1, 4)
                )
            );

            tieButton.addActionListener(e -> {

                normalButton.doClick();

                panel.updateStatus(4, 4);

                panel.showResults(
                    "테스트A:0,테스트B:2,"
                    + "테스트C:2,테스트D:0",
                    Protocol.MODE_NORMAL
                );
            });

            spyTieButton.addActionListener(e -> {

                normalButton.doClick();

                panel.updateStatus(4, 4);

                panel.showResults(
                    "테스트A:0,테스트B:2,"
                    + "테스트C:2,테스트D:0",
                    Protocol.MODE_SPY
                );
            });

            voidButton.addActionListener(e -> {

                revoteButton.doClick();

                panel.updateStatus(4, 4);

                panel.showResults(
                    "테스트B:2,테스트C:2",
                    Protocol.MODE_SPY
                );
            });

            noVoteButton.addActionListener(e -> {

                normalButton.doClick();

                panel.updateStatus(0, 4);

                panel.showResults(
                    "테스트A:0,테스트B:0,"
                    + "테스트C:0,테스트D:0",
                    Protocol.MODE_NORMAL
                );
            });

            JPanel controls = new JPanel();

            controls.add(normalButton);
            controls.add(revoteButton);
            controls.add(tieButton);
            controls.add(spyTieButton);
            controls.add(voidButton);
            controls.add(noVoteButton);

            frame.setLayout(new BorderLayout());

            frame.add(panel, BorderLayout.CENTER);
            frame.add(controls, BorderLayout.SOUTH);

            frame.setSize(900, 600);
            frame.setResizable(false);
            frame.setLocationRelativeTo(null);

            frame.setDefaultCloseOperation(
                JFrame.DISPOSE_ON_CLOSE
            );

            frame.setVisible(true);

            normalButton.doClick();
        });
    }
}
