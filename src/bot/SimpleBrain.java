package bot;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import common.Protocol;

/*
 * 규칙만으로 움직이는 대체 두뇌 (6주차, 최예린)
 * API 키가 없거나 LLM이 실패·지연될 때 쓰고, 라운드 상태(역할·발언 기록)도 여기서 관리한다.
 * GeminiBrain도 상태를 따로 두지 않고 이 객체 것을 같이 쓴다 (두 곳 기록이 어긋나지 않게).
 */
public class SimpleBrain implements AIBrain {

    private static final String[] CITIZEN_LINES = {
        "저는 이거 생각보다 자주 봐요.", "평소에 익숙한 거라 설명하기 어렵네요.", "아마 다들 한 번쯤은 겪어 봤을 거예요."
    };
    private static final String[] LIAR_LINES = {
        "저는 이거 꽤 좋아하는 편이에요.", "생각보다 주변에서 쉽게 볼 수 있어요.", "사람마다 느낌이 조금 다를 것 같아요."
    };
    private static final String[] SUSPECT_LINES = {
        "%s님 설명이 좀 애매했어요.", "%s님은 너무 두루뭉술하게 말한 것 같아요.", "%s님 말만 다른 분들이랑 결이 달랐어요."
    };
    private static final String[] NEUTRAL_LINES = {
        "다들 비슷하게 말해서 헷갈리네요.", "아직은 잘 모르겠어요. 한 번 더 들어 보고 싶어요."
    };

    private final String myNick;
    private final Hints hints;
    private final Random random;

    private String role = Protocol.CITIZEN;
    private String wordOrCategory = "";
    private final List<String[]> speeches = new ArrayList<>();      // {닉네임, 내용}
    private final Set<String> others = new LinkedHashSet<>();       // 이번 라운드에 말한 다른 사람
    private final Set<String> usedLines = new HashSet<>();
    private String suspect;

    public SimpleBrain(String myNick) {
        this(myNick, Hints.get(), new Random());
    }

    public SimpleBrain(String myNick, Hints hints, Random random) {
        this.myNick = myNick;
        this.hints = hints;
        this.random = random;
    }

    @Override
    public synchronized void onRole(String role, String wordOrCategory) {
        this.role = (role == null) ? Protocol.CITIZEN : role;
        this.wordOrCategory = (wordOrCategory == null) ? "" : wordOrCategory.trim();
        speeches.clear();
        others.clear();
        usedLines.clear();
        suspect = null;
    }

    @Override
    public synchronized void onSpeech(String nickname, String text) {
        if (nickname == null || text == null) {
            return;
        }
        speeches.add(new String[] { nickname, text });
        if (!nickname.equals(myNick)) {
            others.add(nickname);
        }
    }

    @Override
    public int pickCard(List<Integer> remaining) {
        if (remaining == null || remaining.isEmpty()) {
            return 1;
        }
        return remaining.get(random.nextInt(remaining.size()));
    }

    @Override
    public synchronized String speak() {
        if (isLiar()) {
            return pickUnused(hints.vagueOf(wordOrCategory), LIAR_LINES);
        }
        List<String> own = hints.hintsOf(wordOrCategory);
        if (!own.isEmpty()) {
            return pickUnused(own, CITIZEN_LINES);
        }
        // 힌트 파일에 없는 단어면 카테고리 공통 문장이라도 쓴다
        String category = hints.categoryOf(wordOrCategory);
        return pickUnused(category == null ? List.of() : hints.vagueOf(category), CITIZEN_LINES);
    }

    @Override
    public synchronized String chat() {
        if (suspect == null) {
            suspect = chooseSuspect(new ArrayList<>(others));
        }
        List<String> lines = new ArrayList<>();
        if (suspect == null) {
            lines.addAll(List.of(NEUTRAL_LINES));
        } else {
            for (String f : SUSPECT_LINES) {
                lines.add(String.format(f, suspect));
            }
        }
        return pickUnused(lines, lines.toArray(new String[0]));
    }

    @Override
    public synchronized String vote(List<String> candidates) {
        List<String> list = withoutMe(candidates);
        if (list.isEmpty()) {
            return (candidates == null || candidates.isEmpty()) ? "" : candidates.get(0);
        }
        if (suspect != null && list.contains(suspect)) {
            return suspect;
        }
        return chooseSuspect(list);
    }

