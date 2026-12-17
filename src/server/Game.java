package server;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

import common.Protocol;

/*
 * 게임 한 판의 진행 흐름 (3주차, 조현규 / 4주차 바보·스파이 모드 추가)
 *
 * 방 하나에 Game 하나. 카운트다운이 끝나면 Game.start(room)으로 만들고, 게임 진행은 별도 스레드(run)가 맡는다.
 *   라운드 반복: /ROUND → 카드 선택 → 차례대로 발언 → 자유 채팅 → 투표 → 정체 공개 → (라이어 지목 시) 정답 기회 → 결과
 *   마지막 라운드가 끝나면 /GAME_OVER 후 방을 대기 상태로 돌린다.
 *
 * 스레드 구조
 *   - 게임 스레드: 단계를 순서대로 진행하고, 각 단계에서 "모두 끝났거나 시간이 다 될 때까지" 기다린다 (wait).
 *   - 클라이언트 스레드(ClientHandler): /CARD_PICK, /SPEAK, /VOTE, /GUESS를 받으면 onXxx()를 불러 값을 기록하고 깨운다 (notifyAll).
 *   두 쪽이 같은 값을 읽고 쓰므로 게임 상태는 모두 이 객체의 잠금(synchronized) 안에서만 다룬다.
 *
 * 판정(제시어·라이어·스파이 고르기, 투표 집계, 정답 비교, 점수 계산)은 예린 GameRules가 맡고, 여기서는 불러서 쓴다.
 * (4주차: 임시로 쓰던 ModeRules를 GameRules로 합치고 삭제, 최예린)
 *
 * 게임 모드 (4주차, 방을 만들 때 정한 Room.getMode())
 *   NORMAL: 3주차 그대로. 동점·무투표면 라이어 승리
 *   FOOL  : 라이어도 /ROLE|CITIZEN|다른단어 를 받아 자기가 라이어인 걸 모른다. 결과에 받은 단어를 공개
 *   SPY   : 4명 이상. 스파이(/ROLE|SPY|제시어) 1명 추가. 동점이면 자유 채팅 → 동점자 재투표 → 또 동점이면 무효
 * 방 상태 변경(대기 중 ↔ 게임 중)은 예린 Room.startGame()/endGame()이 맡는다.
 */
public class Game implements Runnable {

    // ===== 단계별 제한 시간(초) (4주차 회의). 발언 시간은 방을 만들 때 고른 턴 제한시간(10~60초)을 쓴다 =====
    public static final int CARD_SECONDS = 10;      // 카드 선택
    public static final int FREE_CHAT_SECONDS = 30; // 자유 채팅 (스파이 모드 동점 뒤 추가 자유 채팅도 같은 시간)
    public static final int VOTE_SECONDS = 10;      // 투표 (재투표 포함)
    public static final int GUESS_SECONDS = 20;     // 라이어 정답 입력
    public static final int REVEAL_SECONDS = 6;     // 정체 공개 화면을 보여 주는 시간
    // 득표수(/VOTE_RESULT)를 보낸 뒤 정체 공개까지 기다리는 시간. 바로 보내면 표가 한 장씩 올라가는 개표 연출이 중간에 잘렸다 (12/17)
    public static final int TALLY_SECONDS = 5;
    public static final int RESULT_SECONDS = 6;     // 라운드 결과 화면을 보여 주는 시간

    // 테스트 모드: 자동 테스트(GameFlowTest, ModeFlowTest)가 게임 한 판을 빨리 돌리려고 켠다.
    // 실제 시간(자유 채팅 30초 등)으로는 테스트 한 번에 10분 넘게 걸리기 때문. 서버를 그냥 켜면 꺼져 있다
    public static final int TEST_SECONDS = 5;       // 테스트 모드의 카드·발언·자유 채팅·투표·정답 시간
    public static final int TEST_SHOW_SECONDS = 3;  // 테스트 모드의 정체 공개·결과 시간

    // 화면 연출을 볼 시간 (6주차 애니메이션, 현규). 연출 도중 다음 단계가 넘어오지 않게 서버가 기다린다
    public static final int ROUND_INTRO_MILLIS = 2000;   // "ROUND 1" 제목·점수판 → 카드 선택
    public static final int ROLE_REVEAL_MILLIS = 2000;   // 마지막 사람이 역할 카드를 본 뒤 → 첫 차례
    public static final int SPEECH_SHOW_MILLIS = 2000;   // 설명을 큰 글씨로 보여 준 뒤 → 다음 차례 (시간 초과면 바로)
    public static final int TEST_SHOW_MILLIS = 300;      // 테스트 모드에서는 짧게
    private static volatile boolean testMode = false;

    public static void setTestMode(boolean on) {
        testMode = on;
    }

    public static final int MIN_PLAYERS = 3;        // 이보다 적어지면 게임 종료 (퇴장 규칙)
    public static final int SPY_MIN_PLAYERS = 4;    // 스파이 모드는 4명 이상 (4주차 회의)

