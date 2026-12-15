package bot;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

/*
 * Gemini API 호출 (6주차, 최예린)
 *
 * 무료 등급만 쓴다. 외부 라이브러리 없이 java.net.http로 보내고 JSON도 직접 만든다/읽는다.
 * 봇이 여러 명이어도 이 객체 하나를 같이 써서 요청 간격을 지킨다 (BrainFactory가 하나만 만든다).
 * 실패하면 예외 대신 null을 돌려주고, 부른 쪽이 대체 두뇌로 넘어간다.
 */
public class GeminiClient {

    public static final String DEFAULT_MODEL = "gemini-3.1-flash-lite";   // 12/14 기준 무료 등급이 있는 모델
    public static final String DEFAULT_URL = "https://generativelanguage.googleapis.com/v1beta/models/";
    public static final long DEFAULT_GAP_MS = 4000;     // 분당 15회 안쪽으로 맞추려고
    private static final long COOLDOWN_MS = 60_000;     // 429(한도 초과)를 받으면 1분은 LLM을 쉬고 대체 두뇌만 쓴다

    private final String apiKey;
    private final String model;
    private final String baseUrl;
    private final long gapMs;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    private long nextFreeAt;     // 다음 요청을 보내도 되는 시각
    private long blockedUntil;
    private volatile boolean sendThinkingLevel = true;   // 모델이 이 설정을 모르면 한 번 실패한 뒤 빼고 보낸다
    private int requestCount;

    public GeminiClient(String apiKey, String model) {
        this(apiKey, model, DEFAULT_URL, DEFAULT_GAP_MS);
    }

    // 테스트에서 가짜 서버 주소와 간격 0을 넣으려고 연다
    public GeminiClient(String apiKey, String model, String baseUrl, long gapMs) {
        this.apiKey = apiKey;
        this.model = (model == null || model.isEmpty()) ? DEFAULT_MODEL : model;
        this.baseUrl = baseUrl;
        this.gapMs = gapMs;
    }

    /*
     * api_key.txt 읽기. 첫 줄 = 키, "model=이름" 줄이 있으면 모델을 바꾼다 (# 줄은 무시).
     * 파일이 없거나 키가 비어 있으면 null (= LLM 없이 대체 두뇌만 쓴다).
     */
    public static GeminiClient fromKeyFile(String path) {
        return fromKeyFile(path, DEFAULT_GAP_MS);
    }

    // 테스트에서 진짜 Gemini에 연달아 물어보려고 간격을 바꿀 수 있게 한다
    public static GeminiClient fromKeyFile(String path, long gapMs) {
        try {
            String key = null;
            String model = null;
            for (String line : Files.readAllLines(Path.of(path), StandardCharsets.UTF_8)) {
                line = line.replace("﻿", "").trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                if (line.startsWith("model=")) {
                    model = line.substring(6).trim();
                } else if (key == null) {
                    key = line;
                }
            }
            return (key == null || key.isEmpty()) ? null : new GeminiClient(key, model, DEFAULT_URL, gapMs);
        } catch (IOException e) {
            return null;
        }
    }

    public String model() {
        return model;
    }

    public synchronized int requestCount() {
        return requestCount;
    }

