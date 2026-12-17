package test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;

import bot.AIBrain;
import bot.GeminiBrain;
import bot.GeminiClient;
import bot.Hints;
import bot.SimpleBrain;
import common.Protocol;
import server.GameRules;

/*
 * 봇 두뇌 테스트 (6주차, 최예린)
 *
 * 서버 없이 두뇌만 부른다. Gemini 대신 이 안에서 띄우는 가짜 서버를 써서 키가 없어도 전부 돈다.
 * 프로젝트 최상위에 api_key.txt가 있으면 마지막에 진짜 Gemini에 한 번만 물어본다.
 *
 * 실행: java -cp out test.AIBrainTest   (프로젝트 최상위 폴더에서)
 */
public class AIBrainTest {

    private static int pass = 0, fail = 0;

    // 가짜 Gemini가 돌려줄 답과 동작 (테스트마다 바꾼다)
    private static volatile String fakeText = "";
    private static volatile int fakeCode = 200;
    private static volatile long fakeDelayMs = 0;
    private static final AtomicInteger fakeHits = new AtomicInteger();

    public static void main(String[] args) throws Exception {
        HttpServer fake = startFake();
        try {
            hintsFile();
            simpleBrain();
            geminiBrain(fake.getAddress().getPort());
            realGemini();
        } finally {
            fake.stop(0);
        }
        System.out.println("\n결과: 통과 " + pass + " / 실패 " + fail);
        System.exit(fail == 0 ? 0 : 1);
    }

    private static void hintsFile() {
        System.out.println("\n[1] hints.txt");
        Hints h = Hints.get();
        check("1-1. 카테고리를 읽음", !h.categories().isEmpty());
        int missing = 0;
        for (Map.Entry<String, List<String>> e : GameRules.getWords().entrySet()) {
            for (String w : e.getValue()) {
                if (h.hintsOf(w).isEmpty() || !h.wordsOf(e.getKey()).contains(w)) {
                    System.out.println("    힌트 없음: " + e.getKey() + " / " + w);
                    missing++;
                }
            }
        }
        check("1-2. words.txt 모든 단어에 힌트가 있음", missing == 0);
        boolean leak = false;
        for (String c : h.categories()) {
            for (String w : h.wordsOf(c)) {
                for (String hint : h.hintsOf(w)) {
                    leak |= hint.contains(w);
                }
            }
        }
        check("1-3. 힌트에 제시어가 그대로 들어 있지 않음", !leak);
    }

    private static void simpleBrain() {
        System.out.println("\n[2] 대체 두뇌 (LLM 없이)");
        SimpleBrain citizen = new SimpleBrain("봇1", Hints.get(), new Random(1));
        citizen.onRole(Protocol.CITIZEN, "사과");
        int card = citizen.pickCard(List.of(2, 4, 5));
        check("2-1. 남은 카드 중에서 고름", card == 2 || card == 4 || card == 5);
        String s = citizen.speak();
        check("2-2. 시민 설명이 100자 이내 한 문장이고 제시어를 말하지 않음 (" + s + ")",
                okLine(s) && !s.contains("사과"));
        check("2-3. 두 번째 설명은 첫 번째와 다름", !citizen.speak().equals(s));

        citizen.onSpeech("민수", "깎아 먹을지 그냥 먹을지 늘 고민돼요");
        citizen.onSpeech("지은", "아침에 먹으면 좋다고 하잖아요");
        citizen.onSpeech("현우", "저는 운동하고 나서 자주 찾아요");
        citizen.onSpeech("봇1", s);
        String c = citizen.chat();
        check("2-4. 토론 한마디가 동떨어진 말을 한 사람을 짚음 (" + c + ")", okLine(c) && c.contains("현우"));
        check("2-5. 투표는 토론 때 정한 사람", "현우".equals(citizen.vote(List.of("민수", "지은", "현우", "봇1"))));
        check("2-6. 재투표 후보에 없으면 후보 안에서 고름",
                List.of("민수", "지은").contains(citizen.vote(List.of("민수", "지은"))));
        check("2-7. 자기 자신에게는 투표하지 않음", !"봇1".equals(citizen.vote(List.of("봇1", "지은"))));

        SimpleBrain liar = new SimpleBrain("봇2", Hints.get(), new Random(2));
        liar.onRole(Protocol.LIAR, "과일");
        check("2-8. 라이어 설명도 한 문장 (" + liar.speak() + ")", okLine(liar.speak()));
        liar.onSpeech("민수", "겨울에 박스로 사 놔요");
        liar.onSpeech("지은", "까기 쉬워서 앉은자리에서 몇 개씩 먹어요");
        check("2-9. 라이어가 발언을 보고 정답을 추측 (귤)", "귤".equals(liar.guessWord()));
        String lv = liar.vote(List.of("민수", "지은", "봇2"));
        check("2-10. 라이어 투표도 후보 중 다른 사람", lv.equals("민수") || lv.equals("지은"));

        SimpleBrain spy = new SimpleBrain("봇3", Hints.get(), new Random(3));
        spy.onRole(Protocol.SPY, "축구");
        String sp = spy.speak();
        check("2-11. 스파이 설명에 제시어 없음 (" + sp + ")", okLine(sp) && !sp.contains("축구"));
        spy.onRole(Protocol.CITIZEN, "없는단어");
        check("2-12. 힌트 파일에 없는 단어도 무언가 말함", okLine(spy.speak()));

        citizen.reset();
        check("2-13. reset 뒤에도 투표 가능", List.of("가", "나").contains(citizen.vote(List.of("가", "나"))));
        check("2-14. 후보가 비어도 예외 없음", "".equals(citizen.vote(List.of())));
    }

