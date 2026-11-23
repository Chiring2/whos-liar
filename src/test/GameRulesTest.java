package test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import common.Protocol;
import server.GameRules;

/*
 * GameRules 단독 테스트 (3주차, 최예린)
 * 서버 없이 판정 함수만 확인한다. 특히 동점, 아무도 투표 안 함, 정답 띄어쓰기처럼 헷갈리기 쉬운 경우 위주.
 * 실행: java -cp out test.GameRulesTest
 */
public class GameRulesTest {
    private static int pass = 0, fail = 0;

    public static void main(String[] args) throws Exception {
        GameRules rules = new GameRules(new Random(42));

        System.out.println("\n[1] 제시어 파일");
        Map<String, List<String>> words = GameRules.getWords();
        int total = 0;
        boolean clean = true;
        for (List<String> list : words.values()) {
            total += list.size();
            for (String w : list) {
                if (w.contains(",") || w.contains("|") || w.isBlank()) {
                    clean = false;
                }
            }
        }
        check("1-1. 카테고리 7개 불러옴 (실제 " + words.size() + "개)", words.size() == 7);
        check("1-2. 단어 84개 불러옴 (실제 " + total + "개)", total == 84);
        check("1-3. 단어에 , | 빈칸 없음", clean);

        String sample = "﻿# 주석\n\n과일: 사과, 바나나, 사과\n잘못된 줄\n동물: 고양|이, 강아지\n: 빈카테고리\n빈목록:\n";
        Map<String, List<String>> parsed = GameRules.parse(new ByteArrayInputStream(sample.getBytes(StandardCharsets.UTF_8)));
        check("1-4. 주석·빈 줄·콜론 없는 줄 건너뜀", parsed.size() == 2);
        check("1-5. 같은 단어 중복 제거 (과일 2개)", parsed.get("과일").size() == 2);
        check("1-6. | 가 들어간 단어는 건너뜀 (동물 = [강아지])", parsed.get("동물").equals(List.of("강아지")));

        System.out.println("\n[2] 제시어·라이어 고르기");
        Set<String> seen = new HashSet<>();
        boolean noRepeat = true, validPair = true;
        for (int i = 0; i < total; i++) {
            String[] w = rules.pickWord();
            if (!seen.add(w[1])) {
                noRepeat = false;
            }
            if (!words.containsKey(w[0]) || !words.get(w[0]).contains(w[1])) {
                validPair = false;
            }
        }
        check("2-1. 단어 수만큼 뽑아도 한 게임에서 같은 제시어가 다시 안 나옴", noRepeat);
        check("2-2. 고른 제시어가 항상 그 카테고리에 속함", validPair);
        check("2-3. 다 쓰고 나면 다시 처음부터 고름 (멈추지 않음)", rules.pickWord() != null);

        int[] hit = new int[6];
        boolean inRange = true;
        for (int i = 0; i < 6000; i++) {
            int c = rules.assignLiar(5);
            if (c < 1 || c > 5) {
                inRange = false;
            } else {
                hit[c]++;
            }
        }
        check("2-4. 라이어 카드 번호가 항상 1~5", inRange);
        boolean even = true;
        for (int c = 1; c <= 5; c++) {
            if (hit[c] < 1000 || hit[c] > 1400) {   // 6000번 중 1200번 근처
                even = false;
            }
        }
        check("2-5. 카드 1~5가 고르게 나옴 (각 " + hit[1] + "," + hit[2] + "," + hit[3] + "," + hit[4] + "," + hit[5] + "회)", even);

        System.out.println("\n[3] 투표 집계");
        check("3-1. 최다 득표자 1명", rules.tallyVotes(votes("예린", "현규", "지호", "현규", "현규", "예린")).equals("현규"));
        check("3-2. 1등이 동점이면 NONE", rules.tallyVotes(votes("예린", "현규", "현규", "예린")).equals(Protocol.NONE));
        check("3-3. 아무도 투표 안 하면 NONE", rules.tallyVotes(new LinkedHashMap<>()).equals(Protocol.NONE));
        check("3-4. null을 받아도 NONE (멈추지 않음)", rules.tallyVotes(null).equals(Protocol.NONE));
        check("3-5. 일부만 투표해도 투표한 표로만 계산", rules.tallyVotes(votes("예린", "지호")).equals("지호"));
        check("3-6. 2등끼리 동점이어도 1등은 1등", rules.tallyVotes(votes("a", "x", "b", "x", "c", "y", "d", "z")).equals("x"));

        System.out.println("\n[4] 라이어 정답 판정");
        check("4-1. 똑같이 쓰면 정답", rules.checkGuess("사과", "사과"));
        check("4-2. 띄어쓰기가 달라도 정답", rules.checkGuess("김치 찌개", "김치찌개"));
        check("4-3. 앞뒤 공백도 무시", rules.checkGuess("  사과 ", "사과"));
        check("4-4. 영어 대소문자 무시", rules.checkGuess("PIZZA", "pizza"));
        check("4-5. 다른 단어는 오답", !rules.checkGuess("바나나", "사과"));
        check("4-6. 시간 초과(null)는 오답", !rules.checkGuess(null, "사과"));
        check("4-7. 빈 문자열·공백만은 오답", !rules.checkGuess("   ", "사과"));
        check("4-8. 일부만 맞으면 오답 (김치 ≠ 김치찌개)", !rules.checkGuess("김치", "김치찌개"));

        System.out.println("\n[5] 점수 계산");
        List<String> names = List.of("예린", "현규", "지호");
        check("5-1. 시민 승리: 시민 +1, 라이어 0",
                rules.calcScores(names, "현규", false).equals(map("예린", 1, "현규", 0, "지호", 1)));
        check("5-2. 라이어 승리: 라이어 +2, 시민 0",
                rules.calcScores(names, "현규", true).equals(map("예린", 0, "현규", 2, "지호", 0)));
        check("5-3. 라이어가 나가서 없으면(NONE) 남은 사람 모두 시민 +1",
                rules.calcScores(names, Protocol.NONE, false).equals(map("예린", 1, "현규", 1, "지호", 1)));
        check("5-4. 0점인 사람도 결과에 들어 있음", rules.calcScores(names, "현규", true).size() == 3);

        System.out.println("\n결과: 통과 " + pass + " / 실패 " + fail);
        System.exit(fail == 0 ? 0 : 1);
    }

    // votes("투표자1", "대상1", "투표자2", "대상2", ...)
    private static Map<String, String> votes(String... pairs) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            m.put(pairs[i], pairs[i + 1]);
        }
        return m;
    }

    private static Map<String, Integer> map(Object... kv) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], (Integer) kv[i + 1]);
        }
        return m;
    }

    private static void check(String name, boolean ok) {
        if (ok) {
            pass++;
            System.out.println("[통과] " + name);
        } else {
            fail++;
            System.out.println("[실패] " + name);
        }
    }
}
