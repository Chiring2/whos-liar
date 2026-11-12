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
 * 계정 파일 관리와 비밀번호 검증을 담당한다. (최예린)
 *
 * 역할 나눔
 *  - 닉네임·비밀번호 형식 검사, 중복 접속 확인 → 서버(ClientHandler, Server.addOnline)
 *  - 계정 등록, 비밀번호 확인, 계정 파일 저장·불러오기 → 여기
 *
 * 비밀번호는 원문을 저장하지 않고 SHA-256 해시값만 저장한다.
 * 계정 파일 형식: 한 줄에 "닉네임:해시값" (닉네임에 : 는 금지라서 안전)
 *
 * [서버에서 쓰는 법]
 *   String error = accountManager.checkAccount(nick, pw);
 *   if (error != null) → /LOGIN_FAIL|error
 */
public class AccountManager {

    private final String filePath;
    private final Map<String, Account> accounts = new HashMap<>(); // 닉네임 → 계정

    public AccountManager(String filePath) {
        this.filePath = filePath;
        load();
    }

    /**
     * 계정 확인. 처음 쓰는 닉네임이면 그 비밀번호로 새로 등록하고,
     * 이미 있는 닉네임이면 비밀번호가 맞는지 확인한다.
     *
     * 여러 클라이언트 스레드가 동시에 부를 수 있으므로 synchronized로 한 번에 하나씩 처리한다.
     * (같은 닉네임 두 명이 동시에 신규 등록하거나, 파일에 동시에 쓰는 일을 막기 위해)
     *
     * @return 문제 없으면 null, 실패하면 클라이언트에 보낼 사유
     */
    public synchronized String checkAccount(String nickname, String password) {
        String hash = sha256(password);
        Account account = accounts.get(nickname);

        if (account == null) {
            // 처음 보는 닉네임 → 신규 등록 (파일 저장에 성공해야 등록 완료)
            Account newAccount = new Account(nickname, hash);
            try {
                appendToFile(newAccount);
            } catch (IOException e) {
                Server.log("[계정] 파일 저장 실패: " + e.getMessage());
                return "서버 오류로 등록에 실패했습니다";
            }
            accounts.put(nickname, newAccount);
            Server.log("[계정] 신규 등록: " + nickname);
            return null;
        }

        if (!account.getPasswordHash().equals(hash)) {
            return "비밀번호가 틀렸습니다";
        }
        return null;
    }

    // ===================== 회원가입 · 로그인 분리 (2주차) =====================
    // [임시 구현: 조현규] 서버의 /REGISTER, /LOGIN 처리가 부르는 함수 2개.
    // 예린님이 이 모양(이름, 매개변수, 반환값)대로 확인·정리해 주세요.
    //   - 반환: 성공이면 null, 실패면 클라이언트에 보낼 사유 문자열 (checkAccount와 같은 방식)
    //   - 형식 검사(닉네임·비밀번호 규칙)는 서버(ClientHandler)가 먼저 하고 부른다
    //   - 기존 checkAccount()(로그인 시 자동 등록)는 서버에서 더 이상 안 부름 → 정리 후 삭제해도 됨

    /**
     * 회원가입. 처음 보는 닉네임이면 등록하고 파일에 저장한다.
     * @return 성공 null / 실패 "이미 사용 중인 닉네임입니다" 또는 저장 실패 사유
     */
    public synchronized String register(String nickname, String password) {
        if (accounts.containsKey(nickname)) {
            return "이미 사용 중인 닉네임입니다";
        }
        Account newAccount = new Account(nickname, sha256(password));
        try {
            appendToFile(newAccount); // 파일 저장에 성공해야 등록 완료
        } catch (IOException e) {
            Server.log("[계정] 파일 저장 실패: " + e.getMessage());
            return "서버 오류로 가입에 실패했습니다";
        }
        accounts.put(nickname, newAccount);
        Server.log("[계정] 회원가입: " + nickname);
        return null;
    }

    /**
     * 로그인 확인. 등록된 닉네임이고 비밀번호가 맞는지만 본다. (자동 등록 없음)
     * @return 성공 null / 실패 "존재하지 않는 닉네임입니다" 또는 "비밀번호가 틀렸습니다"
     */
    public synchronized String login(String nickname, String password) {
        Account account = accounts.get(nickname);
        if (account == null) {
            return "존재하지 않는 닉네임입니다";
        }
        if (!account.getPasswordHash().equals(sha256(password))) {
            return "비밀번호가 틀렸습니다";
        }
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
            while ((line = in.readLine()) != null) {
                Account a = Account.fromLine(line.trim());
                if (a != null) {
                    accounts.put(a.getNickname(), a);
                }
            }
            Server.log("[계정] " + accounts.size() + "개 불러옴");
        } catch (IOException e) {
            Server.log("[계정] 파일 읽기 실패: " + e.getMessage());
        }
    }

    /** 새 계정 한 줄을 파일 끝에 추가 (FileOutputStream의 두 번째 인자 true = 이어쓰기) */
    private void appendToFile(Account account) throws IOException {
        try (BufferedWriter out = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(filePath, true), StandardCharsets.UTF_8))) {
            out.write(account.toLine());
            out.newLine();
        }
    }
}
