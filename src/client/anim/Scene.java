package client.anim;

import java.awt.Graphics2D;

/** EDT에서 실행한다. 완료된 장면은 접히고 기존 조작 화면이 공간을 돌려받는다. */
public interface Scene {
    void start();
    void paint(Graphics2D g, int w, int h);
    boolean isDone();
}
