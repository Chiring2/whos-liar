package bot;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import common.Protocol;

/*
 * AI 봇의 몸 (6주차, 조현규)
 *
 * 방장이 /BOT_ADD를 보내면 서버(Server.launchBot)가 서버 컴퓨터 안에서 이 객체를 스레드로 띄운다.
 * 봇은 사람과 똑같이 소켓으로 localhost에 접속해서 같은 메시지로 게임을 한다.
 *
 *  - 무슨 말을 하고 누구에게 투표할지는 예린의 두뇌(AIBrain, BrainFactory)가 정한다.
 *  - 여기서는 서버 메시지를 받아 두뇌에 묻고, 사람처럼 1~3초 기다렸다가 답을 보낸다.
 *
 * 스레드 두 개:
 *  1) 읽기 스레드(run): 서버 메시지를 받아 상태만 바꾸고, 할 일을 아래 스레드에 맡긴다 (두뇌가 느려도 메시지를 놓치지 않게)
 *  2) 생각 스레드(think): 기다리기 → 두뇌 호출(LLM이면 최대 약 6초) → 서버로 보내기를 순서대로 한다
 * 단계가 바뀌면 stage 번호가 올라가서, 늦게 끝난 생각(지난 차례의 설명 등)은 보내지 않고 버린다.
 */
public class BotClient implements Runnable {

    private static final String HOST = "localhost";

    private final String name;
    private final String token;
    private final int roomId;
    private final Runnable onFail;      // 접속·입장에 실패했을 때 서버가 이름·사진을 돌려받게
    private final Random random = new Random();

    private Socket socket;
    private PrintWriter out;
    private volatile boolean entered = false;   // 방에 들어갔으면 true
    private volatile boolean closed = false;

    private AIBrain brain;

    // 생각 스레드. 데몬이라 서버가 꺼질 때 같이 끝난다
    private final ScheduledExecutorService think;

    // ----- 게임 상태 (읽기 스레드가 바꾸고 생각 스레드가 읽는다) -----
    private final List<String> players = new CopyOnWriteArrayList<>();   // 방 참가자 (/PLAYERS)
    private final Set<Integer> takenCards = ConcurrentHashMap.newKeySet();
    private volatile int cardCount = 0;
    private volatile boolean cardPicked = false;
    private volatile boolean cardRetried = false;
    private volatile boolean inGame = false;
    private final AtomicInteger stage = new AtomicInteger();   // 단계가 바뀔 때마다 1씩 오른다

