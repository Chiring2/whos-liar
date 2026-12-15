package client.anim;

import java.awt.Graphics2D;

/** EDT에서 실행한다. 완료된 장면은 접히고 기존 조작 화면이 공간을 돌려받는다. */
public interface Scene {
    void start();
    void paint(Graphics2D g, int w, int h);
    boolean isDone();

    /** 결과처럼 장면이 내용을 다 보여 주면 아래 조작 칸을 접어 무대를 넓힌다. */
    default boolean coversStage() { return false; }

    /** 무대를 눌렀을 때(카드 고르기처럼 무대에서 바로 조작하는 장면만 쓴다). 좌표는 무대 기준 px. */
    default void click(int x, int y, int w, int h) {}

    /** 그 자리를 누를 수 있으면 true. 마우스 커서를 손 모양으로 바꾸는 데 쓴다. */
    default boolean clickable(int x, int y, int w, int h) { return false; }
}
