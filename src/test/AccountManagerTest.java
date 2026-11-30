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
 * AccountManager 단독 테스트 (회원가입·로그인·솔트·로그인 실패 제한, 4주차 전적 저장). 서버 없이 이것만 실행해서 확인한다.
 * 실행: java -cp out test.AccountManagerTest
 * (닉네임·비밀번호 형식 검사와 중복 접속은 서버 담당이라 TestClient나 GUI로 확인)
 */
public class AccountManagerTest {
    private static final String TEST_FILE = "test_accounts.txt";
    private static final String LOCK_FILE = "test_accounts_lock.txt";
    private static final String OLD_FILE = "test_accounts_old.txt";
    private static final String RECORD_FILE = "test_accounts_record.txt";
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

        System.out.println("\n결과: 통과 " + pass + " / 실패 " + fail);
        new File(TEST_FILE).delete();
        new File(LOCK_FILE).delete();
        new File(OLD_FILE).delete();
        new File(RECORD_FILE).delete();
        new File(RECORD_FILE + ".tmp").delete();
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
        boolean sixFields = true;
        for (String line : lines) {
            sixFields &= line.split(":").length == 6;
        }
        check("40. 파일 형식이 닉네임:솔트:해시:게임:승리:라이어승리", String.valueOf(sixFields && lines.size() == 3), "true");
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
