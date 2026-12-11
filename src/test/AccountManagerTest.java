package test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import server.AccountManager;

/*
 * AccountManager 단독 테스트 (회원가입·로그인·솔트·로그인 실패 제한, 4주차 전적 저장,
 * 5주차 닉네임 변경·프로필·친구·친구 요청). 서버 없이 이것만 실행해서 확인한다.
 * 실행: java -cp out test.AccountManagerTest
 * (닉네임·비밀번호 형식 검사와 중복 접속은 서버 담당이라 TestClient나 GUI로 확인)
 */
public class AccountManagerTest {
    private static final String TEST_FILE = "test_accounts.txt";
    private static final String LOCK_FILE = "test_accounts_lock.txt";
    private static final String OLD_FILE = "test_accounts_old.txt";
    private static final String RECORD_FILE = "test_accounts_record.txt";
    private static final String MY_FILE = "test_accounts_mypage.txt";      // 5주차
    private static final String MY_FRIENDS = "test_friends_mypage.txt";    // 5주차
    private static int pass = 0, fail = 0;

    public static void main(String[] args) throws Exception {
        new File(TEST_FILE).delete(); // 깨끗한 상태에서 시작
        new File(LOCK_FILE).delete();
        new File(OLD_FILE).delete();
        new File(RECORD_FILE).delete();

        AccountManager am = new AccountManager(TEST_FILE);

        // 가입 안 한 상태에서 로그인 → 자동 등록 없이 거부
        check("1. 가입 전 로그인 거부", am.login("예린", "ab12"), AccountManager.ERR_NO_ACCOUNT);
        check("2. 가입 전 로그인으로 계정이 생기지 않음", String.valueOf(am.size()), "0");

        // 회원가입
        check("3. 회원가입 성공", am.register("예린", "ab12"), null);
        check("4. 같은 닉네임 다시 가입 거부", am.register("예린", "zz99"), AccountManager.ERR_DUPLICATE);
        check("5. 다른 닉네임 가입 성공", am.register("현규", "liar2026"), null);
        check("6. 계정 수 2개", String.valueOf(am.size()), "2");

        // 로그인
        check("7. 맞는 비밀번호 로그인", am.login("예린", "ab12"), null);
        check("8. 틀린 비밀번호 로그인 거부", am.login("예린", "ab13"), AccountManager.ERR_WRONG_PW);
        check("9. 거부된 가입의 비밀번호로는 로그인 안 됨", am.login("예린", "zz99"), AccountManager.ERR_WRONG_PW);
        check("10. 없는 닉네임 로그인 거부", am.login("지호", "ab12"), AccountManager.ERR_NO_ACCOUNT);

        // 서버를 껐다 켠 상황: 새 객체를 만들면 파일에서 다시 불러와야 함
        AccountManager restarted = new AccountManager(TEST_FILE);
        check("11. 재시작 후 계정 수 유지", String.valueOf(restarted.size()), "2");
        check("12. 재시작 후 로그인 성공", restarted.login("현규", "liar2026"), null);
        check("13. 재시작 후 틀린 비밀번호 거부", restarted.login("현규", "liar2025"), AccountManager.ERR_WRONG_PW);
        check("14. 재시작 후에도 중복 가입 거부", restarted.register("현규", "ab12"), AccountManager.ERR_DUPLICATE);

        // 닉네임은 대소문자를 구분한다: Abc 와 abc 는 서로 다른 계정
        check("15. 대문자 닉네임 가입", restarted.register("Abc", "ab12"), null);
        check("16. 소문자 닉네임도 따로 가입 가능", restarted.register("abc", "zz99"), null);
        check("17. Abc 는 자기 비밀번호로 로그인", restarted.login("Abc", "ab12"), null);
        check("18. abc 는 Abc 의 비밀번호로 로그인 안 됨", restarted.login("abc", "ab12"), AccountManager.ERR_WRONG_PW);
        check("19. abc 는 자기 비밀번호로 로그인", restarted.login("abc", "zz99"), null);

        // 솔트: 같은 비밀번호라도 파일에 저장되는 해시값이 달라야 한다
        restarted.register("가나", "same1");
        restarted.register("다라", "same1");
        List<String> lines = Files.readAllLines(new File(TEST_FILE).toPath(), StandardCharsets.UTF_8);
        String hashA = hashOf(lines, "가나");
        String hashB = hashOf(lines, "다라");
        check("20. 같은 비밀번호도 저장된 해시가 다름(솔트)", String.valueOf(hashA != null && !hashA.equals(hashB)), "true");
        check("21. 파일에 비밀번호 원문이 없음", String.valueOf(lines.toString().contains("same1")), "false");
        check("22. 솔트 계정도 재시작 후 로그인 성공", new AccountManager(TEST_FILE).login("가나", "same1"), null);

        // 로그인 실패 제한: 5번 연속 틀리면 잠금 (테스트에서는 잠금 시간을 0.4초로 줄여서 사용)
        AccountManager lock = new AccountManager(LOCK_FILE, 400);
        lock.register("락테스트", "ab12");
        boolean allWrong = true;
        for (int i = 0; i < AccountManager.MAX_FAILS; i++) {
            allWrong &= AccountManager.ERR_WRONG_PW.equals(lock.login("락테스트", "nope1"));
        }
        check("23. 5번 틀리는 동안은 '비밀번호 틀림'", String.valueOf(allWrong), "true");
        String locked = lock.login("락테스트", "ab12");
        check("24. 잠금 중에는 맞는 비밀번호도 거절", String.valueOf(locked != null && locked.startsWith(AccountManager.ERR_LOCKED)), "true");
        Thread.sleep(500);
        check("25. 잠금 시간이 지나면 로그인 가능", lock.login("락테스트", "ab12"), null);

        // 성공하면 실패 횟수가 초기화된다 
        for (int i = 0; i < AccountManager.MAX_FAILS - 1; i++) lock.login("락테스트", "nope1");
        lock.login("락테스트", "ab12");
        boolean notLocked = true;
        for (int i = 0; i < AccountManager.MAX_FAILS - 1; i++) {
            notLocked &= AccountManager.ERR_WRONG_PW.equals(lock.login("락테스트", "nope1"));
        }
        check("26. 로그인 성공 뒤에는 실패 횟수가 초기화됨", String.valueOf(notLocked), "true");

        // 솔트가 없던 옛날 형식("닉네임:해시") 줄은 지원하지 않는다: 읽지 않고 무시한다
        Files.write(new File(OLD_FILE).toPath(),
                ("옛날:" + sha256("old1") + "\n").getBytes(StandardCharsets.UTF_8));
        AccountManager old = new AccountManager(OLD_FILE);
        check("27. 옛날 형식 줄은 계정으로 불러오지 않음", String.valueOf(old.size()), "0");
        check("28. 옛날 형식 계정은 로그인 불가 (새로 가입해야 함)", old.login("옛날", "old1"), AccountManager.ERR_NO_ACCOUNT);

        records();
        mypageCleanup();
        avatars();
        friends();
        nicknameChange();
        concurrentRename();

        System.out.println("\n결과: 통과 " + pass + " / 실패 " + fail);
        new File(TEST_FILE).delete();
        new File(LOCK_FILE).delete();
        new File(OLD_FILE).delete();
        new File(RECORD_FILE).delete();
        new File(RECORD_FILE + ".tmp").delete();
        mypageCleanup();
        System.exit(fail == 0 ? 0 : 1);
    }

