package bot;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import common.Protocol;

/*
 * LLM(Gemini)으로 말하고 투표하는 두뇌 (6주차, 최예린)
 *
 * 매번 LLM에 먼저 묻고, 실패·3초 초과·이상한 답이면 SimpleBrain 답을 쓴다.
 * 요청 수를 줄이려고 토론 한마디(chat)를 물을 때 투표할 사람도 같이 정해 두고,
 * 투표 단계(10초)에서는 정해 둔 답만 보낸다.
 */
public class GeminiBrain implements AIBrain {

    static final long ANSWER_MS = 3000;
    // 설명·토론·정답은 단계 시간이 10초 이상이라 조금 더 기다린다 (3초면 가끔 끊겼다, 12/15)
    static final long TALK_MS = 5000;
    private static final long TURN_QUEUE_MS = 3000;    // 설명 차례는 최소 10초라 앞 요청을 이만큼은 기다려도 된다
    private static final long CHAT_QUEUE_MS = 20_000;  // 자유 토론이 30초라 봇 여러 명이 순서대로 물어볼 수 있게
    private static final Pattern FIT_LABEL = Pattern.compile("(같이|함께)?\\s*맞는\\s*단어");
    private static final int MAX_LINE = 45;             // 지시는 30자, 조금 넘는 건 봐준다
    private static final int HISTORY = 20;              // 프롬프트가 길어지지 않게 최근 발언만 보낸다

    private final SimpleBrain backup;
    private final GeminiClient client;

    public GeminiBrain(String myNick, GeminiClient client) {
        this(new SimpleBrain(myNick), client);
    }

    public GeminiBrain(SimpleBrain backup, GeminiClient client) {
        this.backup = backup;
        this.client = client;
    }

    @Override
    public void onRole(String role, String wordOrCategory) {
        backup.onRole(role, wordOrCategory);
    }

    @Override
    public void onSpeech(String nickname, String text) {
        backup.onSpeech(nickname, text);
    }

    @Override
    public int pickCard(List<Integer> remaining) {
        return backup.pickCard(remaining);   // 카드는 운이라 LLM에 물을 이유가 없다
    }

    @Override
    public String speak() {
        String ask = "네 차례다. 한마디 해라. 앞사람이 한 말과 겹치지 않게.";
        List<String> others = sameCategoryWords();
        if (backup.isLiar() || others.isEmpty()) {
            String line = cleanLine(client.ask(system(), history() + ask, TURN_QUEUE_MS, TALK_MS));
            return line != null ? line : backup.speak();
        }
        /*
         * 같이 들어맞는 다른 단어를 직접 적게 한다. 그냥 "애매하게"라고만 하면
         * 영화관→팝콘처럼 대표 소품을 말해 라이어가 바로 맞혔다 (12/15 실제 키로 확인).
         */
        ask += "\n같은 카테고리의 다른 단어: " + String.join(", ", others)
                + "\n네 말은 제시어 말고도 이 중 두 개 이상에 그럴듯하게 들어맞아야 한다 (라이어가 하나로 좁히지 못하게). 비슷한 다른 단어를 적어도 된다."
                + "\n정확히 두 줄로만 답해라.\n말: 한마디\n같이 맞는 단어: 단어, 단어";
        String answer = client.ask(system(), history() + ask, TURN_QUEUE_MS, TALK_MS);
        if (answer == null) {
            return backup.speak();
        }
        /*
         * 모델이 "같이 맞는 단어:" 표시를 빼고 둘째 줄에 단어만 쓰거나, 두 줄을 한 줄로 붙이거나,
         * 목록에 없는 비슷한 단어(공연장 등)를 적을 때가 많았다 (12/15 실제 키로 확인).
         * 그래서 첫 줄 = 말, 나머지 = 단어로 보고, 목록에 없어도 제시어가 아닌 단어면 센다.
         */
        String plain = answer.replaceAll("[*#`]", "").trim();
        Matcher m = FIT_LABEL.matcher(plain);
        String said;
        String fitPart;
        if (m.find()) {
            said = plain.substring(0, m.start());
            fitPart = plain.substring(m.end());
        } else {
            int nl = plain.indexOf('\n');
            said = nl < 0 ? plain : plain.substring(0, nl);
            fitPart = nl < 0 ? "" : plain.substring(nl + 1);
        }
        said = said.replaceAll("[/\\s]+$", "");
        String word = backup.wordOrCategory();
        int fits = 0;
        for (String w : fitPart.split("[^가-힣a-zA-Z0-9]+")) {
            if (!w.isEmpty() && !w.equals(word) && !w.equals("단어")) {
                fits++;
            }
        }
        String line = cleanLine(said);
        // 스파이는 라이어를 도와야 해서 한 단어만 겹쳐도 된다
        int need = Protocol.SPY.equals(backup.role()) ? 1 : 2;
        if (line != null && fits < need) {
            log("같이 맞는 단어를 " + fits + "개만 적어서 버림: " + oneLine(answer));
            line = null;
        }
        return line != null ? line : backup.speak();
    }

