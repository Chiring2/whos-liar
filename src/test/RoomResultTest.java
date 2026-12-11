package test;

import server.Player;
import server.Room;

/**
 * 게임 종료 후 결과 화면 복귀 단독 테스트 (3주차 테스트 후 추가, 최예린)
 * 서버 없이 Room만으로 확인한다. 실행: java -cp out test.RoomResultTest
 */
public class RoomResultTest {
    private static int pass = 0, fail = 0;

    public static void main(String[] args) throws Exception {
        // 닉네임이 필요 없는 확인이라 접속 정보 없이 Player를 만든다
        Player a = new Player(null), b = new Player(null), c = new Player(null);

        Room room = newRoom(a, b, c);
        check("1. 게임 전에는 시작 가능", room.isEveryoneBack());
        room.startGame();
        room.endGame(60_000);
        check("2. 게임이 끝나면 전원 결과 화면 (3명)", room.countViewingResult() == 3);
        check("3. 한 명이라도 결과 화면에 있으면 시작 불가", !room.isEveryoneBack());
        room.backToRoom(a);
        room.backToRoom(b);
        check("4. 두 명이 돌아와도 한 명 남으면 시작 불가", !room.isEveryoneBack() && room.countViewingResult() == 1);
        room.backToRoom(b);
        check("5. 같은 사람이 두 번 눌러도 문제없음", room.countViewingResult() == 1);
        room.backToRoom(c);
        check("6. 모두 돌아오면 시작 가능", room.isEveryoneBack());

        room = newRoom(a, b, c);
        room.startGame();
        room.endGame(60_000);
        room.backToRoom(a);
        room.leave(c);
        check("7. 결과 화면에서 바로 나간 사람은 기다리지 않음", room.countViewingResult() == 1);
        room.backToRoom(b);
        check("8. 남은 사람이 다 돌아오면 시작 가능", room.isEveryoneBack());

        room = newRoom(a, b, c);
        room.startGame();
        room.endGame(300);
        check("9. 시간이 남아 있으면 시작 불가", !room.isEveryoneBack());
        Thread.sleep(400);
        check("10. 정해진 시간이 지나면 아무도 안 눌러도 시작 가능", room.isEveryoneBack());

        room = newRoom(a, b, c);
        room.startGame();
        room.endGame(60_000);
        Player d = new Player(null);
        room.join(d, "");
        check("11. 결과 화면 중에 새로 들어온 사람은 기다릴 대상이 아님", room.countViewingResult() == 3);

        room = newRoom(a, b, c);
        room.endGame(60_000);
        check("12. 게임 중이 아닐 때 endGame()을 불러도 아무 일 없음", room.isEveryoneBack());

        room = newRoom(a, b, c);
        room.startGame();
        room.endGame(60_000);
        room.backToRoom(a);
        room.backToRoom(b);
        room.backToRoom(c);
        room.startGame();
        room.endGame(60_000);
        check("13. 두 번째 게임이 끝나면 다시 전원 결과 화면", room.countViewingResult() == 3);

        System.out.println("\n결과: 통과 " + pass + " / 실패 " + fail);
        System.exit(fail == 0 ? 0 : 1);
    }

    private static Room newRoom(Player... ps) {
        Room room = new Room(1, "테스트", 8, 1, 10, "NORMAL", "");
        for (Player p : ps) {
            room.join(p, "");
        }
        return room;
    }

    private static void check(String name, boolean ok) {
        if (ok) {
            pass++;
            System.out.println("[통과] " + name);
        } else {
            fail++;
            System.out.println("[실패] " + name);
        }
    }
}
