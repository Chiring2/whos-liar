package client.anim;

import java.awt.Graphics2D;

/** 현규 담당. 연출을 구현하면 재생 중 isDone()에서 false를 반환한다. */
public final class CardScene implements Scene {
    private final int count;
    private final String me;
    private final java.util.Map<Integer, String> taken = new java.util.LinkedHashMap<>();

    public CardScene(int count, String me) {
        this.count = count;
        this.me = me;
    }

    public void markTaken(int number, String name) { taken.put(number, name); }

    @Override public void start() {}
    @Override public void paint(Graphics2D g, int w, int h) {}
    @Override public boolean isDone() { return true; }
}