    private List<String> sameCategoryWords() {
        String word = backup.wordOrCategory();
        String category = backup.hints().categoryOf(word);
        List<String> list = new ArrayList<>(category == null ? List.of() : backup.hints().wordsOf(category));
        list.remove(word);
        return list;
    }

    @Override
    public String chat() {
        List<String> others = backup.others();
        if (!others.isEmpty()) {
            // LLM은 말투가 다른 사람(대개 사람 플레이어)을 찍는 버릇이 있어서 봇끼리 한 사람만 몰아 찍었다 (12/17).
            // 라이어는 대상을 무작위로 정해 주고, 시민은 말투 말고 제시어와 맞는지로만 고르게 하고, 후보 순서도 섞는다
            java.util.Collections.shuffle(others);
            String target = backup.isLiar() ? backup.pickSuspect(others) : null;
            if (target != null) backup.setSuspect(target);
            String ask = "자유 토론 시간이다. 후보: " + String.join(", ", others) + "\n"
                    + (target != null ? "너는 들키지 않게 " + target + "님에게 의심을 돌려라."
                                      : "라이어로 가장 의심되는 사람 한 명을 골라라. " + FAIR)
                    + "\n정확히 두 줄로만 답해라. 말은 위 말투 규칙대로 짧게.\n의심: 닉네임\n말: 토론에서 할 한마디 (예: 민수님 말이 좀 뜬금없었어요.)";
            String answer = client.ask(system(), history() + ask, CHAT_QUEUE_MS, TALK_MS);
            if (answer != null) {
                String name = null;
                String line = null;
                for (String row : answer.split("\n")) {
                    String r = row.trim();
                    if (r.startsWith("의심")) {
                        name = matchName(afterColon(r), others);
                    } else if (r.startsWith("말")) {
                        line = cleanLine(afterColon(r));
                    }
                }
                if (target != null) {
                    name = target;
                    if (line != null && !line.contains(target)) line = null;   // 다른 사람을 짚었으면 대체 두뇌 문장으로
                }
                if (name != null) {
                    backup.setSuspect(name);
                }
                if (line != null) {
                    return line;
                }
            }
        }
        return backup.chat();
    }

    @Override
    public String vote(List<String> candidates) {
        String ready = backup.suspect();
        if (ready != null && candidates != null && candidates.contains(ready)) {
            return ready;
        }
        // 재투표처럼 정해 둔 사람이 후보에 없을 때만 새로 묻는다. 투표 시간이 짧아서 줄은 서지 않는다
        List<String> list = new ArrayList<>(candidates == null ? List.of() : candidates);
        list.remove(backup.myNick());
        if (backup.isLiar()) {
            return backup.vote(candidates);
        }
        java.util.Collections.shuffle(list);
        if (!list.isEmpty()) {
            String ask = "투표 시간이다. 후보: " + String.join(", ", list)
                    + "\n라이어로 가장 의심되는 사람 한 명의 닉네임만 답해라. " + FAIR;
            String name = matchName(client.ask(system(), history() + ask, 0, ANSWER_MS), list);
            if (name != null) {
                backup.setSuspect(name);
                return name;
            }
        }
        return backup.vote(candidates);
    }

