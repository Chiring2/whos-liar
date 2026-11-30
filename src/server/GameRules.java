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
 * 게임 규칙과 판정 (3주차, 최예린 / 4주차 바보·스파이 모드 추가)
 *
 * 게임 진행(Game, 조현규)이 단계마다 불러서 쓰는 판정 함수 모음이다.
 *   pickWord() / pickWordPair()   제시어 고르기 (바보 모드는 라이어용 다른 단어까지)
 *   assignLiar() / assignSpy()    라이어·스파이 카드 번호
 *   tallyVotes()                  투표 집계 (일반·바보는 최다 득표자 하나, 스파이는 동점자 목록)
 *   checkGuess()                  라이어 정답 판정
 *   calcScores()                  라운드 점수
 *   gameWinners()                 게임 승자 (전적 저장용)
 *
 * 게임 하나에 GameRules 하나. 이미 나온 제시어를 게임 단위로 기억해야 해서 static으로 두지 않았다.
 * Game이 자기 잠금 안에서만 부르므로 여기서는 따로 동기화하지 않는다.
 */
public class GameRules {

    // 점수 규칙 (3주차 회의, 4주차 스파이 모드 규칙 표)
    public static final int CITIZEN_WIN_POINT = 1;   // 시민 승리·스파이 적발: 시민 각 +1 (스파이 제외)
    public static final int LIAR_WIN_POINT = 2;      // 라이어 승리: 라이어 +2
    public static final int SPY_WIN_POINT = 1;       // 라이어 승리: 스파이 +1
    public static final int LIAR_GUESS_POINT = 1;    // 스파이 적발 뒤 라이어가 정답을 맞힘: 라이어 +1

    private static final String WORD_FILE = "words.txt";

    // 카테고리 → 제시어 목록. 모든 게임이 같이 읽기만 하므로 서버 전체에서 한 번만 불러온다
    private static final Map<String, List<String>> WORDS = loadWords();

    private final Random random;
    private final Set<String> usedWords = new HashSet<>();   // 이번 게임에서 이미 나온 제시어(시민 단어)

    public GameRules() {
        this(new Random());
    }

    // 테스트용: 같은 seed를 주면 항상 같은 순서로 골라서 결과를 예측할 수 있다
    public GameRules(Random random) {
        this.random = random;
    }

    // ===================== 제시어 · 라이어 =====================

    /*
     * 라운드 제시어. 같은 게임에서 이미 나온 단어는 다시 고르지 않는다.
     * 라운드가 단어 수보다 많아 다 썼으면 기록을 비우고 다시 고른다 (게임이 멈추지 않게).
     * @return {카테고리, 제시어}
     */
    public String[] pickWord() {
        String[] picked = pickFrom(1);
        usedWords.add(picked[1]);
        return picked;
    }

    /*
     * 바보 모드 제시어: 같은 카테고리에서 서로 다른 단어 두 개.
     * 라이어 단어를 같은 카테고리에서 고르는 이유: 다른 카테고리면 첫 발언부터 티가 나서 바보 모드의 재미가 없다.
     * 정답 판정과 "이미 나온 단어" 기록은 시민 단어 기준이다. 라이어 단어는 시민 단어로 다시 나와도 된다.
     * @return {카테고리, 시민 단어, 라이어 단어}
     */
    public String[] pickWordPair() {
        String[] picked = pickFrom(2);
        usedWords.add(picked[1]);
        List<String> others = new ArrayList<>(WORDS.get(picked[0]));
        others.remove(picked[1]);
        return new String[] { picked[0], picked[1], others.get(random.nextInt(others.size())) };
    }

