package server;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import common.Protocol;

/*
 * 게임 규칙과 판정 (3주차, 최예린)
 *
 * 게임 진행(Game, 조현규)이 단계마다 불러서 쓰는 "판정" 함수 모음이다.
 *   pickWord()    라운드 제시어 고르기       {카테고리, 제시어}
 *   assignLiar()  라이어 카드 번호 고르기     1 ~ 카드 수
 *   tallyVotes()  투표 집계                  최다 득표자 닉네임, 동점·무투표면 NONE
 *   checkGuess()  라이어 정답 판정            공백·대소문자 무시
 *   calcScores()  라운드 점수 계산            시민 승리: 시민 +1 / 라이어 승리: 라이어 +2
 *
 * 게임 하나에 GameRules 하나 (Game이 만든다). 같은 게임 안에서는 이미 나온 제시어가 다시 나오지 않게 기억한다.
 * Game이 자기 잠금(synchronized) 안에서 부르기 때문에 한 객체를 여러 스레드가 동시에 쓰지 않는다.
 */
public class GameRules {

    // 점수 규칙 (3주차 회의)
    public static final int CITIZEN_WIN_POINT = 1;   // 시민이 이기면 시민 각자 +1
    public static final int LIAR_WIN_POINT = 2;      // 라이어가 이기면 라이어 +2

    private static final String WORD_FILE = "words.txt";

    // 카테고리 → 제시어 목록. 모든 게임이 같이 읽기만 하므로 서버 전체에서 한 번만 불러온다
    private static final Map<String, List<String>> WORDS = loadWords();

    private final Random random;
    private final Set<String> usedWords = new HashSet<>();   // 이번 게임에서 이미 나온 제시어

    public GameRules() {
        this(new Random());
    }

    // 테스트용: 같은 seed를 주면 항상 같은 순서로 골라서 결과를 예측할 수 있다
    public GameRules(Random random) {
        this.random = random;
    }

    // ===================== 제시어 · 라이어 =====================