    private static void geminiBrain(int port) {
        System.out.println("\n[3] Gemini 두뇌 (가짜 서버)");
        String url = "http://127.0.0.1:" + port + "/v1beta/models/";
        GeminiClient client = new GeminiClient("test-key", null, url, 0);
        GeminiBrain brain = new GeminiBrain(new SimpleBrain("봇1", Hints.get(), new Random(4)), client);
        String s0;
        brain.onRole(Protocol.CITIZEN, "사과");

        fake(200, "말: \\\"집에 늘 있는 편이에요.\\\"\\n같이 맞는 단어: 귤, 바나나", 0);
        check("3-1. LLM 답을 쓰고 따옴표는 뗌", "집에 늘 있는 편이에요.".equals(brain.speak()));

        fake(200, "**말:** 아침에 먹으면 든든해요. 같이 맞는 단어: 바나나, 귤", 0);
        check("3-1a. 두 줄을 한 줄로 붙이거나 꾸며 답해도 읽음", "아침에 먹으면 든든해요.".equals(brain.speak()));

        fake(200, "아침에 꼭 하나씩 챙겨요.\\n바나나, 토마토", 0);
        check("3-1c. 표시 없이 둘째 줄에 단어만 적어도 읽음 (목록 밖 단어도 셈)", "아침에 꼭 하나씩 챙겨요.".equals(brain.speak()));

        fake(200, "말: 빨갛고 둥글어요.\\n같이 맞는 단어: 체리", 0);
        s0 = brain.speak();
        check("3-1b. 다른 단어에 하나만 맞는 뻔한 말은 버림 (" + s0 + ")", !"빨갛고 둥글어요.".equals(s0));

        fake(200, "말: 그건 사과예요\\n같이 맞는 단어: 귤, 바나나", 0);
        String s = brain.speak();
        check("3-2. 제시어를 말한 답은 버리고 대체 문장 (" + s + ")", okLine(s) && !s.contains("사과"));

        fake(200, "말: 봇1: 이건 \\\"줄\\n같이 맞는 단어: 귤, 바나나\\n바꿈\\\" \\uD83C\\uDF4E", 0);
        s = brain.speak();
        check("3-3. JSON 이스케이프를 풀고 말 줄만 (" + s + ")", "이건 \"줄".equals(s));

        brain.onSpeech("민수", "깎아 먹을지 그냥 먹을지 늘 고민돼요");
        brain.onSpeech("현우", "저는 운동하고 나서 자주 찾아요");
        fake(200, "의심: 민수님\\n말: 민수님은 너무 쉽게 말한 것 같아요.", 0);
        String c = brain.chat();
        check("3-4. 토론 답 두 줄을 나눠 읽음", "민수님은 너무 쉽게 말한 것 같아요.".equals(c));
        int before = fakeHits.get();
        check("3-5. 투표는 정해 둔 사람", "민수".equals(brain.vote(List.of("민수", "현우", "봇1"))));
        check("3-6. 투표 때는 요청을 보내지 않음", fakeHits.get() == before);

        fake(200, "현우", 0);
        check("3-7. 재투표처럼 후보가 바뀌면 새로 물어봄", "현우".equals(brain.vote(List.of("현우", "봇1"))));
        fake(200, "아무도 아니에요", 0);
        check("3-8. 후보에 없는 이름이면 대체 두뇌가 고름", "현우".equals(brain.vote(List.of("현우", "봇1"))));

        // 12/17: LLM이 말투가 다른 사람 플레이어만 몰아 찍던 문제
        java.util.Set<String> picked = new java.util.HashSet<>();
        for (int seed = 0; seed < 12; seed++) {
            GeminiBrain lb = new GeminiBrain(new SimpleBrain("봇L", Hints.get(), new Random(seed)), client);
            lb.onRole(Protocol.LIAR, "과일");
            lb.onSpeech("치즈", "초록색이에요");
            lb.onSpeech("봇탐정2", "몸에 좋아서 아침마다 챙겨 먹어요");
            lb.onSpeech("봇탐정3", "껍질 까는 게 좀 귀찮아요");
            fake(200, "의심: 치즈\\n말: 치즈님 말이 좀 짧았어요.", 0);
            String line = lb.chat();
            String target = lb.vote(List.of("치즈", "봇탐정2", "봇탐정3", "봇L"));
            picked.add(target);
            if (!target.equals("치즈") && line.contains("치즈")) picked.add("어긋남");
        }
        check("3-8a. 라이어 봇은 LLM이 한 사람만 골라도 의심 대상을 무작위로 정함 " + picked,
                picked.size() >= 2 && !picked.contains("어긋남"));
        fakeBodies.set(null);
        fake(200, "의심: 현우\\n말: 현우님 말이 좀 애매했어요.", 0);
        brain.chat();
        check("3-8b. 시민 봇에게는 말투가 아니라 제시어와 맞는지로 고르라고 함",
                fakeBodies.get() != null && fakeBodies.get().contains("말투가 다르다는 것만으로는"));

        fake(200, "답", 7000);
        long t = System.currentTimeMillis();
        s = brain.speak();
        long took = System.currentTimeMillis() - t;
        check("3-9. 설명은 5초 넘게 걸리면 대체 문장 (" + took + "ms)", okLine(s) && !s.equals("답") && took < 6000);
        t = System.currentTimeMillis();
        String v = brain.vote(List.of("민수", "봇1"));
        took = System.currentTimeMillis() - t;
        check("3-9b. 투표는 3초 넘게 걸리면 대체 (" + took + "ms)", "민수".equals(v) && took < 4000);

        fake(500, "", 0);
        check("3-10. 서버 오류면 대체 문장", okLine(brain.speak()));

        fake(400, "Unknown name \\\"thinkingConfig\\\"", 0);
        brain.speak();
        fakeBodies.set(null);
        fake(200, "좋아요.", 0);
        brain.speak();
        check("3-11. thinkingLevel이 거절되면 다음부터 빼고 보냄",
                fakeBodies.get() != null && !fakeBodies.get().contains("thinkingLevel"));

        fake(429, "", 0);
        brain.speak();
        before = fakeHits.get();
        fake(200, "다시 됨", 0);
        s = brain.speak();
        check("3-12. 429 뒤에는 잠시 요청 없이 대체 문장", fakeHits.get() == before && !"다시 됨".equals(s));

        GeminiClient slow = new GeminiClient("test-key", null, url, 4000);
        GeminiBrain a = new GeminiBrain(new SimpleBrain("봇A", Hints.get(), new Random(5)), slow);
        a.onRole(Protocol.LIAR, "과일");
        fake(200, "저도 좋아해요.", 0);
        a.speak();
        before = fakeHits.get();
        a.vote(List.of("x", "y"));
        check("3-13. 앞 요청과 4초 안 됐으면 투표는 기다리지 않고 대체", fakeHits.get() == before);

        fake(200, "귤 같아요", 0);
        GeminiClient fresh = new GeminiClient("test-key", null, url, 0);   // 위 client는 429 때문에 쉬는 중이라
        GeminiBrain g = new GeminiBrain(new SimpleBrain("봇G", Hints.get(), new Random(6)), fresh);
        g.onRole(Protocol.LIAR, "과일");
        check("3-14. 라이어 정답 추측은 첫 단어만", "귤".equals(g.guessWord()));
        check("3-15. 요청 본문에 프롬프트가 들어감", fakeBodies.get().contains("후보 단어") && fakeBodies.get().contains("라이어"));

        fake(200, "부드러운 털과 날카로운 발톱을 가졌으며, 밤에도 밝게 빛나는 눈으로 조용히 움직이는 동물입니다.", 0);
        GeminiBrain cat = new GeminiBrain(new SimpleBrain("봇C", Hints.get(), new Random(7)), fresh);
        cat.onRole(Protocol.CITIZEN, "고양이");
        s = cat.speak();
        check("3-16. 사전 풀이처럼 긴 답은 버리고 대체 문장 (" + s + ")", okLine(s) && s.length() < 40 && !s.contains("발톱"));

        // 같은 제시어를 받은 봇 둘이 앞 사람 말을 보고 다른 말을 하는지 (12/16 봇 3명 게임에서 같은 말이 나왔다)
        boolean allDiff = true;
        for (int seed = 0; seed < 30; seed++) {
            SimpleBrain b1 = new SimpleBrain("봇1", Hints.get(), new Random(seed));
            SimpleBrain b2 = new SimpleBrain("봇2", Hints.get(), new Random(seed));
            b1.onRole(Protocol.CITIZEN, "사과");
            b2.onRole(Protocol.CITIZEN, "사과");
            String first = b1.speak();
            b2.onSpeech("봇1", first);
            if (b2.speak().equals(first)) {
                allDiff = false;
            }
        }
        check("3-17. 봇 둘이 같은 설명을 하지 않음 (30판)", allDiff);

        fake(200, "말: 저는 이거 자주 먹어요\n같이 맞는 단어: 배, 귤", 0);
        GeminiBrain copy = new GeminiBrain(new SimpleBrain("봇D", Hints.get(), new Random(8)), fresh);
        copy.onRole(Protocol.CITIZEN, "사과");
        copy.onSpeech("봇 탐정1", "저는 이거 자주 먹어요.");
        s = copy.speak();
        check("3-18. LLM이 앞 사람 말을 따라 하면 버리고 대체 문장 (" + s + ")", okLine(s) && !s.startsWith("저는 이거 자주 먹어요"));
    }