    /*
     * 한 번 물어보고 답 글자만 돌려준다.
     * @param queueMs 앞 요청 때문에 기다려도 되는 최대 시간 (넘으면 보내지 않고 null)
     * @param timeoutMs 보내고 나서 답을 기다리는 최대 시간
     */
    public String ask(String system, String prompt, long queueMs, long timeoutMs) {
        long wait;
        synchronized (this) {
            long now = System.currentTimeMillis();
            if (now < blockedUntil) {
                return null;
            }
            long slot = Math.max(now, nextFreeAt);
            wait = slot - now;
            if (wait > queueMs) {
                return null;
            }
            nextFreeAt = slot + gapMs;   // 자리를 먼저 잡아 두고 잠금 밖에서 기다린다 (다른 봇이 막히지 않게)
            requestCount++;
        }
        try {
            if (wait > 0) {
                Thread.sleep(wait);
            }
            boolean thinking = sendThinkingLevel;
            HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + model + ":generateContent"))
                    .timeout(Duration.ofMillis(timeoutMs))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .header("x-goog-api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(body(system, prompt, thinking), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int code = res.statusCode();
            if (code == 200) {
                return extractText(res.body());
            }
            if (code == 429) {
                synchronized (this) {
                    blockedUntil = System.currentTimeMillis() + COOLDOWN_MS;
                }
                log("무료 한도 초과(429), 1분 동안 대체 두뇌를 씁니다");
            } else if (code == 400 && thinking && res.body().contains("thinking")) {
                sendThinkingLevel = false;
                log("모델이 thinkingLevel을 지원하지 않아 다음부터 빼고 보냅니다");
            } else {
                log("응답 코드 " + code);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | IllegalArgumentException e) {
            log("요청 실패: " + e.getClass().getSimpleName());   // 키가 메시지에 섞일 수 있어서 내용은 찍지 않는다
        }
        return null;
    }

    // 생각(thinking)을 최소로 두는 이유: 3초 안에 답을 받아야 해서
    static String body(String system, String prompt, boolean thinkingLevel) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"systemInstruction\":{\"parts\":[{\"text\":\"").append(escape(system)).append("\"}]},");
        sb.append("\"contents\":[{\"role\":\"user\",\"parts\":[{\"text\":\"").append(escape(prompt)).append("\"}]}],");
        sb.append("\"generationConfig\":{\"temperature\":1.0,\"maxOutputTokens\":512");
        if (thinkingLevel) {
            sb.append(",\"thinkingConfig\":{\"thinkingLevel\":\"minimal\"}");
        }
        sb.append("}}");
        return sb.toString();
    }

    public static String escape(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.toString();
    }

    /*
     * 응답에서 candidates 아래 "text" 값만 이어 붙인다. 전체 JSON을 해석하지 않는 이유:
     * 필요한 건 답 글자 하나뿐이고, 직접 만든 파서가 작을수록 틀릴 곳이 적어서.
     */
    public static String extractText(String json) {
        int start = json.indexOf("\"candidates\"");
        if (start < 0) {
            return null;
        }
        StringBuilder out = new StringBuilder();
        int i = start;
        while ((i = json.indexOf("\"text\"", i)) >= 0) {
            int colon = skipSpaces(json, i + 6);
            if (colon >= json.length() || json.charAt(colon) != ':') {
                i += 6;
                continue;
            }
            int quote = skipSpaces(json, colon + 1);
            if (quote >= json.length() || json.charAt(quote) != '"') {
                i = quote;
                continue;
            }
            int[] end = new int[1];
            out.append(readString(json, quote, end));
            i = end[0];
        }
        return out.length() == 0 ? null : out.toString();
    }

    private static int skipSpaces(String s, int i) {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) {
            i++;
        }
        return i;
    }

    // quote 위치의 문자열을 읽고, 닫는 따옴표 다음 위치를 end[0]에 남긴다
    static String readString(String s, int quote, int[] end) {
        StringBuilder sb = new StringBuilder();
        int i = quote + 1;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '"') {
                end[0] = i + 1;
                return sb.toString();
            }
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(i + 1);
                switch (n) {
                    case 'n': sb.append('\n'); break;
                    case 't': sb.append('\t'); break;
                    case 'r': sb.append('\r'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'u':
                        if (i + 6 <= s.length()) {
                            sb.append((char) Integer.parseInt(s.substring(i + 2, i + 6), 16));
                            i += 4;
                        }
                        break;
                    default: sb.append(n);   // \" \\ \/
                }
                i += 2;
                continue;
            }
            sb.append(c);
            i++;
        }
        end[0] = s.length();
        return sb.toString();
    }

    private static void log(String msg) {
        System.out.println("[봇 두뇌] " + msg);
    }
}