    // 전적 저장 (4주차): 게임 수·승리 수·라이어 승리 수, 서버 재시작 후 유지, 3주차 계정 파일 호환
    private static void records() throws Exception {
        System.out.println("\n[전적 저장]");
        // 3주차까지의 3칸 줄(전적 없음)이 이미 들어 있는 파일에서 시작한다
        AccountManager tmp = new AccountManager(OLD_FILE + ".src");
        tmp.register("예린", "ab12");
        List<String> made = Files.readAllLines(new File(OLD_FILE + ".src").toPath(), StandardCharsets.UTF_8);
        new File(OLD_FILE + ".src").delete();
        String[] f = made.get(0).split(":");
        Files.write(new File(RECORD_FILE).toPath(),
                (f[0] + ":" + f[1] + ":" + f[2] + "\n").getBytes(StandardCharsets.UTF_8));

        AccountManager am = new AccountManager(RECORD_FILE);
        check("29. 전적 칸 없는 3주차 계정도 불러옴", String.valueOf(am.size()), "1");
        check("30. 3주차 계정은 전적 0으로 시작", Arrays.toString(am.getRecord("예린")), "[0, 0, 0]");
        check("31. 3주차 계정 로그인 그대로 됨", am.login("예린", "ab12"), null);
        am.register("현규", "ab12");
        am.register("지호", "ab12");
        check("32. 없는 닉네임 전적은 null", Arrays.toString(am.getRecord("없음")), "null");

        // 1판: 예린 1등, 현규가 라이어로 2라운드 승리
        am.recordGame(List.of("예린", "현규", "지호"), List.of("예린"), Map.of("현규", 2));
        // 2판: 예린·지호 공동 1등, 예린이 라이어로 1라운드 승리, 현규는 중간에 나가서 참가자에 없음
        am.recordGame(List.of("예린", "지호"), List.of("예린", "지호"), Map.of("예린", 1));
        check("33. 예린: 2게임 2승 라이어 1승", Arrays.toString(am.getRecord("예린")), "[2, 2, 1]");
        check("34. 현규: 1게임 0승 라이어 2승 (나간 판은 안 셈)", Arrays.toString(am.getRecord("현규")), "[1, 0, 2]");
        check("35. 지호: 2게임 1승 (공동 1등도 승리)", Arrays.toString(am.getRecord("지호")), "[2, 1, 0]");
        am.recordGame(List.of("예린", "없는사람"), List.of(), Map.of());
        check("36. 가입 안 된 닉네임이 섞여도 나머지는 저장", Arrays.toString(am.getRecord("예린")), "[3, 2, 1]");

        AccountManager restarted = new AccountManager(RECORD_FILE);
        check("37. 서버 재시작 후 전적 유지 (예린)", Arrays.toString(restarted.getRecord("예린")), "[3, 2, 1]");
        check("38. 서버 재시작 후 전적 유지 (현규)", Arrays.toString(restarted.getRecord("현규")), "[1, 0, 2]");
        check("39. 재시작 후에도 비밀번호 로그인 그대로", restarted.login("지호", "ab12"), null);
        List<String> lines = Files.readAllLines(new File(RECORD_FILE).toPath(), StandardCharsets.UTF_8);
        boolean sevenFields = true;
        for (String line : lines) {
            sevenFields &= line.split(":").length == 7;   // 5주차에 프로필 칸이 붙어 7칸
        }
        check("40. 파일 형식이 닉네임:솔트:해시:게임:승리:라이어승리:프로필", String.valueOf(sevenFields && lines.size() == 3), "true");
        check("41. 저장 뒤 임시 파일이 남지 않음", String.valueOf(new File(RECORD_FILE + ".tmp").exists()), "false");
        restarted.register("새사람", "ab12");
        check("42. 전적 저장 뒤 가입한 계정도 재시작 후 유지",
                new AccountManager(RECORD_FILE).login("새사람", "ab12"), null);

        // 전적 칸이 숫자가 아니거나 음수인 줄은 계정 파일이 손상된 것으로 보고 무시한다
        Files.write(new File(RECORD_FILE).toPath(),
                ("a:" + f[1] + ":" + f[2] + ":x:0:0\nb:" + f[1] + ":" + f[2] + ":-1:0:0\n")
                        .getBytes(StandardCharsets.UTF_8));
        check("43. 전적 칸이 잘못된 줄은 무시", String.valueOf(new AccountManager(RECORD_FILE).size()), "0");

        // 여러 방의 게임이 동시에 끝나도 전적이 빠지지 않는지 (recordGame 동기화)
        new File(RECORD_FILE).delete();
        AccountManager con = new AccountManager(RECORD_FILE);
        for (int i = 0; i < 30; i++) {
            con.register("p" + i, "ab12");
        }
        Thread[] th = new Thread[30];
        for (int i = 0; i < 30; i++) {
            final int base = i;
            th[i] = new Thread(() -> {
                for (int k = 0; k < 10; k++) {
                    List<String> ps = List.of("p" + base, "p" + ((base + 1) % 30), "p" + ((base + 2) % 30));
                    con.recordGame(ps, Set.of("p" + base), Map.of());
                }
            });
            th[i].start();
        }
        for (Thread t : th) {
            t.join();
        }
        AccountManager reloaded = new AccountManager(RECORD_FILE);
        boolean allThirty = true;
        for (int i = 0; i < 30; i++) {
            allThirty &= Arrays.toString(reloaded.getRecord("p" + i)).equals("[30, 10, 0]");
        }
        check("44. 30개 방이 동시에 10판씩 끝나도 전적이 정확히 저장됨 (각 30게임 10승)", String.valueOf(allThirty), "true");
    }

