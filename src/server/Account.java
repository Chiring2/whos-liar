package server;

/**
 * 계정 한 개의 정보.
 * 비밀번호는 원문이 아니라 SHA-256 해시값으로만 가지고 있는다.
 * 계정 파일에는 "닉네임:해시값" 한 줄로 저장된다. (닉네임에 : 는 금지라서 안전)
 */
public class Account {
    private final String nickname;
    private final String passwordHash;

    public Account(String nickname, String passwordHash) {
        this.nickname = nickname;
        this.passwordHash = passwordHash;
    }

    public String getNickname() {
        return nickname;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    /** 파일에 저장할 한 줄로 변환: "예린:3a7bd3e2..." */
    public String toLine() {
        return nickname + ":" + passwordHash;
    }

    /** 파일에서 읽은 한 줄을 Account로 변환. 형식이 이상하면 null */
    public static Account fromLine(String line) {
        if (line == null) return null;
        String[] parts = line.split(":", 2);
        if (parts.length != 2 || parts[0].isEmpty() || parts[1].isEmpty()) return null;
        return new Account(parts[0], parts[1]);
    }
}
