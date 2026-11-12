package server;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

/**
 * 계정 한 개의 정보.
 * 비밀번호는 원문이 아니라 "솔트 + 비밀번호"를 SHA-256으로 해시한 값으로만 가지고 있는다.
 * 솔트는 계정마다 다른 랜덤 문자열이라서, 같은 비밀번호를 써도 저장되는 해시값이 달라진다.
 *
 * 계정 파일에는 "닉네임:솔트:해시값" 한 줄로 저장된다. (닉네임에 : 는 금지라서 안전)
 * 솔트 없이 저장된 옛날 형식 "닉네임:해시값"도 읽을 수 있다. (솔트가 빈 문자열이면 옛날 방식과 같은 해시)
 */
public class Account {
    private static final SecureRandom RANDOM = new SecureRandom();

    private final String nickname;
    private final String salt;
    private final String passwordHash;

    public Account(String nickname, String salt, String passwordHash) {
        this.nickname = nickname;
        this.salt = salt;
        this.passwordHash = passwordHash;
    }

    /** 새 계정 만들기: 랜덤 솔트를 만들고 비밀번호를 해시해서 보관한다. */
    public static Account create(String nickname, String password) {
        String salt = newSalt();
        return new Account(nickname, salt, AccountManager.sha256(salt + password));
    }

    /** 입력한 비밀번호가 맞는지 확인한다. (해시끼리 같은 시간에 비교해서 비교 시간 차이로 단서를 주지 않음) */
    public boolean matches(String password) {
        String hash = AccountManager.sha256(salt + password);
        return MessageDigest.isEqual(
                hash.getBytes(StandardCharsets.UTF_8),
                passwordHash.getBytes(StandardCharsets.UTF_8));
    }

    /** 16바이트 랜덤 값을 16진수 32글자로 */
    private static String newSalt() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    public String getNickname() {
        return nickname;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    /** 파일에 저장할 한 줄로 변환: "예린:솔트:해시값" */
    public String toLine() {
        return nickname + ":" + salt + ":" + passwordHash;
    }

    /** 파일에서 읽은 한 줄을 Account로 변환. 형식이 이상하면 null */
    public static Account fromLine(String line) {
        if (line == null) return null;
        String[] parts = line.split(":", 3);
        if (parts.length == 3 && !parts[0].isEmpty() && !parts[1].isEmpty() && !parts[2].isEmpty()) {
            return new Account(parts[0], parts[1], parts[2]);      // 새 형식: 닉네임:솔트:해시
        }
        if (parts.length == 2 && !parts[0].isEmpty() && !parts[1].isEmpty()) {
            return new Account(parts[0], "", parts[1]);            // 옛날 형식: 닉네임:해시 (솔트 없음)
        }
        return null;
    }
}