    // ===================== 5주차: 마이페이지 =====================

    private static void mypageCleanup() {
        for (String f : new String[] { MY_FILE, MY_FRIENDS, MY_FILE + ".tmp", MY_FRIENDS + ".tmp",
                TEST_FILE + ".friends", LOCK_FILE + ".friends", OLD_FILE + ".friends", RECORD_FILE + ".friends" }) {
            new File(f).delete();
        }
    }

    private static AccountManager fresh() {
        mypageCleanup();
        return reopen();
    }

    // 서버를 껐다 켠 상황
    private static AccountManager reopen() {
        return new AccountManager(MY_FILE, MY_FRIENDS, 200);
    }

    // 프로필 번호
    private static void avatars() throws Exception {
        System.out.println("\n[프로필 그림]");
        AccountManager am = fresh();
        am.register("예린", "ab12");
        check("45. 처음 가입하면 프로필 1번", String.valueOf(am.getAvatar("예린")), "1");
        check("46. 없는 닉네임 프로필은 0", String.valueOf(am.getAvatar("없음")), "0");
        check("47. 프로필 5번으로 변경", am.setAvatar("예린", "5"), null);
        check("48. 범위 밖 번호(9) 거부", am.setAvatar("예린", "9"), AccountManager.ERR_AVATAR);
        check("49. 0번 거부", am.setAvatar("예린", "0"), AccountManager.ERR_AVATAR);
        check("50. 숫자가 아니면 거부", am.setAvatar("예린", "abc"), AccountManager.ERR_AVATAR);
        check("51. 거부된 뒤에도 5번 유지", String.valueOf(am.getAvatar("예린")), "5");
        check("52. 서버 재시작 후 프로필 유지", String.valueOf(reopen().getAvatar("예린")), "5");
        check("53. 재시작 후 로그인 그대로", reopen().login("예린", "ab12"), null);

        // 4주차 형식(6칸) 줄은 프로필 1번으로 읽어야 한다
        String line = Files.readAllLines(new File(MY_FILE).toPath(), StandardCharsets.UTF_8).get(0);
        String six = line.substring(0, line.lastIndexOf(':'));
        String broken = six + ":99";   // 그림 수보다 큰 번호
        Files.write(new File(MY_FILE).toPath(), (six + "\n" + broken.replaceFirst("예린", "현규") + "\n")
                .getBytes(StandardCharsets.UTF_8));
        AccountManager old = reopen();
        check("54. 프로필 칸 없는 4주차 계정도 불러옴", String.valueOf(old.size()), "2");
        check("55. 4주차 계정은 프로필 1번", String.valueOf(old.getAvatar("예린")), "1");
        check("56. 프로필 번호가 범위 밖이면 계정은 살리고 1번", String.valueOf(old.getAvatar("현규")), "1");
    }

