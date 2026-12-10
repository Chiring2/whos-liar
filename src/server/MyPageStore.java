package server;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import common.Protocol;

/*
 * 마이페이지 데이터 (5주차, 조현규 임시 버전)
 *
 * 5주차 일정에서 닉네임 변경·프로필 번호·친구 데이터는 예린 AccountManager 담당이다.
 * 서버 연결(ClientHandler, Server)을 먼저 완성해 테스트하려고 같은 역할을 메모리에만 만들어 두었다.
 * 예린 버전이 오면 이 파일의 메서드를 부르는 곳을 AccountManager로 바꾸고 이 파일은 지운다.
 * AccountManager를 직접 고치지 않은 이유: 예린이 같은 파일을 고치는 중이라 합칠 때 충돌이 나지 않게.
 *
 * 임시 버전이라 안 되는 것 (예린 버전에서 처리):
 *   - 파일 저장이 없어서 서버를 다시 켜면 친구·요청·프로필이 사라진다
 *   - 닉네임을 바꿔도 계정 파일(비밀번호·전적)은 옛 닉네임 그대로다. 그래서 다음 로그인은 옛 닉네임으로 해야 한다
 *
 * 여러 클라이언트 스레드가 동시에 부르므로 public 메서드는 모두 synchronized.
 */
public class MyPageStore {

    private final AccountManager accounts;   // 계정이 있는지, 비밀번호가 맞는지 확인용
    private final Map<String, Set<String>> friends = new HashMap<>();   // 닉네임 → 친구들 (양쪽에 같이 넣는다)
    private final Map<String, Set<String>> requests = new HashMap<>();  // 받은 사람 → 요청 보낸 사람들 (보낸 순서)
    private final Map<String, Integer> avatars = new HashMap<>();      // 닉네임 → 프로필 그림 번호 (없으면 1)

    public MyPageStore(AccountManager accounts) {
        this.accounts = accounts;
    }

    private boolean exists(String nick) {
        return accounts.getRecord(nick) != null;   // 계정이 없으면 null
    }

    private Set<String> setOf(Map<String, Set<String>> map, String nick) {
        return map.computeIfAbsent(nick, k -> new LinkedHashSet<>());
    }

    // ===================== 닉네임 변경 =====================

    /*
     * @return 실패 사유, 성공이면 null. 성공하면 친구·요청·프로필을 새 닉네임으로 옮긴다
     */
    public synchronized String changeNickname(String oldNick, String password, String newNick) {
        if (newNick.length() < 2 || newNick.length() > 8) {
            return "닉네임은 2~8자여야 합니다";
        }
        if (!newNick.matches(Protocol.NICK_PATTERN) || newNick.equals(Protocol.NONE)) {
            return "닉네임은 한글·영문·숫자만 쓸 수 있습니다";
        }
        if (newNick.equals(oldNick)) {
            return "지금과 같은 닉네임입니다";
        }
        if (exists(newNick)) {
            return AccountManager.ERR_DUPLICATE;
        }
        String pwError = accounts.login(oldNick, password);   // 로그인과 같은 방법으로 비밀번호 확인
        if (pwError != null) {
            return pwError;
        }
        renameIn(friends, oldNick, newNick);
        renameIn(requests, oldNick, newNick);
        Integer avatar = avatars.remove(oldNick);
        if (avatar != null) {
            avatars.put(newNick, avatar);
        }
        return null;
    }

    // 열쇠와, 다른 사람 목록 안에 들어 있는 이름을 모두 바꾼다
    private void renameIn(Map<String, Set<String>> map, String oldNick, String newNick) {
        Set<String> mine = map.remove(oldNick);
        if (mine != null) {
            map.put(newNick, mine);
        }
        for (Set<String> s : map.values()) {
            if (s.remove(oldNick)) {
                s.add(newNick);
            }
        }
    }

    // ===================== 프로필 그림 =====================

    public synchronized int getAvatar(String nick) {
        return avatars.getOrDefault(nick, 1);
    }

    // @return 실패 사유, 성공이면 null
    public synchronized String setAvatar(String nick, String numText) {
        int n;
        try {
            n = Integer.parseInt(numText.trim());
        } catch (NumberFormatException e) {
            return "프로필 번호가 올바르지 않습니다";
        }
        if (n < 1 || n > Protocol.AVATAR_COUNT) {
            return "프로필 번호는 1~" + Protocol.AVATAR_COUNT + "이어야 합니다";
        }
        avatars.put(nick, n);
        return null;
    }

    // ===================== 친구 =====================

    /*
     * from이 to에게 친구 요청. to가 오프라인이어도 저장해 두었다가 접속하면 보인다.
     * to가 이미 from에게 요청을 보내 둔 상태(서로 요청)면 바로 친구가 된다 (5주차 일정, 회의에서 확인).
     * @return 실패 사유, 성공이면 null
     */
    public synchronized String requestFriend(String from, String to) {
        if (from.equals(to)) {
            return "자기 자신에게는 친구 요청을 보낼 수 없습니다";
        }
        if (!exists(to)) {
            return AccountManager.ERR_NO_ACCOUNT;
        }
        if (areFriends(from, to)) {
            return "이미 친구입니다";
        }
        if (setOf(requests, to).contains(from)) {
            return "이미 친구 요청을 보냈습니다";
        }
        if (setOf(requests, from).remove(to)) {
            makeFriends(from, to);
        } else {
            setOf(requests, to).add(from);
        }
        return null;
    }

    public synchronized String accept(String me, String from) {
        if (!setOf(requests, me).remove(from)) {
            return "받은 친구 요청이 없습니다";
        }
        makeFriends(me, from);
        return null;
    }

    public synchronized String reject(String me, String from) {
        if (!setOf(requests, me).remove(from)) {
            return "받은 친구 요청이 없습니다";
        }
        return null;
    }

    public synchronized String removeFriend(String me, String other) {
        if (!areFriends(me, other)) {
            return "친구가 아닙니다";
        }
        setOf(friends, me).remove(other);
        setOf(friends, other).remove(me);
        return null;
    }

    private void makeFriends(String a, String b) {
        setOf(friends, a).add(b);
        setOf(friends, b).add(a);
    }

    public synchronized boolean areFriends(String a, String b) {
        return setOf(friends, a).contains(b);
    }

    // 복사본을 돌려준다 (부르는 쪽이 잠금 밖에서 돌려도 안전하게)
    public synchronized List<String> friendsOf(String nick) {
        return new ArrayList<>(setOf(friends, nick));
    }

    public synchronized List<String> requestsTo(String nick) {
        return new ArrayList<>(setOf(requests, nick));
    }
}
