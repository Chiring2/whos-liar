package server;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.Map;

/**
 * 계정 파일 관리, 회원가입, 로그인 확인을 담당한다. (최예린)
 *
 * 역할 나눔
 *  - 닉네임·비밀번호 형식 검사, 중복 접속 확인 → 서버(ClientHandler, Server.addOnline)
 *  - 회원가입(계정 등록), 로그인(비밀번호 확인), 계정 파일 저장·불러오기 → 여기
 *
 * 비밀번호는 원문을 저장하지 않고, 계정마다 다른 솔트를 붙인 SHA-256 해시값만 저장한다. (Account 참고)
 * 계정 파일 형식: 한 줄에 "닉네임:솔트:해시값" (닉네임에 : 는 쓸 수 없어서 안전)
 *
 * 로그인 실패 제한: 같은 닉네임으로 비밀번호를 MAX_FAILS번 연속 틀리면 잠시 로그인을 막는다.
 * 닉네임은 대소문자를 구분한다. (Abc 와 abc 는 서로 다른 계정)
 *
 * [서버에서 쓰는 법] 두 함수 모두 성공이면 null, 실패면 클라이언트에 보낼 사유를 돌려준다.
 *   String error = accountManager.register(nick, pw);  // /REGISTER 처리
 *   String error = accountManager.login(nick, pw);     // /LOGIN 처리 (가입한 닉네임만, 자동 등록 없음)
 *
 * 두 함수 모두 synchronized: 여러 클라이언트 스레드가 동시에 불러도 한 번에 하나씩 처리한다.
 * (같은 닉네임으로 두 명이 동시에 가입하거나, 계정 파일에 동시에 쓰는 일을 막기 위해)
 */
public class AccountManager {

    public static final String ERR_DUPLICATE = "이미 사용 중인 닉네임입니다";
    public static final String ERR_SAVE = "서버 오류로 가입에 실패했습니다";
    public static final String ERR_NO_ACCOUNT = "존재하지 않는 닉네임입니다";
    public static final String ERR_WRONG_PW = "비밀번호가 틀렸습니다";
    public static final String ERR_LOCKED = "비밀번호를 여러 번 틀려 잠시 로그인할 수 없습니다";

    public static final int MAX_FAILS = 5;            // 연속으로 틀릴 수 있는 횟수
    public static final long LOCK_MILLIS = 30_000;    // 잠금 시간 (30초)

    private final String filePath;
    private final long lockMillis;
    private final Map<String, Account> accounts = new HashMap<>(); // 닉네임 → 계정 (대소문자 구분)
    private final Map<String, Attempt> attempts = new HashMap<>(); // 닉네임 → 로그인 실패 기록

    /** 로그인 실패 기록: 연속 실패 횟수와 잠금이 풀리는 시각 */
    private static class Attempt {
        int fails = 0;
        long lockedUntil = 0;
    }

    public AccountManager(String filePath) {
        this(filePath, LOCK_MILLIS);
    }

    /** 잠금 시간을 바꿔서 만든다. (테스트에서 짧게 줄여 쓰려고) */
    public AccountManager(String filePath, long lockMillis) {
        this.filePath = filePath;
        this.lockMillis = lockMillis;
        load();
    }

    // ===================== 회원가입 · 로그인 =====================

    /**
     * 회원가입. 처음 보는 닉네임이면 등록하고 파일에 저장한다.
     * 형식 검사(닉네임·비밀번호 규칙)는 서버가 먼저 하고 부른다.
     *
     * @return 성공 null / 실패 "이미 사용 중인 닉네임입니다" 또는 "서버 오류로 가입에 실패했습니다"
     */
    public synchronized String register(String nickname, String password) {
        if (accounts.containsKey(nickname)) {
            return ERR_DUPLICATE;
        }

        Account newAccount = Account.create(nickname, password); // 계정마다 새 솔트
        try {
            appendToFile(newAccount); // 파일 저장에 성공해야 등록 완료 (실패하면 메모리에도 안 넣음)
        } catch (IOException e) {
            Server.log("[계정] 파일 저장 실패: " + e.getMessage());
            return ERR_SAVE;
        }
        accounts.put(nickname, newAccount);
        Server.log("[계정] 회원가입: " + nickname);
        return null;
    }