    // 방 → 진행 중인 게임. ClientHandler가 자기 방의 게임을 찾을 때 쓴다 (Countdown과 같은 방식)
    private static final ConcurrentHashMap<Room, Game> games = new ConcurrentHashMap<>();

    private final Room room;
    private final GameRules rules = new GameRules();   // [예린 GameRules]
    private final int totalRounds;
    private final String mode;                         // NORMAL / FOOL / SPY
    private final int minPlayers;                      // 이 모드의 최소 인원

    // 이 게임의 단계별 시간. 게임을 시작할 때 정해서 끝날 때까지 바뀌지 않는다
    private final int cardSeconds, turnSeconds, freeChatSeconds, voteSeconds, guessSeconds, revealSeconds, resultSeconds, tallySeconds;
    private final int roundIntroMillis, roleRevealMillis, speechShowMillis;

    // ----- 게임 전체 -----
    private final List<Player> players;                       // 참가자 (입장 순서). 나간 사람은 빠진다
    private final Map<Player, Integer> scores = new HashMap<>(); // 누적 점수
    private final Map<Player, Integer> liarWinRounds = new HashMap<>(); // 라이어로 이긴 라운드 수 (전적 저장용, 4주차 최예린)
    private GamePhase phase = GamePhase.ROUND_START;
    private boolean ended = false;                             // 게임이 끝났거나 중단됨
    private int round = 0;

    // ----- 라운드마다 초기화 -----
    private String category;                                    // 제시어의 카테고리 (라이어에게 보냄)
    private String word;                                        // 제시어 (시민에게 보냄)
    private int cardCount;                                      // 이번 라운드 카드 수
    private int liarCard;                                       // 라이어 카드 번호 (1부터)
    private Player liar;                                        // 라이어 카드를 고른 사람
    private boolean liarLeft;                                   // 이번 라운드에 라이어가 나갔는지
    private final Map<Integer, Player> cardOwner = new HashMap<>();   // 카드 번호 → 고른 사람
    private final Map<Player, Integer> pickedCard = new HashMap<>();  // 사람 → 고른 카드
    private Player turnPlayer;                                  // 지금 발언 차례
    private boolean spoken;                                     // 지금 차례인 사람이 발언했는지
    private final Map<Player, Player> votes = new LinkedHashMap<>();  // 투표한 사람 → 지목한 사람
    private String guess;                                       // 라이어가 쓴 정답 (안 썼으면 null)
    private String liarWord;                                    // 바보 모드: 라이어가 받은 다른 단어
    private int spyCard;                                        // 스파이 카드 번호 (스파이 모드가 아니면 0)
    private Player spy;                                         // 스파이 카드를 고른 사람
    private String spyName;                                     // 결과 공개용. 스파이가 나가도 남겨 둔다
    private List<Player> candidates;                            // 재투표 후보 (null이면 전원이 후보)
    private int lastMaxVotes;                                   // 마지막 투표의 최다 득표수 (/REVEAL에 씀)

    private Game(Room room, List<Player> players, int totalRounds, String mode) {
        this.room = room;
        this.players = new ArrayList<>(players);
        this.totalRounds = totalRounds;
        this.mode = mode;
        this.minPlayers = minPlayers(mode);
        this.cardSeconds = testMode ? TEST_SECONDS : CARD_SECONDS;
        this.turnSeconds = testMode ? TEST_SECONDS : room.getTurnLimit();   // [예린 Room] 방을 만들 때 고른 턴 제한시간
        this.freeChatSeconds = testMode ? TEST_SECONDS : FREE_CHAT_SECONDS;
        this.voteSeconds = testMode ? TEST_SECONDS : VOTE_SECONDS;
        this.guessSeconds = testMode ? TEST_SECONDS : GUESS_SECONDS;
        this.revealSeconds = testMode ? TEST_SHOW_SECONDS : REVEAL_SECONDS;
        this.resultSeconds = testMode ? TEST_SHOW_SECONDS : RESULT_SECONDS;
        this.tallySeconds = testMode ? 1 : TALLY_SECONDS;
        this.roundIntroMillis = testMode ? TEST_SHOW_MILLIS : ROUND_INTRO_MILLIS;
        this.roleRevealMillis = testMode ? TEST_SHOW_MILLIS : ROLE_REVEAL_MILLIS;
        this.speechShowMillis = testMode ? TEST_SHOW_MILLIS : SPEECH_SHOW_MILLIS;
        for (Player p : this.players) {
            scores.put(p, 0);
        }
    }

    // ===================== 시작 · 찾기 =====================