    // api_key.txt가 있을 때만. 키는 화면에 찍지 않는다. 말투가 괜찮은지 눈으로 보려고 예시를 여러 개 찍는다
    private static void realGemini() {
        GeminiClient real = GeminiClient.fromKeyFile("api_key.txt", 0);
        System.out.println("\n[4] 진짜 Gemini (" + (real == null ? "api_key.txt가 없어 건너뜁니다)" : real.model() + ")"));
        if (real == null) {
            return;
        }
        String[][] cases = { { Protocol.CITIZEN, "고양이" }, { Protocol.CITIZEN, "라면" }, { Protocol.CITIZEN, "영화관" },
                             { Protocol.SPY, "축구" }, { Protocol.LIAR, "과일" } };
        int answered = 0;
        for (String[] c : cases) {
            int before = real.requestCount();
            GeminiBrain brain = new GeminiBrain(new SimpleBrain("봇 탐정1", Hints.get(), new Random()), real);
            brain.onRole(c[0], c[1]);
            if (c[0].equals(Protocol.LIAR)) {
                brain.onSpeech("민수", "저는 겨울에 많이 먹어요.");
                brain.onSpeech("지은", "손이 노래질 때까지 먹은 적 있어요.");
            }
            String line = brain.speak();
            boolean llm = real.requestCount() > before && !Hints.get().hintsOf(c[1]).contains(line.replaceAll("\\.$", ""))
                    && !Hints.get().vagueOf(c[1]).contains(line.replaceAll("\\.$", ""));
            answered += llm ? 1 : 0;
            System.out.println("    " + c[0] + " / " + c[1] + " → " + line + (llm ? "" : "  (대체 문장)"));
        }
        check("4-1. 진짜 Gemini가 답함 (5번 중 " + answered + "번, 대체 문장은 너무 길거나 실패한 경우)", answered > 0);
    }