    /**
     * 로그인 확인. 가입한 닉네임이고 비밀번호가 맞는지만 본다. (자동 등록 없음)
     * 같은 닉네임으로 비밀번호를 MAX_FAILS번 연속 틀리면 lockMillis 동안 맞는 비밀번호로도 로그인할 수 없다.
     * (가입하지 않은 닉네임은 기록하지 않는다. 아무 닉네임이나 보내서 기록이 쌓이는 것을 막기 위해)
     *
     * @return 성공 null / 실패 "존재하지 않는 닉네임입니다", "비밀번호가 틀렸습니다",
     *         "비밀번호를 여러 번 틀려 잠시 로그인할 수 없습니다 (N초 후 다시 시도)"
     */
    public synchronized String login(String nickname, String password) {
        Account account = accounts.get(nickname);
        if (account == null) {
            return ERR_NO_ACCOUNT;
        }

        Attempt attempt = attempts.computeIfAbsent(nickname, k -> new Attempt());
        long now = System.currentTimeMillis();

        // 잠금 중이면 비밀번호를 확인하지 않고 바로 거절
        if (attempt.lockedUntil > now) {
            long seconds = (attempt.lockedUntil - now + 999) / 1000;
            return ERR_LOCKED + " (" + seconds + "초 후 다시 시도)";
        }

        if (!account.matches(password)) {
            attempt.fails++;
            if (attempt.fails >= MAX_FAILS) {
                attempt.fails = 0;
                attempt.lockedUntil = now + lockMillis;
                Server.log("[계정] " + nickname + " 로그인 " + MAX_FAILS + "회 실패 → 잠금");
            }
            return ERR_WRONG_PW;
        }

        attempts.remove(nickname); // 성공하면 실패 기록 초기화
        return null;
    }

    /** 등록된 계정 수 (테스트·로그용) */
    public synchronized int size() {
        return accounts.size();
    }

    // ===================== 비밀번호 해시 =====================

    /** 문자열을 SHA-256 해시값(16진수 64글자)으로 바꾼다. */
    static String sha256(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            // SHA-256은 자바에 항상 들어 있어서 실제로는 발생하지 않음
            throw new RuntimeException(e);
        }
    }

    // ===================== 파일 저장 · 불러오기 =====================

    /** 서버 시작 시 계정 파일을 읽어 accounts에 채운다. 파일이 없으면 빈 상태로 시작. */
    private void load() {
        File file = new File(filePath);
        if (!file.exists()) {
            Server.log("[계정] 계정 파일 없음. 새로 시작");
            return;
        }

        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            int skipped = 0; // 읽을 수 없는 줄 수
            while ((line = in.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                Account a = Account.fromLine(trimmed);
                if (a != null) {
                    accounts.put(a.getNickname(), a);
                } else {
                    skipped++;
                }
            }
            Server.log("[계정] " + accounts.size() + "개 불러옴");
            if (skipped > 0) {
                Server.log("[계정] 형식이 맞지 않는 줄 " + skipped + "개는 무시함");
            }
        } catch (IOException e) {
            Server.log("[계정] 파일 읽기 실패: " + e.getMessage());
        }
    }

    // 새 계정 한 줄을 파일 끝에 추가 (FileOutputStream의 두 번째 인자 true = 이어쓰기)
    private void appendToFile(Account account) throws IOException {
        try (BufferedWriter out = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(filePath, true), StandardCharsets.UTF_8))) {
            out.write(account.toLine());
            out.newLine();
        }
    }
}