    @Override
    public String guessWord() {
        String category = backup.wordOrCategory();
        List<String> words = backup.hints().wordsOf(category);
        String ask = "너는 라이어로 지목됐다. 지금까지 발언을 보고 제시어를 맞혀라."
                + (words.isEmpty() ? "" : "\n후보 단어: " + String.join(", ", words))
                + "\n단어 하나만 답해라.";
        String answer = client.ask(system(), history() + ask, TURN_QUEUE_MS, TALK_MS);
        if (answer != null) {
            String w = answer.trim().split("\\s+")[0].replaceAll("[^가-힣a-zA-Z0-9]", "");
            if (!w.isEmpty() && w.length() <= 20) {
                return w;
            }
        }
        return backup.guessWord();
    }

    @Override
    public void reset() {
        backup.reset();
    }

    /*
     * 역할별 지시. 바보 모드 라이어는 서버가 CITIZEN으로 보내 주므로 따로 다룰 필요가 없다.
     * 게임 내용(닉네임·발언·단어) 말고는 아무것도 보내지 않는다 (무료 등급은 구글이 내용을 볼 수 있어서).
     * 예시를 넣은 이유: 규칙만 주면 사전 풀이처럼 길고 정답이 뻔한 문장이 나와서 (12/15 실제 키로 확인).
     */
    // 설명이 짧거나 말투가 다르다는 이유만으로 사람 플레이어를 몰아 찍지 않게
    private static final String FAIR = "설명이 짧거나 말투가 다르다는 것만으로는 의심하지 마라. "
            + "제시어를 아는 네가 보기에 제시어와 안 맞거나 다른 단어를 말하는 듯한 사람을 골라라. "
            + "다들 맞는 말을 했으면 가장 애매했던 사람을 골라라.";

    String system() {
        String role = backup.role();
        String w = backup.wordOrCategory();
        StringBuilder sb = new StringBuilder();
        sb.append("너는 친구들과 라이어 게임을 하는 사람 '").append(backup.myNick()).append("'이다. ");
        sb.append("시민은 모두 같은 제시어를 받고 라이어는 카테고리만 안다. 돌아가며 제시어를 한마디씩 설명하고, 토론 뒤 라이어를 투표로 찾는다.\n");
        if (Protocol.LIAR.equals(role)) {
            sb.append("너는 라이어다. 카테고리는 '").append(w).append("'이고 제시어는 모른다. ");
            sb.append("앞사람들 말에 슬쩍 묻어가면서, 어느 단어에도 맞을 만한 말로 아는 척해라. 아직 아무도 말 안 했으면 카테고리 전체에 두루 맞는 말을 해라.\n");
        } else if (Protocol.SPY.equals(role)) {
            sb.append("너는 스파이다. 제시어는 '").append(w).append("'다. 라이어가 이기면 너도 이긴다. 라이어가 누군지는 모른다. ");
            sb.append("시민처럼 굴되 라이어가 눈치챌 수 있게 아주 살짝만 흘려라.\n");
        } else {
            sb.append("너는 시민이다. 제시어는 '").append(w).append("'다. ");
            sb.append("라이어가 듣고 바로 맞히면 시민이 진다. 제시어 하면 떠오르는 대표 특징·소품·소리·장면(예: 영화관→팝콘, 고양이→집사·우다다)은 쓰지 마라. ");
            sb.append("같은 카테고리의 다른 단어 두세 개에도 해당될 만큼 애매하지만, 제시어를 아는 사람은 '그럴 수 있지' 하고 고개를 끄덕일 말을 해라.\n");
        }
        sb.append("말투: 친구한테 하듯 짧은 구어체 존댓말 한마디. 15~30자. 설명문·사전식 정의·나열 금지. 특징은 하나만.\n");
        sb.append("좋은 예 (제시어 우산): 저는 이거 맨날 잃어버려요. / (라면): 밤늦게 자꾸 생각나요. / (축구): 어릴 때 운동장에서 많이 했어요.\n");
        sb.append("나쁜 예 (제시어 고양이): 집사와 함께 살며 발톱이 날카로운 작은 육식 동물이에요. (길고 정답이 뻔함)\n");
        sb.append("나쁜 예 (제시어 영화관): 옆 사람 팝콘 소리가 신경 쓰여요. (팝콘 하나로 바로 맞힘) → 좋은 예: 주말엔 미리 예약 안 하면 자리가 없어요.\n");
        sb.append("제시어 자체는 절대 말하지 마라. 따옴표나 설명 없이 말할 내용만 써라.");
        return sb.toString();
    }

