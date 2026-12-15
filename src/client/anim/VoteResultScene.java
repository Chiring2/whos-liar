package client.anim;

import java.awt.Graphics2D;

/** 예린 담당. 연출을 구현하면 재생 중 isDone()에서 false를 반환한다. */
public record VoteResultScene(String counts, String mode, boolean revote) implements Scene {
    @Override public void start() {}
    @Override public void paint(Graphics2D g, int w, int h) {}
    @Override public boolean isDone() { return true; }
}