    // 친구·친구 요청
    private static void friends() throws Exception {
        System.out.println("\n[친구]");
        AccountManager am = fresh();
        for (String n : new String[] { "예린", "현규", "지호", "민수" }) {
            am.register(n, "ab12");
        }

        check("57. 친구 요청 성공", am.requestFriend("예린", "현규"), null);
        check("58. 요청만으로는 친구 아님", String.valueOf(am.areFriends("예린", "현규")), "false");
        check("59. 받은 사람의 받은 요청 목록에 보임", am.requestsTo("현규").toString(), "[예린]");
        check("60. 보낸 사람의 보낸 요청 목록에 보임", am.requestsFrom("예린").toString(), "[현규]");
        check("61. 없는 닉네임에게 요청 거부", am.requestFriend("예린", "없음"), AccountManager.ERR_NO_ACCOUNT);
        check("62. 나 자신에게 요청 거부", am.requestFriend("예린", "예린"), AccountManager.ERR_FRIEND_SELF);
        check("63. 같은 사람에게 두 번 요청 거부", am.requestFriend("예린", "현규"), AccountManager.ERR_ALREADY_REQUESTED);

        check("64. 수락", am.acceptFriend("현규", "예린"), null);
        check("65. 수락하면 양쪽 모두 친구", am.friendsOf("예린") + "" + am.friendsOf("현규"), "[현규][예린]");
        check("66. 수락하면 받은 요청에서 빠짐", am.requestsTo("현규").toString(), "[]");
        check("67. 이미 친구에게 요청 거부", am.requestFriend("현규", "예린"), AccountManager.ERR_ALREADY_FRIEND);
        check("68. 받은 적 없는 요청 수락 거부", am.acceptFriend("지호", "예린"), AccountManager.ERR_NO_REQUEST);

        am.requestFriend("지호", "예린");
        check("69. 거절", am.rejectFriend("예린", "지호"), null);
        check("70. 거절하면 친구 아니고 요청도 없음",
                am.areFriends("예린", "지호") + "" + am.requestsTo("예린"), "false[]");
        check("71. 거절당해도 다시 요청할 수 있음", am.requestFriend("지호", "예린"), null);

        // 서로 요청 (민수→현규, 현규→민수)
        am.requestFriend("민수", "현규");
        check("72. 서로 요청하면 두 번째 요청이 성공", am.requestFriend("현규", "민수"), null);
        check("73. 서로 요청하면 바로 친구", String.valueOf(am.areFriends("현규", "민수") && am.areFriends("민수", "현규")), "true");
        check("74. 서로 요청 후 남은 요청 없음", am.requestsTo("현규") + "" + am.requestsTo("민수"), "[][]");

        check("75. 친구 끊기", am.removeFriend("민수", "현규"), null);
        check("76. 끊으면 양쪽 목록에서 빠짐", am.friendsOf("현규") + "" + am.friendsOf("민수"), "[예린][]");
        check("77. 친구가 아니면 끊기 거부", am.removeFriend("민수", "현규"), AccountManager.ERR_NOT_FRIEND);

        // 오프라인 요청: 새 객체로 다시 읽어도 남아 있어야 한다
        am.requestFriend("민수", "지호");
        am.requestFriend("예린", "민수");
        AccountManager restarted = reopen();
        check("78. 재시작 후 친구 유지", restarted.friendsOf("예린").toString(), "[현규]");
        check("79. 재시작 후 받은 요청 유지 (오프라인 요청)", restarted.requestsTo("예린").toString(), "[지호]");
        check("80. 재시작 후 여러 요청도 유지", restarted.requestsTo("지호") + "" + restarted.requestsTo("민수"), "[민수][예린]");
        check("81. 재시작 후 수락해도 친구가 됨", restarted.acceptFriend("지호", "민수"), null);
        check("82. 재시작 후 끊은 친구는 그대로 끊김", String.valueOf(restarted.areFriends("현규", "민수")), "false");
        check("83. 수락 결과도 다시 재시작 후 유지", String.valueOf(reopen().areFriends("지호", "민수")), "true");
        check("84. 친구 파일은 따로 저장 (계정 파일은 7칸 그대로)",
                String.valueOf(new File(MY_FRIENDS).exists()
                        && Files.readAllLines(new File(MY_FILE).toPath()).get(0).split(":").length == 7), "true");

        Files.write(new File(MY_FRIENDS).toPath(), "F:예린:현규\nF:예린:유령\nX:a:b\n깨진줄\nR:지호:예린\n"
                .getBytes(StandardCharsets.UTF_8));
        AccountManager messy = reopen();
        check("85. 잘못된 줄·없는 계정 줄은 무시하고 나머지는 읽음",
                messy.friendsOf("예린") + "" + messy.requestsTo("예린"), "[현규][지호]");
    }

