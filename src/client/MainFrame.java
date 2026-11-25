
package client;

import java.awt.CardLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.concurrent.ExecutionException;

import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

import common.Protocol;

public class MainFrame extends JFrame {

    // 화면 전환
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel mainPanel = new JPanel(cardLayout);

    // 클라이언트 화면
    private final LoginPanel loginPanel;
    private final RegisterPanel registerPanel;
    private final LobbyPanel lobbyPanel;
    private final WaitingRoomPanel waitingRoomPanel;
    private final GamePanel gamePanel;
    private final CardSelectionPanel cardSelectionPanel;
    private final SpeechPanel speechPanel;
    private final FreeChatPanel freeChatPanel;
    private final VotePanel votePanel;
    private final RoundOutcomePanel outcomePanel;
    private final FinalRankingPanel finalRankingPanel;

    // 투표 득표수 결과 저장
    private String lastVoteCounts = "";

    // 현재 방 참가자 목록
    private String currentPlayers = "";

    // 게임의 자유 채팅 단계 여부
    private boolean freeChatStage = false;

    // 발언 단계 상태
    private boolean speechStageShown = false;

    // 서버 연결
    private final ClientConnection connection;

    // 접속 및 화면 상태
    private String serverHost = "localhost";
    private String pendingAction = "";
    private String pendingNickname = "";
    private String currentNickname = "";
    private String currentScreen = "LOGIN";