    /*
     * 카운트다운이 끝나면 부른다. 방을 게임 중으로 바꾸고 게임 스레드를 시작한다.
     * @return 시작했으면 true (이미 게임 중이거나 인원이 부족하면 false)
     */
    public static boolean start(Room room) {
        // [가정] 예린 Room.getPlayers(): 참가자 목록의 복사본 (입장 순서)
        List<Player> now = room.getPlayers();
        int min = minPlayers(room.getMode());
        if (now.size() < min) {
            ClientHandler.broadcastSystem(room, min + "명 이상이어야 게임을 시작할 수 있습니다.");
            return false;
        }
        // [예린 Room] startGame(): 방 상태를 게임 중(PLAY)으로. 이미 게임 중이면 false (시작 중복 방지)
        if (!room.startGame()) {
            return false;
        }
        // [가정] 예린 Room.getRounds(): 방 만들 때 정한 총 라운드 수
        Game game = new Game(room, now, room.getRounds(), room.getMode());
        games.put(room, game);

        Thread th = new Thread(game, "Game-" + room.getId());
        th.setDaemon(true);
        th.start();
        Server.log(room.getId() + "번 방 게임 시작 (" + game.mode + ", " + now.size() + "명, " + game.totalRounds + "라운드)");
        return true;
    }

    // 모드별 최소 인원. 게임 시작 검사(ClientHandler)와 퇴장 규칙에서 같이 쓴다
    public static int minPlayers(String mode) {
        return Protocol.MODE_SPY.equals(mode) ? SPY_MIN_PLAYERS : MIN_PLAYERS;
    }

    // 이 방에서 진행 중인 게임. 없으면 null
    public static Game of(Room room) {
        return room == null ? null : games.get(room);
    }

    public synchronized GamePhase getPhase() {
        return phase;
    }

    // ===================== 게임 스레드 =====================

    @Override
    public void run() {
        try {
            for (int r = 1; r <= totalRounds; r++) {
                if (isEnded()) {
                    return;
                }
                playRound(r);
            }
            finishGame(true);
        } catch (InterruptedException e) {
            // 서버 종료 등으로 스레드가 중단된 경우
        } catch (RuntimeException e) {
            // 게임 진행 중 예상 못한 오류가 나도 방이 "게임 중"으로 묶여 있지 않게 정리한다
            Server.log(room.getId() + "번 방 게임 오류: " + e);
            ClientHandler.broadcastSystem(room, "오류로 게임이 중단되었습니다.");
            finishGame();
        }
    }