    // 단어가 minWords개 이상인 카테고리에서, 아직 안 나온 단어 하나를 {카테고리, 단어}로 고른다
    private String[] pickFrom(int minWords) {
        List<String[]> candidates = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : WORDS.entrySet()) {
            if (e.getValue().size() < minWords) {
                continue;
            }
            for (String w : e.getValue()) {
                if (!usedWords.contains(w)) {
                    candidates.add(new String[] { e.getKey(), w });
                }
            }
        }
        if (candidates.isEmpty()) {
            if (usedWords.isEmpty()) {
                // 조건에 맞는 카테고리가 아예 없음 (바보 모드인데 모든 카테고리 단어가 1개). 비워도 소용없어서 멈춘다
                throw new IllegalStateException("단어가 " + minWords + "개 이상인 카테고리가 없습니다");
            }
            usedWords.clear();
            return pickFrom(minWords);
        }
        return candidates.get(random.nextInt(candidates.size()));
    }

    /*
     * 라이어 카드 번호 (1 ~ cardCount).
     * 사람이 아니라 카드에 라이어를 정해 두는 이유: 누가 라이어가 될지는 각자 고른 카드로 정해지게 하려고.
     */
    public int assignLiar(int cardCount) {
        if (cardCount < 1) {
            throw new IllegalArgumentException("카드 수는 1 이상이어야 합니다: " + cardCount);
        }
        return random.nextInt(cardCount) + 1;
    }

    /*
     * 스파이 카드 번호. 라이어 카드와 겹치지 않는 1 ~ cardCount 중 하나.
     * 라이어 카드를 뺀 (cardCount - 1)장 중에서 고른 뒤 라이어 카드 뒤쪽은 한 칸 밀어 준다.
     * 겹치면 다시 뽑는 방식보다 횟수가 정해져 있고, 남은 카드가 모두 같은 확률로 나온다.
     */
    public int assignSpy(int cardCount, int liarCard) {
        if (cardCount < 2) {
            throw new IllegalArgumentException("스파이를 정하려면 카드가 2장 이상이어야 합니다: " + cardCount);
        }
        if (liarCard < 1 || liarCard > cardCount) {
            throw new IllegalArgumentException("라이어 카드 번호가 범위 밖입니다: " + liarCard);
        }
        int card = random.nextInt(cardCount - 1) + 1;
        return (card >= liarCard) ? card + 1 : card;
    }

    // ===================== 투표 · 정답 =====================

    /*
     * 일반·바보 모드 투표 집계.
     * 동점·무투표를 NONE 하나로 돌려주는 이유: 이 두 모드는 동점이면 재투표 없이 라이어 승리라서 누가 동점인지는 필요 없다.
     * @param votes 투표한 사람 → 지목한 사람 (투표 안 한 사람은 없다)
     * @return 최다 득표자 닉네임, 동점이거나 아무도 투표하지 않았으면 Protocol.NONE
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

    /*
     * 스파이 모드 투표 집계: 최다 득표자 "목록". 한 명이면 지목, 두 명 이상이면 동점.
     * 목록으로 돌려주는 이유: 스파이 모드는 동점자끼리 재투표하므로 동점자가 누구인지 알아야 한다.
     * 아무도 투표하지 않으면 후보 전원이 0표 동점이다 (4주차 회의: 무투표도 동점으로 보고 재투표).
     * 후보가 아닌 사람에게 간 표는 세지 않는다 (재투표 중에 나간 동점자에게 간 표 등).
     * @param candidates 이번 투표 후보 (첫 투표는 참가자 전원, 재투표는 동점자). 순서가 결과 순서가 된다
     * @param votes 투표한 사람 → 지목한 사람
     */
    public List<String> tallyVotes(List<String> candidates, Map<String, String> votes) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String c : candidates) {
            counts.put(c, 0);
        }
        if (votes != null) {
            for (String target : votes.values()) {
                if (counts.containsKey(target)) {
                    counts.merge(target, 1, Integer::sum);
                }
            }
        }
        int max = 0;
        for (int n : counts.values()) {
            max = Math.max(max, n);
        }
        List<String> top = new ArrayList<>();
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (e.getValue() == max) {
                top.add(e.getKey());
            }
        }
        return top;
    }

    // 사람별 득표수 (투표가 들어온 순서대로). 0표인 사람은 들어 있지 않다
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
     * 라이어 정답 판정. 바보 모드도 시민 단어가 정답이다.
     * 띄어쓰기·영어 대소문자를 무시하는 이유: "김치 찌개"처럼 뜻이 같은데 표기만 달라서 지는 일이 없게.
     * 시간 초과(null)와 빈 문자열은 오답.
     */
    public boolean checkGuess(String guess, String answer) {
        if (guess == null || answer == null) {
            return false;
        }
        String g = normalize(guess);
        return !g.isEmpty() && g.equals(normalize(answer));
    }

    // NFC로 맞추는 이유: 맥에서 입력한 한글은 자모가 풀린(NFD) 형태로 올 수 있어 눈으로는 같아도 equals가 다르다
    static String normalize(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFC);
        n = n.replaceAll("\\s+", "");
        return n.toLowerCase(Locale.ROOT);
    }

    // ===================== 점수 =====================

    /*
     * 일반·바보 모드 라운드 점수. 시민 승리면 라이어 빼고 각 +1, 라이어 승리면 라이어 +2.
     * 라이어가 나가서 목록에 없으면(liarName이 NONE 등) 남은 사람은 모두 시민으로 계산된다.
     * @param names 지금 남아 있는 참가자
     * @return 참가자 → 이번 라운드 점수 (0점인 사람도 들어 있다)
     */
    public Map<String, Integer> calcScores(List<String> names, String liarName, boolean liarWins) {
        return calcScores(names, liarName, null, liarWins ? Protocol.LIAR : Protocol.CITIZEN, false);
    }

    /*
     * 모드 공통 라운드 점수 (4주차 "스파이 모드 규칙 (확정)" 표).
     *   LIAR    라이어 +2, 스파이 +1
     *   CITIZEN 시민 각 +1
     *   SPY     스파이 적발: 시민 각 +1, 라이어가 정답을 맞혔으면 라이어 +1
     *   VOID    재투표까지 동점: 모두 0
     * "시민 +1"에 스파이를 넣지 않는 이유: 스파이는 라이어 편이라 라이어가 질 때 같이 점수를 받으면 안 된다.
     * 일반·바보 모드는 spyName이 null이라 위 표의 스파이 칸이 그냥 빠진다.
     * @param spyName 스파이 닉네임 (스파이 모드가 아니거나 스파이가 나갔으면 null 가능)
     * @param liarGuessed 스파이 적발 뒤 라이어가 정답을 맞혔는지 (result가 SPY일 때만 본다)
     */
    public Map<String, Integer> calcScores(List<String> names, String liarName, String spyName,
                                           String result, boolean liarGuessed) {
        Map<String, Integer> scores = new LinkedHashMap<>();
        for (String name : names) {
            boolean isLiar = name.equals(liarName);
            boolean isSpy = name.equals(spyName);
            boolean isCitizen = !isLiar && !isSpy;
            int point = 0;
            switch (result) {
                case Protocol.LIAR:
                    point = isLiar ? LIAR_WIN_POINT : (isSpy ? SPY_WIN_POINT : 0);
                    break;
                case Protocol.CITIZEN:
                    point = isCitizen ? CITIZEN_WIN_POINT : 0;
                    break;
                case Protocol.SPY:
                    if (isCitizen) {
                        point = CITIZEN_WIN_POINT;
                    } else if (isLiar && liarGuessed) {
                        point = LIAR_GUESS_POINT;
                    }
                    break;
                default:   // VOID
                    break;
            }
            scores.put(name, point);
        }
        return scores;
    }

    /*
     * 게임 승자: 최종 점수가 가장 높은 사람. 1등이 여럿이면 모두 승자.
     * 최고 점수가 0이면 승자가 없다고 본다 (모든 라운드가 무효였던 경우 전원이 "이긴" 것으로 세지 않게).
     * @param finalScores 끝까지 남은 참가자 → 최종 점수
     */
    public List<String> gameWinners(Map<String, Integer> finalScores) {
        int max = 0;
        for (int v : finalScores.values()) {
            max = Math.max(max, v);
        }
        List<String> winners = new ArrayList<>();
        if (max > 0) {
            for (Map.Entry<String, Integer> e : finalScores.entrySet()) {
                if (e.getValue() == max) {
                    winners.add(e.getKey());
                }
            }
        }
        return winners;
    }

    // ===================== 제시어 파일 =====================

    // 테스트에서 실제 단어 목록과 비교하려고 공개한다. 받은 쪽이 바꾸지 않는다는 약속으로만 쓴다
    public static Map<String, List<String>> getWords() {
        return WORDS;
    }

    /*
     * 제시어 파일을 읽는다. 실행 방법(IntelliJ, 이클립스, 명령 프롬프트)마다 실행 폴더가 달라서 여러 곳을 찾는다.
     *   1) 클래스와 같은 패키지의 words.txt (IntelliJ는 src 안의 txt를 실행 폴더로 같이 복사한다)
     *   2) 실행 폴더 기준 src/server/words.txt, 그다음 words.txt
     *   3) 모두 없으면 코드 안의 기본 단어 (파일 하나 때문에 서버가 못 뜨는 일이 없게)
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
