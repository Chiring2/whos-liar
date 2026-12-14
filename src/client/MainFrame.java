
package client;

import java.awt.CardLayout;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.concurrent.ExecutionException;

import javax.swing.JFrame;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import java.awt.FlowLayout;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

import common.Protocol;

public class MainFrame extends JFrame {

    // 화면 전환
    private final CardLayout cardLayout =
        new CardLayout();

    private final JPanel mainPanel =
        new JPanel(cardLayout);

    // 클라이언트 화면
    private final LoginPanel loginPanel;
    private final RegisterPanel registerPanel;
    private final LobbyPanel lobbyPanel;
    private final java.util.Map<String, String> lobbyModes = new java.util.HashMap<>();
    private final MyPagePanel myPagePanel;
    private int myAvatar = 0;
    private final WaitingRoomPanel waitingRoomPanel;
    private final GamePanel gamePanel;
    private final CardSelectionPanel cardSelectionPanel;
    private final SpeechPanel speechPanel;
    private final FreeChatPanel freeChatPanel;
    private final VotePanel votePanel;
    private final RoundOutcomePanel outcomePanel;
    private final FinalRankingPanel finalRankingPanel;
    
    // 대기실과 자유 채팅의 이모티콘 전송 제한 공유
    private final EmojiBar.Cooldown emojiCooldown =
        new EmojiBar.Cooldown();

    // 게임 진행 상태
    private String lastVoteCounts = "";
    private String currentPlayers = "";

    private boolean freeChatStage = false;
    private boolean speechStageShown = false;
    private boolean voteStartedThisRound = false;

    // 서버 연결
    private final ClientConnection connection;

    // 접속 및 화면 상태
    private String serverHost = "localhost";
    private String pendingAction = "";
    private String pendingNickname = "";
    private String currentNickname = "";
    private String currentScreen = "LOGIN";

    public MainFrame() {

    	setTitle("Who's Liar");

    	// 게임 창 크기 고정
    	setResizable(false);
    	setSize(Theme.WINDOW_WIDTH, Theme.WINDOW_HEIGHT);
    	setLocationRelativeTo(null);

        setDefaultCloseOperation(
            JFrame.EXIT_ON_CLOSE
        );

        connection = new ClientConnection(
            this::handleServerMessage,
            this::handleDisconnect
        );

        // 화면 생성
        loginPanel = new LoginPanel(this);
        registerPanel = new RegisterPanel(this);
        lobbyPanel = new LobbyPanel(this);
        arrangeLobby(lobbyPanel, lobbyModes);
        myPagePanel = new MyPagePanel(this::sendMyPage, this::showLobby);

        waitingRoomPanel =
        	    new WaitingRoomPanel(emojiCooldown);
        gamePanel = new GamePanel();
        cardSelectionPanel = new CardSelectionPanel();
        speechPanel = new SpeechPanel();
        freeChatPanel =
        	    new FreeChatPanel(emojiCooldown);
        votePanel = new VotePanel();
        outcomePanel = new RoundOutcomePanel();
        finalRankingPanel = new FinalRankingPanel();

        // 최종 순위 화면 버튼 연결
        finalRankingPanel.setReturnAction(
            this::returnToWaitingRoom
        );

        finalRankingPanel.setAutoReturnAction(
            this::autoReturnToWaitingRoom
        );

        finalRankingPanel.setLeaveAction(
            this::leaveRoom
        );

        // 라이어 정답 제출
        outcomePanel.setGuessAction(this::sendGuess);

        // 대기실 버튼 연결
        waitingRoomPanel.setActions(
            this::sendChat,
            this::leaveRoom,
            this::startGame
        );

        speechPanel.setSpeakAction(this::sendSpeech);

        // 화면 등록
        mainPanel.add(loginPanel, "LOGIN");
        mainPanel.add(registerPanel, "REGISTER");
        mainPanel.add(lobbyPanel, "LOBBY");
        mainPanel.add(myPagePanel, "MYPAGE");
        mainPanel.add(waitingRoomPanel, "WAITING");
        mainPanel.add(gamePanel, "GAME");
        // 최종 순위는 게임 칸 안이 아니라 창 전체에 띄우려고 따로 등록한다 (6주차)
        mainPanel.add(finalRankingPanel, "RANKING");

        add(mainPanel);

        // 프로그램 종료 시 서버 연결 종료
        addWindowListener(new WindowAdapter() {

            @Override
            public void windowClosing(WindowEvent e) {

                connection.close();
            }
        });

        showLogin();
        setVisible(true);
    }

    // ==============================
    // 화면 전환
    // ==============================

    // (6주차) 로그인 ↔ 회원가입은 키아트는 그대로 두고 오른쪽 서류만 넘기는 것처럼 보이게 한다.
    public void showLogin() {

        boolean fromRegister = "REGISTER".equals(currentScreen);
        java.awt.image.BufferedImage page =
            fromRegister ? registerPanel.snapshotPaper() : null;

        currentScreen = "LOGIN";
        cardLayout.show(mainPanel, "LOGIN");
        loginPanel.playPageTurn(page);
    }

    public void showRegister() {

        boolean fromLogin = "LOGIN".equals(currentScreen);
        java.awt.image.BufferedImage page =
            fromLogin ? loginPanel.snapshotPaper() : null;

        currentScreen = "REGISTER";
        cardLayout.show(mainPanel, "REGISTER");
        registerPanel.playPageTurn(page);
    }

