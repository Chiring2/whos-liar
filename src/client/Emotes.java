package client;

import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import javax.imageio.ImageIO;
import javax.swing.Icon;

/*
 * 이모티콘 그림 (12/17)
 * 이모지 글꼴은 윈도우·맥마다 모양이 다르고 자바에서는 흑백으로 나오기도 해서 그림 파일로 바꿨다.
 * 서버에는 지금처럼 이모지 글자 하나를 보내고, 받은 쪽 화면에서만 그림 + 짧은 말로 바꿔 보여 준다.
 * (서버·봇은 고칠 필요가 없다)
 */
public final class Emotes {

    // 순서 = images/emote_1.png ~ emote_6.png
    private static final String[] CODES = { "🔍", "🙅", "👍", "😅", "😄", "🤔" };
    private static final String[] LABELS = { "수상해", "나 아니야", "인정", "당황", "웃음", "생각 중" };

    private static final Map<Integer, BufferedImage> files = new HashMap<>();
    private static final Map<String, BufferedImage> sizes = new HashMap<>();

    private Emotes() {}

    public static int count() {
        return CODES.length;
    }

    public static String code(int index) {
        return CODES[index];
    }

    public static String label(int index) {
        return LABELS[index];
    }

    /** 채팅 한 줄이 이모티콘 하나뿐이면 그 번호, 아니면 -1. */
    public static int indexOf(String text) {
        String t = text == null ? "" : text.strip();
        for (int i = 0; i < CODES.length; i++) {
            if (CODES[i].equals(t)) return i;
        }
        return -1;
    }

    /** 글 안에서 가장 먼저 나오는 이모티콘 위치와 번호 {위치, 번호}, 없으면 null. */
    static int[] find(String text, int from) {
        int best = -1, which = -1;
        for (int i = 0; i < CODES.length; i++) {
            int at = text.indexOf(CODES[i], from);
            if (at >= 0 && (best < 0 || at < best)) {
                best = at;
                which = i;
            }
        }
        return best < 0 ? null : new int[] { best, which };
    }

    public static synchronized BufferedImage image(int index) {
        if (files.containsKey(index)) return files.get(index);
        String name = "emote_" + (index + 1) + ".png";
        BufferedImage img = null;
        // 프로필 사진과 같은 순서로 찾는다: jar 안(/images/) → 실행 위치의 images 폴더
        try (InputStream in = Emotes.class.getResourceAsStream("/images/" + name)) {
            if (in != null) img = ImageIO.read(in);
        } catch (IOException e) {
            // 아래 폴더 경로로 다시 시도한다
        }
        if (img == null) {
            File f = new File("images", name);
            try {
                if (f.exists()) img = ImageIO.read(f);
            } catch (IOException e) {
                // 아래에서 한 번에 알린다
            }
        }
        if (img == null) System.err.println("[Emotes] 이모티콘 그림이 없다: images/" + name);
        files.put(index, img);
        return img;
    }

    /*
     * 그림을 size 크기로 그린다. 256px 그림을 한 번에 32px로 줄이면 선이 깨져 보여서(12/17 예린),
     * 실제 화면 픽셀 크기(윈도우 배율 포함)에 맞춰 반씩 여러 번 줄인 그림을 만들어 두고 그대로 찍는다.
     */
    public static void draw(Graphics2D g, int index, double x, double y, double size) {
        double zoom = Math.max(1, Math.abs(g.getTransform().getScaleX()));
        BufferedImage img = scaled(index, (int) Math.round(size * zoom));
        if (img == null) return;
        Graphics2D d = (Graphics2D) g.create();
        d.translate(x, y);
        d.scale(size / img.getWidth(), size / img.getHeight());
        d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        d.drawImage(img, 0, 0, null);
        d.dispose();
    }

    private static synchronized BufferedImage scaled(int index, int px) {
        String key = index + ":" + px;
        BufferedImage cached = sizes.get(key);
        if (cached != null) return cached;
        BufferedImage img = image(index);
        if (img == null || px <= 0) return null;
        int w = img.getWidth();
        while (w / 2 >= px) {   // 반씩 줄이면 모든 픽셀이 고르게 섞여 선이 매끄럽다
            w /= 2;
            img = resize(img, w);
        }
        if (w != px) img = resize(img, px);
        sizes.put(key, img);
        return img;
    }

    private static BufferedImage resize(BufferedImage src, int px) {
        BufferedImage out = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, px, px, null);
        g.dispose();
        return out;
    }

    /** 채팅 기록(JTextPane)에 넣는 그림. 위 draw로 그려서 배율이 커도 선명하다. */
    static Icon icon(int index, int size) {
        return new Icon() {
            @Override public void paintIcon(Component c, Graphics g, int x, int y) {
                draw((Graphics2D) g, index, x, y, size);
            }
            @Override public int getIconWidth() { return size; }
            @Override public int getIconHeight() { return size; }
        };
    }
}
