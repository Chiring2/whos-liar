package test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import common.Protocol;
import server.GameRules;

/*
 * GameRules 단독 테스트 (3주차, 최예린 / 4주차 바보·스파이 판정, 점수 표 전체, 게임 승자 추가)
 * 서버 없이 판정 함수만 확인한다. 동점, 무투표, 스파이 점수처럼 헷갈리기 쉬운 경우 위주.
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

        foolMode(words);
        spyPick();
        spyVotes(rules);
        spyScores(rules);
        winners(rules);

        System.out.println("\n결과: 통과 " + pass + " / 실패 " + fail);
        System.exit(fail == 0 ? 0 : 1);
    }

    // ===================== 4주차 =====================

    private static void foolMode(Map<String, List<String>> words) {
        System.out.println("\n[6] 바보 모드 제시어 (pickWordPair)");
        GameRules r = new GameRules(new Random(7));
        int total = 0;
        for (List<String> list : words.values()) {
            if (list.size() >= 2) {
                total += list.size();
            }
        }
        boolean sameCategory = true, different = true, noRepeat = true;
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < total; i++) {
            String[] w = r.pickWordPair();
            List<String> list = words.get(w[0]);
            if (list == null || !list.contains(w[1]) || !list.contains(w[2])) {
                sameCategory = false;
            }
            if (w[1].equals(w[2])) {
                different = false;
            }
            if (!seen.add(w[1])) {
                noRepeat = false;
            }
        }
        check("6-1. 시민 단어와 라이어 단어가 같은 카테고리", sameCategory);
        check("6-2. 시민 단어와 라이어 단어가 항상 다름", different);
        check("6-3. 한 게임에서 시민 단어가 다시 안 나옴 (" + total + "번)", noRepeat);
        check("6-4. 다 쓰고 나면 다시 처음부터 고름 (멈추지 않음)", r.pickWordPair().length == 3);
        String[] w = r.pickWordPair();
        check("6-5. 정답 판정은 시민 단어 기준 (라이어 단어는 오답)",
                r.checkGuess(w[1], w[1]) && !r.checkGuess(w[2], w[1]));
    }

    private static void spyPick() {
        System.out.println("\n[7] 스파이 고르기 (assignSpy)");
        GameRules r = new GameRules(new Random(3));
        boolean neverLiar = true, inRange = true;
        int[] hit = new int[6];
        for (int i = 0; i < 8000; i++) {
            int liar = r.assignLiar(5);
            int spy = r.assignSpy(5, liar);
            if (spy == liar) {
                neverLiar = false;
            }
            if (spy < 1 || spy > 5) {
                inRange = false;
            }
            if (liar == 3 && spy >= 1 && spy <= 5) {
                hit[spy]++;
            }
        }
        check("7-1. 스파이 카드는 라이어 카드와 절대 안 겹침 (8000번)", neverLiar);
        check("7-2. 스파이 카드 번호가 항상 1~5", inRange);
        int sum = hit[1] + hit[2] + hit[4] + hit[5];
        boolean even = hit[3] == 0;
        for (int c : new int[] { 1, 2, 4, 5 }) {
            if (hit[c] < sum / 4 * 0.8 || hit[c] > sum / 4 * 1.2) {
                even = false;
            }
        }
        check("7-3. 라이어가 3번일 때 나머지 카드가 고르게 나옴 (" + hit[1] + "," + hit[2] + "," + hit[4] + "," + hit[5] + ")", even);
        boolean edge = true;
        for (int i = 0; i < 200; i++) {
            edge &= r.assignSpy(2, 1) == 2 && r.assignSpy(2, 2) == 1;
        }
        check("7-4. 카드 2장이면 라이어가 아닌 쪽이 스파이", edge);
        check("7-5. 카드 1장이면 예외 (스파이를 정할 수 없음)", throwsIAE(() -> r.assignSpy(1, 1)));
        check("7-6. 라이어 카드가 범위 밖이면 예외", throwsIAE(() -> r.assignSpy(4, 5)));
    }

    private static void spyVotes(GameRules r) {
        System.out.println("\n[8] 스파이 모드 투표 집계 (tallyVotes 동점자 목록)");
        List<String> all = List.of("예린", "현규", "지호", "성욱");
        check("8-1. 최다 득표자 1명이면 그 사람만",
                r.tallyVotes(all, votes("예린", "현규", "지호", "현규", "성욱", "예린")).equals(List.of("현규")));
        check("8-2. 동점이면 동점자 전원 (후보 순서대로)",
                r.tallyVotes(all, votes("예린", "지호", "현규", "예린", "지호", "예린", "성욱", "지호")).equals(List.of("예린", "지호")));
        check("8-3. 아무도 투표 안 하면 후보 전원이 동점", r.tallyVotes(all, new LinkedHashMap<>()).equals(all));
        check("8-4. null 투표도 후보 전원 동점 (멈추지 않음)", r.tallyVotes(all, null).equals(all));
        List<String> tied = List.of("예린", "지호");
        check("8-5. 재투표: 후보가 아닌 사람에게 간 표는 무시",
                r.tallyVotes(tied, votes("현규", "예린", "성욱", "성욱", "예린", "지호", "지호", "현규")).equals(tied));
        check("8-6. 재투표: 한 명이 더 받으면 그 사람",
                r.tallyVotes(tied, votes("현규", "예린", "성욱", "예린", "예린", "지호")).equals(List.of("예린")));
        check("8-7. 일반 tallyVotes는 그대로 (동점이면 NONE)",
                r.tallyVotes(votes("예린", "지호", "현규", "예린")).equals(Protocol.NONE));
    }

    // 확정된 스파이 모드 점수 표 6줄 + 예외 상황. 예린 = 라이어, 현규 = 스파이, 지호·성욱 = 시민
    private static void spyScores(GameRules r) {
        System.out.println("\n[9] 스파이 모드 점수 표 (calcScores)");
        List<String> n = List.of("예린", "현규", "지호", "성욱");
        String liar = "예린", spy = "현규";
        check("9-1. 라이어 지목 + 정답 → 라이어 승리: 라이어 +2, 스파이 +1, 시민 0",
                r.calcScores(n, liar, spy, Protocol.LIAR, true).equals(map("예린", 2, "현규", 1, "지호", 0, "성욱", 0)));
        check("9-2. 라이어 지목 + 오답 → 시민 승리: 시민 각 +1, 라이어·스파이 0",
                r.calcScores(n, liar, spy, Protocol.CITIZEN, false).equals(map("예린", 0, "현규", 0, "지호", 1, "성욱", 1)));
        check("9-3. 시민 지목 → 라이어 승리: 라이어 +2, 스파이 +1",
                r.calcScores(n, liar, spy, Protocol.LIAR, false).equals(map("예린", 2, "현규", 1, "지호", 0, "성욱", 0)));
        check("9-4. 스파이 지목 + 라이어 정답: 시민 각 +1, 라이어 +1, 스파이 0",
                r.calcScores(n, liar, spy, Protocol.SPY, true).equals(map("예린", 1, "현규", 0, "지호", 1, "성욱", 1)));
        check("9-5. 스파이 지목 + 라이어 오답: 시민 각 +1, 라이어·스파이 0",
                r.calcScores(n, liar, spy, Protocol.SPY, false).equals(map("예린", 0, "현규", 0, "지호", 1, "성욱", 1)));
        check("9-6. 재투표까지 동점 → 무효: 전원 0",
                r.calcScores(n, liar, spy, Protocol.VOID, false).equals(map("예린", 0, "현규", 0, "지호", 0, "성욱", 0)));
        check("9-7. 라이어·스파이 외 결과에서 liarGuessed는 무시 (시민 승리 + true)",
                r.calcScores(n, liar, spy, Protocol.CITIZEN, true).equals(map("예린", 0, "현규", 0, "지호", 1, "성욱", 1)));

        List<String> spyGone = List.of("예린", "지호", "성욱");
        check("9-8. 스파이가 나가서 목록에 없어도 나머지는 표대로 (라이어 승리)",
                r.calcScores(spyGone, liar, spy, Protocol.LIAR, false).equals(map("예린", 2, "지호", 0, "성욱", 0)));
        check("9-9. 스파이 없는 라운드(null)의 시민 승리 = 일반 모드와 같음",
                r.calcScores(spyGone, liar, null, Protocol.CITIZEN, false).equals(r.calcScores(spyGone, liar, false)));
        List<String> liarGone = List.of("현규", "지호", "성욱");
        check("9-10. 라이어가 나가 시민 승리: 스파이는 시민 +1에 안 들어감",
                r.calcScores(liarGone, liar, spy, Protocol.CITIZEN, false).equals(map("현규", 0, "지호", 1, "성욱", 1)));
        check("9-11. 일반 모드 3인자 calcScores는 스파이 칸이 없어 3주차와 같음",
                r.calcScores(List.of("예린", "지호", "성욱"), liar, true).equals(map("예린", 2, "지호", 0, "성욱", 0)));
    }

    private static void winners(GameRules r) {
        System.out.println("\n[10] 게임 승자 (gameWinners, 전적 저장용)");
        check("10-1. 1등 한 명", r.gameWinners(map("예린", 5, "현규", 3, "지호", 1)).equals(List.of("예린")));
        check("10-2. 공동 1등은 모두 승자", r.gameWinners(map("예린", 4, "현규", 4, "지호", 1)).equals(List.of("예린", "현규")));
        check("10-3. 모두 0점이면 승자 없음 (전부 무효 라운드)", r.gameWinners(map("예린", 0, "현규", 0)).isEmpty());
        check("10-4. 참가자가 없으면 빈 목록", r.gameWinners(new LinkedHashMap<>()).isEmpty());
        List<String> w = new ArrayList<>(r.gameWinners(map("a", 2, "b", 1, "c", 2, "d", 2)));
        check("10-5. 1등이 셋이어도 모두 (" + w + ")", w.equals(List.of("a", "c", "d")));
    }

    private static boolean throwsIAE(Runnable r) {
        try {
            r.run();
            return false;
        } catch (IllegalArgumentException e) {
            return true;
        }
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
