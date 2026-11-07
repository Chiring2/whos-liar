package test;

import java.io.File;

import server.AccountManager;

/**
 * AccountManager 단독 테스트. 서버 없이 이것만 실행해서 확인한다.
 * 실행: java -cp out test.AccountManagerTest
 * (형식 검사와 중복 접속은 서버 담당이라 TestClient로 확인)
 */
public class AccountManagerTest {
    private static final String TEST_FILE = "test_accounts.txt";
    private static int pass = 0, fail = 0;

    public static void main(String[] args) {
        new File(TEST_FILE).delete(); // 깨끗한 상태에서 시작

        AccountManager am = new AccountManager(TEST_FILE);
        check("1. 신규 등록", am.checkAccount("예린", "1234"), null);
        check("2. 같은 비번으로 다시 확인", am.checkAccount("예린", "1234"), null);
        check("3. 틀린 비밀번호", am.checkAccount("예린", "9999"), "비밀번호가 틀렸습니다");
        check("4. 다른 사람 신규 등록", am.checkAccount("현규", "abcd"), null);
        check("5. 계정 수 2개", String.valueOf(am.size()), "2");

        // 서버를 껐다 켠 상황: 새 객체를 만들면 파일에서 다시 불러와야 함
        AccountManager restarted = new AccountManager(TEST_FILE);
        check("6. 재시작 후 계정 수 유지", String.valueOf(restarted.size()), "2");
        check("7. 재시작 후 기존 비번 통과", restarted.checkAccount("예린", "1234"), null);
        check("8. 재시작 후 틀린 비번 거부", restarted.checkAccount("현규", "0000"), "비밀번호가 틀렸습니다");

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