    /*
     * 라운드 제시어를 무작위로 하나 고른다. 같은 게임에서 이미 나온 단어는 다시 고르지 않는다.
     * 전부 다 썼으면(라운드가 단어 수보다 많으면) 기록을 비우고 다시 고른다.
     * @return {카테고리, 제시어}
     */
    public String[] pickWord() {
        List<String[]> candidates = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : WORDS.entrySet()) {
            for (String w : e.getValue()) {
                if (!usedWords.contains(w)) {
                    candidates.add(new String[] { e.getKey(), w });
                }
            }
        }
        if (candidates.isEmpty()) {
            usedWords.clear();
            return pickWord();
        }
        String[] picked = candidates.get(random.nextInt(candidates.size()));
        usedWords.add(picked[1]);
        return picked;
    }

    /*
     * 라이어 카드 번호를 고른다. 카드 번호는 1부터 cardCount까지이고, 그중 하나가 라이어 카드다.
     * 누가 라이어가 되는지는 각자 어떤 카드를 고르느냐로 정해진다 (서버만 알고 있음).
     */
    public int assignLiar(int cardCount) {
        if (cardCount < 1) {
            throw new IllegalArgumentException("카드 수는 1 이상이어야 합니다: " + cardCount);
        }
        return random.nextInt(cardCount) + 1;
    }

    // ===================== 투표 · 정답 =====================

    /*
     * 투표를 집계해서 최다 득표자를 구한다.
     * @param votes 투표한 사람 닉네임 → 지목한 사람 닉네임 (투표 안 한 사람은 들어 있지 않다)
     * @return 최다 득표자 닉네임. 아무도 투표하지 않았거나 1등이 여러 명(동점)이면 Protocol.NONE
     */
    public String tallyVotes(Map<String, String> votes) {
        Map<String, Integer> counts = countVotes(votes);
        String top = Protocol.NONE;
        int max = 0;
        boolean tie = false;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (e.getValue() > max) {
                max = e.getValue();
                top = e.getKey();
                tie = false;
            } else if (e.getValue() == max) {
                tie = true;
            }
        }
        return (max == 0 || tie) ? Protocol.NONE : top;
    }

    // 사람별 득표수 (투표가 들어온 순서대로). tallyVotes()와 화면 표시에 같이 쓸 수 있다
    public Map<String, Integer> countVotes(Map<String, String> votes) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        if (votes == null) {
            return counts;
        }
        for (String target : votes.values()) {
            if (target == null || target.isEmpty() || target.equals(Protocol.NONE)) {
                continue;   // 기권은 세지 않는다
            }
            counts.merge(target, 1, Integer::sum);
        }
        return counts;
    }

    /*
     * 라이어가 쓴 정답이 제시어와 같은지 판정한다.
     * 띄어쓰기와 영어 대소문자는 무시한다. 예) "김치 찌개" = "김치찌개", "Pizza" = "pizza"
     * 시간 초과로 정답을 안 쓴 경우(null)나 빈 문자열은 오답이다.
     */
    public boolean checkGuess(String guess, String answer) {
        if (guess == null || answer == null) {
            return false;
        }
        String g = normalize(guess);
        return !g.isEmpty() && g.equals(normalize(answer));
    }

    // 비교용으로 다듬기: 한글 자모 조합을 통일(NFC)하고, 모든 공백을 지우고, 소문자로
    static String normalize(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFC);
        n = n.replaceAll("\\s+", "");
        return n.toLowerCase(Locale.ROOT);
    }

    // ===================== 점수 =====================

    /*
     * 라운드 점수를 계산한다 (3주차 회의 규칙).
     *   시민 승리: 라이어를 뺀 모든 참가자 +1, 라이어 0
     *   라이어 승리: 라이어 +2, 나머지 0
     * 라이어가 게임 중에 나가서 참가자에 없으면(liarName이 NONE이거나 목록에 없음) 남은 사람은 모두 시민이다.
     * @param names 지금 남아 있는 참가자 닉네임
     * @return 참가자 닉네임 → 이번 라운드 점수 (0점인 사람도 들어 있다)
     */
    public Map<String, Integer> calcScores(List<String> names, String liarName, boolean liarWins) {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (String name : names) {
            boolean isLiar = name.equals(liarName);
            int point;
            if (liarWins) {
                point = isLiar ? LIAR_WIN_POINT : 0;
            } else {
                point = isLiar ? 0 : CITIZEN_WIN_POINT;
            }
            result.put(name, point);
        }
        return result;
    }

    // ===================== 제시어 파일 =====================

    // 지금 불러온 제시어 (테스트·확인용, 읽기만)
    public static Map<String, List<String>> getWords() {
        return WORDS;
    }

    /*
     * 제시어 파일을 읽는다. 찾는 순서:
     *   1) 클래스와 같은 패키지의 words.txt (IntelliJ는 src 안의 txt를 실행 폴더로 같이 복사한다)
     *   2) 실행 폴더 기준 src/server/words.txt, 그다음 words.txt (명령 프롬프트로 실행할 때)
     *   3) 모두 없거나 비어 있으면 코드 안의 기본 단어
     * 파일이 없어서 게임이 멈추는 일은 없게 한다.
     */
    private static Map<String, List<String>> loadWords() {
        Map<String, List<String>> words = null;
        try (InputStream in = GameRules.class.getResourceAsStream(WORD_FILE)) {
            if (in != null) {
                words = parse(in);
            }
        } catch (IOException e) {
            Server.log("[제시어] 기본 위치 읽기 실패: " + e.getMessage());
        }
        for (String path : new String[] { "src/server/" + WORD_FILE, WORD_FILE }) {
            if (words != null && !words.isEmpty()) {
                break;
            }
            try (InputStream in = new FileInputStream(path)) {
                words = parse(in);
            } catch (IOException e) {
                // 이 위치에 없음 → 다음 위치, 다 없으면 아래 기본 단어
            }
        }
        if (words == null || words.isEmpty()) {
            Server.log("[제시어] " + WORD_FILE + "을 찾지 못해 기본 단어를 사용합니다");
            words = new LinkedHashMap<>();
            words.put("과일", List.of("사과", "바나나", "딸기", "포도", "수박"));
            words.put("동물", List.of("강아지", "고양이", "호랑이", "코끼리", "펭귄"));
            words.put("음식", List.of("떡볶이", "피자", "라면", "비빔밥", "치킨"));
        }
        int total = 0;
        for (List<String> list : words.values()) {
            total += list.size();
        }
        Server.log("[제시어] 카테고리 " + words.size() + "개, 단어 " + total + "개 불러옴");
        return words;
    }

    // "카테고리: 단어, 단어" 형식의 줄을 읽는다. 형식이 틀린 줄과 구분자가 들어간 단어는 건너뛴다
    public static Map<String, List<String>> parse(InputStream in) throws IOException {
        Map<String, List<String>> words = new LinkedHashMap<>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while ((line = reader.readLine()) != null) {
            line = line.replace("﻿", "").trim();   // 메모장이 붙이는 BOM 제거
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            int colon = line.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            String category = line.substring(0, colon).trim();
            if (category.isEmpty() || category.contains(Protocol.SEP)) {
                continue;
            }
            List<String> list = words.computeIfAbsent(category, k -> new ArrayList<>());
            for (String w : line.substring(colon + 1).split(",")) {
                w = w.trim();
                if (!w.isEmpty() && !w.contains(Protocol.SEP) && !list.contains(w)) {
                    list.add(w);
                }
            }
            if (list.isEmpty()) {
                words.remove(category);
            }
        }
        return words;
    }
}
