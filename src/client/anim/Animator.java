package client.anim;

import client.Theme;
import java.awt.*;
import java.util.function.IntConsumer;
import javax.swing.*;

/** 서버가 단계를 바꾸면 즉시 교체한다. 이 시계가 전환, 장면 재생, 단계 시간 표시를 함께 구동한다. */
public final class Animator extends JPanel {
    private static final int ENTER_MS = 260;
    private final Timer clock = new Timer(32, e -> tick());
    private final IntConsumer onSecond;
    private Scene scene;
    private long entered;
    private long deadline;
    private int seconds;
    private boolean counting;

    public Animator(IntConsumer onSecond) {
        this.onSecond = onSecond;
        setBackground(Theme.NAVY);
        setPreferredSize(new Dimension(1, 208));
        setVisible(false);
        java.awt.event.MouseAdapter mouse = new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                if (scene != null) scene.click(e.getX(), e.getY(), getWidth(), getHeight());
            }
            @Override public void mouseMoved(java.awt.event.MouseEvent e) {
                boolean hand = scene != null && scene.clickable(e.getX(), e.getY(), getWidth(), getHeight());
                setCursor(Cursor.getPredefinedCursor(hand ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    public Scene currentScene() { return scene; }

    public void play(Scene next) {
        scene = next;
        entered = System.nanoTime();
        if (scene != null) scene.start();
        tick();
    }

    public void countdown(int duration) {
        deadline = System.nanoTime() + Math.max(0, duration) * 1_000_000_000L;
        seconds = Math.max(0, duration);
        counting = seconds > 0;
        onSecond.accept(seconds);
        tick();
    }

    public void stopCountdown() {
        counting = false;
        tick();
    }

    public void reset() {
        play(null);
        countdown(0);
    }

    private void tick() {
        if (counting) {
            int left = (int) Math.max(0, (deadline - System.nanoTime() + 999_999_999L) / 1_000_000_000L);
            if (left != seconds) {
                seconds = left;
                onSecond.accept(left);
            }
            counting = left > 0;
        }
        if (scene != null && scene.isDone()) scene = null;
        setVisible(scene != null);
        if (scene != null) repaint();
        if (scene != null || counting) clock.start();
        else clock.stop();
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        if (scene == null) return;
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            float t = Math.min(1f, (System.nanoTime() - entered) / (ENTER_MS * 1_000_000f));
            g.setComposite(AlphaComposite.SrcOver.derive(t));
            g.translate(0, Math.round(10 * (1 - t) * (1 - t)));
            scene.paint(g, getWidth(), getHeight());
        } finally {
            g.dispose();
        }
    }

    @Override public void removeNotify() {
        clock.stop();
        super.removeNotify();
    }

    @Override public void addNotify() {
        super.addNotify();
        tick();
    }
}
