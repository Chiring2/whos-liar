package client.anim;

import java.awt.Graphics2D;

/** 예린 담당. 연출을 구현하면 재생 중 isDone()에서 false를 반환한다. */
public record VerdictScene(Stage stage) implements Scene {
    public interface Stage {}
    public record Reveal(String accused, int votes, String role, String counts) implements Stage {}
    public record Guess(String liar, String me, int seconds) implements Stage {}
    public record Result(String winner, String liar, String word, String scores, String liarWord, String spy) implements Stage {}

    @Override public void start() {}
    @Override public void paint(Graphics2D g, int w, int h) {}
    @Override public boolean isDone() { return true; }
}