    // 라운드 하나 진행
    private void playRound(int r) throws InterruptedException {
        // ----- 1. 라운드 시작 -----
        synchronized (this) {
            round = r;
            resetRound();
            phase = GamePhase.ROUND_START;
            if (isFool()) {
                // 바보 모드: 라이어는 같은 카테고리의 다른 단어를 시민인 것처럼 받는다
                // [예린 GameRules] pickWordPair(): {카테고리, 시민 단어, 라이어 단어}
                String[] w = rules.pickWordPair();
                category = w[0];
                word = w[1];
                liarWord = w[2];
            } else {
                // [예린 GameRules] pickWord(): {카테고리, 제시어}
                String[] w = rules.pickWord();
                category = w[0];
                word = w[1];
            }
            room.broadcast(Protocol.make(Protocol.ROUND, String.valueOf(round), String.valueOf(totalRounds), scoreString(false)));
        }
        // 라운드 시작 연출("ROUND 1" + 점수판)을 볼 시간 (6주차)
        waitMillis(() -> false, roundIntroMillis);
        if (isEnded()) {
            return;
        }

        // ----- 2. 카드 선택 (카드 수 = 이때의 인원. 도중에 누가 나가도 카드 번호는 그대로) -----
        synchronized (this) {
            phase = GamePhase.CARD;
            cardCount = players.size();
            // 라이어·스파이 카드는 카드 수가 정해진 뒤에 고른다 (라운드 시작과 카드 선택 사이에 누가 나가도 없는 카드가 뽑히지 않게)
            // [예린 GameRules] assignLiar(카드 수): 라이어 카드 번호 (1 ~ 카드 수)
            liarCard = rules.assignLiar(cardCount);
            // [예린 GameRules] assignSpy(카드 수, 라이어 카드): 라이어와 겹치지 않는 스파이 카드 번호
            spyCard = isSpyMode() ? rules.assignSpy(cardCount, liarCard) : 0;
            room.broadcast(Protocol.make(Protocol.CARD_START, String.valueOf(cardCount), String.valueOf(cardSeconds)));
        }
        waitUntil(() -> pickedCard.size() >= players.size(), cardSeconds);
        if (isEnded()) {
            return;
        }
        synchronized (this) {
            autoAssignCards();
            if (liar == null) {
                // 라이어 카드를 고를 사람이 나가서 남은 경우 → 라이어가 나간 것과 같이 처리
                liarLeft = true;
            }
            // 스파이 카드가 남은 경우(고를 사람이 나감)는 이번 라운드를 스파이 없이 진행한다
        }
        if (checkLiarLeft()) {
            return;
        }
        // 마지막으로 카드를 고른 사람도 역할 공개 연출을 볼 수 있게 잠깐 기다린다 (6주차)
        waitMillis(() -> false, roleRevealMillis);
        if (isEnded() || checkLiarLeft()) {
            return;
        }

        // ----- 3. 차례대로 발언 (카드 번호 순서) -----
        for (Player speaker : speakingOrder()) {
            synchronized (this) {
                if (!players.contains(speaker)) {
                    continue;   // 차례가 오기 전에 나감
                }
                phase = GamePhase.TURN;
                turnPlayer = speaker;
                spoken = false;
                room.broadcast(Protocol.make(Protocol.TURN, speaker.getNickname(), String.valueOf(turnSeconds)));
            }
            waitUntil(() -> spoken || !players.contains(speaker), turnSeconds);
            if (isEnded() || checkLiarLeft()) {
                return;
            }
            boolean said;
            synchronized (this) {
                said = spoken;
                if (!spoken && players.contains(speaker)) {
                    room.broadcast(Protocol.make(Protocol.SPEECH, speaker.getNickname(), "시간 초과"));
                }
                turnPlayer = null;
            }
            // 설명을 했으면 모두가 큰 글씨로 읽을 시간을 준 뒤 다음 차례. 시간 초과면 보여 줄 말이 없으니 바로 (6주차)
            if (said) {
                waitMillis(() -> false, speechShowMillis);
                if (isEnded() || checkLiarLeft()) {
                    return;
                }
            }
        }

        // ----- 4. 자유 채팅 -----
        runFreeChat();
        if (isEnded() || checkLiarLeft()) {
            return;
        }

        // ----- 5. 투표 (전원이 후보) -----
        runVote(null);
        if (isEnded() || checkLiarLeft()) {
            return;
        }
        List<String> top = closeVote();

        // ----- 5-1. 스파이 모드 동점: 자유 채팅 한 번 더 → 동점자만 재투표 → 또 동점이면 무효 (4주차 회의) -----
        if (isSpyMode() && top.size() != 1) {
            ClientHandler.broadcastSystem(room, "동점이라 자유 채팅 후 동점자끼리 다시 투표합니다.");
            waitUntil(() -> false, revealSeconds);   // 득표수를 볼 시간
            if (isEnded() || checkLiarLeft()) {
                return;
            }
            runFreeChat();
            if (isEnded() || checkLiarLeft()) {
                return;
            }
            List<Player> tied = new ArrayList<>();
            synchronized (this) {
                for (String name : top) {
                    Player p = findPlayer(name);
                    if (p != null) {
                        tied.add(p);   // 자유 채팅 중에 나간 동점자는 후보에서 뺀다
                    }
                }
            }
            if (tied.size() >= 2) {
                runVote(tied);
                if (isEnded() || checkLiarLeft()) {
                    return;
                }
                top = closeVote();
            } else {
                top = new ArrayList<>();   // 남은 동점자가 1명이면 그 사람이 지목, 0명이면 무효
                for (Player p : tied) {
                    top.add(p.getNickname());
                }
            }
            if (top.size() != 1) {
                ClientHandler.broadcastSystem(room, "재투표도 동점이라 이번 라운드는 무효입니다.");
                finishRound(Protocol.VOID, false);
                waitUntil(() -> false, resultSeconds);
                return;
            }
        }

        // ----- 6. 정체 공개 (개표 연출이 끝날 때까지 기다렸다가) -----
        waitUntil(() -> false, tallySeconds);
        if (isEnded() || checkLiarLeft()) {
            return;
        }
        Player accused;
        synchronized (this) {
            phase = GamePhase.REVEAL;
            accused = (top.size() == 1) ? findPlayer(top.get(0)) : null;
            if (accused == null) {
                // 일반·바보 모드의 동점·무투표 (스파이 모드는 위에서 처리해서 여기 오지 않는다)
                room.broadcast(Protocol.make(Protocol.REVEAL, Protocol.NONE, String.valueOf(lastMaxVotes), Protocol.NONE));
                ClientHandler.broadcastSystem(room, "동점이라 라이어를 찾지 못했습니다 (라이어 승리)");
            } else {
                String identity = (accused == liar) ? Protocol.LIAR : (accused == spy) ? Protocol.SPY : Protocol.CITIZEN;
                room.broadcast(Protocol.make(Protocol.REVEAL, accused.getNickname(), String.valueOf(lastMaxVotes), identity));
            }
        }
        waitUntil(() -> false, revealSeconds);
        if (isEnded() || checkLiarLeft()) {
            return;
        }

        // ----- 7. 승패 판정 -----
        // 라이어가 지목되면 정답 기회. 스파이가 지목되면 (스파이 공개 다음) 라이어 공개 → 정답 기회. 그 밖에는 라이어 승리
        String result;
        boolean liarGuessed = false;
        if (accused != null && (accused == liar || accused == spy)) {
            synchronized (this) {
                phase = GamePhase.GUESS;
                // GUESS_START에 라이어 닉네임이 들어 있어서 스파이가 지목된 경우 이 메시지가 라이어 공개 역할도 한다
                room.broadcast(Protocol.make(Protocol.GUESS_START, liar.getNickname(), String.valueOf(guessSeconds)));
            }
            waitUntil(() -> guess != null, guessSeconds);
            if (isEnded() || checkLiarLeft()) {
                return;
            }
            synchronized (this) {
                // [예린 GameRules] checkGuess(정답, 제시어): 공백·대소문자를 무시하고 비교. 시간 초과(null)는 오답
                // 바보 모드도 시민 단어(word)가 정답이다
                liarGuessed = guess != null && rules.checkGuess(guess, word);
            }
            if (accused == spy) {
                result = Protocol.SPY;   // 스파이 적발: 라이어 정답 여부는 점수에만 반영
            } else {
                result = liarGuessed ? Protocol.LIAR : Protocol.CITIZEN;
            }
        } else {
            result = Protocol.LIAR;   // 동점(일반·바보)이거나 시민이 지목되면 라이어 승리
        }

        // ----- 8. 라운드 결과 -----
        finishRound(result, liarGuessed);
        waitUntil(() -> false, resultSeconds);
    }

