package client;

import static client.PaperDesk.drawDesk;
import static client.PaperDesk.smooth;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javax.swing.*;
import javax.swing.border.EmptyBorder;

import common.Protocol;

/*
 * 대기실 화면 (6주차 화면 구성 변경, 현규)
 * 위: 참가자 사진 줄 (방 최대 인원만큼 칸, 방장·나 표시, 빈 자리)
 * 아래 왼쪽: 종이 채팅 + 이모티콘 / 아래 오른쪽: 방 설정, 게임 시작·방 나가기
 * 카운트다운은 머리 띠 아래 빨간 띠로 보여 준다.
 * MainFrame이 부르는 메서드(setRoomInfo, setPlayers, setHost, updateCountdown 등)의 이름과 동작은 그대로다.
 */
public class WaitingRoomPanel extends JPanel {

    // 종이 위 색 (PaperFormPanel과 같은 값)
    private static final Color PAPER_TOP = new Color(0xF1E8D4);
    private static final Color PAPER_BOTTOM = new Color(0xE6DAC0);
    private static final Color PAPER_LINE = new Color(0xBFAE8C);
    private static final Color INK_FAINT = new Color(0x9A8A70);

    // 머리 띠
    private final JLabel titleLabel =
        new JLabel("대기실", SwingConstants.CENTER);

    private final JLabel countLabel =
        new JLabel(" ");

    private final CountdownBanner banner =
        new CountdownBanner();

    // 현재 방 정보
    private String currentRoomId = "";
    private String currentRoomTitle = "";
    private String currentMode = Protocol.MODE_NORMAL;

    private String hostName = "";
    private int maxPlayers = 0;

    // 참가자: 입장 순서대로 이름, 사진 번호(/PLAYER_AVATARS), 내 닉네임
    private final List<String> players = new ArrayList<>();
    private final Map<String, Integer> avatars = new HashMap<>();
    private String myNickname = "";

    private final SeatsPanel seats = new SeatsPanel();

    // 방 설정 값
    private final JLabel maxValue = settingValue();
    private final JLabel roundValue = settingValue();
    private final JLabel timeValue = settingValue();
    private final JLabel modeValue = settingValue();
    private final JLabel hostValue = settingValue();

    // 채팅 (이모지를 같이 그리려고 글꼴을 글자마다 바꿀 수 있는 JTextPane을 쓴다)
    private final JTextPane chatArea = new JTextPane();
    private final JTextField chatField = new JTextField();

    // 종이 위 황동 테두리 명판. 방 나가기보다 눈에 먼저 들어오게 크게 둔다
    private final JButton startButton =
        new PlaqueButton("게임 시작", "방장만 누를 수 있어요");

    private final JLabel hintLabel =
        new JLabel(" ", SwingConstants.CENTER);

    private final JLabel ruleLabel =
        new JLabel(" ", SwingConstants.CENTER);

    // 이모티콘 영역
    private final EmojiBar emojiBar;

    // 게임 시작 버튼 상태
    private boolean isHost = false;
    private boolean countdownLocked = false;

    // 서버 통신과 연결할 동작
    private Consumer<String> onChat;
    private Runnable onLeave;
    private Runnable onStart;

    // AI 봇 (6주차, 현규): 방장 화면에서 첫 빈 자리 "봇 추가", 봇 사진 구석 X로 빼기
    private Runnable onBotAdd;
    private Consumer<String> onBotRemove;
    private long lastBotClick = 0;

    // 독립 실행용 생성자
    public WaitingRoomPanel() {

        this(new EmojiBar.Cooldown());
    }

