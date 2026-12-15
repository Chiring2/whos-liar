package client.anim;

import java.awt.Graphics2D;

/** 현규 담당. 연출을 구현하면 재생 중 isDone()에서 false를 반환한다. */
public final class SpeakerCloseupScene implements Scene {
    private final String speaker;
    private final int seconds;
    private String speech = "";

    public SpeakerCloseupScene(String speaker, int seconds) {
        this.speaker = speaker;
        this.seconds = seconds;
    }

    public void onSpeech(String name, String message) {
        if (speaker.equals(name)) speech = message;
    }

    @Override public void start() {}
    @Override public void paint(Graphics2D g, int w, int h) {}
    @Override public boolean isDone() { return true; }
}
