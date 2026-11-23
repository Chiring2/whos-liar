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
 * 게임 한 판의 진행 흐름 (3주차, 조현규)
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
 * 판정(제시어·라이어 고르기, 투표 집계, 정답 비교, 점수 계산)은 예린 GameRules가 맡고, 여기서는 불러서 쓴다.
 * 방 상태 변경(대기 중 ↔ 게임 중)은 예린 Room.startGame()/endGame()이 맡는다.
 */
public class Game implements Runnable {

    // ===== 단계별 제한 시간(초): 테스트하기 편하게 모두 5초. 최종 때 숫자만 바꾸면 된다 =====
    public static final int CARD_SECONDS = 5;       // 카드 선택
    public static final int TURN_SECONDS = 5;       // 한 사람의 발언
    public static final int FREE_CHAT_SECONDS = 5;  // 자유 채팅
    public static final int VOTE_SECONDS = 5;       // 투표
    public static final int GUESS_SECONDS = 5;      // 라이어 정답 입력
    public static final int REVEAL_SECONDS = 3;     // 정체 공개 화면을 보여 주는 시간
    public static final int RESULT_SECONDS = 3;     // 라운드 결과 화면을 보여 주는 시간

    public static final int MIN_PLAYERS = 3;        // 이보다 적어지면 게임 종료 (퇴장 규칙)

    // 방 → 진행 중인 게임. ClientHandler가 자기 방의 게임을 찾을 때 쓴다 (Countdown과 같은 방식)
    private static final ConcurrentHashMap<Room, Game> games = new ConcurrentHashMap<>();

    private final Room room;
    private final GameRules rules = new GameRules();   // [예린 GameRules]
    private final int totalRounds;

    // ----- 게임 전체 -----
    private final List<Player> players;                       // 참가자 (입장 순서). 나간 사람은 빠진다
    private final Map<Player, Integer> scores = new HashMap<>(); // 누적 점수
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

    private Game(Room room, List<Player> players, int totalRounds) {
        this.room = room;
        this.players = new ArrayList<>(players);
        this.totalRounds = totalRounds;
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
        if (now.size() < MIN_PLAYERS) {
            ClientHandler.broadcastSystem(room, MIN_PLAYERS + "명 이상이어야 게임을 시작할 수 있습니다.");
            return false;
        }
        // [예린 Room] startGame(): 방 상태를 게임 중(PLAY)으로. 이미 게임 중이면 false (시작 중복 방지)
        if (!room.startGame()) {
            return false;
        }
        // [가정] 예린 Room.getRounds(): 방 만들 때 정한 총 라운드 수
        Game game = new Game(room, now, room.getRounds());
        games.put(room, game);

        Thread th = new Thread(game, "Game-" + room.getId());
        th.setDaemon(true);
        th.start();
        Server.log(room.getId() + "번 방 게임 시작 (" + now.size() + "명, " + game.totalRounds + "라운드)");
        return true;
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
            finishGame();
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
            // [예린 GameRules] pickWord(): {카테고리, 제시어}
            String[] w = rules.pickWord();
            category = w[0];
            word = w[1];
            // [예린 GameRules] assignLiar(카드 수): 라이어 카드 번호 (1 ~ 카드 수)
            liarCard = rules.assignLiar(players.size());
            room.broadcast(Protocol.make(Protocol.ROUND, String.valueOf(round), String.valueOf(totalRounds), scoreString(false)));
        }