    // 자유 채팅 (이 단계에서만 /CHAT 허용). 정해진 시간 동안 그대로 둔다
    private void runFreeChat() throws InterruptedException {
        synchronized (this) {
            phase = GamePhase.FREE_CHAT;
            room.broadcast(Protocol.make(Protocol.FREE_CHAT, String.valueOf(freeChatSeconds)));
        }
        waitUntil(() -> false, freeChatSeconds);
    }

    /*
     * 투표 받기. candidates가 null이면 전원이 후보, 아니면 재투표(그 사람들만 후보).
     * 투표는 재투표 때도 남아 있는 사람 전원이 한다.
     */
    private void runVote(List<Player> candidateList) throws InterruptedException {
        synchronized (this) {
            phase = GamePhase.VOTE;
            votes.clear();
            candidates = candidateList;
            if (candidates == null) {
                room.broadcast(Protocol.make(Protocol.VOTE_START, String.valueOf(voteSeconds), "ANON"));
            } else {
                List<String> names = new ArrayList<>();
                for (Player p : candidates) {
                    names.add(p.getNickname());
                }
                room.broadcast(Protocol.make(Protocol.VOTE_START, String.valueOf(voteSeconds), "ANON",
                        String.join(Protocol.LIST_SEP, names)));
            }
            sendVoteStatus();
        }
        waitUntil(() -> votes.size() >= players.size(), voteSeconds);
    }

    /*
     * 투표를 마감하고 사람별 득표수(/VOTE_RESULT)를 보낸 뒤 최다 득표자 목록을 돌려준다.
     * 한 명이면 지목, 비어 있거나 두 명 이상이면 동점.
     *   일반·바보: 예린 tallyVotes() 그대로 (동점·무투표 → NONE → 빈 목록)
     *   스파이: 동점자를 알아야 재투표를 하므로 동점자 목록 (무투표면 후보 전원)
     */
    private synchronized List<String> closeVote() {
        phase = GamePhase.REVEAL;
        List<String> candidateNames = new ArrayList<>();
        for (Player p : (candidates == null) ? players : candidates) {
            if (players.contains(p)) {
                candidateNames.add(p.getNickname());   // 투표 중에 나간 후보는 뺀다
            }
        }
        Map<String, Integer> counts = countVotes(candidateNames);
        // 투표가 끝나면 누가 몇 표 받았는지 전원에게 보여 준다 (3주차 회의 규칙). 누가 누구에게 투표했는지는 보내지 않는다
        room.broadcast(Protocol.make(Protocol.VOTE_RESULT, joinCounts(counts)));
        lastMaxVotes = counts.isEmpty() ? 0 : Collections.max(counts.values());

        List<String> top = new ArrayList<>();
        if (isSpyMode()) {
            // [예린 GameRules] tallyVotes(후보, 투표): 최다 득표자 목록 (무투표면 후보 전원)
            top.addAll(rules.tallyVotes(candidateNames, voteNames()));
        } else {
            // [예린 GameRules] tallyVotes(투표한 사람 → 지목한 사람): 최다 득표자 닉네임, 동점·무투표면 NONE
            String t = rules.tallyVotes(voteNames());
            if (!t.equals(Protocol.NONE)) {
                top.add(t);
            }
        }
        return top;
    }