    // 닉네임 변경 (전적·프로필·친구·요청이 따라오는지)
    private static void nicknameChange() throws Exception {
        System.out.println("\n[닉네임 변경]");
        AccountManager am = fresh();
        for (String n : new String[] { "예린", "현규", "지호", "민수" }) {
            am.register(n, "ab12");
        }
        am.recordGame(List.of("예린", "현규", "지호"), List.of("예린"), Map.of("예린", 2));
        am.setAvatar("예린", "7");
        am.requestFriend("예린", "현규");
        am.acceptFriend("현규", "예린");      // 예린-현규 친구
        am.requestFriend("지호", "예린");     // 예린이 받은 요청
        am.requestFriend("예린", "민수");     // 예린이 보낸 요청

        check("86. 너무 짧은 닉네임 거부", am.changeNickname("예린", "ab12", "a"), AccountManager.ERR_NICK_LENGTH);
        check("87. 너무 긴 닉네임 거부", am.changeNickname("예린", "ab12", "가나다라마바사아자"), AccountManager.ERR_NICK_LENGTH);
        check("88. 특수문자 닉네임 거부", am.changeNickname("예린", "ab12", "예린!"), AccountManager.ERR_NICK_CHARS);
        check("89. NONE 거부", am.changeNickname("예린", "ab12", "NONE"), AccountManager.ERR_NICK_RESERVED);
        check("90. 지금과 같은 닉네임 거부", am.changeNickname("예린", "ab12", "예린"), AccountManager.ERR_SAME_NICK);
        check("91. 다른 계정 닉네임 거부", am.changeNickname("예린", "ab12", "현규"), AccountManager.ERR_DUPLICATE);
        check("92. 비밀번호 틀리면 거부", am.changeNickname("예린", "zz99", "예린2"), AccountManager.ERR_WRONG_PW);
        check("93. 실패한 뒤에는 아무것도 안 바뀜", am.login("예린", "ab12") + "" + am.friendsOf("현규"), "null[예린]");

        check("94. 닉네임 변경 성공", am.changeNickname("예린", "ab12", "예린2"), null);
        check("95. 새 닉네임 + 같은 비밀번호로 로그인", am.login("예린2", "ab12"), null);
        check("96. 옛 닉네임으로는 로그인 안 됨", am.login("예린", "ab12"), AccountManager.ERR_NO_ACCOUNT);
        check("97. 계정 수는 그대로", String.valueOf(am.size()), "4");
        check("98. 전적이 따라옴", Arrays.toString(am.getRecord("예린2")), "[1, 1, 2]");
        check("99. 프로필이 따라옴", String.valueOf(am.getAvatar("예린2")), "7");
        check("100. 내 친구 목록 그대로", am.friendsOf("예린2").toString(), "[현규]");
        check("101. 친구의 목록에도 새 닉네임", am.friendsOf("현규").toString(), "[예린2]");
        check("102. 받은 요청이 따라옴", am.requestsTo("예린2") + "" + am.requestsTo("예린"), "[지호][]");
        check("103. 보낸 요청도 새 닉네임으로", am.requestsTo("민수") + "" + am.requestsFrom("예린2"), "[예린2][민수]");
        check("104. 옮겨진 요청을 수락할 수 있음", am.acceptFriend("민수", "예린2"), null);
        check("105. 옛 닉네임은 다시 가입할 수 있음 (새 사람)", am.register("예린", "qq11"), null);
        check("106. 새로 가입한 옛 닉네임은 친구가 없음", am.friendsOf("예린") + "" + am.requestsTo("예린"), "[][]");

        AccountManager restarted = reopen();
        check("107. 재시작 후 새 닉네임 로그인", restarted.login("예린2", "ab12"), null);
        check("108. 재시작 후 전적·프로필 유지",
                Arrays.toString(restarted.getRecord("예린2")) + restarted.getAvatar("예린2"), "[1, 1, 2]7");
        check("109. 재시작 후 친구·받은 요청 유지",
                restarted.friendsOf("예린2") + "" + restarted.requestsTo("예린2"), "[현규, 민수][지호]");
        check("110. 재시작 후 옛 닉네임에는 남은 데이터 없음",
                restarted.friendsOf("예린") + "" + restarted.requestsTo("예린") + restarted.getAvatar("예린"), "[][]1");

        for (int i = 0; i < AccountManager.MAX_FAILS; i++) {
            restarted.changeNickname("현규", "wrong1", "현규2");
        }
        String locked = restarted.changeNickname("현규", "ab12", "현규2");
        check("111. 비밀번호 5번 틀리면 맞는 비밀번호도 잠금",
                String.valueOf(locked != null && locked.startsWith(AccountManager.ERR_LOCKED)), "true");
        Thread.sleep(300);
        check("112. 잠금이 풀리면 변경 가능", restarted.changeNickname("현규", "ab12", "현규2"), null);
    }