    @Override
    public synchronized String guessWord() {
        List<String> words = hints.wordsOf(wordOrCategory);
        if (words.isEmpty()) {
            return "모르겠어요";
        }
        String all = othersText();
        String best = null;
        double bestScore = -1;
        for (String w : words) {
            double s = hints.closeness(all, w) + random.nextDouble() * 0.001;   // 동점이면 무작위
            if (s > bestScore) {
                bestScore = s;
                best = w;
            }
        }
        return best;
    }

    @Override
    public synchronized void reset() {
        onRole(Protocol.CITIZEN, "");
    }

    /*
     * 시민은 내 제시어와 가장 동떨어진 말을 한 사람을 의심한다.
     * 스파이는 라이어 편이라 가장 의심스러운 사람은 피해서 고르고, 라이어는 아무나 지목한다.
     */
    private String chooseSuspect(List<String> list) {
        if (list.isEmpty()) {
            return null;
        }
        if (isLiar()) {
            return list.get(random.nextInt(list.size()));
        }
        String farthest = null;
        double low = Double.MAX_VALUE;
        for (String nick : list) {
            double s = closenessOf(nick) + random.nextDouble() * 0.001;
            if (s < low) {
                low = s;
                farthest = nick;
            }
        }
        if (Protocol.SPY.equals(role) && list.size() > 1) {
            List<String> rest = new ArrayList<>(list);
            rest.remove(farthest);
            return rest.get(random.nextInt(rest.size()));
        }
        return farthest;
    }

    private double closenessOf(String nick) {
        double best = 0;
        for (String[] s : speeches) {
            if (s[0].equals(nick)) {
                best = Math.max(best, hints.closeness(s[1], wordOrCategory));
            }
        }
        return best;
    }

    private String pickUnused(List<String> first, String[] backup) {
        List<String> pool = new ArrayList<>();
        for (String s : first) {
            if (!usedLines.contains(s) && !alreadySaid(s)) {
                pool.add(s);
            }
        }
        if (pool.isEmpty()) {
            for (String s : backup) {
                if (!usedLines.contains(s) && !alreadySaid(s)) {
                    pool.add(s);
                }
            }
        }
        if (pool.isEmpty()) {
            pool.add(backup[random.nextInt(backup.length)]);
        }
        String line = pool.get(random.nextInt(pool.size()));
        usedLines.add(line);
        return line.endsWith(".") || line.endsWith("?") || line.endsWith("!") ? line : line + ".";
    }

    /*
     * 이번 라운드에 누가 이미 한 말과 (거의) 같은지.
     * 봇끼리 같은 제시어·같은 힌트 목록을 받아서 두 봇이 똑같은 말을 하는 일이 있었다 (12/16).
     */
    synchronized boolean alreadySaid(String line) {
        String t = line.replaceAll("[^가-힣a-zA-Z0-9]", "");
        for (String[] s : speeches) {
            String said = s[1].replaceAll("[^가-힣a-zA-Z0-9]", "");
            if (t.equals(said) || Hints.overlap(line, s[1]) >= 0.7) {
                return true;
            }
        }
        return false;
    }

    private List<String> withoutMe(List<String> candidates) {
        List<String> list = new ArrayList<>();
        if (candidates != null) {
            for (String c : candidates) {
                if (c != null && !c.equals(myNick)) {
                    list.add(c);
                }
            }
        }
        return list;
    }

    private String othersText() {
        StringBuilder sb = new StringBuilder();
        for (String[] s : speeches) {
            if (!s[0].equals(myNick)) {
                sb.append(s[1]).append(' ');
            }
        }
        return sb.toString();
    }

    // ===== GeminiBrain이 같은 상태를 보려고 쓰는 것들 =====

    String myNick() {
        return myNick;
    }

    synchronized String role() {
        return role;
    }

    synchronized String wordOrCategory() {
        return wordOrCategory;
    }

    boolean isLiar() {
        return Protocol.LIAR.equals(role());
    }

    synchronized List<String[]> speeches() {
        return new ArrayList<>(speeches);
    }

    synchronized List<String> others() {
        return new ArrayList<>(others);
    }

    synchronized String suspect() {
        return suspect;
    }

    // 라이어 봇이 누구에게 의심을 돌릴지는 LLM에 맡기지 않고 여기서 무작위로 정한다
    synchronized String pickSuspect(List<String> list) {
        return chooseSuspect(withoutMe(list));
    }

    synchronized void setSuspect(String nick) {
        suspect = nick;
    }

    Hints hints() {
        return hints;
    }
}
