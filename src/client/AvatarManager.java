package client;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import javax.imageio.ImageIO;
import javax.swing.ImageIcon;

import common.Protocol;

/*
 * 프로필 사진 8종 (최예린, 6주차)
 * images/avatar_1.png ~ avatar_8.png (400x400, 머리~가슴)를 불러와 크기에 맞게 줄여 쓴다.
 * 서버에는 번호(1~8)만 저장한다 (Protocol.AVATAR_COUNT).
 */
public final class AvatarManager {

    // 동그란 사진은 정사각형 그림에서 얼굴 쪽만 잘라 쓴다 (그림 한 변을 1로 본 비율)
    private static final double CIRCLE_X = 26 / 164.0;
    private static final double CIRCLE_Y = 20 / 164.0;
    private static final double CIRCLE_SIZE = 112 / 164.0;

    private static final Map<Integer, BufferedImage> files = new HashMap<>();
    // 같은 사진을 화면마다 계속 다시 줄이지 않으려고 만들어 둔 걸 재사용한다
    private static final Map<String, ImageIcon> cache = new HashMap<>();

    private AvatarManager() {}

    public static int count() {
        return Protocol.AVATAR_COUNT;
    }

    /** 사각 증명사진, 머리~가슴 (마이페이지 선택칸, 신분증) */
    public static ImageIcon icon(int number, int size) {
        return cached(number, size, false);
    }

    /** 동그란 사진, 얼굴 위주 (친구 목록처럼 작게 여러 개 보일 때) */
    public static ImageIcon circleIcon(int number, int size) {
        return cached(number, size, true);
    }

    private static synchronized ImageIcon cached(int number, int size, boolean circle) {
        int n = Math.max(1, Math.min(count(), number));
        String key = (circle ? "C" : "S") + n + "_" + size;
        ImageIcon icon = cache.get(key);
        if (icon == null) {
            icon = new ImageIcon(scale(load(n), size, circle));
            cache.put(key, icon);
        }
        return icon;
    }

    private static BufferedImage scale(BufferedImage file, int size, boolean circle) {
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        if (circle) {
            g.setClip(new Ellipse2D.Double(0, 0, size, size));
        }
        if (file == null) {
            // 그림을 못 찾았을 때 화면이 깨지지 않게 빈 사진 칸만 둔다
            g.setColor(new Color(0x2A221C));
            g.fillRect(0, 0, size, size);
            g.dispose();
            return out;
        }
        BufferedImage src = file;
        if (circle) {
            int n = file.getWidth();
            src = file.getSubimage((int) Math.round(n * CIRCLE_X), (int) Math.round(n * CIRCLE_Y),
                (int) Math.round(n * CIRCLE_SIZE), (int) Math.round(n * CIRCLE_SIZE));
        }
        // 크게 줄일 때 drawImage만 쓰면 자글자글해져서 평균을 내며 줄이는 방식을 쓴다
        g.drawImage(src.getScaledInstance(size, size, Image.SCALE_AREA_AVERAGING), 0, 0, null);
        g.dispose();
        return out;
    }

    // PaperFormPanel의 키아트와 같은 방식: jar 안(/images/)을 먼저 보고, 없으면 실행 위치의 images 폴더를 본다
    private static synchronized BufferedImage load(int number) {
        if (files.containsKey(number)) return files.get(number);
        String name = "avatar_" + number + ".png";
        BufferedImage img = null;
        try (InputStream in = AvatarManager.class.getResourceAsStream("/images/" + name)) {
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
        if (img == null) {
            System.err.println("[AvatarManager] 프로필 사진이 없다: images/" + name);
        }
        files.put(number, img);   // 없을 때도 넣어 두어 매번 파일을 찾지 않게 한다
        return img;
    }
}