    // 라운드 결과 계산과 전송. result: LIAR / CITIZEN / SPY(스파이 적발) / VOID
    private synchronized void finishRound(String result, boolean liarGuessed) {
        phase = GamePhase.RESULT;
        List<String> names = new ArrayList<>();
        for (Player p : players) {
            names.add(p.getNickname());
        }
        String liarName = (liar == null) ? Protocol.NONE : liar.getNickname();

        Map<String, Integer> delta;
        if (isSpyMode()) {
            // [예린 GameRules] calcScores(참가자, 라이어, 스파이, 결과, 라이어 정답 여부): 스파이 모드 점수 표
            delta = rules.calcScores(names, liarName, spyName, result, liarGuessed);
        } else {
            // [예린 GameRules] calcScores(참가자, 라이어, 라이어 승리 여부): 닉네임 → 이번 라운드 점수 (시민 승리 시 시민 +1, 라이어 승리 시 라이어 +2)
            delta = rules.calcScores(names, liarName, result.equals(Protocol.LIAR));
        }

        if (result.equals(Protocol.LIAR) && liar != null && players.contains(liar)) {
            liarWinRounds.merge(liar, 1, Integer::sum);
        }

        List<String> parts = new ArrayList<>();
        for (Player p : players) {
            int d = delta.getOrDefault(p.getNickname(), 0);
            scores.put(p, scores.get(p) + d);
            parts.add(p.getNickname() + Protocol.SCORE_SEP + "+" + d);
        }
        // 끝 두 칸(4주차): 바보 모드면 라이어가 받은 단어, 스파이 모드면 스파이. 해당 모드가 아니면 빈 값
        String shownLiarWord = (isFool() && liarWord != null) ? liarWord : "";
        String shownSpy = (isSpyMode() && spyName != null) ? spyName : "";
        // 마지막 칸(12/17): 라이어가 적은 답. 틀린 답도 결과 화면에서 제시어와 나란히 보여 주려고 보낸다 (정답 기회가 없었거나 시간 초과면 빈 값)
        String shownGuess = guess == null ? "" : guess;
        room.broadcast(Protocol.make(Protocol.ROUND_RESULT, result, liarName, word,
                String.join(Protocol.LIST_SEP, parts), shownLiarWord, shownSpy, shownGuess));
        // 결과 화면이 새 칸을 아직 안 읽어도 내용을 알 수 있게 채팅 기록에도 남긴다
        if (!shownLiarWord.isEmpty() && liar != null) {
            ClientHandler.broadcastSystem(room, "라이어는 " + liarName + "였고 받은 단어는 " + shownLiarWord + "였습니다.");
        }
        if (!shownSpy.isEmpty()) {
            ClientHandler.broadcastSystem(room, "스파이는 " + shownSpy + "였습니다.");
        }
        Server.log(room.getId() + "번 방 " + round + "라운드 결과: " + result + " (라이어 " + liarName
                + (shownSpy.isEmpty() ? "" : ", 스파이 " + shownSpy) + ")");
    }

    // 게임 종료: 최종 순위 전송 후 방을 대기 상태로 돌린다. 여러 번 불려도 한 번만 실행
    private void finishGame() {
        finishGame(false);
    }

    /*
     * completed: 마지막 라운드까지 다 마쳤는지. 이때만 전적을 저장한다 (4주차, 최예린)
     * 인원 부족·오류로 중간에 끝난 게임은 승패를 가릴 수 없어서 세지 않는다.
     */
    private void finishGame(boolean completed) {
        List<String> finalNames = new ArrayList<>();
        Map<String, Integer> finalScores = new LinkedHashMap<>();
        Map<String, Integer> liarWins = new HashMap<>();
        List<String> winners = null;
        AccountManager accounts = null;
        synchronized (this) {
            if (phase == GamePhase.OVER) {
                return;
            }
            phase = GamePhase.OVER;
            ended = true;
            notifyAll();
            room.broadcast(Protocol.make(Protocol.GAME_OVER, scoreString(true)));
            if (completed && !players.isEmpty()) {
                for (Player p : players) {
                    finalNames.add(p.getNickname());
                    finalScores.put(p.getNickname(), scores.get(p));
                    liarWins.put(p.getNickname(), liarWinRounds.getOrDefault(p, 0));
                }
                // [예린 GameRules] gameWinners(최종 점수): 1등 목록 (공동 1등 포함, 최고 점수 0이면 없음)
                winners = rules.gameWinners(finalScores);
                accounts = players.get(0).getHandler().getServer().getAccountManager();
            }
        }
        // 파일 쓰기는 게임 잠금 밖에서: 저장하는 동안 이 방 클라이언트의 요청이 기다리지 않게
        if (accounts != null) {
            accounts.recordGame(finalNames, winners, liarWins);
        }
        games.remove(room, this);
        // [예린 Room] endGame(): 방 상태를 대기 중(WAIT)으로
        room.endGame();
        Server.log(room.getId() + "번 방 게임 종료");
    }

    // ===================== 클라이언트 요청 (ClientHandler 스레드가 부름) =====================
    // 문제가 없으면 null, 거절하면 /ERROR로 보낼 사유를 돌려준다

    // /CARD_PICK|카드번호
    public synchronized String onCardPick(Player p, String rawCard) {
        if (phase != GamePhase.CARD) {
            return "지금은 카드를 고를 수 없습니다";
        }
        if (!players.contains(p)) {
            return "게임 참가자가 아닙니다";
        }
        if (pickedCard.containsKey(p)) {
            return "이미 카드를 골랐습니다";
        }
        int card;
        try {
            card = Integer.parseInt(rawCard.trim());
        } catch (NumberFormatException e) {
            return "카드 번호가 올바르지 않습니다";
        }
        if (card < 1 || card > cardCount) {
            return "없는 카드 번호입니다";
        }
        if (cardOwner.containsKey(card)) {
            return "이미 선택된 카드입니다";
        }
        giveCard(p, card);
        notifyAll();
        return null;
    }