    private String history() {
        List<String[]> all = backup.speeches();
        if (all.isEmpty()) {
            return "아직 아무도 말하지 않았다.\n";
        }
        StringBuilder sb = new StringBuilder("지금까지 발언:\n");
        for (String[] s : all.subList(Math.max(0, all.size() - HISTORY), all.size())) {
            sb.append("- ").append(s[0]).append(": \"").append(s[1]).append("\"\n");
        }
        return sb.toString();
    }

    /*
     * 한 줄로 다듬고 쓸 수 없는 답은 null.
     * 시민·스파이가 제시어를 그대로 말하면 라이어가 바로 맞히므로 버린다.
     */
    String cleanLine(String text) {
        if (text == null) {
            return null;
        }
        String line = null;
        for (String row : text.split("\n")) {
            if (!row.trim().isEmpty()) {
                line = row.trim();
                break;
            }
        }
        if (line == null) {
            return null;
        }
        if (line.matches("^말\\s*:.*")) {
            line = afterColon(line);
        }
        String me = backup.myNick();
        if (line.startsWith(me + ":")) {
            line = line.substring(me.length() + 1).trim();
        }
        line = line.replaceAll("^[-*\\s]+", "");
        line = line.replaceAll("^[\"'“”‘’]+|[\"'“”‘’]+$", "").replace(Protocol.SEP, " ").trim();
        if (line.isEmpty()) {
            return null;
        }
        String word = backup.wordOrCategory().replace(" ", "");
        if (!backup.isLiar() && !word.isEmpty() && line.replace(" ", "").contains(word)) {
            log("제시어를 말해서 버림: " + line);
            return null;
        }
        // 길게 늘어놓으면 사람 같지 않고 정답도 드러나서 버리고 대체 문장을 쓴다
        if (line.length() > MAX_LINE) {
            log(line.length() + "자라 길어서 버림: " + line);
            return null;
        }
        // 앞 사람 말을 그대로 따라 하면 티가 나서 버린다
        if (backup.alreadySaid(line)) {
            log("앞에서 나온 말과 같아서 버림: " + line);
            return null;
        }
        return line;
    }

    // "봇 탐정2님" 처럼 꾸며 답해도 찾을 수 있게, 후보 중 답에 들어 있는 가장 긴 이름을 고른다
    static String matchName(String answer, List<String> candidates) {
        if (answer == null) {
            return null;
        }
        String best = null;
        for (String c : candidates) {
            if (answer.contains(c) && (best == null || c.length() > best.length())) {
                best = c;
            }
        }
        return best;
    }

    // 왜 대체 문장이 나갔는지 서버 창에서 보이게 한다 (발표 전에 프롬프트를 고칠 때 필요)
    private static void log(String msg) {
        System.out.println("[봇 두뇌] " + msg);
    }

    private static String oneLine(String s) {
        return s.replace("\n", " / ").trim();
    }

    private static String afterColon(String row) {
        int i = row.indexOf(':');
        return i < 0 ? row : row.substring(i + 1).trim();
    }
}
