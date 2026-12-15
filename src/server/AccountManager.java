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
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import common.Protocol;

/*
 * 회원가입, 로그인 확인, 전적 저장, 계정 파일 관리 (최예린)
 * 5주차: 닉네임 변경, 프로필 번호, 친구·친구 요청 (friends.txt)
 *
 * 역할 나눔
 *  - 닉네임·비밀번호 형식 검사, 중복 접속 확인 → 서버(ClientHandler, Server.addOnline)
 *  - 계정 등록·비밀번호 확인·전적·파일 저장 → 여기
 *
 * 서버에서 쓰는 법: register()/login()은 성공이면 null, 실패면 클라이언트에 보낼 사유를 돌려준다.
 * 게임이 끝나면 Game이 recordGame()으로 전적을 넘긴다 (4주차).
 * 마이페이지 메서드도 똑같이 성공 null, 실패면 사유를 돌려준다.
 *
 * 친구는 friends.txt에 따로 저장한다. 한 줄에 "F:닉1:닉2"(친구) 또는 "R:보낸사람:받은사람"(요청).
 * 계정 줄에 붙이지 않은 이유: 친구가 늘수록 줄이 길어지고, 계정 형식을 또 바꾸면 예전 파일 읽기가 복잡해져서.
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

    public static final String ERR_NICK_LENGTH = "닉네임은 2~8자여야 합니다";
    public static final String ERR_NICK_CHARS = "닉네임은 한글·영문·숫자만 쓸 수 있습니다";
    public static final String ERR_NICK_RESERVED = "사용할 수 없는 닉네임입니다";
    public static final String ERR_SAME_NICK = "지금과 같은 닉네임입니다";
    public static final String ERR_CHANGE_SAVE = "서버 오류로 닉네임을 바꾸지 못했습니다";
    public static final String ERR_AVATAR = "프로필 번호는 1~" + Protocol.AVATAR_COUNT + "이어야 합니다";
    public static final String ERR_FRIEND_SELF = "자기 자신에게는 친구 요청을 보낼 수 없습니다";
    public static final String ERR_ALREADY_FRIEND = "이미 친구입니다";
    public static final String ERR_ALREADY_REQUESTED = "이미 친구 요청을 보냈습니다";
    public static final String ERR_NO_REQUEST = "받은 친구 요청이 없습니다";
    public static final String ERR_NOT_FRIEND = "친구가 아닙니다";

    // 비밀번호를 계속 대입해 보는 공격을 늦추려고 연속 실패 시 잠근다
    public static final int MAX_FAILS = 5;
    public static final long LOCK_MILLIS = 30_000;

    private final String filePath;
    private final String friendsPath;
    private final long lockMillis;
    // LinkedHashMap으로 바꾼 이유: 파일 전체를 다시 쓸 때 가입 순서가 섞이지 않게
    private final Map<String, Account> accounts = new LinkedHashMap<>(); // 닉네임 → 계정 (대소문자 구분)
    private final Map<String, Attempt> attempts = new HashMap<>(); // 닉네임 → 로그인 실패 기록

    // 친구는 양쪽 다 넣는다. 요청은 받는 사람 기준으로 둔다 (접속했을 때 바로 꺼내서 보여 주려고)
    private final Map<String, Set<String>> friends = new HashMap<>();    // 닉네임 → 친구들
    private final Map<String, Set<String>> requests = new HashMap<>();   // 받은 사람 → 요청 보낸 사람들

    // 로그인 실패 기록: 연속 실패 횟수와 잠금이 풀리는 시각
    private static class Attempt {
        int fails = 0;
        long lockedUntil = 0;
    }

    // 친구 파일 이름을 안 주면 "계정파일.friends"를 쓴다 (테스트마다 친구 파일이 따로 생기게)
    public AccountManager(String filePath) {
        this(filePath, filePath + ".friends", LOCK_MILLIS);
    }

    // 테스트에서 잠금 30초를 기다리지 않으려고 잠금 시간을 받는 생성자를 따로 둔다
    public AccountManager(String filePath, long lockMillis) {
        this(filePath, filePath + ".friends", lockMillis);
    }

    public AccountManager(String filePath, String friendsPath) {
        this(filePath, friendsPath, LOCK_MILLIS);
    }

    public AccountManager(String filePath, String friendsPath, long lockMillis) {
        this.filePath = filePath;
        this.friendsPath = friendsPath;
        this.lockMillis = lockMillis;
        load();
        loadFriends();   // 계정을 먼저 읽어야 없는 계정이 든 친구 줄을 거를 수 있다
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

    // 전적 {게임 수, 승리 수, 라이어 승리 수}. 없는 닉네임이면 null
    public synchronized int[] getRecord(String nickname) {
        Account a = accounts.get(nickname);
        return (a == null) ? null : new int[] { a.getGames(), a.getWins(), a.getLiarWins() };
    }

    // ===================== 닉네임 변경 (5주차) =====================

    // 가입(ClientHandler)과 닉네임 변경이 같은 규칙을 쓰도록 여기 한 곳에만 둔다. 맞으면 null
    public static String checkNicknameFormat(String nick) {
        if (nick.length() < 2 || nick.length() > 8) {
            return ERR_NICK_LENGTH;
        }
        if (!nick.matches(Protocol.NICK_PATTERN)) {
            return ERR_NICK_CHARS;
        }
        if (nick.equals(Protocol.NONE)) {
            return ERR_NICK_RESERVED;
        }
        // 봇 이름(봇탐정1, 봇탐정2, ...)과 헷갈리지 않게 사람은 이 이름으로 시작할 수 없다 (6주차, 현규)
        if (nick.startsWith(Protocol.BOT_PREFIX)) {
            return ERR_NICK_RESERVED;
        }
        return null;
    }

    /*
     * 닉네임 변경. 형식 → 같은 닉네임 → 중복 → 비밀번호 순으로 확인하고, 계정·친구·요청을 옮긴 뒤 두 파일에 저장한다.
     * 비밀번호는 login()으로 확인해서 5번 틀리면 잠기는 것도 로그인과 같다 (변경 화면으로 비밀번호를 계속 넣어 보는 걸 막으려고).
     *
     * 같은 닉네임으로 동시에 가입·변경: register()와 이 메서드가 같은 객체 잠금이라 하나씩만 들어오고,
     * 나중에 온 쪽은 중복 검사에서 걸린다. 접속 중인 닉네임은 서버가 reserveNickname으로 먼저 막는다.
     *
     * 저장이 실패하면 메모리도 원래대로 돌린다. 안 그러면 성공이라고 보냈는데 서버 재시작 후 옛 닉네임으로 돌아간다.
     */
    public synchronized String changeNickname(String oldNick, String password, String newNick) {
        String formatError = checkNicknameFormat(newNick);
        if (formatError != null) {
            return formatError;
        }
        if (newNick.equals(oldNick)) {
            return ERR_SAME_NICK;
        }
        if (accounts.containsKey(newNick)) {
            return ERR_DUPLICATE;
        }
        String pwError = login(oldNick, password);   // 이미 잡은 잠금이라 다시 불러도 멈추지 않는다
        if (pwError != null) {
            return pwError;
        }

        // 저장에 실패하면 되돌리려고 복사해 둔다
        Map<String, Account> accountsBackup = new LinkedHashMap<>(accounts);
        Map<String, Set<String>> friendsBackup = deepCopy(friends);
        Map<String, Set<String>> requestsBackup = deepCopy(requests);

        Account old = accounts.remove(oldNick);
        accounts.put(newNick, old.renamed(newNick));
        attempts.remove(oldNick);
        renameIn(friends, oldNick, newNick);
        renameIn(requests, oldNick, newNick);   // 받은 요청, 보낸 요청이 둘 다 바뀐다

        try {
            saveAll();
            saveFriends();
        } catch (IOException e) {
            accounts.clear();
            accounts.putAll(accountsBackup);
            friends.clear();
            friends.putAll(friendsBackup);
            requests.clear();
            requests.putAll(requestsBackup);
            // 계정 파일은 써지고 친구 파일에서 실패했을 수 있어서 계정 파일을 원래대로 한 번 더 쓴다
            try {
                saveAll();
            } catch (IOException ignored) {
                // 메모리는 이미 옛 상태라 다음 저장 때 맞춰진다
            }
            Server.log("[계정] 닉네임 변경 저장 실패: " + e.getMessage());
            return ERR_CHANGE_SAVE;
        }
        Server.log("[계정] 닉네임 변경: " + oldNick + " → " + newNick);
        return null;
    }

    // 맵의 키와, 다른 사람 목록 안에 있는 이름까지 바꾼다. 목록 순서는 그대로 둔다
    private static void renameIn(Map<String, Set<String>> map, String oldNick, String newNick) {
        Set<String> mine = map.remove(oldNick);
        if (mine != null) {
            map.put(newNick, mine);
        }
        for (Map.Entry<String, Set<String>> e : map.entrySet()) {
            Set<String> s = e.getValue();
            if (s.contains(oldNick)) {
                Set<String> replaced = new LinkedHashSet<>();
                for (String n : s) {
                    replaced.add(n.equals(oldNick) ? newNick : n);
                }
                e.setValue(replaced);
            }
        }
    }

    private static Map<String, Set<String>> deepCopy(Map<String, Set<String>> map) {
        Map<String, Set<String>> copy = new HashMap<>();
        for (Map.Entry<String, Set<String>> e : map.entrySet()) {
            copy.put(e.getKey(), new LinkedHashSet<>(e.getValue()));
        }
        return copy;
    }

    // ===================== 프로필 그림 (5주차) =====================

    // 없는 닉네임이면 0
    public synchronized int getAvatar(String nickname) {
        Account a = accounts.get(nickname);
        return (a == null) ? 0 : a.getAvatar();
    }

    // 클라이언트가 보낸 문자열을 그대로 받아서 숫자인지, 1~8인지 여기서 확인한다
    public synchronized String setAvatar(String nickname, String numText) {
        int n;
        try {
            n = Integer.parseInt(numText.trim());
        } catch (NumberFormatException e) {
            return ERR_AVATAR;
        }
        if (n < 1 || n > Protocol.AVATAR_COUNT) {
            return ERR_AVATAR;
        }
        Account a = accounts.get(nickname);
        if (a == null) {
            return ERR_NO_ACCOUNT;
        }
        if (a.getAvatar() == n) {
            return null;
        }
        a.setAvatar(n);
        try {
            saveAll();
        } catch (IOException e) {
            // recordGame과 같은 방식: 메모리 값은 남겨 두고 다음 저장 때 같이 저장한다
            Server.log("[계정] 프로필 저장 실패: " + e.getMessage());
        }
        return null;
    }

    // ===================== 친구 (5주차) =====================

    private Set<String> setOf(Map<String, Set<String>> map, String nick) {
        return map.computeIfAbsent(nick, k -> new LinkedHashSet<>());
    }

    /*
     * 친구 요청. to가 오프라인이어도 파일에 남겨 두므로 다음 접속 때 받은 요청에 보인다.
     * to가 이미 나에게 요청해 둔 상태면 바로 친구로 맺는다 (회의에서 정함).
     * 요청만 간 건지 친구가 된 건지는 부르는 쪽에서 areFriends로 확인한다.
     */
    public synchronized String requestFriend(String from, String to) {
        if (from.equals(to)) {
            return ERR_FRIEND_SELF;
        }
        if (!accounts.containsKey(to) || !accounts.containsKey(from)) {
            return ERR_NO_ACCOUNT;
        }
        if (areFriends(from, to)) {
            return ERR_ALREADY_FRIEND;
        }
        if (setOf(requests, to).contains(from)) {
            return ERR_ALREADY_REQUESTED;
        }
        if (setOf(requests, from).remove(to)) {
            makeFriends(from, to);
        } else {
            setOf(requests, to).add(from);
        }
        saveFriendsQuietly();
        return null;
    }

    public synchronized String acceptFriend(String me, String from) {
        if (!setOf(requests, me).remove(from)) {
            return ERR_NO_REQUEST;
        }
        makeFriends(me, from);
        saveFriendsQuietly();
        return null;
    }

    // 거절은 요청만 지운다. 상대는 다시 요청할 수 있다
    public synchronized String rejectFriend(String me, String from) {
        if (!setOf(requests, me).remove(from)) {
            return ERR_NO_REQUEST;
        }
        saveFriendsQuietly();
        return null;
    }

    public synchronized String removeFriend(String me, String other) {
        if (!areFriends(me, other)) {
            return ERR_NOT_FRIEND;
        }
        setOf(friends, me).remove(other);
        setOf(friends, other).remove(me);
        saveFriendsQuietly();
        return null;
    }

    private void makeFriends(String a, String b) {
        setOf(friends, a).add(b);
        setOf(friends, b).add(a);
        // 남아 있는 요청도 지운다 (친구인데 받은 요청에 또 뜨지 않게)
        setOf(requests, a).remove(b);
        setOf(requests, b).remove(a);
    }

    public synchronized boolean areFriends(String a, String b) {
        Set<String> s = friends.get(a);
        return s != null && s.contains(b);
    }

    // 복사본을 돌려주는 이유: Server가 잠금 밖에서 for문을 돌리기 때문이다
    public synchronized List<String> friendsOf(String nickname) {
        Set<String> s = friends.get(nickname);
        return (s == null) ? new ArrayList<>() : new ArrayList<>(s);
    }

    public synchronized List<String> requestsTo(String nickname) {
        Set<String> s = requests.get(nickname);
        return (s == null) ? new ArrayList<>() : new ArrayList<>(s);
    }

    // 내가 보냈는데 상대가 아직 수락·거절하지 않은 요청
    public synchronized List<String> requestsFrom(String nickname) {
        List<String> result = new ArrayList<>();
        for (Map.Entry<String, Set<String>> e : requests.entrySet()) {
            if (e.getValue().contains(nickname)) {
                result.add(e.getKey());
            }
        }
        return result;
    }

    // 실패해도 메모리 값은 남는다. 다음 변경 때 파일 전체를 다시 쓰므로 그때 같이 저장된다
    private void saveFriendsQuietly() {
        try {
            saveFriends();
        } catch (IOException e) {
            Server.log("[친구] 저장 실패: " + e.getMessage());
        }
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
        List<String> lines = new ArrayList<>();
        for (Account a : accounts.values()) {
            lines.add(a.toLine());
        }
        writeAtomically(filePath, lines);
    }

    // 친구는 양쪽 맵에 다 있어서 그대로 쓰면 두 줄이 된다. a < b일 때만 써서 한 줄로 만든다
    private void saveFriends() throws IOException {
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, Set<String>> e : friends.entrySet()) {
            for (String other : e.getValue()) {
                if (e.getKey().compareTo(other) < 0) {
                    lines.add("F:" + e.getKey() + ":" + other);
                }
            }
        }
        for (Map.Entry<String, Set<String>> e : requests.entrySet()) {
            for (String from : e.getValue()) {
                lines.add("R:" + from + ":" + e.getKey());
            }
        }
        writeAtomically(friendsPath, lines);
    }

    // 계정 파일에 없는 닉네임이 있는 줄은 버린다 (accounts.txt만 지우고 다시 시작한 경우 등)
    private void loadFriends() {
        File file = new File(friendsPath);
        if (!file.exists()) {
            return;
        }
        int count = 0, skipped = 0;
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                String[] p = trimmed.split(":");
                if (p.length != 3 || p[1].equals(p[2])
                        || !accounts.containsKey(p[1]) || !accounts.containsKey(p[2])) {
                    skipped++;
                    continue;
                }
                if (p[0].equals("F")) {
                    makeFriends(p[1], p[2]);
                } else if (p[0].equals("R") && !areFriends(p[1], p[2])) {
                    setOf(requests, p[2]).add(p[1]);
                } else {
                    skipped++;
                    continue;
                }
                count++;
            }
            Server.log("[친구] 친구·요청 " + count + "개 불러옴");
            if (skipped > 0) {
                Server.log("[친구] 형식이 맞지 않거나 없는 계정이 들어 있는 줄 " + skipped + "개는 무시함");
            }
        } catch (IOException e) {
            Server.log("[친구] 파일 읽기 실패: " + e.getMessage());
        }
    }

    // 임시 파일에 다 쓴 뒤 바꿔치기한다 (계정·친구 파일 같이 씀)
    private static void writeAtomically(String path, List<String> lines) throws IOException {
        File file = new File(path);
        File tmp = new File(path + ".tmp");
        try (BufferedWriter out = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8))) {
            for (String line : lines) {
                out.write(line);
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