    // ===== 가짜 Gemini =====

    private static final java.util.concurrent.atomic.AtomicReference<String> fakeBodies =
            new java.util.concurrent.atomic.AtomicReference<>();

    private static void fake(int code, String text, long delayMs) {
        fakeCode = code;
        fakeText = text;
        fakeDelayMs = delayMs;
    }

    private static HttpServer startFake() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            fakeHits.incrementAndGet();
            fakeBodies.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                Thread.sleep(fakeDelayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            String body = fakeCode == 200
                    ? "{\"candidates\": [{\"content\": {\"parts\": [{\"text\": \"" + fakeText + "\"}],\"role\": \"model\"}}],"
                      + "\"usageMetadata\": {\"promptTokenCount\": 10}}"
                    : "{\"error\": {\"code\": " + fakeCode + ", \"message\": \"" + fakeText + "\"}}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "application/json");
            try {
                ex.sendResponseHeaders(fakeCode, bytes.length);
                try (OutputStream out = ex.getResponseBody()) {
                    out.write(bytes);
                }
            } catch (IOException e) {
                // 두뇌가 시간 초과로 먼저 끊은 경우
            }
        });
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.start();
        return server;
    }

    private static boolean okLine(String s) {
        return s != null && !s.trim().isEmpty() && s.length() <= Protocol.MAX_TEXT && !s.contains("\n");
    }

    private static void check(String name, boolean ok) {
        System.out.println((ok ? "  [통과] " : "  [실패] ") + name);
        if (ok) {
            pass++;
        } else {
            fail++;
        }
    }
}