        // ----- 2. 카드 선택 (카드 수 = 이때의 인원. 도중에 누가 나가도 카드 번호는 그대로) -----
        synchronized (this) {
            phase = GamePhase.CARD;
            cardCount = players.size();
            room.broadcast(Protocol.make(Protocol.CARD_START, String.valueOf(cardCount), String.valueOf(CARD_SECONDS)));
        }
        waitUntil(() -> pickedCard.size() >= players.size(), CARD_SECONDS);
        if (isEnded()) {
            return;
        }
        synchronized (this) {
            autoAssignCards();
            if (liar == null) {
                // 라이어 카드를 고를 사람이 나가서 남은 경우 → 라이어가 나간 것과 같이 처리
                liarLeft = true;
            }
        }
        if (checkLiarLeft()) {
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
                room.broadcast(Protocol.make(Protocol.TURN, speaker.getNickname(), String.valueOf(TURN_SECONDS)));
            }
            waitUntil(() -> spoken || !players.contains(speaker), TURN_SECONDS);
            if (isEnded() || checkLiarLeft()) {
                return;
            }
            synchronized (this) {
                if (!spoken && players.contains(speaker)) {
                    room.broadcast(Protocol.make(Protocol.SPEECH, speaker.getNickname(), "시간 초과"));
                }
                turnPlayer = null;
            }
        }

        // ----- 4. 자유 채팅 (이 단계에서만 /CHAT 허용) -----
        synchronized (this) {
            phase = GamePhase.FREE_CHAT;
            room.broadcast(Protocol.make(Protocol.FREE_CHAT, String.valueOf(FREE_CHAT_SECONDS)));
        }
        waitUntil(() -> false, FREE_CHAT_SECONDS);   // 정해진 시간 동안 그대로 둔다
        if (isEnded() || checkLiarLeft()) {
            return;
        }

        // ----- 5. 투표 -----
        synchronized (this) {
            phase = GamePhase.VOTE;
            room.broadcast(Protocol.make(Protocol.VOTE_START, String.valueOf(VOTE_SECONDS), "ANON"));
            sendVoteStatus();
        }
        waitUntil(() -> votes.size() >= players.size(), VOTE_SECONDS);
        if (isEnded() || checkLiarLeft()) {
            return;
        }

        // ----- 6. 투표 결과(사람별 득표수)와 정체 공개 -----
        Player accused;
        synchronized (this) {
            phase = GamePhase.REVEAL;
            Map<String, Integer> counts = countVotes();
            // 투표가 끝나면 누가 몇 표 받았는지 전원에게 보여 준다 (3주차 회의 규칙). 누가 누구에게 투표했는지는 보내지 않는다
            room.broadcast(Protocol.make(Protocol.VOTE_RESULT, joinCounts(counts)));

            // [예린 GameRules] tallyVotes(투표한 사람 → 지목한 사람): 최다 득표자 닉네임, 동점·무투표면 NONE
            String top = rules.tallyVotes(voteNames());
            accused = findPlayer(top);
            if (accused == null) {
                int max = counts.isEmpty() ? 0 : Collections.max(counts.values());
                room.broadcast(Protocol.make(Protocol.REVEAL, Protocol.NONE, String.valueOf(max), Protocol.NONE));
            } else {
                String identity = (accused == liar) ? Protocol.LIAR : Protocol.CITIZEN;
                room.broadcast(Protocol.make(Protocol.REVEAL, accused.getNickname(),
                        String.valueOf(counts.getOrDefault(accused.getNickname(), 0)), identity));
            }
        }
        waitUntil(() -> false, REVEAL_SECONDS);
        if (isEnded() || checkLiarLeft()) {
            return;
        }

        // ----- 7. 승패 판정: 라이어가 지목되면 정답 기회, 아니면 라이어 승리 -----
        boolean liarWins;
        if (accused != null && accused == liar) {
            synchronized (this) {
                phase = GamePhase.GUESS;
                room.broadcast(Protocol.make(Protocol.GUESS_START, liar.getNickname(), String.valueOf(GUESS_SECONDS)));
            }
            waitUntil(() -> guess != null, GUESS_SECONDS);
            if (isEnded() || checkLiarLeft()) {
                return;
            }
            synchronized (this) {
                // [예린 GameRules] checkGuess(정답, 제시어): 공백·대소문자를 무시하고 비교. 시간 초과(null)는 오답
                liarWins = guess != null && rules.checkGuess(guess, word);
            }
        } else {
            liarWins = true;   // 동점(NONE)이거나 시민이 지목되면 라이어 승리
        }

        // ----- 8. 라운드 결과 -----
        finishRound(liarWins);
        waitUntil(() -> false, RESULT_SECONDS);
    }

    // 라운드 결과 계산과 전송
    private synchronized void finishRound(boolean liarWins) {
        phase = GamePhase.RESULT;
        List<String> names = new ArrayList<>();
        for (Player p : players) {
            names.add(p.getNickname());
        }
        String liarName = (liar == null) ? Protocol.NONE : liar.getNickname();

        // [예린 GameRules] calcScores(참가자, 라이어, 라이어 승리 여부): 닉네임 → 이번 라운드 점수 (시민 승리 시 시민 +1, 라이어 승리 시 라이어 +2)
        Map<String, Integer> delta = rules.calcScores(names, liarName, liarWins);

        List<String> parts = new ArrayList<>();
        for (Player p : players) {
            int d = delta.getOrDefault(p.getNickname(), 0);
            scores.put(p, scores.get(p) + d);
            parts.add(p.getNickname() + Protocol.SCORE_SEP + "+" + d);
        }
        String winner = liarWins ? Protocol.LIAR : Protocol.CITIZEN;
        room.broadcast(Protocol.make(Protocol.ROUND_RESULT, winner, liarName, word,
                String.join(Protocol.LIST_SEP, parts)));
        Server.log(room.getId() + "번 방 " + round + "라운드 결과: " + winner + " 승리 (라이어 " + liarName + ")");
    }

    // 게임 종료: 최종 순위 전송 후 방을 대기 상태로 돌린다. 여러 번 불려도 한 번만 실행
    private void finishGame() {
        synchronized (this) {
            if (phase == GamePhase.OVER) {
                return;
            }
            phase = GamePhase.OVER;
            ended = true;
            notifyAll();
            room.broadcast(Protocol.make(Protocol.GAME_OVER, scoreString(true)));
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
     *   - 남은 인원이 3명 미만이면 게임 종료
     *   - 라이어가 나가면 그 라운드는 시민 승리
     */
    public void onPlayerLeft(Player p) {
        boolean endNow = false;
        synchronized (this) {
            if (ended || !players.remove(p)) {
                return;
            }
            scores.remove(p);
            // 나간 사람의 투표와, 나간 사람을 지목한 투표는 지운다 (지목한 사람은 다시 투표)
            votes.remove(p);
            votes.values().removeIf(target -> target == p);

            if (players.size() < MIN_PLAYERS) {
                ClientHandler.broadcastSystem(room, "남은 인원이 " + MIN_PLAYERS + "명 미만이라 게임을 종료합니다.");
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
        long deadline = System.currentTimeMillis() + seconds * 1000L;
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
        finishRound(false);
        waitUntil(() -> false, RESULT_SECONDS);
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
    }

    // 카드 배정: 현황은 방 전체에(역할 없이), 역할·단어는 본인에게만
    private void giveCard(Player p, int card) {
        cardOwner.put(card, p);
        pickedCard.put(p, card);
        room.broadcast(Protocol.make(Protocol.CARD_TAKEN, String.valueOf(card), p.getNickname()));
        if (card == liarCard) {
            liar = p;
            p.send(Protocol.make(Protocol.ROLE, Protocol.LIAR, category));   // 라이어: 카테고리만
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

    // 사람별 득표수 (0표인 사람 포함, 표 많은 순 → 같으면 입장 순)
    private Map<String, Integer> countVotes() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Player p : players) {
            counts.put(p.getNickname(), 0);
        }
        for (Player target : votes.values()) {
            counts.merge(target.getNickname(), 1, Integer::sum);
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