    // /SPEAK|내용
    public synchronized String onSpeak(Player p, String rawText) {
        if (phase != GamePhase.TURN) {
            return "지금은 발언할 수 없습니다";
        }
        if (p != turnPlayer) {
            return "내 차례가 아닙니다";
        }
        if (spoken) {
            return "이미 발언했습니다";
        }
        String text = Protocol.clean(rawText);
        if (text.isEmpty()) {
            return "발언 내용을 입력하세요";
        }
        spoken = true;
        room.broadcast(Protocol.make(Protocol.SPEECH, p.getNickname(), text));
        notifyAll();
        return null;
    }

    // /VOTE|닉네임 (다시 투표하면 마지막 선택으로 덮어쓴다)
    public synchronized String onVote(Player p, String targetName) {
        if (phase != GamePhase.VOTE) {
            return "지금은 투표할 수 없습니다";
        }
        if (!players.contains(p)) {
            return "게임 참가자가 아닙니다";
        }
        Player target = findPlayer(targetName.trim());
        if (target == null) {
            return "없는 플레이어입니다";
        }
        if (target == p) {
            return "자기 자신에게는 투표할 수 없습니다";
        }
        if (candidates != null && !candidates.contains(target)) {
            return "재투표 후보가 아닙니다";
        }
        votes.put(p, target);
        sendVoteStatus();
        notifyAll();
        return null;
    }

    // /GUESS|정답 (라이어 본인이 한 번만)
    public synchronized String onGuess(Player p, String rawText) {
        if (phase != GamePhase.GUESS) {
            return "지금은 정답을 입력할 수 없습니다";
        }
        if (p != liar) {
            return "라이어만 정답을 입력할 수 있습니다";
        }
        if (guess != null) {
            return "정답은 한 번만 입력할 수 있습니다";
        }
        String text = Protocol.clean(rawText);
        if (text.isEmpty()) {
            return "정답을 입력하세요";
        }
        guess = text;
        notifyAll();
        return null;
    }

    /*
     * 게임 중에 누가 나갔을 때 (나가기 버튼·연결 끊김 모두 ClientHandler.leaveCurrentRoom()에서 부름)
     * 퇴장 규칙 (3주차 회의)
     *   - 남은 인원이 최소 인원(일반·바보 3명, 스파이 4명) 미만이면 게임 종료
     *   - 라이어가 나가면 그 라운드는 시민 승리
     *   - 스파이가 나가도 인원이 충분하면 계속 진행 (4주차 회의). 정체가 드러나지 않게 따로 알리지 않는다
     */
    public void onPlayerLeft(Player p) {
        boolean endNow = false;
        synchronized (this) {
            if (ended || !players.remove(p)) {
                return;
            }
            scores.remove(p);
            liarWinRounds.remove(p);
            // 나간 사람의 투표와, 나간 사람을 지목한 투표는 지운다 (지목한 사람은 다시 투표)
            votes.remove(p);
            votes.values().removeIf(target -> target == p);

            if (players.size() < minPlayers) {
                ClientHandler.broadcastSystem(room, "남은 인원이 " + minPlayers + "명 미만이라 게임을 종료합니다.");
                endNow = true;
            } else if (p == liar && phase != GamePhase.RESULT) {
                liarLeft = true;
            } else if (phase == GamePhase.VOTE) {
                sendVoteStatus();
            }
            notifyAll();   // 기다리던 게임 스레드를 깨워 상황을 다시 보게 한다
        }
        if (endNow) {
            finishGame();
        }
    }

    // ===================== 내부 도구 =====================

    // done이 참이 되거나, 시간이 다 되거나, 게임이 끝나거나, 라이어가 나갈 때까지 기다린다
    private synchronized void waitUntil(BooleanSupplier done, int seconds) throws InterruptedException {
        waitMillis(done, seconds * 1000L);
    }

    // waitUntil의 밀리초 버전 (연출 대기처럼 1초보다 짧거나 초 단위가 아닌 대기용, 6주차)
    private synchronized void waitMillis(BooleanSupplier done, long millis) throws InterruptedException {
        long deadline = System.currentTimeMillis() + millis;
        while (!ended && !liarLeft && !done.getAsBoolean()) {
            long left = deadline - System.currentTimeMillis();
            if (left <= 0) {
                return;
            }
            wait(left);
        }
    }

    private synchronized boolean isEnded() {
        return ended;
    }

    // 라이어가 나갔으면 그 라운드를 시민 승리로 끝낸다
    private boolean checkLiarLeft() throws InterruptedException {
        synchronized (this) {
            if (!liarLeft || ended) {
                return false;
            }
            ClientHandler.broadcastSystem(room, "라이어가 나가서 이번 라운드는 시민 승리입니다.");
            liarLeft = false;   // 처리 끝. 그대로 두면 아래 결과 화면 대기가 바로 끝나 버린다
        }
        finishRound(Protocol.CITIZEN, false);
        waitUntil(() -> false, resultSeconds);
        return true;
    }

