package bot;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/*
 * hints.txt 읽기 (6주차, 최예린)
 * LLM 없이도 봇이 그럴듯하게 말하고, 라이어 봇이 정답을 고를 후보를 알게 하려고 둔다.
 */
public class Hints {

    private static final String FILE = "hints.txt";
    private static Hints shared;

    private final Map<String, List<String>> wordsByCategory = new LinkedHashMap<>();
    private final Map<String, List<String>> hintsByWord = new HashMap<>();
    private final Map<String, String> categoryByWord = new HashMap<>();
    private final Map<String, List<String>> vagueByCategory = new HashMap<>();

    // 봇이 여러 명이어도 파일은 한 번만 읽는다
    public static synchronized Hints get() {
        if (shared == null) {
            shared = load();
        }
        return shared;
    }

    // words.txt와 같은 순서로 찾는다 (실행 방법마다 실행 폴더가 달라서)
    private static Hints load() {
        try (InputStream in = Hints.class.getResourceAsStream(FILE)) {
            if (in != null) {
                return parse(in);
            }
        } catch (IOException e) {
            // 다음 위치에서 찾는다
        }
        for (String path : new String[] { "src/bot/" + FILE, FILE }) {
            try (InputStream in = new FileInputStream(path)) {
                return parse(in);
            } catch (IOException e) {
                // 다음 위치
            }
        }
        System.out.println("[봇 두뇌] " + FILE + "을 찾지 못해 기본 문장만 씁니다");
        return new Hints();
    }

    public static Hints parse(InputStream in) throws IOException {
        Hints h = new Hints();
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String category = null;
        String line;
        while ((line = reader.readLine()) != null) {
            line = line.replace("﻿", "").trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("[") && line.endsWith("]")) {
                category = line.substring(1, line.length() - 1).trim();
                h.wordsByCategory.putIfAbsent(category, new ArrayList<>());
                continue;
            }
            int colon = line.indexOf(':');
            if (category == null || colon < 1) {
                continue;
            }
            String key = line.substring(0, colon).trim();
            List<String> texts = splitHints(line.substring(colon + 1));
            if (key.equals("*")) {
                h.vagueByCategory.put(category, texts);
            } else {
                h.wordsByCategory.get(category).add(key);
                h.hintsByWord.put(key, texts);
                h.categoryByWord.put(key, category);
            }
        }
        return h;
    }

    private static List<String> splitHints(String s) {
        List<String> list = new ArrayList<>();
        for (String part : s.split("/")) {
            if (!part.trim().isEmpty()) {
                list.add(part.trim());
            }
        }
        return list;
    }

    public List<String> hintsOf(String word) {
        return hintsByWord.getOrDefault(word, Collections.emptyList());
    }

    public List<String> wordsOf(String category) {
        return wordsByCategory.getOrDefault(category, Collections.emptyList());
    }

    public List<String> vagueOf(String category) {
        return vagueByCategory.getOrDefault(category, Collections.emptyList());
    }

    public String categoryOf(String word) {
        return categoryByWord.get(word);
    }

    public Set<String> categories() {
        return wordsByCategory.keySet();
    }

    /*
     * 단어와 힌트를 합친 글이 말과 얼마나 겹치는지 (0~1).
     * 한국어는 띄어쓰기·어미가 제각각이라 단어 대신 두 글자 묶음으로 비교한다.
     */
    public double closeness(String speech, String word) {
        StringBuilder ref = new StringBuilder(word);
        for (String hint : hintsOf(word)) {
            ref.append(' ').append(hint);
        }
        return overlap(speech, ref.toString());
    }

    public static double overlap(String text, String ref) {
        Set<String> a = bigrams(text);
        if (a.isEmpty()) {
            return 0;
        }
        Set<String> b = bigrams(ref);
        int same = 0;
        for (String g : a) {
            if (b.contains(g)) {
                same++;
            }
        }
        return (double) same / a.size();
    }

    // 흔한 어미("해요", "에요")까지 겹쳐서 다 비슷해 보이는 걸 막으려고 뺀다
    private static final Set<String> COMMON = new HashSet<>(List.of(
            "해요", "에요", "예요", "어요", "아요", "이에", "있어", "거예", "이요", "는데", "니다", "습니", "같아", "같은"));

    private static Set<String> bigrams(String s) {
        String t = s.replaceAll("[^가-힣a-zA-Z0-9]", "");
        Set<String> set = new HashSet<>();
        for (int i = 0; i + 2 <= t.length(); i++) {
            String g = t.substring(i, i + 2);
            if (!COMMON.contains(g)) {
                set.add(g);
            }
        }
        return set;
    }
}
