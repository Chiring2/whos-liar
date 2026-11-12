package server;

/**
 * 방 안에서의 게임 정보. 방에 들어갈 때 만들고 나가면 버린다.
 * (접속 정보는 ClientHandler, 게임 정보는 Player로 나눔)
 * ※ 2~3주차에 채움
 */
public class Player {

    private final ClientHandler handler;  // 이 플레이어에게 메시지 보낼 때 사용

    private int score = 0;          // 누적 점수
    private String role;            // CITIZEN / LIAR  (3주차)
    private int pickedCard = -1;    // 고른 카드 번호  (3주차)
    private String voteTarget;      // 투표한 닉네임   (3주차)

    public Player(ClientHandler handler) {
        this.handler = handler;
    }

    public ClientHandler getHandler() {
        return handler;
    }

    public String getNickname() {
        return handler.getNickname();
    }

    public void send(String msg) {
        handler.send(msg);
    }

    public int getScore() {
        return score;
    }

    public void addScore(int delta) {
        score += delta;
    }

    // TODO(3주차) role, pickedCard, voteTarget getter/setter 및 라운드 초기화 메서드
}
