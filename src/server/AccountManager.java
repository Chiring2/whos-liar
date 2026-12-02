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
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/*
 * 회원가입, 로그인 확인, 전적 저장, 계정 파일 관리 (최예린)
 *
 * 역할 나눔
 *  - 닉네임·비밀번호 형식 검사, 중복 접속 확인 → 서버(ClientHandler, Server.addOnline)
 *  - 계정 등록·비밀번호 확인·전적·파일 저장 → 여기
 *
 * 서버에서 쓰는 법: register()/login()은 성공이면 null, 실패면 클라이언트에 보낼 사유를 돌려준다.
 * 게임이 끝나면 Game이 recordGame()으로 전적을 넘긴다 (4주차).
 *
 * public 메서드를 모두 synchronized로 둔 이유: 여러 클라이언트 스레드와 여러 방의 게임 스레드가 같은 계정 목록과
 * 같은 파일을 쓰기 때문이다 (같은 닉네임 동시 가입, 두 방이 동시에 끝나 파일을 같이 쓰는 경우 등).
 */
public class AccountManager {

    public static final String ERR_DUPLICATE = "이미 사용 중인 닉네임입니다";
    public static final String ERR_SAVE = "서버 오류로 가입에 실패했습니다";
    public static final String ERR_NO_ACCOUNT = "존재하지 않는 닉네임입니다";
    public static final String ERR_WRONG_PW = "비밀번호가 틀렸습니다";
    public static final String ERR_LOCKED = "비밀번호를 여러 번 틀려 잠시 로그인할 수 없습니다";

    // 비밀번호를 계속 대입해 보는 공격을 늦추려고 연속 실패 시 잠근다
    public static final int MAX_FAILS = 5;
    public static final long LOCK_MILLIS = 30_000;

    private final String filePath;
    private final long lockMillis;
    private final Map<String, Account> accounts = new HashMap<>(); // 닉네임 → 계정 (대소문자 구분)
    private final Map<String, Attempt> attempts = new HashMap<>(); // 닉네임 → 로그인 실패 기록

    // 로그인 실패 기록: 연속 실패 횟수와 잠금이 풀리는 시각
    private static class Attempt {
        int fails = 0;
        long lockedUntil = 0;
    }

    public AccountManager(String filePath) {
        this(filePath, LOCK_MILLIS);
    }

    // 테스트에서 잠금 30초를 기다리지 않으려고 잠금 시간을 받는 생성자를 따로 둔다
    public AccountManager(String filePath, long lockMillis) {
        this.filePath = filePath;
        this.lockMillis = lockMillis;
        load();
    }

    // ===================== 회원가입 · 로그인 =====================

    /*
     * 회원가입. 형식 검사는 서버가 먼저 하고 부른다.
     * @return 성공 null / 실패 ERR_DUPLICATE, ERR_SAVE
     */
    public synchronized String register(String nickname, String password) {
        if (accounts.containsKey(nickname)) {
            return ERR_DUPLICATE;
        }

        Account newAccount = Account.create(nickname, password); // 계정마다 새 솔트
        try {
            // 파일에 먼저 쓰는 이유: 메모리에만 들어가면 가입 성공이라고 했는데 서버를 껐다 켜면 계정이 사라진다
            appendToFile(newAccount);
        } catch (IOException e) {
            Server.log("[계정] 파일 저장 실패: " + e.getMessage());
            return ERR_SAVE;
        }
        accounts.put(nickname, newAccount);
        Server.log("[계정] 회원가입: " + nickname);
        return null;
    }

    /*
     * 로그인 확인 (자동 등록 없음). MAX_FAILS번 연속 틀리면 lockMillis 동안 맞는 비밀번호도 거절한다.
     * 가입하지 않은 닉네임은 실패 기록을 남기지 않는다: 아무 닉네임이나 보내서 기록이 끝없이 쌓이는 걸 막으려고.
     * @return 성공 null / 실패 ERR_NO_ACCOUNT, ERR_WRONG_PW, ERR_LOCKED + " (N초 후 다시 시도)"
     */
    public synchronized String login(String nickname, String password) {
        Account account = accounts.get(nickname);
        if (account == null) {
            return ERR_NO_ACCOUNT;
        }

        Attempt attempt = attempts.computeIfAbsent(nickname, k -> new Attempt());
        long now = System.currentTimeMillis();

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

        attempts.remove(nickname);   // "연속" 실패만 세야 하므로 성공하면 초기화
        return null;
    }

    public synchronized int size() {
        return accounts.size();
    }

    // ===================== 전적 (4주차) =====================

    /*
     * 게임 하나가 끝까지 끝났을 때 참가자들의 전적을 올리고 파일에 저장한다.
     * @param players 끝까지 남은 참가자 (중간에 나간 사람은 Game이 넣지 않는다)
     * @param winners 그중 1등 (GameRules.gameWinners)
     * @param liarWins 참가자 → 이번 게임에서 라이어로 이긴 라운드 수 (없으면 0으로 본다)
     */
    public synchronized void recordGame(Collection<String> players, Collection<String> winners,
                                        Map<String, Integer> liarWins) {
        for (String nick : players) {
            Account a = accounts.get(nick);
            if (a != null) {
                a.addGame(winners.contains(nick), liarWins.getOrDefault(nick, 0));
            }
        }
        try {
            saveAll();
        } catch (IOException e) {
            // 메모리의 전적은 남겨 둔다. 다음 게임이 끝날 때 파일 전체를 다시 쓰므로 그때 같이 저장된다
            Server.log("[계정] 전적 저장 실패: " + e.getMessage());
        }
    }

    // 전적 {게임 수, 승리 수, 라이어 승리 수}. 없는 닉네임이면 null (5주차 마이페이지에서 쓸 예정)
    public synchronized int[] getRecord(String nickname) {
        Account a = accounts.get(nickname);
        return (a == null) ? null : new int[] { a.getGames(), a.getWins(), a.getLiarWins() };
    }

    // ===================== 비밀번호 해시 =====================

    // 16진수 64글자로 돌려준다. 계정 파일이 텍스트라서 바이트 그대로는 저장할 수 없다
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

    // 파일이 없으면 처음 실행한 서버이므로 빈 상태로 시작한다
    private void load() {
        File file = new File(filePath);
        if (!file.exists()) {
            Server.log("[계정] 계정 파일 없음. 새로 시작");
            return;
        }

        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            int skipped = 0;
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

    // 가입은 한 줄만 늘어나므로 파일 전체를 다시 쓰지 않고 이어 쓴다
    private void appendToFile(Account account) throws IOException {
        try (BufferedWriter out = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(filePath, true), StandardCharsets.UTF_8))) {
            out.write(account.toLine());
            out.newLine();
        }
    }

    /*
     * 계정 전체를 파일에 다시 쓴다. 전적은 기존 줄의 숫자를 바꿔야 해서 이어 쓰기로는 안 된다.
     * 임시 파일에 다 쓴 뒤 바꿔치기하는 이유: 쓰는 도중에 서버가 꺼져도 원래 파일이 반쯤 지워진 채로 남지 않게.
     */
    private void saveAll() throws IOException {
        File file = new File(filePath);
        File tmp = new File(filePath + ".tmp");
        try (BufferedWriter out = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8))) {
            for (Account a : accounts.values()) {
                out.write(a.toLine());
                out.newLine();
            }
        }
        try {
            Files.move(tmp.toPath(), file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