    // 실제 게임에서는 공통 이모티콘 제한 객체 사용
    public WaitingRoomPanel(
            EmojiBar.Cooldown cooldown) {

        setLayout(new BorderLayout());
        Theme.stylePanel(this);

        // ---------- 머리 띠 ----------
        JLabel gameName = new JLabel("누가 라이어인가?");
        gameName.setFont(Theme.titleFont(Font.BOLD, 22));
        gameName.setForeground(Theme.TEXT);

        titleLabel.setFont(Theme.font(Font.BOLD, 14));
        titleLabel.setForeground(Theme.PRIMARY);

        countLabel.setFont(Theme.font(Font.PLAIN, 13));
        countLabel.setForeground(Theme.MUTED);

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(Theme.NAVY);
        header.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER),
            new EmptyBorder(12, 24, 12, 24)));

        header.add(gameName, BorderLayout.WEST);
        header.add(titleLabel, BorderLayout.CENTER);
        header.add(countLabel, BorderLayout.EAST);

        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(header, BorderLayout.NORTH);
        north.add(banner, BorderLayout.SOUTH);

        add(north, BorderLayout.NORTH);

        // ---------- 가운데: 사진 줄 + 아래 영역 ----------
        JPanel body = new JPanel(new BorderLayout(0, 14));
        body.setOpaque(false);
        body.setBorder(new EmptyBorder(16, 24, 20, 24));

        body.add(seats, BorderLayout.NORTH);

        // 아래 왼쪽: 종이 채팅
        PaperPanel paper = new PaperPanel(new BorderLayout(0, 10));
        paper.setBorder(new EmptyBorder(16, 22, 16, 22));

        JLabel chatTitle = new JLabel("채팅");
        chatTitle.setFont(Theme.titleFont(Font.BOLD, 19));
        chatTitle.setForeground(PaperFormPanel.INK);
        chatTitle.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, PAPER_LINE),
            new EmptyBorder(0, 0, 8, 0)));

        paper.add(chatTitle, BorderLayout.NORTH);

        chatArea.setEditable(false);
        chatArea.setOpaque(false);
        chatArea.setBorder(new EmptyBorder(2, 2, 2, 2));

        JScrollPane chatScroll = new JScrollPane(chatArea);
        Theme.styleScroll(chatScroll);
        chatScroll.setOpaque(false);
        chatScroll.getViewport().setOpaque(false);
        chatScroll.setBorder(BorderFactory.createEmptyBorder());

        paper.add(chatScroll, BorderLayout.CENTER);

        // 입력줄: 종이 위 밑줄 칸 + 보내기
        chatField.setOpaque(false);
        chatField.setFont(Theme.font(Font.PLAIN, 14));
        chatField.setForeground(PaperFormPanel.INK);
        chatField.setCaretColor(PaperFormPanel.INK);
        chatField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 2, 0, INK_FAINT),
            new EmptyBorder(6, 2, 6, 2)));

        JButton sendButton =
            Theme.button("보내기", Theme.ButtonType.SECONDARY);
        sendButton.setPreferredSize(new Dimension(86, 36));

        JPanel sendBox = new JPanel(new BorderLayout(12, 0));
        sendBox.setOpaque(false);
        sendBox.add(chatField, BorderLayout.CENTER);
        sendBox.add(sendButton, BorderLayout.EAST);

        paper.add(sendBox, BorderLayout.SOUTH);

        // 이모티콘 (지금 모양 그대로, 종이 아래 어두운 줄에 둔다)
        emojiBar = new EmojiBar(
            cooldown,
            this::sendEmoji
        );

        JPanel emojiRow = new JPanel(new BorderLayout());
        emojiRow.setBackground(Theme.NAVY);
        emojiRow.setBorder(new EmptyBorder(4, 12, 4, 12));
        emojiRow.add(emojiBar, BorderLayout.CENTER);

        JPanel chatColumn = new JPanel(new BorderLayout());
        chatColumn.setOpaque(false);
        chatColumn.add(paper, BorderLayout.CENTER);
        chatColumn.add(emojiRow, BorderLayout.SOUTH);

        // 아래 오른쪽: 방 설정과 버튼을 밝은 종이 한 장에 모은다 (어두운 바탕 위에서 잘 보이게)
        PaperPanel side = new PaperPanel(new BorderLayout());
        side.setBorder(new EmptyBorder(16, 22, 16, 22));
        side.setPreferredSize(new Dimension(330, 0));

        JPanel settings = new JPanel(new GridBagLayout());
        settings.setOpaque(false);

        JLabel settingsTitle = new JLabel("방 설정");
        settingsTitle.setFont(Theme.titleFont(Font.BOLD, 19));
        settingsTitle.setForeground(PaperFormPanel.INK);
        settingsTitle.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, PAPER_LINE),
            new EmptyBorder(0, 0, 8, 0)));

        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.gridwidth = 2;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(0, 0, 14, 0);
        settings.add(settingsTitle, c);

        addSetting(settings, "최대 인원", maxValue, 1);
        addSetting(settings, "라운드", roundValue, 2);
        addSetting(settings, "턴 제한", timeValue, 3);
        addSetting(settings, "모드", modeValue, 4);
        addSetting(settings, "방장", hostValue, 5);

        // 실수로 누르지 않게 나가기는 작은 글자 버튼으로 둔다
        JButton leaveButton = new TextButton("←  방 나가기");

        hintLabel.setFont(Theme.font(Font.BOLD, 12));
        hintLabel.setForeground(PaperFormPanel.INK_SUB);

        ruleLabel.setFont(Theme.font(Font.PLAIN, 11));
        ruleLabel.setForeground(INK_FAINT);

        JPanel actions = new JPanel();
        actions.setOpaque(false);
        actions.setLayout(new BoxLayout(actions, BoxLayout.Y_AXIS));

        for (JComponent comp : new JComponent[] {
                startButton, leaveButton, hintLabel, ruleLabel}) {

            comp.setAlignmentX(Component.CENTER_ALIGNMENT);
        }

        startButton.setPreferredSize(new Dimension(300, 62));
        startButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 62));
        leaveButton.setPreferredSize(new Dimension(300, 30));
        leaveButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        hintLabel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
        ruleLabel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 18));

        actions.add(hintLabel);
        actions.add(ruleLabel);
        actions.add(Box.createVerticalStrut(12));
        actions.add(startButton);
        actions.add(Box.createVerticalStrut(8));
        actions.add(leaveButton);

        side.add(settings, BorderLayout.NORTH);
        side.add(actions, BorderLayout.SOUTH);

        JPanel bottom = new JPanel(new BorderLayout(20, 0));
        bottom.setOpaque(false);
        bottom.add(chatColumn, BorderLayout.CENTER);
        bottom.add(side, BorderLayout.EAST);

        body.add(bottom, BorderLayout.CENTER);

        add(body, BorderLayout.CENTER);

        startButton.setEnabled(false);
        updateHint();

        // 버튼 및 Enter 키로 채팅 전송
        sendButton.addActionListener(e -> sendChat());
        chatField.addActionListener(e -> sendChat());

        leaveButton.addActionListener(e -> {

            if (onLeave != null) {
                onLeave.run();
            }
        });

        startButton.addActionListener(e -> {

            if (onStart != null) {
                onStart.run();
            }
        });
    }

    // 로비·마이페이지와 같은 불빛 든 책상 바탕
    @Override
    protected void paintComponent(Graphics graphics) {

        drawDesk(smooth(graphics), getWidth(), getHeight());
    }

    private static JLabel settingValue() {

        JLabel label = new JLabel("-");
        label.setFont(Theme.font(Font.BOLD, 13));
        label.setForeground(PaperFormPanel.INK);
        return label;
    }

    private static void addSetting(
            JPanel panel, String name, JLabel value, int row) {

        JLabel label = new JLabel(name);
        label.setFont(Theme.font(Font.PLAIN, 13));
        label.setForeground(PaperFormPanel.INK_SUB);

        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 8, 0);

        c.gridx = 0;
        c.ipadx = 20;
        panel.add(label, c);

        c.gridx = 1;
        c.ipadx = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        panel.add(value, c);
    }

    // 서버 전송 기능 연결
    public void setActions(
            Consumer<String> chatAction,
            Runnable leaveAction,
            Runnable startAction) {

        onChat = chatAction;
        onLeave = leaveAction;
        onStart = startAction;

        emojiBar.setActive(
            onChat != null && !currentRoomId.isEmpty()
        );
    }

    // (6주차) 봇 추가·빼기 동작 연결. MainFrame이 /BOT_ADD, /BOT_REMOVE|이름 을 보낸다
    public void setBotActions(Runnable addAction, Consumer<String> removeAction) {

        onBotAdd = addAction;
        onBotRemove = removeAction;
    }

    // 봇인지: 사람은 봇탐정으로 시작하는 닉네임을 쓸 수 없어서 이름으로 알 수 있다
    static boolean isBotName(String name) {

        return name != null && name.startsWith(Protocol.BOT_PREFIX);
    }

    // 방장이 지금 봇을 넣거나 뺄 수 있는지 (게임 시작 카운트다운 중에는 막는다)
    private boolean canEditBots() {

        return isHost && !countdownLocked && !currentRoomId.isEmpty();
    }

    // 버튼을 빠르게 여러 번 눌러 같은 요청이 겹치지 않게 (0.3초)
    private boolean clickAllowed() {

        long now = System.currentTimeMillis();

        if (now - lastBotClick < 300) {
            return false;
        }

        lastBotClick = now;
        return true;
    }

    // 현재 방 번호 저장
    public void setRoomId(String roomId) {

        currentRoomId = roomId == null
            ? ""
            : roomId.trim();

        updateRoomTitle();

        emojiBar.setActive(
            onChat != null && !currentRoomId.isEmpty()
        );
    }

    // (6주차) 내 닉네임: 사진 줄에서 내 자리를 '나'로 표시한다
    public void setMyNickname(String nickname) {

        myNickname = nickname == null ? "" : nickname;
        seats.repaint();
    }

    // (6주차) /PLAYER_AVATARS 처리: "닉1:번호,닉2:번호,..."
    public void setAvatars(String detail) {

        avatars.clear();

        if (detail != null) {

            for (String item : detail.split(",")) {

                int colon = item.lastIndexOf(':');

                if (colon <= 0) {
                    continue;
                }

                try {
                    avatars.put(
                        item.substring(0, colon).trim(),
                        Integer.parseInt(item.substring(colon + 1).trim())
                    );
                } catch (NumberFormatException ignored) {
                    // 잘못된 칸은 건너뛰고 기본 사진을 쓴다
                }
            }
        }

        seats.repaint();
    }

    // 방 번호와 제목 표시
    private void updateRoomTitle() {

        StringBuilder text = new StringBuilder("대기실");

        if (!currentRoomId.isEmpty()) {
            text.append(" · ").append(currentRoomId).append("번 방");
        }

        if (!currentRoomTitle.isEmpty()) {
            text.append(" 「").append(currentRoomTitle).append("」");
        }

        titleLabel.setText(text.toString());
    }

    // 서버의 ROOM_INFO 메시지 처리
    public void setRoomInfo(
            String title,
            int maxPlayers,
            int rounds,
            int seconds,
            String mode,
            String host) {

        currentRoomTitle = title;
        currentMode = mode;

        updateRoomTitle();

        hostName = host == null ? "" : host;
        this.maxPlayers = maxPlayers;

        maxValue.setText(maxPlayers + "명");
        roundValue.setText(rounds + "라운드");
        timeValue.setText(seconds + "초");
        modeValue.setText(getModeName(currentMode) + " (" + modeDescription(currentMode) + ")");
        hostValue.setText(hostName.isEmpty() ? "-" : hostName);

        ruleLabel.setText(
            minPlayers() + "명 이상 시작"
            + (Protocol.MODE_SPY.equals(currentMode) ? " · 스파이 모드" : " · 스파이 모드는 4명 이상")
        );

        updateCount();
        updateHint();
        seats.repaint();
    }

    private int minPlayers() {

        return Protocol.MODE_SPY.equals(currentMode) ? 4 : 3;
    }

    private static String modeDescription(String mode) {

        if (Protocol.MODE_FOOL.equals(mode)) {
            return "라이어만 다른 제시어";
        }

        if (Protocol.MODE_SPY.equals(mode)) {
            return "라이어 편 스파이";
        }

        return "시민 vs 라이어";
    }

    private void updateCount() {

        countLabel.setText(
            maxPlayers > 0
                ? players.size() + " / " + maxPlayers + "명"
                : players.size() + "명"
        );
    }

    // 버튼 아래 안내 문구
    private void updateHint() {

        String text;

        if (countdownLocked) {
            text = "곧 게임이 시작돼요";
        } else if (isHost) {
            int need = minPlayers() - players.size();
            text = need > 0
                ? need + "명 더 모이면 시작할 수 있어요"
                : players.size() + "명 모였어요 · 게임을 시작할 수 있어요";
        } else if (!hostName.isEmpty()) {
            text = "방장(" + hostName + ")이 시작하면 바로 게임이 열려요";
        } else {
            text = " ";
        }

        hintLabel.setText(text);
    }

    // 현재 방의 게임 모드
    public String getCurrentMode() {

        return currentMode;
    }

    // 게임 모드 한글 변환
    public static String getModeName(String mode) {

        if (Protocol.MODE_FOOL.equals(mode)) {
            return "바보";
        }

        if (Protocol.MODE_SPY.equals(mode)) {
            return "스파이";
        }

        if (Protocol.MODE_NORMAL.equals(mode)) {
            return "일반";
        }

        return "알 수 없음";
    }

    // 참가자 목록 갱신
    public void setPlayers(String names) {

        players.clear();

        if (names != null && !names.isEmpty()) {

            for (String name : names.split(",")) {

                if (!name.trim().isEmpty()) {
                    players.add(name.trim());
                }
            }
        }

        updateCount();
        updateHint();
        seats.revalidate();
        seats.repaint();
    }

    // 방장 여부 저장
    public void setHost(boolean host) {

        isHost = host;
        seats.repaint();   // 방장이 되면 "봇 추가"·X가 보이게 (6주차)
        updateStartButton();
    }

    // 방장이고 카운트다운 중이 아닐 때만 시작 가능
    private void updateStartButton() {

        startButton.setEnabled(
            isHost && !countdownLocked
        );

        seats.repaint();   // 카운트다운 중에는 봇 추가·X를 숨긴다 (6주차)

        updateHint();
    }

    // 서버 카운트다운 메시지 처리
    public void updateCountdown(int seconds) {

        countdownLocked = seconds > 0;

        updateStartButton();

        if (seconds == 0) {

            banner.show("게임 시작이 취소되었습니다.", false);

        } else if (seconds > 0) {

            banner.show("게임 시작까지 " + seconds + "초", true);
        }
    }

    // 카운트다운 완료
    public void finishCountdown() {

        countdownLocked = true;
        updateStartButton();

        banner.show("사건 파일을 펼치는 중...", true);

        emojiBar.setActive(false);
    }

    // 대기실 복귀 시 초기화
    public void clearCountdown() {

        countdownLocked = false;
        updateStartButton();

        banner.hideBanner();

        emojiBar.setActive(
            onChat != null && !currentRoomId.isEmpty()
        );
    }

    // 일반 채팅 및 이모티콘 표시
    public void addChat(
            String nickname,
            String message) {

        boolean mine = nickname != null && nickname.equals(myNickname);

        EmojiBar.appendStyled(
            chatArea, nickname + "   ",
            Theme.font(Font.BOLD, 15),
            mine ? PaperFormPanel.INK_BRASS : PaperFormPanel.INK, true
        );

        EmojiBar.appendStyled(
            chatArea, message + "\n",
            Theme.font(Font.PLAIN, 15),
            PaperFormPanel.INK, false
        );

        spaceLines();

        chatArea.setCaretPosition(
            chatArea.getDocument().getLength()
        );
    }

    // 채팅 줄 간격을 넉넉하게 (종이 노트처럼)
    private void spaceLines() {

        javax.swing.text.StyledDocument doc = chatArea.getStyledDocument();
        javax.swing.text.SimpleAttributeSet ps = new javax.swing.text.SimpleAttributeSet();
        javax.swing.text.StyleConstants.setSpaceBelow(ps, 7f);
        doc.setParagraphAttributes(0, doc.getLength(), ps, false);
    }

    // 시스템 알림 표시
    public void addSystemMessage(String message) {

        EmojiBar.appendStyled(
            chatArea, "— " + message + "\n",
            Theme.font(Font.PLAIN, 12),
            PaperFormPanel.INK_SUB, false
        );

        spaceLines();

        chatArea.setCaretPosition(
            chatArea.getDocument().getLength()
        );
    }

    // 방 퇴장 시 초기화 (내 닉네임은 로그인 동안 그대로 둔다)
    public void resetRoom() {

        currentRoomId = "";
        currentRoomTitle = "";
        currentMode = Protocol.MODE_NORMAL;

        updateRoomTitle();

        hostName = "";
        maxPlayers = 0;

        for (JLabel value : new JLabel[] {
                maxValue, roundValue, timeValue, modeValue, hostValue}) {
            value.setText("-");
        }

        ruleLabel.setText(" ");

        players.clear();
        avatars.clear();
        updateCount();
        seats.repaint();

        clearCountdown();

        chatArea.setText("");
        chatField.setText("");

        setHost(false);

        emojiBar.setActive(false);
    }

    // ===================== 사진 줄 =====================

    /*
     * 방 최대 인원만큼 칸을 나눠 그린다. 들어온 사람은 종이 액자 안 증명사진(AvatarManager),
     * 아래에 이름과 방장·나 표시. 빈 칸은 점선 상자.
     */
    private class SeatsPanel extends JPanel {

        private static final int PHOTO_MAX = 140;

        // 그릴 때 정해지는 누를 수 있는 곳 (봇 추가 칸, 봇 X 버튼)
        private Rectangle addArea;
        private final Map<Rectangle, String> removeAreas = new HashMap<>();

        SeatsPanel() {
            setOpaque(false);
            setPreferredSize(new Dimension(0, 236));

            MouseAdapter mouse = new MouseAdapter() {

                @Override
                public void mouseMoved(MouseEvent e) {
                    boolean hot = target(e) != null;
                    setCursor(hot ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
                    setToolTipText(hot ? (target(e).isEmpty() ? "AI 봇을 한 명 넣어요" : target(e) + " 빼기") : null);
                }

                @Override
                public void mouseClicked(MouseEvent e) {
                    String t = target(e);
                    if (t == null || !canEditBots() || !clickAllowed()) {
                        return;
                    }
                    if (t.isEmpty()) {
                        if (onBotAdd != null) onBotAdd.run();
                    } else if (onBotRemove != null) {
                        onBotRemove.accept(t);
                    }
                }
            };

            addMouseListener(mouse);
            addMouseMotionListener(mouse);
        }

        // 누른 곳: "" = 봇 추가, 봇 이름 = 그 봇 빼기, null = 아무것도 아님
        private String target(MouseEvent e) {
            if (!canEditBots()) {
                return null;
            }
            for (Map.Entry<Rectangle, String> x : removeAreas.entrySet()) {
                if (x.getKey().contains(e.getPoint())) {
                    return x.getValue();
                }
            }
            if (addArea != null && addArea.contains(e.getPoint())) {
                return "";
            }
            return null;
        }

        @Override
        protected void paintComponent(Graphics graphics) {

            super.paintComponent(graphics);

            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            addArea = null;
            removeAreas.clear();
            boolean editable = canEditBots();

            int slots = Math.max(maxPlayers, Math.max(players.size(), 3));
            int slotWidth = getWidth() / slots;
            int photo = Math.min(PHOTO_MAX, slotWidth - 30);
            int frame = 7;

            for (int i = 0; i < slots; i++) {

                int cx = slotWidth * i + slotWidth / 2;
                int boxX = cx - photo / 2 - frame;
                int boxY = 10;
                int box = photo + frame * 2;

                if (i < players.size()) {

                    String name = players.get(i);
                    boolean me = name.equals(myNickname);
                    boolean host = name.equals(hostName);

                    // 그림자 + 종이 액자
                    g.setColor(new Color(0, 0, 0, 110));
                    g.fillRect(boxX + 3, boxY + 8, box, box);
                    g.setColor(me ? new Color(0xF4ECDA) : PaperFormPanel.PAPER);
                    g.fillRect(boxX, boxY, box, box);

                    g.drawImage(AvatarManager.icon(avatarOf(name, i), photo).getImage(),
                        boxX + frame, boxY + frame, null);

                    if (me) {
                        g.setColor(Theme.PRIMARY);
                        g.setStroke(new BasicStroke(3));
                        g.drawRect(boxX - 1, boxY - 1, box + 1, box + 1);
                    }

                    // 이름
                    g.setFont(Theme.font(Font.BOLD, 16));
                    g.setColor(Theme.TEXT);
                    drawCentered(g, name, cx, boxY + box + 26);

                    // 봇이면 방장 화면에서 사진 오른쪽 위에 빼기(X) 버튼 (6주차)
                    boolean bot = isBotName(name);
                    if (bot && editable) {
                        int d = 26;
                        int xx = boxX + box - d / 2 - 2, yy = boxY - d / 2 + 2;
                        g.setColor(new Color(0x9E3B2E));
                        g.fill(new Ellipse2D.Float(xx, yy, d, d));
                        g.setColor(PaperFormPanel.PAPER);
                        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                        g.drawLine(xx + 8, yy + 8, xx + d - 8, yy + d - 8);
                        g.drawLine(xx + d - 8, yy + 8, xx + 8, yy + d - 8);
                        removeAreas.put(new Rectangle(xx - 4, yy - 4, d + 8, d + 8), name);
                    }

                    // 방장 / 나 / AI / 참가자
                    int tagY = boxY + box + 36;
                    List<String> tags = new ArrayList<>();
                    if (host) tags.add("방장");
                    if (me) tags.add("나");
                    if (bot) tags.add("AI");

                    if (tags.isEmpty()) {
                        g.setFont(Theme.font(Font.PLAIN, 12));
                        g.setColor(Theme.MUTED);
                        drawCentered(g, "참가자", cx, tagY + 14);
                    } else {
                        drawTags(g, tags, cx, tagY);
                    }

                } else {

                    g.setColor(new Color(0x6B5B47));
                    g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT,
                        BasicStroke.JOIN_MITER, 10, new float[] {6, 5}, 0));
                    g.drawRect(boxX, boxY, box, box);

                    // 방장 화면이면 첫 빈 자리가 "봇 추가" 버튼이 된다 (6주차)
                    if (editable && addArea == null) {
                        addArea = new Rectangle(boxX, boxY, box, box);
                        g.setColor(new Color(201, 164, 92, 40));
                        g.fillRect(boxX, boxY, box, box);
                        g.setColor(Theme.PRIMARY);
                        g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT,
                            BasicStroke.JOIN_MITER, 10, new float[] {6, 5}, 0));
                        g.drawRect(boxX, boxY, box, box);
                        g.setFont(Theme.titleFont(Font.BOLD, 30));
                        drawCentered(g, "+", cx, boxY + box / 2 - 2);
                        g.setFont(Theme.font(Font.BOLD, 13));
                        drawCentered(g, "AI 봇 추가", cx, boxY + box / 2 + 22);
                    } else {
                        g.setFont(Theme.font(Font.PLAIN, 13));
                        drawCentered(g, "빈 자리", cx, boxY + box / 2 + 5);
                    }
                }
            }

            g.dispose();
        }

        private void drawTags(Graphics2D g, List<String> tags, int cx, int y) {

            g.setFont(Theme.font(Font.BOLD, 11));
            FontMetrics fm = g.getFontMetrics();
            int gap = 6, padX = 9, h = 20;
            int total = -gap;

            for (String t : tags) {
                total += fm.stringWidth(t) + padX * 2 + gap;
            }

            int x = cx - total / 2;

            for (String t : tags) {

                int w = fm.stringWidth(t) + padX * 2;

                if ("방장".equals(t)) {
                    g.setColor(Theme.PRIMARY);
                    g.fillRoundRect(x, y, w, h, h, h);
                    g.setColor(Theme.BACKGROUND);
                } else if ("AI".equals(t)) {
                    g.setColor(Theme.INFO);
                    g.fillRoundRect(x, y, w, h, h, h);
                    g.setColor(Color.WHITE);
                } else {
                    g.setColor(Theme.PRIMARY);
                    g.setStroke(new BasicStroke(1.2f));
                    g.drawRoundRect(x, y, w, h, h, h);
                }

                g.drawString(t, x + padX, y + h / 2 + fm.getAscent() / 2 - 2);
                x += w + gap;
            }
        }

        private void drawCentered(Graphics2D g, String text, int cx, int baseline) {

            g.drawString(text, cx - g.getFontMetrics().stringWidth(text) / 2, baseline);
        }
    }

    // 서버가 알려준 사진 번호, 없으면 자리 순서로 기본 사진을 고른다
    private int avatarOf(String name, int index) {

        Integer n = avatars.get(name);

        if (n != null && n >= 1) {
            return n;
        }

        return index % AvatarManager.count() + 1;
    }

    // ===================== 종이 바탕 =====================

    private static class PaperPanel extends JPanel {

        PaperPanel(java.awt.LayoutManager layout) {
            super(layout);
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics) {

            Graphics2D g = (Graphics2D) graphics.create();
            g.setPaint(new GradientPaint(0, 0, PAPER_TOP, 0, getHeight(), PAPER_BOTTOM));
            g.fillRect(0, 0, getWidth(), getHeight());
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    // ===================== 버튼 =====================

    private static void plain(JButton b) {

        b.setContentAreaFilled(false);
        b.setBorderPainted(false);
        b.setFocusPainted(false);
        b.setOpaque(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    // 진갈색 판 + 황동 테두리. 누를 수 없을 때(방장 아님, 카운트다운 중)는 흐린 갈색으로 바뀐다
    private static class PlaqueButton extends JButton {

        private final String sub;

        PlaqueButton(String text, String sub) {
            super(text);
            this.sub = sub;
            plain(this);
        }

        @Override
        protected void paintComponent(Graphics graphics) {

            Graphics2D g = smooth(graphics);
            boolean on = isEnabled();
            int w = getWidth() - 3;
            int h = getHeight() - 4;

            g.setColor(new Color(0, 0, 0, 70));
            g.fillRect(2, 4, w, h);

            Color top = !on ? new Color(0x8A7C69)
                : getModel().isRollover() ? new Color(0x4A3D33) : new Color(0x40342B);
            Color bottom = on ? new Color(0x2A221C) : new Color(0x7A6D5C);
            g.setPaint(new GradientPaint(0, 0, top, 0, h, bottom));
            g.fillRect(0, 0, w, h);

            Color line = on ? new Color(0xB8914A) : new Color(0xB3A58E);
            g.setColor(line);
            g.setStroke(new BasicStroke(1.2f));
            g.drawRect(5, 5, w - 11, h - 11);
            for (int[] p : new int[][] {{10, 10}, {w - 11, 10}, {10, h - 11}, {w - 11, h - 11}}) {
                g.fill(new Ellipse2D.Float(p[0] - 2, p[1] - 2, 4, 4));
            }

            g.setFont(Theme.titleFont(Font.BOLD, 20));
            FontMetrics fm = g.getFontMetrics();
            int y = h / 2 + 2;
            g.setColor(on ? new Color(0xF1E6D0) : new Color(0xE8DDC8));
            g.drawString(getText(), (w - fm.stringWidth(getText())) / 2, y);

            g.setFont(Theme.font(Font.PLAIN, 11));
            fm = g.getFontMetrics();
            g.setColor(on ? new Color(0xC9B48A) : new Color(0xE0D4BC));
            g.drawString(sub, (w - fm.stringWidth(sub)) / 2, y + 18);

            g.dispose();
        }
    }

    // 글자만 있는 버튼. 마우스를 올리면 진해지고 밑줄이 생긴다
    private static class TextButton extends JButton {

        TextButton(String text) {
            super(text);
            plain(this);
        }

        @Override
        protected void paintComponent(Graphics graphics) {

            Graphics2D g = smooth(graphics);
            boolean hot = getModel().isRollover();

            g.setFont(Theme.font(Font.BOLD, 13));
            FontMetrics fm = g.getFontMetrics();
            int x = (getWidth() - fm.stringWidth(getText())) / 2;
            int y = getHeight() / 2 + fm.getAscent() / 2 - 2;

            g.setColor(hot ? PaperFormPanel.INK : PaperFormPanel.INK_SUB);
            g.drawString(getText(), x, y);
            if (hot) {
                g.drawLine(x, y + 3, x + fm.stringWidth(getText()), y + 3);
            }

            g.dispose();
        }
    }

    // ===================== 카운트다운 띠 =====================

    private static class CountdownBanner extends JPanel {

        private String text = "";
        private boolean urgent = true;

        CountdownBanner() {
            setOpaque(false);
            setPreferredSize(new Dimension(0, 0));
        }

        void show(String text, boolean urgent) {
            this.text = text;
            this.urgent = urgent;
            setPreferredSize(new Dimension(0, 46));
            revalidate();
            repaint();
        }

        void hideBanner() {
            text = "";
            setPreferredSize(new Dimension(0, 0));
            revalidate();
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {

            if (text.isEmpty() || getHeight() == 0) {
                return;
            }

            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            Color band = urgent ? Theme.DANGER : Theme.SURFACE;
            int w = getWidth(), h = getHeight(), edge = w / 5;

            g.setColor(band);
            g.fillRect(edge, 0, w - edge * 2, h);
            g.setPaint(new GradientPaint(0, 0, new Color(band.getRed(), band.getGreen(), band.getBlue(), 0), edge, 0, band));
            g.fillRect(0, 0, edge, h);
            g.setPaint(new GradientPaint(w - edge, 0, band, w, 0, new Color(band.getRed(), band.getGreen(), band.getBlue(), 0)));
            g.fillRect(w - edge, 0, edge, h);

            g.setComposite(AlphaComposite.SrcOver);
            String small = urgent ? "CASE OPEN" : "";
            g.setFont(Theme.font(Font.BOLD, 12));
            FontMetrics sf = g.getFontMetrics();
            g.setFont(Theme.titleFont(Font.BOLD, 21));
            FontMetrics bf = g.getFontMetrics();

            int gap = small.isEmpty() ? 0 : 14;
            int total = sf.stringWidth(small) + gap + bf.stringWidth(text);
            int x = (w - total) / 2;
            int base = h / 2 + bf.getAscent() / 2 - 3;

            g.setColor(Theme.TEXT);
            g.setFont(Theme.font(Font.BOLD, 12));
            g.drawString(small, x, base - 2);
            g.setFont(Theme.titleFont(Font.BOLD, 21));
            g.drawString(text, x + sf.stringWidth(small) + gap, base);

            g.dispose();
        }
    }

    // 이모티콘을 입력창 없이 즉시 전송
    private void sendEmoji(String emoji) {

        if (onChat == null
                || currentRoomId.isEmpty()) {

            return;
        }

        onChat.accept(emoji);
    }

    // 일반 채팅 전송
    private void sendChat() {

        String message =
            chatField.getText().trim();

        if (message.isEmpty()) {
            return;
        }

        if (message.length() > Protocol.MAX_TEXT) {

            GameDialog.notice(
                this, "대기실 안내",
                "채팅은 100자 이내로 입력해주세요."
            );

            return;
        }

        if (onChat == null) {

            GameDialog.notice(
                this, "대기실 안내",
                "채팅은 서버 연동 후 사용할 수 있습니다."
            );

            return;
        }

        onChat.accept(message);
        chatField.setText("");
    }

    // 서버 없이 대기실 확인
    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            JFrame frame = new JFrame(
                "Who's Liar - 대기실 미리보기"
            );

            WaitingRoomPanel room =
                new WaitingRoomPanel();

            room.setRoomId("1");
            room.setMyNickname("테스트B");

            room.setRoomInfo(
                "테스트 방",
                6,
                3,
                30,
                Protocol.MODE_SPY,
                "테스트A"
            );

            room.setPlayers(
                "테스트A,테스트B,테스트C,테스트D"
            );

            room.setAvatars("테스트A:3,테스트B:2,테스트C:4,테스트D:6");

            room.setHost(true);

            room.addSystemMessage(
                "테스트용 대기실입니다."
            );

            room.setActions(

                msg -> room.addChat(
                    "테스트A", msg
                ),

                () -> JOptionPane.showMessageDialog(
                    room,
                    "방 나가기 클릭 (미리보기)"
                ),

                () -> JOptionPane.showMessageDialog(
                    room,
                    "게임 시작 클릭 (미리보기)"
                )
            );

            frame.setContentPane(room);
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
