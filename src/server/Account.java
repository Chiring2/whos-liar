package server;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

import common.Protocol;

/*
 * 계정 한 개의 정보: 닉네임, 비밀번호 해시, 전적 (최예린)
 *
 * 비밀번호는 원문 대신 "솔트 + 비밀번호"의 SHA-256 해시만 가진다. 파일이 새어 나가도 비밀번호가 바로 드러나지 않게.
 * 솔트를 계정마다 다르게 하는 이유: 같은 비밀번호를 쓴 계정끼리 해시가 같아서 한 번에 들키는 일을 막으려고.
 *
 * 계정 파일 한 줄: 닉네임:솔트:해시:게임수:승리수:라이어승리수:프로필번호
 *   (4주차에 전적 세 칸, 5주차에 프로필 번호 한 칸 추가)
 * 구분자를 : 로 쓸 수 있는 이유는 닉네임 규칙상 : 가 들어갈 수 없기 때문이다.
 */
public class Account {
    private static final SecureRandom RANDOM = new SecureRandom();

    private final String nickname;
    private final String salt;
    private final String passwordHash;

    // 전적 (4주차). AccountManager의 잠금 안에서만 바꾸고 읽는다
    private int games;       // 끝까지 마친 게임 수
    private int wins;        // 게임 1등 횟수 (공동 1등 포함)
    private int liarWins;    // 라이어로 이긴 라운드 수

    // 프로필 그림 번호 (5주차). 고른 적 없으면 1번으로 둔다
    public static final int DEFAULT_AVATAR = 1;
    private int avatar = DEFAULT_AVATAR;

    public Account(String nickname, String salt, String passwordHash) {
        this.nickname = nickname;
        this.salt = salt;
        this.passwordHash = passwordHash;
    }

    // 새 계정 만들기: 랜덤 솔트를 만들고 비밀번호를 해시해서 보관
    public static Account create(String nickname, String password) {
        String salt = newSalt();
        return new Account(nickname, salt, AccountManager.sha256(salt + password));
    }

    // 해시 비교를 MessageDigest.isEqual로 하는 이유: 앞에서부터 다른 글자가 나오면 바로 끝나는 equals와 달리
    // 걸리는 시간이 일정해서, 응답 시간으로 해시를 한 글자씩 맞혀 보는 공격에 덜 취약하다
    public boolean matches(String password) {
        String hash = AccountManager.sha256(salt + password);
        return MessageDigest.isEqual(
                hash.getBytes(StandardCharsets.UTF_8),
                passwordHash.getBytes(StandardCharsets.UTF_8));
    }

    // 16바이트 = 128비트. 계정끼리 솔트가 겹칠 일이 사실상 없는 길이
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

    public int getGames() {
        return games;
    }

    public int getWins() {
        return wins;
    }

    public int getLiarWins() {
        return liarWins;
    }

    public int getAvatar() {
        return avatar;
    }

    // 범위 검사는 AccountManager.setAvatar에서 하고 부른다
    void setAvatar(int avatar) {
        this.avatar = avatar;
    }

    // 닉네임만 바꾼 새 계정 (5주차). 솔트·해시를 그대로 가져가므로 비밀번호는 바뀌지 않는다.
    // nickname을 고치지 않고 새 객체를 만드는 이유: 저장에 실패하면 옛 객체를 다시 넣기만 하면 되돌릴 수 있어서
    Account renamed(String newNickname) {
        Account a = new Account(newNickname, salt, passwordHash);
        a.games = games;
        a.wins = wins;
        a.liarWins = liarWins;
        a.avatar = avatar;
        return a;
    }

    // 게임 하나가 끝났을 때 전적 반영 (AccountManager.recordGame에서만 부른다)
    void addGame(boolean won, int liarRoundWins) {
        games++;
        if (won) {
            wins++;
        }
        liarWins += liarRoundWins;
    }

    public String toLine() {
        return nickname + ":" + salt + ":" + passwordHash + ":" + games + ":" + wins + ":" + liarWins + ":" + avatar;
    }

    /*
     * 파일 한 줄 → Account. 형식이 틀리면 null.
     * 전적 칸이 없는 3칸 줄(3주차까지 만든 계정)도 받는다. 전적 저장 때문에 기존 계정을 다시 가입하게 하지 않으려고.
     * 프로필 칸이 없는 6칸 줄(4주차 계정)도 받고, 프로필은 1번으로 둔다.
     * 솔트가 없던 2칸 줄(2주차 전 형식)은 비밀번호를 확인할 수 없어서 받지 않는다.
     */
    public static Account fromLine(String line) {
        if (line == null) {
            return null;
        }
        String[] parts = line.split(":");
        if ((parts.length != 3 && parts.length != 6 && parts.length != 7)
                || parts[0].isEmpty() || parts[1].isEmpty() || parts[2].isEmpty()) {
            return null;
        }
        Account a = new Account(parts[0], parts[1], parts[2]);
        if (parts.length >= 6) {
            try {
                a.games = Integer.parseInt(parts[3]);
                a.wins = Integer.parseInt(parts[4]);
                a.liarWins = Integer.parseInt(parts[5]);
                if (parts.length == 7) {
                    a.avatar = Integer.parseInt(parts[6]);
                }
            } catch (NumberFormatException e) {
                return null;
            }
            if (a.games < 0 || a.wins < 0 || a.liarWins < 0) {
                return null;
            }
            // 프로필 번호 하나 때문에 계정을 못 읽으면 로그인이 안 되므로 1번으로 바꿔서 살린다
            if (a.avatar < 1 || a.avatar > Protocol.AVATAR_COUNT) {
                a.avatar = DEFAULT_AVATAR;
            }
        }
        return a;
    }
}