    // 같은 닉네임으로 동시에 가입·변경하면 하나만 성공해야 한다
    private static void concurrentRename() throws Exception {
        System.out.println("\n[동시 가입·변경]");
        boolean allOk = true;
        for (int round = 0; round < 20; round++) {
            AccountManager am = fresh();
            for (int i = 0; i < 6; i++) {
                am.register("u" + i, "ab12");
            }
            String[] results = new String[10];
            Thread[] th = new Thread[10];
            for (int i = 0; i < 10; i++) {
                final int k = i;
                // 0~5번은 "목표"로 변경, 6~9번은 "목표"로 가입
                th[i] = new Thread(() -> results[k] = (k < 6)
                        ? am.changeNickname("u" + k, "ab12", "목표")
                        : am.register("목표", "zz99"));
            }
            for (Thread t : th) {
                t.start();
            }
            for (Thread t : th) {
                t.join();
            }
            int success = 0;
            for (String r : results) {
                if (r == null) {
                    success++;
                } else if (!r.equals(AccountManager.ERR_DUPLICATE)) {
                    allOk = false;   // 나머지는 모두 "이미 사용 중"이어야 한다
                }
            }
            long lines = Files.readAllLines(new File(MY_FILE).toPath(), StandardCharsets.UTF_8).stream()
                    .filter(l -> l.startsWith("목표:")).count();
            allOk &= success == 1 && lines == 1 && reopen().size() == 6 + (results[6] == null || results[7] == null
                    || results[8] == null || results[9] == null ? 1 : 0);
        }
        check("113. 같은 닉네임으로 동시에 가입·변경해도 하나만 성공 (20회 반복)", String.valueOf(allOk), "true");
    }

    // 계정 파일 줄 목록에서 해당 닉네임의 해시값을 꺼낸다. 없으면 null
    private static String hashOf(List<String> lines, String nickname) {
        for (String line : lines) {
            String[] parts = line.split(":");
            if (parts.length >= 3 && parts[0].equals(nickname)) {
                return parts[2];
            }
        }
        return null;
    }

    // 옛날 형식 줄을 만들기 위한 SHA-256 (AccountManager의 것은 서버 패키지 안에서만 쓸 수 있어서 따로 둠)
    private static String sha256(String text) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest(text.getBytes(StandardCharsets.UTF_8))) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    private static void check(String name, String actual, String expected) {
        boolean ok = (expected == null) ? actual == null : expected.equals(actual);
        if (ok) {
            pass++;
            System.out.println("[통과] " + name);
        } else {
            fail++;
            System.out.println("[실패] " + name + " (기대: " + expected + ", 실제: " + actual + ")");
        }
    }
}