    // 생성자
    public MainFrame() {
        setTitle("Who's Liar");
        // 게임 중 점수판·중앙 화면·고정 기록창이 모두 보이도록 확보
        setSize(1200, 750);
        setMinimumSize(new java.awt.Dimension(1000, 650));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        connection = new ClientConnection(
            this::handleServerMessage,
            this::handleDisconnect
        );

        // 화면 생성
        loginPanel = new LoginPanel(this);
        registerPanel = new RegisterPanel(this);
        lobbyPanel = new LobbyPanel(this);
        waitingRoomPanel = new WaitingRoomPanel();
        gamePanel = new GamePanel();
        cardSelectionPanel = new CardSelectionPanel();
        speechPanel = new SpeechPanel();
        freeChatPanel = new FreeChatPanel();
        votePanel = new VotePanel();
        outcomePanel = new RoundOutcomePanel();
        finalRankingPanel = new FinalRankingPanel();
        finalRankingPanel.setReturnAction(this::returnToWaitingRoom);
        finalRankingPanel.setAutoReturnAction(this::autoReturnToWaitingRoom);
        finalRankingPanel.setLeaveAction(this::leaveRoom);

        // 라이어 정답 전송 연결
        outcomePanel.setGuessAction(this::sendGuess);

        // 버튼 및 입력 동작 연결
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
        mainPanel.add(waitingRoomPanel, "WAITING");
        mainPanel.add(gamePanel, "GAME");
        add(mainPanel);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                connection.close();
            }
        });

        showLogin();
        setVisible(true);
    }

    // 화면 전환
    public void showLogin() {
        currentScreen = "LOGIN";
        cardLayout.show(mainPanel, "LOGIN");
    }

    public void showRegister() {
        currentScreen = "REGISTER";
        cardLayout.show(mainPanel, "REGISTER");
    }

    public void showLobby() {
        currentScreen = "LOBBY";
        cardLayout.show(mainPanel, "LOBBY");
    }

    public void showWaitingRoom() {
        currentScreen = "WAITING";
        cardLayout.show(mainPanel, "WAITING");
    }

    public void showGame() {
        currentScreen = "GAME";
        cardLayout.show(mainPanel, "GAME");
    }

    // 서버 주소 및 회원 인증
    public void setServerHost(String host) {
        String h = host == null ? "" : host.trim();
        serverHost = h.isEmpty() ? "localhost" : h;
    }

    public void login(String nickname, String password) {
        sendAuth(Protocol.LOGIN, nickname, password);
    }

    public void register(String nickname, String password) {
        sendAuth(Protocol.REGISTER, nickname, password);
    }

    private void sendAuth(String command, String nickname, String password) {
        pendingAction = command;
        pendingNickname = nickname;
        final String host = serverHost;

        boolean registering = Protocol.REGISTER.equals(command);

        if (registering) {
            registerPanel.setBusy(true);
        } else {
            loginPanel.setBusy(true);
        }

        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                if (!connection.isConnected()) {
                    connection.connect(host);
                }

                connection.send(
                    Protocol.make(command, nickname, password)
                );
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();

                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    requestFailed("요청이 중단되었습니다.");

                } catch (ExecutionException e) {
                    requestFailed(
                        "서버 연결 실패: " + e.getCause().getMessage()
                    );
                }
            }
        }.execute();
    }

    private void requestFailed(String reason) {
        connection.close();
        loginPanel.setBusy(false);
        registerPanel.setBusy(false);
        pendingAction = "";

        JOptionPane.showMessageDialog(this, reason);
    }

    // 서버 메시지 처리
    private void handleServerMessage(String message) {
        String command = Protocol.command(message);
        String[] values = Protocol.split(message, 2);
        String detail = values.length > 1 ? values[1] : "";

        switch (command) {

            // 로그인 및 회원가입
            case Protocol.LOGIN_OK:
                currentNickname = detail;
                pendingAction = "";
                loginPanel.setBusy(false);

                showLobby();
                requestRoomList();
                break;

            case Protocol.LOGIN_FAIL:
                requestFailed("로그인 실패: " + detail);
                break;

            case Protocol.REGISTER_OK:
                connection.close();
                pendingAction = "";
                registerPanel.setBusy(false);
                registerPanel.clearFields();
                loginPanel.setNickname(pendingNickname);

                showLogin();

                JOptionPane.showMessageDialog(
                    this,
                    "회원가입이 완료되었습니다. 로그인해주세요."
                );
                break;

            case Protocol.REGISTER_FAIL:
                requestFailed("회원가입 실패: " + detail);
                break;

            // 로비 및 방 입장
            case Protocol.ROOM_LIST:
                lobbyPanel.updateRoomList(detail);
                break;

            case Protocol.ROOM_JOIN_OK:
                finalRankingPanel.stopAutoReturn();
                waitingRoomPanel.resetRoom();
                waitingRoomPanel.setRoomId(detail);

                currentPlayers = "";

                showWaitingRoom();
                break;

            case Protocol.ROOM_JOIN_FAIL:
                JOptionPane.showMessageDialog(
                    this,
                    "방 입장 실패: " + detail
                );
                break;

            // 대기실 정보
            case Protocol.ROOM_INFO: {
                String[] info = Protocol.split(message, 7);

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

                    // 현재 사용자가 방장인지 확인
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

            case Protocol.PLAYERS:
                waitingRoomPanel.setPlayers(detail);

                // 투표 후보 목록에 사용할 참가자 정보
                currentPlayers = detail;
                break;

            // 대기실 채팅
            case Protocol.CHAT: {

                String[] chat = Protocol.split(message, 3);

                if (chat.length == 3) {

                    if ("GAME".equals(currentScreen)
                            && freeChatStage) {

                        freeChatPanel.addChat(chat[1], chat[2]);
                        gamePanel.appendRoundLog(
                            "[채팅] " + chat[1] + ": " + chat[2]
                        );

                    } else if ("WAITING".equals(currentScreen)) {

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
                    int seconds = Integer.parseInt(detail.trim());

                    if ("WAITING".equals(currentScreen)
                            && seconds >= 0 && seconds <= 5) {
                        waitingRoomPanel.updateCountdown(seconds);
                    }

                } catch (NumberFormatException e) {
                    System.out.println(
                        "잘못된 카운트다운 값: " + detail
                    );
                }
                break;

            case Protocol.SYSTEM:
                // 대기실뿐 아니라 게임 중에도 시스템 공지를 볼 수 있도록 한다.
                waitingRoomPanel.addSystemMessage(detail);
                if ("GAME".equals(currentScreen)) {
                    gamePanel.appendRoundLog("[안내] " + detail);
                    if (detail.contains("중단") || detail.contains("종료")) {
                        JOptionPane.showMessageDialog(this, detail, "게임 안내",
                            JOptionPane.INFORMATION_MESSAGE);
                    }
                }
                if (detail.startsWith("게임을 시작합니다!")) {
                    waitingRoomPanel.finishCountdown();
                }
                break;

            case Protocol.ROOM_LEFT:
                finalRankingPanel.stopAutoReturn();
                resetGameForRoom();
                waitingRoomPanel.resetRoom();
                currentPlayers = "";
                showLobby();
                requestRoomList();
                break;

            // 3주차: 라운드 시작
            case Protocol.ROUND: {
                String[] parts = Protocol.split(message, 4);

                if (parts.length != 4) {
                    break;
                }

                try {
                    int current = Integer.parseInt(parts[1]);
                    int total = Integer.parseInt(parts[2]);

                    // 새 라운드 시작 시 화면 초기화
                    gamePanel.resetGame();
                    speechPanel.reset();
                    speechStageShown = false;

                    // 자유 채팅 및 투표 초기화
                    freeChatStage = false;
                    freeChatPanel.reset();
                    votePanel.reset();
                    outcomePanel.reset();
                    finalRankingPanel.reset();
                    lastVoteCounts = "";

                    gamePanel.setRound(
                        current,
                        total,
                        parts[3]
                    );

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
                String[] parts = Protocol.split(message, 3);

                if (parts.length != 3) {
                    break;
                }

                try {
                    int cardCount = Integer.parseInt(parts[1]);
                    int seconds = Integer.parseInt(parts[2]);

                    cardSelectionPanel.startSelection(
                        cardCount,
                        this::sendCardPick
                    );

                    gamePanel.showStageContent(cardSelectionPanel);
                    gamePanel.startPhase("카드 선택", seconds);

                } catch (IllegalArgumentException e) {
                    System.out.println(
                        "카드 선택 시작 오류: " + message
                    );
                }
                break;
            }

            // 선택된 카드 표시
            case Protocol.CARD_TAKEN: {
                String[] parts = Protocol.split(message, 3);

                if (parts.length != 3) {
                    break;
                }

                try {
                    int number = Integer.parseInt(parts[1]);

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

            // 본인의 역할과 단어 수신
            case Protocol.ROLE: {
                String[] parts = Protocol.split(message, 3);

                if (parts.length == 3) {
                    cardSelectionPanel.showMyRole(parts[1], parts[2]);
                    // 자동 배정으로 카드 화면이 넘어가도 계속 역할 확인 가능
                    gamePanel.setMyRole(parts[1], parts[2]);
                }
                break;
            }

            // 발언 차례 시작
            case Protocol.TURN: {
                String[] parts = Protocol.split(message, 3);

                if (parts.length != 3) {
                    break;
                }

                try {
                    String speaker = parts[1];
                    int seconds = Integer.parseInt(parts[2]);

                    // 해당 라운드에서 첫 발언일 때만 화면 전환
                    if (!speechStageShown) {
                        gamePanel.showStageContent(speechPanel);
                        speechStageShown = true;
                    }

                    // 본인 차례일 때만 입력 가능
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
                String[] parts = Protocol.split(message, 3);

                if (parts.length == 3) {
                    speechPanel.addSpeech(parts[1], parts[2]);
                    gamePanel.appendRoundLog(
                        "[발언] " + parts[1] + ": " + parts[2]
                    );
                }
                break;
            }
            

            // 자유 채팅 시작
            // /FREE_CHAT|제한시간
            case Protocol.FREE_CHAT:

            	try {
            		int seconds = Integer.parseInt(detail.trim());

            		freeChatStage = true;

            		freeChatPanel.startChat(
            				seconds,
            				this::sendChat
            		);

            		gamePanel.showStageContent(freeChatPanel);
            		gamePanel.startPhase("자유 채팅", seconds);

            	} catch (NumberFormatException e) {
            		System.out.println(
            				"잘못된 자유 채팅 시간: " + message
            				);
            	}

            	break;

            // 투표 시작
            // /VOTE_START|제한시간|ANON
         	case Protocol.VOTE_START: {

         		String[] parts = Protocol.split(message, 3);

         		if (parts.length != 3) {
         			break;
         		}

         		try {
         			int seconds = Integer.parseInt(parts[1]);

         			// 자유 채팅 종료
         			freeChatStage = false;
         			freeChatPanel.finishChat();

         			// 투표 화면 생성
         			votePanel.startVote(
         					seconds,
         					currentPlayers,
         					currentNickname,
         					this::sendVote
         			);

         			gamePanel.showStageContent(votePanel);
         			gamePanel.startPhase("투표 (익명)", seconds);

         		} catch (NumberFormatException e) {
         			System.out.println(
         					"잘못된 투표 시간: " + message
         					);
         		}

         		break;
         	}

         	// 투표 현황
         	// /VOTE_STATUS|완료수|전체수
         	case Protocol.VOTE_STATUS: {

         		String[] parts = Protocol.split(message, 3);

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

         	// 투표 결과
         	// /VOTE_RESULT|닉네임:표수,...
         	case Protocol.VOTE_RESULT:

         	    // 바로 이어지는 정체 공개에서도 득표수를 보여주기 위해 저장
         	    lastVoteCounts = detail;

         	    votePanel.showResults(detail);

         	    gamePanel.showStageContent(votePanel);
         	    gamePanel.startPhase("투표 결과", 0);

         	    break;


         	// 정체 공개
         	// /REVEAL|닉네임|득표수|정체
         	case Protocol.REVEAL: {

         	    String[] parts = Protocol.split(message, 4);

         	    if (parts.length != 4) {
         	        break;
         	    }

         	    try {
         	        int votes = Integer.parseInt(parts[2]);

         	        outcomePanel.showReveal(
         	            parts[1],
         	            votes,
         	            parts[3],
         	            lastVoteCounts
         	        );

         	        gamePanel.showStageContent(outcomePanel);

         	        // 현재 서버의 정체 공개 시간은 3초
         	        gamePanel.startPhase("정체 공개", 3);

         	    } catch (NumberFormatException e) {
         	        System.out.println(
         	            "잘못된 정체 공개 정보: " + message
         	        );
         	    }

         	    break;
         	}

         	// 라이어 정답 입력
         	// /GUESS_START|라이어닉네임|제한시간
         	case Protocol.GUESS_START: {

         	    String[] parts = Protocol.split(message, 3);

         	    if (parts.length != 3) {
         	        break;
         	    }

         	    try {
         	        int seconds = Integer.parseInt(parts[2]);

         	        outcomePanel.showGuess(
         	            parts[1],
         	            currentNickname,
         	            seconds
         	        );

         	        gamePanel.showStageContent(outcomePanel);
         	        gamePanel.startPhase("라이어 정답 입력", seconds);

         	    } catch (NumberFormatException e) {
         	        System.out.println(
         	            "잘못된 정답 기회 정보: " + message
         	        );
         	    }

         	    break;
         	}

         	// 라운드 결과
         	// /ROUND_RESULT|승리팀|라이어|제시어|점수변경
         	case Protocol.ROUND_RESULT: {

         	    String[] parts = Protocol.split(message, 5);

         	    if (parts.length != 5) {
         	        break;
         	    }

         	    outcomePanel.showRoundResult(
         	        parts[1],
         	        parts[2],
         	        parts[3],
         	        parts[4]
         	    );

         	    gamePanel.showStageContent(outcomePanel);
         	    gamePanel.startPhase("라운드 결과", 3);

         	    break;
         	}
         	

         	// 게임 종료 및 최종 순위
         	// /GAME_OVER|닉네임:점수,닉네임:점수,...
         	case Protocol.GAME_OVER:

         		// 이전 게임 단계 종료
         		freeChatStage = false;
         		freeChatPanel.finishChat();
         		votePanel.finishVote();

         		// 최종 누적 점수 갱신
         		gamePanel.updateScores(detail);

         		// 최종 순위 화면 표시
         		finalRankingPanel.showRankings(detail);

         		gamePanel.showStageContent(finalRankingPanel);
         		gamePanel.startPhase("게임 종료", 0);

         		showGame();
         		break;

            // 서버 오류
            case Protocol.ERROR:
                if ("GAME".equals(currentScreen)) {
                    gamePanel.appendRoundLog("[오류] " + detail);
                }
                if (pendingAction.isEmpty()) {
                    // 로그인 이후에는 연결 유지
                    JOptionPane.showMessageDialog(
                        this,
                        "서버 오류: " + detail
                    );

                } else {
                    // 로그인 및 회원가입 중에는 연결 종료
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

    // 서버 연결 종료
    private void handleDisconnect(String reason) {
        finalRankingPanel.stopAutoReturn();
        resetGameForRoom();
        waitingRoomPanel.resetRoom();
        loginPanel.setBusy(false);
        registerPanel.setBusy(false);

        String previousAction = pendingAction;
        pendingAction = "";
        lobbyPanel.clearRooms();

        if (Protocol.REGISTER.equals(previousAction)) {
            showRegister();
        } else {
            showLogin();
        }

        JOptionPane.showMessageDialog(this, reason);
    }

    // 방 생성 및 입장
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
            JOptionPane.showMessageDialog(
                this,
                "방 생성 요청 실패: " + e.getMessage()
            );
            return false;
        }
    }
    

    // 최종 순위 화면의 수동 복귀 또는 15초 자동 복귀
    private void returnToWaitingRoom() {
        if (!"GAME".equals(currentScreen)) {
            return;
        }

        // 서버가 /BACK_TO_ROOM을 처리해야 전원 복귀 판정에 반영된다.
        // 이 ZIP의 서버는 아직 해당 명령이 없으므로 서버 팀 코드 반영 후 테스트.
        sendRoomCommand(Protocol.BACK_TO_ROOM);
        autoReturnToWaitingRoom();
    }

    // 서버는 GAME_OVER로부터 15초가 지나면 자동 복귀 처리한다.
    // 타임아웃에는 /BACK_TO_ROOM을 중복으로 보내지 않는다.
    private void autoReturnToWaitingRoom() {
        if (!"GAME".equals(currentScreen)) {
            return;
        }
        resetGameForRoom();
        // 방 번호·방장·참가자·대기실 채팅은 유지한다.
        waitingRoomPanel.clearCountdown();
        showWaitingRoom();
    }

    // 게임 종료·퇴장·연결 종료 시 공통 초기화
    private void resetGameForRoom() {
        freeChatStage = false;
        freeChatPanel.reset();
        votePanel.reset();
        speechPanel.reset();
        outcomePanel.reset();
        finalRankingPanel.reset();
        lastVoteCounts = "";
        speechStageShown = false;
        gamePanel.resetGame();
    }


    public void joinRoom(String roomId, String password) {
        try {
            connection.send(
                Protocol.make(
                    Protocol.ROOM_JOIN,
                    roomId,
                    password
                )
            );

        } catch (IOException e) {
            JOptionPane.showMessageDialog(
                this,
                "방 입장 요청 실패: " + e.getMessage()
            );
        }
    }

    // 방 및 게임 명령 전송
    private void sendRoomCommand(String message) {
        try {
            connection.send(message);

        } catch (IOException e) {
            JOptionPane.showMessageDialog(
                this,
                "서버 요청 실패: " + e.getMessage()
            );
        }
    }

    // 카드 선택 요청
    private void sendCardPick(int cardNumber) {
        sendRoomCommand(
            Protocol.make(
                Protocol.CARD_PICK,
                String.valueOf(cardNumber)
            )
        );
    }

    // 발언 내용 전송
    private void sendSpeech(String message) {
        sendRoomCommand(
            Protocol.make(
                Protocol.SPEAK,
                message
            )
        );
    }
    // 익명 투표 전송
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
            Protocol.make(Protocol.CHAT, message)
        );
    }

    // 방 나가기
    private void leaveRoom() {
        sendRoomCommand(Protocol.ROOM_LEAVE);
    }

    // 게임 시작
    private void startGame() {
        sendRoomCommand(Protocol.GAME_START);
    }

    // 방 목록 요청
    public void requestRoomList() {
        try {
            connection.send(Protocol.ROOM_LIST);

        } catch (IOException e) {
            JOptionPane.showMessageDialog(
                this,
                "방 목록 요청 실패: " + e.getMessage()
            );
        }
    }

    // 로그아웃
    public void logout() {
        connection.close();
        pendingAction = "";
        lobbyPanel.clearRooms();
        loginPanel.setBusy(false);
        showLogin();
    }

    // 프로그램 실행
    public static void main(String[] args) {
        SwingUtilities.invokeLater(MainFrame::new);
    }
}
