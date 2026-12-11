package server;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import common.Protocol;

/*
 * 바보·스파이 모드 판정 (4주차, 조현규 임시 버전)
 *
 * 4주차 일정에서 판정은 예린 GameRules 담당(pickWordPair, 스파이 고르기, tallyVotes·calcScores 확장)이다.
 * Game을 먼저 완성해 테스트하려고 같은 역할의 함수를 따로 만들어 둔 것이고,
 * 예린 버전이 오면 Game에서 부르는 곳을 GameRules로 바꾸고 이 파일은 지운다.
 * GameRules를 직접 고치지 않은 이유: 예린이 같은 파일을 고치는 중이라 합칠 때 충돌이 나지 않게.
 *
 * 게임 하나에 하나 (Game이 만든다). Game의 잠금 안에서만 불리므로 여러 스레드가 동시에 쓰지 않는다.
 */
public class ModeRules {

    // 스파이 모드 점수 (4주차 "스파이 모드 규칙 (확정)" 표)
    public static final int LIAR_WIN_POINT = GameRules.LIAR_WIN_POINT;       // 라이어 승리: 라이어 +2
    public static final int SPY_WIN_POINT = 1;                               // 라이어 승리: 스파이 +1
    public static final int CITIZEN_WIN_POINT = GameRules.CITIZEN_WIN_POINT; // 시민 승리·스파이 적발: 시민 각 +1
    public static final int LIAR_GUESS_POINT = 1;                            // 스파이 적발 후 라이어가 정답: 라이어 +1

    private final Random random;
    private final Set<String> usedWords = new HashSet<>();   // 이번 게임에서 이미 나온 시민 단어

    public ModeRules() {
        this(new Random());
    }

    public ModeRules(Random random) {
        this.random = random;
    }

    /*
     * 바보 모드 제시어: 같은 카테고리에서 서로 다른 단어 두 개.
     * 시민 단어는 같은 게임에서 다시 나오지 않게 한다 (pickWord와 같은 규칙).
     * @return {카테고리, 시민 단어, 라이어가 받을 단어}
     */
    public String[] pickWordPair() {
        List<String[]> candidates = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : GameRules.getWords().entrySet()) {
            if (e.getValue().size() < 2) {
                continue;   // 단어가 하나뿐인 카테고리는 라이어 단어를 따로 줄 수 없다
            }
            for (String w : e.getValue()) {
                if (!usedWords.contains(w)) {
                    candidates.add(new String[] { e.getKey(), w });
                }
            }
        }
        if (candidates.isEmpty()) {
            usedWords.clear();
            return pickWordPair();
        }
        String[] picked = candidates.get(random.nextInt(candidates.size()));
        List<String> others = new ArrayList<>(GameRules.getWords().get(picked[0]));
        others.remove(picked[1]);
        usedWords.add(picked[1]);
        return new String[] { picked[0], picked[1], others.get(random.nextInt(others.size())) };
    }

    // 스파이 카드 번호: 라이어 카드와 겹치지 않게 1 ~ cardCount 중 하나
    public int assignSpy(int cardCount, int liarCard) {
        if (cardCount < 2) {
            throw new IllegalArgumentException("스파이를 정하려면 카드가 2장 이상이어야 합니다: " + cardCount);
        }
        int card = random.nextInt(cardCount - 1) + 1;
        return (card >= liarCard) ? card + 1 : card;
    }

    /*
     * 최다 득표자 목록. 한 명이면 지목, 두 명 이상이면 동점.
     * 아무도 투표하지 않으면 후보 전원이 0표 동점이다 (4주차 회의: 무투표도 동점으로 보고 재투표).
     * @param candidates 이번 투표의 후보 닉네임 (첫 투표는 참가자 전원, 재투표는 동점자)
     * @param votes 투표한 사람 → 지목한 사람
     */
    public List<String> topVoted(List<String> candidates, Map<String, String> votes) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String c : candidates) {
            counts.put(c, 0);
        }
        for (String target : votes.values()) {
            if (counts.containsKey(target)) {
                counts.merge(target, 1, Integer::sum);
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

    /*
     * 스파이 모드 라운드 점수. "시민 +1"에 스파이는 들어가지 않는다.
     * @param result 승리팀 값: LIAR / CITIZEN / SPY(스파이 적발) / VOID
     * @param liarGuessed 스파이 적발 뒤 라이어가 정답을 맞혔는지 (SPY일 때만 의미 있음)
     * @return 참가자 닉네임 → 이번 라운드 점수 (0점 포함). 나간 라이어·스파이는 names에 없으므로 점수도 없다
     */
    public Map<String, Integer> calcSpyScores(List<String> names, String liarName, String spyName,
                                              String result, boolean liarGuessed) {
        Map<String, Integer> scores = new LinkedHashMap<>();
        for (String name : names) {
            boolean isLiar = name.equals(liarName);
            boolean isSpy = name.equals(spyName);
            int point = 0;
            switch (result) {
                case Protocol.LIAR:
                    point = isLiar ? LIAR_WIN_POINT : (isSpy ? SPY_WIN_POINT : 0);
                    break;
                case Protocol.CITIZEN:
                    point = (isLiar || isSpy) ? 0 : CITIZEN_WIN_POINT;
                    break;
                case Protocol.SPY:
                    if (isLiar) {
                        point = liarGuessed ? LIAR_GUESS_POINT : 0;
                    } else if (!isSpy) {
                        point = CITIZEN_WIN_POINT;
                    }
                    break;
                default:   // VOID
                    break;
            }
            scores.put(name, point);
        }
        return scores;
    }
}
