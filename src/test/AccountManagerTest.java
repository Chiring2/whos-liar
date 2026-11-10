package test;

import java.io.File;

import server.AccountManager;

/**
 * AccountManager 단독 테스트 (회원가입·로그인). 서버 없이 이것만 실행해서 확인한다.
 * 실행: java -cp out test.AccountManagerTest
 * (닉네임·비밀번호 형식 검사와 중복 접속은 서버 담당이라 TestClient나 GUI로 확인)
 */
public class AccountManagerTest {
    private static final String TEST_FILE = "test_accounts.txt";
    private static int pass = 0, fail = 0;

    public static void main(String[] args) {
        new File(TEST_FILE).delete(); // 깨끗한 상태에서 시작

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

        System.out.println("\n결과: 통과 " + pass + " / 실패 " + fail);
        new File(TEST_FILE).delete();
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