    private void resetRound() {
        category = null;
        word = null;
        liar = null;
        liarLeft = false;
        cardOwner.clear();
        pickedCard.clear();
        turnPlayer = null;
        spoken = false;
        votes.clear();
        guess = null;
        liarWord = null;
        spyCard = 0;
        spy = null;
        spyName = null;
        candidates = null;
        lastMaxVotes = 0;
    }

    private boolean isFool() {
        return Protocol.MODE_FOOL.equals(mode);
    }

    private boolean isSpyMode() {
        return Protocol.MODE_SPY.equals(mode);
    }

    // 카드 배정: 현황은 방 전체에(역할 없이), 역할·단어는 본인에게만
    private void giveCard(Player p, int card) {
        cardOwner.put(card, p);
        pickedCard.put(p, card);
        room.broadcast(Protocol.make(Protocol.CARD_TAKEN, String.valueOf(card), p.getNickname()));
        if (card == liarCard) {
            liar = p;
            if (isFool()) {
                p.send(Protocol.make(Protocol.ROLE, Protocol.CITIZEN, liarWord));   // 바보 모드 라이어: 시민처럼 다른 단어
            } else {
                p.send(Protocol.make(Protocol.ROLE, Protocol.LIAR, category));      // 라이어: 카테고리만
            }
        } else if (card == spyCard) {
            spy = p;
            spyName = p.getNickname();
            p.send(Protocol.make(Protocol.ROLE, Protocol.SPY, word));   // 스파이: 제시어 (라이어가 누군지는 모름)
        } else {
            p.send(Protocol.make(Protocol.ROLE, Protocol.CITIZEN, word));    // 시민: 제시어
        }
    }

    // 시간 안에 못 고른 사람에게 남은 카드를 무작위로 배정
    private void autoAssignCards() {
        List<Integer> left = new ArrayList<>();
        for (int c = 1; c <= cardCount; c++) {
            if (!cardOwner.containsKey(c)) {
                left.add(c);
            }
        }
        Collections.shuffle(left);
        int i = 0;
        for (Player p : players) {
            if (!pickedCard.containsKey(p) && i < left.size()) {
                giveCard(p, left.get(i++));
            }
        }
    }

    // 발언 순서: 고른 카드 번호 순
    private synchronized List<Player> speakingOrder() {
        List<Player> order = new ArrayList<>(players);
        order.sort((a, b) -> Integer.compare(pickedCard.getOrDefault(a, 999), pickedCard.getOrDefault(b, 999)));
        return order;
    }

    private void sendVoteStatus() {
        room.broadcast(Protocol.make(Protocol.VOTE_STATUS, String.valueOf(votes.size()), String.valueOf(players.size())));
    }

    // 후보별 득표수 (0표인 후보 포함, 표 많은 순 → 같으면 입장 순)
    private Map<String, Integer> countVotes(List<String> candidateNames) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String name : candidateNames) {
            counts.put(name, 0);
        }
        for (Player target : votes.values()) {
            if (counts.containsKey(target.getNickname())) {
                counts.merge(target.getNickname(), 1, Integer::sum);
            }
        }
        List<Map.Entry<String, Integer>> list = new ArrayList<>(counts.entrySet());
        list.sort((a, b) -> b.getValue() - a.getValue());   // 정렬이 안정적이라 같은 표는 입장 순서 유지
        Map<String, Integer> sorted = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : list) {
            sorted.put(e.getKey(), e.getValue());
        }
        return sorted;
    }

    private String joinCounts(Map<String, Integer> counts) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            parts.add(e.getKey() + Protocol.SCORE_SEP + e.getValue());
        }
        return String.join(Protocol.LIST_SEP, parts);
    }

    // 예린 tallyVotes()에 넘길 형태: 투표한 사람 닉네임 → 지목한 사람 닉네임
    private Map<String, String> voteNames() {
        Map<String, String> m = new LinkedHashMap<>();
        for (Map.Entry<Player, Player> e : votes.entrySet()) {
            m.put(e.getKey().getNickname(), e.getValue().getNickname());
        }
        return m;
    }

    private Player findPlayer(String nickname) {
        if (nickname == null) {
            return null;
        }
        for (Player p : players) {
            if (p.getNickname().equals(nickname)) {
                return p;
            }
        }
        return null;
    }

    // "닉:점수,닉:점수" (sorted면 점수 높은 순, 같으면 입장 순)
    private String scoreString(boolean sorted) {
        List<Player> order = new ArrayList<>(players);
        if (sorted) {
            order.sort((a, b) -> scores.get(b) - scores.get(a));
        }
        List<String> parts = new ArrayList<>();
        for (Player p : order) {
            parts.add(p.getNickname() + Protocol.SCORE_SEP + scores.get(p));
        }
        return String.join(Protocol.LIST_SEP, parts);
    }
}