    // 로비가 만든 버튼과 내 정보 라벨을 재배치해 기존 액션과 갱신 대상을 유지한다.
    static void arrangeLobby(LobbyPanel lobby, java.util.Map<String, String> modes) {
        BorderLayout layout = (BorderLayout) lobby.getLayout();
        JPanel top = (JPanel) layout.getLayoutComponent(BorderLayout.NORTH);
        BorderLayout topLayout = (BorderLayout) top.getLayout();
        JPanel identity = (JPanel) topLayout.getLayoutComponent(BorderLayout.WEST);
        JPanel toolbar = (JPanel) topLayout.getLayoutComponent(BorderLayout.EAST);
        JButton logout = (JButton) layout.getLayoutComponent(BorderLayout.SOUTH);
        JScrollPane rooms = (JScrollPane) layout.getLayoutComponent(BorderLayout.CENTER);
        JLabel title = (JLabel) identity.getComponent(0);
        JLabel profile = (JLabel) identity.getComponent(1);

        Theme.styleTitle(title);
        title.setText("사건 파일 서랍");
        JPanel heading = new JPanel(new GridLayout(1, 3));
        Theme.styleSurface(heading);
        heading.setBackground(Theme.NAVY);
        JLabel count = new JLabel("", SwingConstants.CENTER);
        count.setFont(Theme.BUTTON_FONT);
        count.setForeground(Theme.PRIMARY);
        JLabel brand = new JLabel("W H O ’ S   L I A R", SwingConstants.RIGHT);
        brand.setFont(Theme.SECTION_FONT);
        brand.setForeground(Theme.MUTED);
        heading.add(title);
        heading.add(count);
        heading.add(brand);

        JPanel account = new JPanel(new GridLayout(1, 0, 8, 0));
        JPanel roomActions = new JPanel(new GridLayout(0, 1, 0, 8));
        account.setOpaque(false);
        roomActions.setOpaque(false);
        JButton selectedJoin = null;
        for (Component item : toolbar.getComponents()) {
            JButton button = (JButton) item;
            if ("마이페이지".equals(button.getText())) {
                styleLobbyButton(button);
                account.add(button);
            } else if ("선택한 방 입장".equals(button.getText())) {
                selectedJoin = button;
            } else {
                Theme.styleButton(button, "방 만들기".equals(button.getText())
                    ? Theme.ButtonType.PRIMARY : Theme.ButtonType.SECONDARY);
                roomActions.add(button);
            }
        }
        styleLobbyButton(logout);
        account.add(logout);

        JPanel profileBlock = new JPanel(new BorderLayout(0, Theme.GAP));
        profileBlock.setOpaque(false);
        profile.setFont(Theme.BUTTON_FONT);
        profile.setBorder(Theme.surfaceBorder(Theme.GAP));
        profileBlock.add(profile, BorderLayout.NORTH);
        profileBlock.add(account, BorderLayout.CENTER);

        JPanel actions = new JPanel(new BorderLayout(0, Theme.PADDING));
        actions.setOpaque(false);
        actions.add(profileBlock, BorderLayout.NORTH);
        actions.add(roomActions, BorderLayout.CENTER);
        JPanel sidebar = new JPanel(new BorderLayout());
        Theme.styleSurface(sidebar);
        sidebar.setPreferredSize(new Dimension(285, 0));
        sidebar.add(actions, BorderLayout.NORTH);

        lobby.remove(top);
        lobby.remove(rooms);
        lobby.add(heading, BorderLayout.NORTH);
        lobby.add(sidebar, BorderLayout.EAST);
        JTable table = (JTable) rooms.getViewport().getView();
        RoomShelf shelf = new RoomShelf(table, selectedJoin, count, modes);
        JScrollPane scroll = new JScrollPane(shelf,
            JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(20);
        lobby.add(scroll, BorderLayout.CENTER);
    }

    private static final class RoomShelf extends JPanel {
        private final JTable table;
        private final JButton selectedJoin;
        private final JLabel count;
        private boolean pending;

        private final java.util.Map<String, String> modes;

        RoomShelf(JTable table, JButton selectedJoin, JLabel count, java.util.Map<String, String> modes) {
            super(new BorderLayout());
            this.modes = modes;
            this.table = table;
            this.selectedJoin = selectedJoin;
            this.count = count;
            Theme.stylePanel(this);
            // 방 목록 수신 시 여러 행이 연속 추가되므로 한 번만 다시 그린다.
            table.getModel().addTableModelListener(event -> {
                if (pending) return;
                pending = true;
                SwingUtilities.invokeLater(() -> {
                    pending = false;
                    rebuild();
                });
            });
            rebuild();
        }

        @Override public Dimension getPreferredSize() {
            return new Dimension(1, super.getPreferredSize().height);
        }

        private void rebuild() {
            removeAll();
            int size = table.getRowCount();
            count.setText("방 " + size + "개");
            if (size == 0) {
                JLabel empty = new JLabel("아직 열린 방이 없습니다.", SwingConstants.CENTER);
                Theme.styleHint(empty);
                add(empty, BorderLayout.CENTER);
            } else {
                JPanel grid = new JPanel(new GridLayout(0, 2, Theme.GAP, Theme.PADDING));
                grid.setOpaque(false);
                for (int row = 0; row < size; row++) grid.add(card(row));
                add(grid, BorderLayout.NORTH);
            }
            revalidate();
            repaint();
        }

        private JPanel card(int row) {
            String id = table.getValueAt(row, 0).toString();
            String state = table.getValueAt(row, 3).toString();
            boolean playing = "게임 중".equals(state);
            JLabel tab = new JLabel("CASE #" + id);
            tab.setOpaque(true);
            tab.setBackground(Theme.SELECTION);
            tab.setForeground(Theme.TEXT);
            tab.setFont(Theme.BUTTON_FONT);
            tab.setBorder(BorderFactory.createEmptyBorder(4, 12, 4, 12));
            JPanel tabRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
            tabRow.setOpaque(false);
            tabRow.add(tab);

            JLabel name = new JLabel();
            name.putClientProperty("html.disable", true);
            name.setText(table.getValueAt(row, 1).toString());
            Theme.styleSection(name);
            name.setForeground(playing ? Theme.MUTED : PaperFormPanel.INK);
            name.setToolTipText(name.getText());
            JLabel details = new JLabel(table.getValueAt(row, 2) + "명  ·  " + state
                + "  ·  " + table.getValueAt(row, 4));
            details.setFont(Theme.BODY_FONT);
            details.setForeground(playing ? Theme.MUTED : PaperFormPanel.INK_SUB);
            JButton enter = Theme.button("입장", Theme.ButtonType.SECONDARY);
            enter.getAccessibleContext().setAccessibleName(id + "번 방 입장");
            enter.setEnabled(!playing);
            enter.addActionListener(event -> {
                // 갱신 직전 클릭도 현재 방 번호로 찾아 기존 비밀번호 및 입장 검사를 거친다.
                for (int index = 0; index < table.getRowCount(); index++) {
                    if (id.equals(table.getValueAt(index, 0))) {
                        table.setRowSelectionInterval(index, index);
                        selectedJoin.doClick(0);
                        return;
                    }
                }
            });
            JPanel bottom = new JPanel(new BorderLayout(8, 0));
            bottom.setOpaque(false);
            bottom.add(details, BorderLayout.CENTER);
            bottom.add(enter, BorderLayout.EAST);
            JPanel body = new JPanel(new BorderLayout(0, Theme.GAP));
            Theme.styleSurface(body);
            if (!playing) body.setBackground(PaperFormPanel.PAPER);
            JPanel firstLine = new JPanel(new BorderLayout(8, 0));
            firstLine.setOpaque(false);
            firstLine.add(name, BorderLayout.CENTER);
            String mode = modes.get(id);
            JLabel badge = new JLabel(mode == null ? "모드 · 입장 후 확인"
                : WaitingRoomPanel.getModeName(mode) + " 모드");
            Theme.styleHint(badge);
            badge.setForeground(playing ? Theme.PRIMARY : PaperFormPanel.INK_BRASS);
            firstLine.add(badge, BorderLayout.EAST);
            body.add(firstLine, BorderLayout.NORTH);
            body.add(bottom, BorderLayout.SOUTH);
            JPanel folder = new JPanel(new BorderLayout());
            folder.setOpaque(false);
            folder.add(tabRow, BorderLayout.NORTH);
            folder.add(body, BorderLayout.CENTER);
            return folder;
        }
    }

    private static void styleLobbyButton(JButton button) {
        Theme.styleButton(button, Theme.ButtonType.SECONDARY);
        button.setBorderPainted(true);
        button.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Theme.PRIMARY),
            BorderFactory.createEmptyBorder(10, 12, 10, 12)));
    }

    static void updateLobbyRooms(LobbyPanel lobbyPanel, java.util.Map<String, String> lobbyModes, String data) {
        lobbyModes.clear();
        java.util.StringJoiner rooms = new java.util.StringJoiner(";");
        for (String room : data.split(";")) {
            // 기존 다섯 필드는 LobbyPanel에 전달하고, 선택적인 여섯째 모드는 카드에 표시한다.
            String[] fields = room.split(",", -1);
            if (fields.length == 6) {
                lobbyModes.put(fields[0], fields[5]);
                rooms.add(room.substring(0, room.lastIndexOf(',')));
            } else {
                rooms.add(room);
            }
        }
        lobbyPanel.updateRoomList(rooms.toString());
    }

    public void showLobby() {

        currentScreen = "LOBBY";
        cardLayout.show(mainPanel, "LOBBY");
    }

    public void showMyPage() {
        if (!"LOBBY".equals(currentScreen)) return;
        currentScreen = "MYPAGE";
        myPagePanel.setIdentity(currentNickname);
        cardLayout.show(mainPanel, "MYPAGE");
        sendMyPage(Protocol.RECORD_REQ);
        sendMyPage(Protocol.FRIEND_LIST);
    }

    private void sendMyPage(String message) {
        if (!"MYPAGE".equals(currentScreen)) return;
        sendRoomCommand(message);
    }

    private void resetMyPage() {
        myAvatar = 0;
        currentNickname = "";
        myPagePanel.reset();
        lobbyPanel.setMyInfo("", 0);
    }

    public void showWaitingRoom() {

        currentScreen = "WAITING";
        cardLayout.show(mainPanel, "WAITING");
    }

    public void showGame() {

        currentScreen = "GAME";
        cardLayout.show(mainPanel, "GAME");
    }

    // ==============================
    // 서버 주소 및 회원 인증
    // ==============================

    public void setServerHost(String host) {

        String h = host == null ? "" : host.trim();

        serverHost = h.isEmpty()
            ? "localhost"
            : h;
    }

    public void login(
            String nickname,
            String password) {

        sendAuth(
            Protocol.LOGIN,
            nickname,
            password
        );
    }

    public void register(
            String nickname,
            String password) {

        sendAuth(
            Protocol.REGISTER,
            nickname,
            password
        );
    }

    private void sendAuth(
            String command,
            String nickname,
            String password) {

        pendingAction = command;
        pendingNickname = nickname;

        final String host = serverHost;

        boolean registering =
            Protocol.REGISTER.equals(command);

        if (registering) {

            registerPanel.setBusy(true);

        } else {

            loginPanel.setBusy(true);
        }

        new SwingWorker<Void, Void>() {

            @Override
            protected Void doInBackground()
                    throws Exception {

                if (!connection.isConnected()) {

                    connection.connect(host);
                }

                connection.send(
                    Protocol.make(
                        command,
                        nickname,
                        password
                    )
                );

                return null;
            }

            @Override
            protected void done() {

                try {

                    get();

                } catch (InterruptedException e) {

                    Thread.currentThread().interrupt();

                    requestFailed(
                        "요청이 중단되었습니다."
                    );

                } catch (ExecutionException e) {

                    requestFailed(
                        "서버 연결 실패: "
                        + e.getCause().getMessage()
                    );
                }
            }

        }.execute();
    }

    private void requestFailed(String reason) {

        boolean wasLogin = Protocol.LOGIN.equals(pendingAction);
        boolean wasRegister = Protocol.REGISTER.equals(pendingAction);

        connection.close();

        loginPanel.setBusy(false);
        registerPanel.setBusy(false);

        pendingAction = "";

        // 로그인·회원가입 실패는 알림창 대신 그 화면 안에서 흔들림과 빨간 문구로 알린다.
        if (wasLogin) {

            loginPanel.showError(reason);
            return;
        }

        if (wasRegister) {

            registerPanel.showError(reason);
            return;
        }

        GameDialog.notice(
            this, "연결 안내",
            reason
        );
    }

    // ==============================
    // 서버 메시지 처리
    // ==============================

    private void handleServerMessage(String message) {

        String command =
            Protocol.command(message);

        String[] values =
            Protocol.split(message, 2);

        String detail =
            values.length > 1 ? values[1] : "";

        switch (command) {

            // 로그인 성공
            case Protocol.LOGIN_OK:

                myPagePanel.reset();
                myAvatar = 0;
                currentNickname = detail;
                myPagePanel.setIdentity(detail);
                lobbyPanel.setMyInfo(detail, myAvatar);
                pendingAction = "";

                // 도장 연출이 끝난 뒤 로비로 넘어간다. 그 사이에 연결이 끊기면 로비로 가지 않는다.
                loginPanel.playSuccess(() -> {

                    loginPanel.setBusy(false);

                    if (!connection.isConnected()) return;

                    showLobby();
                    requestRoomList();
                });

                break;

            // 로그인 실패
            case Protocol.LOGIN_FAIL:

                requestFailed(
                    "로그인 실패: " + detail
                );

                break;

            // 회원가입 성공
            case Protocol.REGISTER_OK:

                connection.close();
                pendingAction = "";

                // 알림창 대신 "등록" 도장을 보여 주고, 닉네임을 채운 로그인 서류로 넘긴다.
                final String registered = pendingNickname;

                registerPanel.playSuccess(() -> {

                    registerPanel.setBusy(false);
                    registerPanel.clearFields();
                    loginPanel.setNickname(registered);
                    showLogin();
                });

                break;

            // 회원가입 실패
            case Protocol.REGISTER_FAIL:

                requestFailed(
                    "회원가입 실패: " + detail
                );

                break;

            case Protocol.RECORD: {
                String[] r = Protocol.split(message, 4);
                if (r.length == 4) {
                    try {
                        myPagePanel.setRecord(Integer.parseInt(r[1]),
                            Integer.parseInt(r[2]), Integer.parseInt(r[3]));
                    } catch (NumberFormatException e) {
                        myPagePanel.setStatus("전적 데이터 형식 오류");
                    }
                }
                break;
            }
            case Protocol.NICK_CHANGE_OK:
                currentNickname = detail;
                myPagePanel.nicknameChanged(detail);
                lobbyPanel.setMyInfo(detail, myAvatar);
                break;
            case Protocol.NICK_CHANGE_FAIL:
                myPagePanel.setStatus("닉네임 변경 실패: " + detail);
                break;
            case Protocol.AVATAR_OK:
                try {
                    int n = Integer.parseInt(detail);
                    if (n >= 1 && n <= Protocol.AVATAR_COUNT) {
                        myAvatar = n;
                        myPagePanel.setAvatar(n);
                        lobbyPanel.setMyInfo(currentNickname, n);
                        myPagePanel.setStatus("프로필 저장 완료");
                    }
                } catch (NumberFormatException e) {
                    myPagePanel.setStatus("프로필 번호 오류");
                }
                break;
            case Protocol.FRIEND_LIST: {
                String[] f = Protocol.split(message, 3);
                if (f.length == 3) myPagePanel.setFriends(f[1], f[2]);
                break;
            }
            case Protocol.FRIEND_ADD_OK:
                myPagePanel.setStatus(detail + "님에게 친구 요청 처리 완료");
                break;
            case Protocol.FRIEND_REQUEST:
                myPagePanel.addRequest(detail);
                GameDialog.friendRequest(this, detail);
                break;

            // 로비 방 목록
            case Protocol.ROOM_LIST:

                updateLobbyRooms(lobbyPanel, lobbyModes, detail);

                break;

            // 방 입장 성공
            case Protocol.ROOM_JOIN_OK:

                finalRankingPanel.stopAutoReturn();

                waitingRoomPanel.resetRoom();
                waitingRoomPanel.setRoomId(detail);
                waitingRoomPanel.setMyNickname(currentNickname);   // (6주차, 현규) 사진 줄 '나' 표시

                currentPlayers = "";

                showWaitingRoom();

                break;

            // 방 입장 실패
            case Protocol.ROOM_JOIN_FAIL:

                GameDialog.notice(
                    this, "방 입장 안내",
                    "방 입장 실패: " + detail
                );

                break;

            // 대기실 방 정보
            case Protocol.ROOM_INFO: {

                String[] info =
                    Protocol.split(message, 7);

                if (info.length != 7) {
                    break;
                }

                try {

                    waitingRoomPanel.setRoomInfo(
                        info[1],
                        Integer.parseInt(info[2]),
                        Integer.parseInt(info[3]),
                        Integer.parseInt(info[4]),
                        info[5],
                        info[6]
                    );

                    waitingRoomPanel.setHost(
                        currentNickname.equals(info[6])
                    );

                } catch (NumberFormatException e) {

                    System.out.println(
                        "잘못된 방 정보: " + message
                    );
                }

                break;
            }

            // 참가자 목록
            case Protocol.PLAYERS:

                waitingRoomPanel.setPlayers(detail);

                currentPlayers = detail;

                break;

            // 다른 사람 사진을 그리려고 받는 프로필 번호 "닉:번호,..." (6주차)
            case Protocol.PLAYER_AVATARS:

                // 대기실 사진 줄에도 같은 번호를 넘긴다 (6주차, 현규)
                waitingRoomPanel.setAvatars(detail);

                for (String pair : detail.split(Protocol.LIST_SEP)) {

                    int colon = pair.lastIndexOf(Protocol.SCORE_SEP);

                    if (colon > 0) {

                        try {
                            finalRankingPanel.setAvatar(
                                pair.substring(0, colon),
                                Integer.parseInt(pair.substring(colon + 1))
                            );
                        } catch (NumberFormatException e) {
                            System.out.println("잘못된 프로필 번호: " + pair);
                        }
                    }
                }

                break;

            // 대기실 및 게임 채팅
            case Protocol.CHAT: {

                String[] chat =
                    Protocol.split(message, 3);

                if (chat.length == 3) {

                    if ("GAME".equals(currentScreen)
                            && freeChatStage) {

                        freeChatPanel.addChat(
                            chat[1],
                            chat[2]
                        );

                        gamePanel.appendRoundLog(
                            "[채팅] " + chat[1]
                            + ": " + chat[2]
                        );

                    } else if (
                            "WAITING".equals(currentScreen)) {

                        waitingRoomPanel.addChat(
                            chat[1],
                            chat[2]
                        );
                    }
                }

                break;
            }

            // 게임 시작 카운트다운
            case Protocol.COUNTDOWN:

                try {

                    int seconds =
                        Integer.parseInt(detail.trim());

                    if ("WAITING".equals(currentScreen)
                            && seconds >= 0) {

                        waitingRoomPanel.updateCountdown(
                            seconds
                        );
                    }

                } catch (NumberFormatException e) {

                    System.out.println(
                        "잘못된 카운트다운 값: " + detail
                    );
                }

                break;

            // 시스템 안내
            case Protocol.SYSTEM:

                waitingRoomPanel.addSystemMessage(
                    detail
                );

                if ("GAME".equals(currentScreen)) {

                    gamePanel.appendRoundLog(
                        "[안내] " + detail
                    );

                    if (detail.contains("중단")
                            || detail.contains("종료")) {

                        GameDialog.notice(this, detail);
                    }
                }

                if (detail.startsWith(
                        "게임을 시작합니다!")) {

                    waitingRoomPanel.finishCountdown();
                }

                break;

            // 방 퇴장
            case Protocol.ROOM_LEFT:

                finalRankingPanel.stopAutoReturn();

                resetGameForRoom();
                waitingRoomPanel.resetRoom();

                currentPlayers = "";

                showLobby();
                requestRoomList();

                break;

            // ==============================
            // 라운드 시작
            // ==============================

            case Protocol.ROUND: {

                String[] parts =
                    Protocol.split(message, 4);

                if (parts.length != 4) {
                    break;
                }

                try {

                    int current =
                        Integer.parseInt(parts[1]);

                    int total =
                        Integer.parseInt(parts[2]);

                    resetGameForRoom();

                    String mode =
                        waitingRoomPanel.getCurrentMode();

                    gamePanel.setMode(mode);

                    gamePanel.setRound(
                        current,
                        total,
                        parts[3]
                    );

                    // 첫 라운드에 모드별 규칙 안내
                    if (current == 1) {

                        showModeRules(mode);
                    }

                    showGame();

                } catch (NumberFormatException e) {

                    System.out.println(
                        "잘못된 라운드 정보: " + message
                    );
                }

                break;
            }

            // 카드 선택 시작
            case Protocol.CARD_START: {

                String[] parts =
                    Protocol.split(message, 3);

                if (parts.length != 3) {
                    break;
                }

                try {

                    int cardCount =
                        Integer.parseInt(parts[1]);

                    int seconds =
                        Integer.parseInt(parts[2]);

                    cardSelectionPanel.startSelection(
                        cardCount,
                        this::sendCardPick
                    );

                    gamePanel.showStageContent(
                        cardSelectionPanel
                    );

                    gamePanel.startPhase(
                        "카드 선택",
                        seconds
                    );

                } catch (IllegalArgumentException e) {

                    System.out.println(
                        "카드 선택 시작 오류: " + message
                    );
                }

                break;
            }

            // 선택된 카드 표시
            case Protocol.CARD_TAKEN: {

                String[] parts =
                    Protocol.split(message, 3);

                if (parts.length != 3) {
                    break;
                }

                try {

                    int number =
                        Integer.parseInt(parts[1]);

                    cardSelectionPanel.markTaken(
                        number,
                        parts[2]
                    );

                } catch (NumberFormatException e) {

                    System.out.println(
                        "잘못된 카드 번호: " + message
                    );
                }

                break;
            }

            // 본인 역할 및 제시어
            case Protocol.ROLE: {

                String[] parts =
                    Protocol.split(message, 3);

                if (parts.length == 3) {

                    cardSelectionPanel.showMyRole(
                        parts[1],
                        parts[2]
                    );

                    gamePanel.setMyRole(
                        parts[1],
                        parts[2]
                    );
                }

                break;
            }

            // 발언 차례
            case Protocol.TURN: {

                String[] parts =
                    Protocol.split(message, 3);

                if (parts.length != 3) {
                    break;
                }

                try {

                    String speaker = parts[1];

                    int seconds =
                        Integer.parseInt(parts[2]);

                    if (!speechStageShown) {

                        gamePanel.showStageContent(
                            speechPanel
                        );

                        speechStageShown = true;
                    }

                    speechPanel.setTurn(
                        speaker,
                        currentNickname
                    );

                    gamePanel.startPhase(
                        "발언 - " + speaker,
                        seconds
                    );

                } catch (NumberFormatException e) {

                    System.out.println(
                        "잘못된 발언 차례 정보: " + message
                    );
                }

                break;
            }

            // 참가자 발언 수신
            case Protocol.SPEECH: {

                String[] parts =
                    Protocol.split(message, 3);

                if (parts.length == 3) {

                    speechPanel.addSpeech(
                        parts[1],
                        parts[2]
                    );

                    gamePanel.appendRoundLog(
                        "[발언] " + parts[1]
                        + ": " + parts[2]
                    );
                }

                break;
            }

            // ==============================
            // 자유 채팅 및 추가 자유 채팅
            // ==============================

            case Protocol.FREE_CHAT:

                try {

                    int seconds =
                        Integer.parseInt(detail.trim());

                    freeChatStage = true;

                    freeChatPanel.startChat(
                        seconds,
                        this::sendChat
                    );

                    gamePanel.showStageContent(
                        freeChatPanel
                    );

                    // 스파이 모드 첫 투표 이후 추가 채팅
                    boolean additionalChat =
                        voteStartedThisRound
                        && Protocol.MODE_SPY.equals(
                            waitingRoomPanel.getCurrentMode()
                        );

                    if (additionalChat) {

                        gamePanel.startPhase(
                            "추가 자유 채팅 (재투표 준비)",
                            seconds
                        );

                        gamePanel.appendRoundLog(
                            "[안내] 동점이 발생하여 "
                            + "추가 자유 채팅을 진행합니다."
                        );

                    } else {

                        gamePanel.startPhase(
                            "자유 채팅",
                            seconds
                        );
                    }

                } catch (NumberFormatException e) {

                    System.out.println(
                        "잘못된 자유 채팅 시간: " + message
                    );
                }

                break;

            // ==============================
            // 일반 투표 및 동점자 재투표
            // ==============================

            case Protocol.VOTE_START: {

                String[] parts =
                    Protocol.split(message, 4);

                if (parts.length < 3) {
                    break;
                }

                try {

                    int seconds =
                        Integer.parseInt(parts[1]);

                    freeChatStage = false;

                    freeChatPanel.finishChat();

                    voteStartedThisRound = true;
                    lastVoteCounts = "";

                    // 후보 목록이 따로 전달되면 재투표
                    boolean isRevote =
                        parts.length == 4;

                    if (isRevote) {

                        String candidates =
                            parts[3];

                        votePanel.startRevote(
                            seconds,
                            currentPlayers,
                            candidates,
                            currentNickname,
                            this::sendVote
                        );

                        gamePanel.startPhase(
                            "동점자 재투표 (익명)",
                            seconds
                        );

                        gamePanel.appendRoundLog(
                            "[안내] 동점이라 다시 투표합니다."
                        );

                        gamePanel.appendRoundLog(
                            "[안내] 재투표 후보: "
                            + candidates
                        );

                    } else {

                        votePanel.startVote(
                            seconds,
                            currentPlayers,
                            currentNickname,
                            this::sendVote
                        );

                        gamePanel.startPhase(
                            "투표 (익명)",
                            seconds
                        );
                    }

                    gamePanel.showStageContent(
                        votePanel
                    );

                } catch (NumberFormatException e) {

                    System.out.println(
                        "잘못된 투표 정보: " + message
                    );
                }

                break;
            }

            // 투표 완료 인원
            case Protocol.VOTE_STATUS: {

                String[] parts =
                    Protocol.split(message, 3);

                if (parts.length == 3) {

                    try {

                        votePanel.updateStatus(
                            Integer.parseInt(parts[1]),
                            Integer.parseInt(parts[2])
                        );

                    } catch (NumberFormatException e) {

                        System.out.println(
                            "잘못된 투표 현황: " + message
                        );
                    }
                }

                break;
            }

            // 참가자별 득표수
            case Protocol.VOTE_RESULT:

                lastVoteCounts = detail;

                // 게임 모드에 따라 동점 안내 구분
                votePanel.showResults(
                    detail,
                    waitingRoomPanel.getCurrentMode()
                );

                gamePanel.showStageContent(
                    votePanel
                );

                if (votePanel.isRevote()) {

                    gamePanel.startPhase(
                        "재투표 결과",
                        0
                    );

                    gamePanel.appendRoundLog(
                        "[재투표 결과] " + detail
                    );

                } else {

                    gamePanel.startPhase(
                        "투표 결과",
                        0
                    );

                    gamePanel.appendRoundLog(
                        "[투표 결과] " + detail
                    );
                }

                break;

            // ==============================
            // 정체 공개 및 정답 기회
            // ==============================

            case Protocol.REVEAL: {

                String[] parts =
                    Protocol.split(message, 4);

                if (parts.length != 4) {
                    break;
                }

                try {

                    int votes =
                        Integer.parseInt(parts[2]);

                    outcomePanel.showReveal(
                        parts[1],
                        votes,
                        parts[3],
                        lastVoteCounts
                    );

                    gamePanel.showStageContent(
                        outcomePanel
                    );

                    gamePanel.startPhase(
                        Protocol.SPY.equals(parts[3])
                            ? "스파이 정체 공개"
                            : "정체 공개",
                        6
                    );

                } catch (NumberFormatException e) {

                    System.out.println(
                        "잘못된 정체 공개 정보: " + message
                    );
                }

                break;
            }

            // 라이어 정답 입력
            case Protocol.GUESS_START: {

                String[] parts =
                    Protocol.split(message, 3);

                if (parts.length != 3) {
                    break;
                }

                try {

                    int seconds =
                        Integer.parseInt(parts[2]);

                    outcomePanel.showGuess(
                        parts[1],
                        currentNickname,
                        seconds
                    );

                    gamePanel.showStageContent(
                        outcomePanel
                    );

                    gamePanel.startPhase(
                        "라이어 정답 입력",
                        seconds
                    );

                } catch (NumberFormatException e) {

                    System.out.println(
                        "잘못된 정답 기회 정보: " + message
                    );
                }

                break;
            }

            // ==============================
            // 라운드 결과
            // ==============================

            // /ROUND_RESULT|승리팀|라이어|제시어
            // |점수변경|라이어가받은단어|스파이
            case Protocol.ROUND_RESULT: {

                String[] parts =
                    Protocol.split(message, 7);

                if (parts.length < 5) {

                    System.out.println(
                        "잘못된 라운드 결과 형식: " + message
                    );

                    break;
                }

                String winner = parts[1];
                String liar = parts[2];
                String word = parts[3];
                String scoreChanges = parts[4];

                // 해당 모드가 아니면 빈 문자열
                String liarWord =
                    parts.length >= 6 ? parts[5] : "";

                String spy =
                    parts.length >= 7 ? parts[6] : "";

                freeChatStage = false;

                freeChatPanel.finishChat();
                votePanel.finishVote();

                // 확장된 결과 데이터를 화면으로 전달
                outcomePanel.showRoundResult(
                    winner,
                    liar,
                    word,
                    scoreChanges,
                    liarWord,
                    spy
                );

                gamePanel.showStageContent(
                    outcomePanel
                );

                // 무효 라운드 및 승리팀 안내
                String resultText;

                if (Protocol.VOID.equals(winner)) {

                    resultText = "라운드 무효";

                } else if (Protocol.SPY.equals(winner)) {

                    resultText = "스파이 적발";

                } else if (Protocol.LIAR.equals(winner)) {

                    resultText = "라이어 승리";

                } else if (Protocol.CITIZEN.equals(winner)) {

                    resultText = "시민 승리";

                } else {

                    resultText = "라운드 종료";
                }

                gamePanel.startPhase(
                    "라운드 결과 - " + resultText,
                    6
                );

                gamePanel.appendRoundLog(
                    "[라운드 결과] " + resultText
                );

                break;
            }

            // ==============================
            // 게임 종료 및 최종 순위
            // ==============================

            case Protocol.GAME_OVER:

                freeChatStage = false;

                freeChatPanel.finishChat();
                votePanel.finishVote();

                gamePanel.updateScores(detail);

                // 최종 순위에서 내 줄 표시와 1위 사진에 쓴다 (6주차)
                finalRankingPanel.setMe(currentNickname, myAvatar);
                finalRankingPanel.showRankings(
                    detail
                );

                gamePanel.startPhase(
                    "게임 종료",
                    0
                );

                // 대기실 복귀 조건이 GAME 기준이라 화면 이름은 그대로 두고 카드만 바꾼다 (6주차)
                currentScreen = "GAME";
                cardLayout.show(mainPanel, "RANKING");

                break;

            // 서버 오류
            case Protocol.ERROR:

                if ("GAME".equals(currentScreen)) {

                    gamePanel.appendRoundLog(
                        "[오류] " + detail
                    );
                }

                if ("MYPAGE".equals(currentScreen)) {
                    myPagePanel.setStatus("서버 오류: " + detail);
                    break;
                }

                if (pendingAction.isEmpty()) {

                    GameDialog.notice(
                        this, "연결 안내",
                        "서버 오류: " + detail
                    );

                } else {

                    requestFailed(
                        "서버 오류: " + detail
                    );
                }

                break;

            default:

                System.out.println(
                    "서버 메시지: " + message
                );

                break;
        }
    }

    // ==============================
    // 게임 모드별 규칙 안내
    // ==============================

    private void showModeRules(String mode) {

        gamePanel.appendRoundLog(
            "[안내] "
            + WaitingRoomPanel.getModeName(mode)
            + " 모드 시작"
        );

        switch (mode) {

            // 바보 모드
            case Protocol.MODE_FOOL:

                gamePanel.appendRoundLog(
                    "[안내] 라이어는 시민과 다른 제시어를 "
                    + "받으며 자신의 정체를 모릅니다."
                );

                gamePanel.appendRoundLog(
                    "[안내] 동점 또는 무투표 시 "
                    + "라이어 승리입니다."
                );

                break;

            // 스파이 모드
            case Protocol.MODE_SPY:

                gamePanel.appendRoundLog(
                    "[안내] 스파이는 제시어를 알고 "
                    + "라이어의 승리를 돕습니다."
                );

                gamePanel.appendRoundLog(
                    "[안내] 동점 시 추가 채팅 후 "
                    + "동점자만 후보로 재투표합니다."
                );

                gamePanel.appendRoundLog(
                    "[안내] 재투표도 동점이면 "
                    + "라운드 무효입니다."
                );

                break;

            // 일반 모드
            default:

                gamePanel.appendRoundLog(
                    "[안내] 시민은 제시어, "
                    + "라이어는 카테고리를 받습니다."
                );

                gamePanel.appendRoundLog(
                    "[안내] 동점 또는 무투표 시 "
                    + "라이어 승리입니다."
                );

                break;
        }
    }

    // ==============================
    // 서버 연결 종료
    // ==============================

    private void handleDisconnect(String reason) {

        resetMyPage();

        finalRankingPanel.stopAutoReturn();

        resetGameForRoom();
        waitingRoomPanel.resetRoom();

        loginPanel.setBusy(false);
        registerPanel.setBusy(false);

        String previousAction = pendingAction;

        pendingAction = "";
        currentPlayers = "";

        lobbyPanel.clearRooms();

        if (Protocol.REGISTER.equals(previousAction)) {

            showRegister();

        } else {

            showLogin();
        }

        GameDialog.notice(
            this, "연결 안내",
            reason
        );
    }

    // ==============================
    // 방 생성 및 입장
    // ==============================

    public boolean createRoom(
            String title,
            int maxPlayers,
            int rounds,
            int seconds,
            String mode,
            String password) {

        try {

            connection.send(
                Protocol.make(
                    Protocol.ROOM_CREATE,
                    title,
                    String.valueOf(maxPlayers),
                    String.valueOf(rounds),
                    String.valueOf(seconds),
                    mode,
                    password
                )
            );

            return true;

        } catch (IOException e) {

            GameDialog.notice(
                this, "연결 안내",
                "방 생성 요청 실패: " + e.getMessage()
            );

            return false;
        }
    }

    public void joinRoom(
            String roomId,
            String password) {

        try {

            connection.send(
                Protocol.make(
                    Protocol.ROOM_JOIN,
                    roomId,
                    password
                )
            );

        } catch (IOException e) {

            GameDialog.notice(
                this, "방 입장 안내",
                "방 입장 요청 실패: " + e.getMessage()
            );
        }
    }

    // ==============================
    // 게임 종료 후 대기실 복귀
    // ==============================

    private void returnToWaitingRoom() {

        if (!"GAME".equals(currentScreen)) {
            return;
        }

        sendRoomCommand(
            Protocol.BACK_TO_ROOM
        );

        autoReturnToWaitingRoom();
    }

    // 15초 자동 복귀
    private void autoReturnToWaitingRoom() {

        if (!"GAME".equals(currentScreen)) {
            return;
        }

        resetGameForRoom();

        waitingRoomPanel.clearCountdown();

        showWaitingRoom();
    }

    // 새 라운드 및 게임 종료 시 초기화
    private void resetGameForRoom() {

        freeChatStage = false;
        speechStageShown = false;
        voteStartedThisRound = false;

        freeChatPanel.reset();
        votePanel.reset();
        speechPanel.reset();
        outcomePanel.reset();
        finalRankingPanel.reset();

        lastVoteCounts = "";

        gamePanel.resetGame();
    }

    // ==============================
    // 서버 명령 전송
    // ==============================

    private void sendRoomCommand(String message) {

        try {

            connection.send(message);

        } catch (IOException e) {

            GameDialog.notice(
                this, "연결 안내",
                "서버 요청 실패: " + e.getMessage()
            );
        }
    }

    // 카드 선택
    private void sendCardPick(int cardNumber) {

        sendRoomCommand(
            Protocol.make(
                Protocol.CARD_PICK,
                String.valueOf(cardNumber)
            )
        );
    }

    // 발언 전송
    private void sendSpeech(String message) {

        sendRoomCommand(
            Protocol.make(
                Protocol.SPEAK,
                message
            )
        );
    }

    // 일반 투표 및 재투표
    private void sendVote(String nickname) {

        sendRoomCommand(
            Protocol.make(
                Protocol.VOTE,
                nickname
            )
        );
    }

    // 라이어 정답 제출
    private void sendGuess(String answer) {

        sendRoomCommand(
            Protocol.make(
                Protocol.GUESS,
                answer
            )
        );
    }

    // 채팅 전송
    private void sendChat(String message) {

        sendRoomCommand(
            Protocol.make(
                Protocol.CHAT,
                message
            )
        );
    }

    // 방 나가기
    private void leaveRoom() {

        sendRoomCommand(
            Protocol.ROOM_LEAVE
        );
    }

    // 게임 시작
    private void startGame() {

        sendRoomCommand(
            Protocol.GAME_START
        );
    }

    // 방 목록 요청
    public void requestRoomList() {

        try {

            connection.send(
                Protocol.ROOM_LIST
            );

        } catch (IOException e) {

            GameDialog.notice(
                this, "연결 안내",
                "방 목록 요청 실패: " + e.getMessage()
            );
        }
    }

    // 로그아웃
    public void logout() {

        connection.close();
        resetMyPage();

        pendingAction = "";

        lobbyPanel.clearRooms();
        loginPanel.setBusy(false);

        showLogin();
    }


    // 프로그램 실행
    public static void main(String[] args) {

    	SwingUtilities.invokeLater(() -> {

    		Theme.install();

    		new MainFrame();
    	});
     }

	}