    public BotClient(String name, String token, int roomId, Runnable onFail) {
        this.name = name;
        this.token = token;
        this.roomId = roomId;
        this.onFail = onFail;
        this.think = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "bot-" + name + "-think");
            t.setDaemon(true);
            return t;
        });
    }

    @Override
    public void run() {
        try {
            socket = new Socket(HOST, Protocol.PORT);
            socket.setTcpNoDelay(true);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), Protocol.ENCODING));
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), Protocol.ENCODING), true);

            // 두뇌는 접속한 뒤에 만든다 (api_key.txt가 있으면 Gemini, 없으면 대체 두뇌)
            brain = BrainFactory.create(name);

            send(Protocol.make(Protocol.BOT_LOGIN, name, token, String.valueOf(roomId)));

            String line;
            while (!closed && (line = in.readLine()) != null) {
                handle(line);
            }
        } catch (IOException e) {
            if (!closed && !entered) {
                System.out.println("[봇 " + name + "] 접속 실패: " + e.getMessage());
            }
        } catch (RuntimeException e) {
            // 두뇌나 메시지 처리 중 예상 못 한 오류가 나도 서버 쪽은 연결 종료로 정리된다
            System.out.println("[봇 " + name + "] 오류로 종료: " + e);
        } finally {
            if (!entered) {
                onFail.run();
            }
            close();
        }
    }

    // ===================== 서버 메시지 처리 (읽기 스레드) =====================

    private void handle(String line) {
        String cmd = Protocol.command(line);
        String[] v = line.split("\\" + Protocol.SEP, -1);

        switch (cmd) {
            case Protocol.LOGIN_FAIL:
            case Protocol.ROOM_JOIN_FAIL:
                System.out.println("[봇 " + name + "] 입장 실패: " + (v.length > 1 ? v[1] : ""));
                close();
                break;

            case Protocol.ROOM_JOIN_OK:
                entered = true;
                break;

            case Protocol.ROOM_LEFT:
                close();
                break;

            case Protocol.PLAYERS:
                players.clear();
                if (v.length > 1) {
                    for (String n : v[1].split(Protocol.LIST_SEP)) {
                        if (!n.isEmpty()) {
                            players.add(n);
                        }
                    }
                }
                break;

            case Protocol.ROUND:
                inGame = true;
                stage.incrementAndGet();
                break;

            case Protocol.ROLE:
                // /ROLE|역할|제시어(라이어면 카테고리)
                later(0, 0, () -> brain.onRole(arg(v, 1), arg(v, 2)));
                break;

            case Protocol.SPEECH:
            case Protocol.CHAT:
                // /SPEECH|닉|내용, /CHAT|닉|내용. 대기실 잡담은 두뇌에 넘기지 않는다
                if (inGame && v.length > 2) {
                    String who = v[1];
                    String text = line.substring(line.indexOf(Protocol.SEP, line.indexOf(Protocol.SEP) + 1) + 1);
                    later(0, 0, () -> brain.onSpeech(who, text));
                }
                break;

            case Protocol.CARD_START:
                // /CARD_START|카드수|제한시간 → 1~2초 뒤 남은 카드 중 하나
                onCardStart(toInt(arg(v, 1), 0));
                break;

            case Protocol.CARD_TAKEN:
                // /CARD_TAKEN|번호|닉네임
                takenCards.add(toInt(arg(v, 1), -1));
                if (name.equals(arg(v, 2))) {
                    cardPicked = true;
                }
                break;

            case Protocol.ERROR:
                // 카드를 동시에 골라 이미 가져간 카드였으면 한 번만 다시 고른다
                if (inGame && cardCount > 0 && !cardPicked && !cardRetried) {
                    cardRetried = true;
                    int s = stage.get();
                    later(300, 600, () -> pickCard(s));
                }
                break;

            case Protocol.TURN:
                // /TURN|발언자|제한시간 → 내 차례면 생각하는 척 기다렸다 설명 한 마디
                onTurn(arg(v, 1), toInt(arg(v, 2), 10));
                break;

            case Protocol.FREE_CHAT:
                // /FREE_CHAT|제한시간 → 봇마다 다른 때에 한마디 (요청이 한꺼번에 몰리지 않게)
                onFreeChat(toInt(arg(v, 1), 30));
                break;

            case Protocol.VOTE_START:
                // /VOTE_START|제한시간|ANON[|후보1,후보2] (후보가 없으면 나를 뺀 참가자 전원)
                onVoteStart(toInt(arg(v, 1), 10), v.length > 3 ? v[3] : "");
                break;

            case Protocol.GUESS_START:
                // /GUESS_START|라이어|제한시간 → 내가 라이어면 제시어 추측
                onGuessStart(arg(v, 1), toInt(arg(v, 2), 20));
                break;

            case Protocol.GAME_OVER:
                inGame = false;
                cardCount = 0;
                stage.incrementAndGet();
                later(0, 0, () -> brain.reset());
                // 사람처럼 최종 순위를 잠깐 보고 대기실로 돌아간다 (안 보내면 방장이 15초 기다려야 다음 게임을 시작할 수 있다)
                later(1000, 2000, () -> send(Protocol.BACK_TO_ROOM));
                break;

            default:
                break;   // 방 정보, 시스템 메시지, 점수 등은 봇이 쓸 일이 없다
        }
    }

    private void onCardStart(int count) {
        int s = stage.incrementAndGet();
        cardCount = count;
        takenCards.clear();
        cardPicked = false;
        cardRetried = false;
        later(1000, 2000, () -> pickCard(s));
    }

    private void pickCard(int s) {
        if (stage.get() != s || cardPicked || cardCount <= 0) {
            return;
        }
        List<Integer> remaining = new ArrayList<>();
        for (int i = 1; i <= cardCount; i++) {
            if (!takenCards.contains(i)) {
                remaining.add(i);
            }
        }
        if (remaining.isEmpty()) {
            return;
        }
        int pick = brain.pickCard(remaining);
        if (!remaining.contains(pick)) {
            pick = remaining.get(random.nextInt(remaining.size()));
        }
        sendIfStage(s, Protocol.make(Protocol.CARD_PICK, String.valueOf(pick)));
    }

    private void onTurn(String speaker, int seconds) {
        int s = stage.incrementAndGet();
        if (!name.equals(speaker)) {
            return;
        }
        // 제한 시간이 짧아도 두뇌가 답할 시간이 남게, 기다리는 시간은 제한 시간의 1/3을 넘지 않게
        int maxWait = Math.max(500, Math.min(3000, seconds * 1000 / 3));
        later(Math.min(1000, maxWait), maxWait,
                () -> sendIfStage(s, Protocol.make(Protocol.SPEAK, cleanOr(brain.speak(), "음... 잘 모르겠어요."))));
    }

    private void onFreeChat(int seconds) {
        int s = stage.incrementAndGet();
        // 자유 토론 시간의 앞쪽 60% 안에서 봇마다 무작위로 (최대 15초)
        int maxWait = Math.max(1500, Math.min(15000, seconds * 600));
        later(800, maxWait, () -> {
            String text = brain.chat();   // 예린 두뇌는 이때 투표할 사람도 같이 정해 둔다
            sendIfStage(s, Protocol.make(Protocol.CHAT, cleanOr(text, "다들 비슷하게 말해서 헷갈리네요.")));
        });
    }

    private void onVoteStart(int seconds, String candidateText) {
        int s = stage.incrementAndGet();
        List<String> candidates = new ArrayList<>();
        if (!candidateText.isEmpty()) {
            for (String n : candidateText.split(Protocol.LIST_SEP)) {
                if (!n.isEmpty()) {
                    candidates.add(n);
                }
            }
        } else {
            candidates.addAll(players);
        }
        candidates.remove(name);   // 나에게는 투표할 수 없다
        if (candidates.isEmpty()) {
            return;
        }
        int maxWait = Math.max(800, Math.min(2500, seconds * 1000 / 3));
        later(Math.min(800, maxWait), maxWait, () -> {
            String target = brain.vote(new ArrayList<>(candidates));
            if (target == null || !candidates.contains(target)) {
                target = candidates.get(random.nextInt(candidates.size()));
            }
            sendIfStage(s, Protocol.make(Protocol.VOTE, target));
        });
    }

    private void onGuessStart(String liar, int seconds) {
        int s = stage.incrementAndGet();
        if (!name.equals(liar)) {
            return;
        }
        int maxWait = Math.max(1000, Math.min(3000, seconds * 1000 / 4));
        later(Math.min(1500, maxWait), maxWait,
                () -> sendIfStage(s, Protocol.make(Protocol.GUESS, cleanOr(brain.guessWord(), "모르겠어요"))));
    }

    // ===================== 생각 스레드에 맡기기 =====================

    // min~max 밀리초 뒤에 생각 스레드에서 실행. 두뇌가 예외를 던져도 봇이 멈추지 않게 잡는다
    private void later(int minMs, int maxMs, Runnable job) {
        int delay = maxMs > minMs ? minMs + random.nextInt(maxMs - minMs + 1) : minMs;
        try {
            think.schedule(() -> {
                if (closed) {
                    return;
                }
                try {
                    job.run();
                } catch (RuntimeException e) {
                    System.out.println("[봇 " + name + "] 두뇌 처리 중 오류: " + e);
                }
            }, delay, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException e) {
            // 이미 닫힌 봇
        }
    }

    // 생각하는 동안 단계가 바뀌었으면(내 차례가 끝났으면) 보내지 않는다
    private void sendIfStage(int s, String msg) {
        if (stage.get() == s) {
            send(msg);
        }
    }

    private synchronized void send(String msg) {
        if (out != null && !closed) {
            out.println(msg);
        }
    }

    private void close() {
        if (closed) {
            return;
        }
        closed = true;
        think.shutdownNow();
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException e) {
            // 이미 닫힘
        }
    }

    // ===================== 작은 도우미 =====================

    private static String arg(String[] v, int i) {
        return i < v.length ? v[i] : "";
    }

    private static int toInt(String s, int fallback) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    // 줄바꿈·| 제거하고 100자로. 두뇌가 빈 답을 주면 대신할 문장
    private static String cleanOr(String text, String fallback) {
        String t = text == null ? "" : Protocol.clean(text.replace(Protocol.SEP, " "));
        return t.isEmpty() ? fallback : t;
    }

    // 테스트·로그용
    public String getName() {
        return name;
    }
}
