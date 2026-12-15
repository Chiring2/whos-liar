package client.anim;

import java.awt.*;
import java.awt.geom.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 게임 캐릭터 8명(프로필 사진 8종)의 상반신 그림과 표정 3종.
 * 프로필 사진(avatar_1~8.png)과 같은 사람으로 보이게 사진 그릴 때 쓴 도형 좌표(200 x 200 칸)를 그대로 옮겼다.
 * 원점은 상반신 중심이고 테이블에 앉힐 때 크기는 44 x 42 정도이다.
 */
public final class CharacterArt {
    public enum Face { NORMAL, TALKING, POINTED, SMIRK }
    private CharacterArt() {}

    private enum Hat { NONE, FEDORA, BERET, CAP }
    private enum Hair { SHORT, SLICK, MESSY, LONG, PONY, WAVE }
    private enum Extra { NONE, BOW, GLASSES, TURTLE, MONOCLE, STACHE }

    private record Look(Color skin, Color hair, Color coat, Color shirt, Color tie,
                        Hat hat, Hair style, Extra extra, Color lip) {}

    // 순서는 프로필 사진 avatar_1~8.png와 같다 (중절모, 베레모, 나비넥타이, 동그란 안경, 포니테일, 캡 모자, 외알 안경, 콧수염)
    private static final Look[] LOOKS = {
        new Look(c(0xC9A58A), c(0x2A211B), c(0x6B5A45), c(0xD8CCB4), c(0x6E2A22), Hat.FEDORA, Hair.SHORT, Extra.NONE, null),
        new Look(c(0xD6B49A), c(0x3A271C), c(0x7A6230), c(0xCFC2A6), null, Hat.BERET, Hair.LONG, Extra.NONE, c(0x8E3A30)),
        new Look(c(0xC2A083), c(0x1E1916), c(0x2F3B30), c(0xDDD2BC), null, Hat.NONE, Hair.SLICK, Extra.BOW, null),
        new Look(c(0xCFA88A), c(0x2B2420), c(0x4A4152), c(0xBDB3A2), c(0x2A2530), Hat.NONE, Hair.MESSY, Extra.GLASSES, null),
        new Look(c(0xD9B89E), c(0x4A2C1F), c(0x5E2A26), c(0x5E2A26), null, Hat.NONE, Hair.PONY, Extra.TURTLE, c(0x8E3A30)),
        new Look(c(0xB88F70), c(0x251E19), c(0x2C3640), c(0xA79C88), null, Hat.CAP, Hair.SHORT, Extra.NONE, null),
        new Look(c(0xC7A386), c(0x8C857C), c(0x26221F), c(0xDDD2BC), c(0x3D3A36), Hat.NONE, Hair.SLICK, Extra.MONOCLE, null),
        new Look(c(0xBE9578), c(0x3A2A20), c(0x4B3B30), c(0xCFC2A6), null, Hat.NONE, Hair.WAVE, Extra.STACHE, null),
    };

    private static final double TABLE_SCALE = 0.32;
    private static final Color INK = c(0x1A120D);
    private static final Color SWEAT = c(0x9FB6C4);
    private static final Map<String, Path2D> PATHS = new HashMap<>();
    private static List<String> roster = List.of();
    private static final Map<String, Integer> avatars = new HashMap<>();

    /** /PLAYERS 목록을 받아 두면 결과 장면에서도 테이블과 같은 사람이 나온다. */
    public static void rememberPlayers(String players) {
        List<String> names = new ArrayList<>();
        for (String entry : players.split(",")) {
            String name = entry.trim();
            if (!name.isEmpty() && !names.contains(name)) names.add(name);
        }
        roster = List.copyOf(names);
    }

    /** /PLAYER_AVATARS(닉:번호,...)를 받아 두면 게임 캐릭터가 프로필 사진과 같은 사람이 된다. */
    public static void rememberAvatars(String pairs) {
        for (String pair : pairs.split(",")) {
            int colon = pair.lastIndexOf(':');
            if (colon <= 0) continue;
            try {
                avatars.put(pair.substring(0, colon).trim(), Integer.parseInt(pair.substring(colon + 1).trim()));
            } catch (NumberFormatException ignored) {
                // 번호가 이상하면 아래 입장 순서 규칙으로 정한다
            }
        }
    }

    /** 프로필 번호가 있으면 그 번호, 없으면 입장 순서, 그것도 없으면 이름으로 정해 화면마다 바뀌지 않게 했다. */
    public static int numberOf(String name) {
        Integer avatar = avatars.get(name);
        if (avatar != null && avatar >= 1 && avatar <= LOOKS.length) return avatar;
        int index = roster.indexOf(name);
        if (index >= 0) return index % 6 + 1;
        return Math.floorMod(name.hashCode(), 6) + 1;
    }

    static List<String> roster() { return roster; }

    public static void paint(Graphics2D g, int character, Face face, boolean back) {
        Graphics2D d = (Graphics2D) g.create();
        d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        d.clip(new RoundRectangle2D.Double(-34, -24, 68, 45, 10, 10));   // 어깨까지 보이게 옆은 넉넉히
        d.scale(TABLE_SCALE, TABLE_SCALE);
        d.translate(-100, -96);
        drawBust(d, look(character), face, back, false);
        d.dispose();
    }

    /**
     * 테이블 뒤나 클로즈업에 앉히는 큰 그림. 원점은 상반신 중심이고 몸은 아래로 길게 이어져 테이블이 가린다.
     * 잘라 내지 않으므로 아래쪽은 부르는 쪽에서 테이블이나 화면 끝으로 가려야 한다.
     */
    public static void paintFigure(Graphics2D g, int character, Face face, boolean back, double scale) {
        Graphics2D d = (Graphics2D) g.create();
        d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        d.scale(scale * TABLE_SCALE, scale * TABLE_SCALE);
        d.translate(-100, -96);
        drawBust(d, look(character), face, back, true);
        // 테이블 아래까지 몸을 이어 그려서 어디서 잘려도 옷으로 보이게 한다
        Look p = look(character);
        d.setColor(back ? p.coat.darker() : p.coat);
        d.fill(new Rectangle2D.Double(32, 202, 136, 160));
        d.setPaint(new GradientPaint(0, 202, new Color(0, 0, 0, 90), 0, 300, new Color(0, 0, 0, 170)));
        d.fill(new Rectangle2D.Double(32, 202, 136, 160));
        d.dispose();
    }

    /** 결과 장면에서 쓰는 증명사진. 사진 PNG와 같은 어두운 배경에 가슴까지 담는다. */
    public static void paintPhoto(Graphics2D g, int character, Face face, double x, double y, double size) {
        Graphics2D d = (Graphics2D) g.create();
        d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        d.clip(new RoundRectangle2D.Double(x, y, size, size, size * .06, size * .06));
        d.translate(x, y);
        d.scale(size / 164, size / 164);
        d.translate(-18, -10);
        d.setPaint(new RadialGradientPaint(new Point2D.Double(100, 72), 115, new float[]{0f, .6f, 1f},
                new Color[]{c(0x55473A), c(0x2A221C), c(0x14100D)}));
        d.fill(new Rectangle2D.Double(0, 0, 200, 200));
        drawBust(d, look(character), face, false, false);
        d.dispose();
    }

    private static Look look(int character) {
        return LOOKS[Math.floorMod(character - 1, LOOKS.length)];
    }

    // 증명사진은 가슴까지 넓게 담지만, 테이블에 앉힌 그림은 어깨가 너무 넓어 보여서 좁은 몸을 쓴다
    private static final String WIDE_BODY = "M-2 202 L-2 176 Q8 142 60 132 L84 124 L100 150 L116 124 L140 132 Q192 142 202 176 L202 202 Z";
    private static final String WIDE_BACK = "M-2 202 L-2 176 Q8 142 60 132 Q80 124 100 124 Q120 124 140 132 Q192 142 202 176 L202 202 Z";
    private static final String SLIM_BACK = "M32 202 L32 172 Q36 144 66 134 Q84 125 100 125 Q116 125 134 134 Q164 144 168 172 L168 202 Z";
    private static final String SLIM_BODY = "M32 202 L32 172 Q36 144 66 134 L84 124 L100 150 L116 124 L134 134 Q164 144 168 172 L168 202 Z";

    private static void drawBust(Graphics2D g, Look p, Face face, boolean back, boolean slim) {
        boolean fem = p.style == Hair.LONG || p.style == Hair.PONY;
        boolean open = p.extra == Extra.STACHE;
        if (p.style == Hair.LONG) fill(g, p.hair, "M62 80 Q60 38 100 36 Q140 38 138 80 L141 128 Q128 136 118 126 L82 126 Q72 136 59 128 Z");
        if (p.style == Hair.PONY) fill(g, p.hair, "M114 106 Q114 89 131 89 Q148 89 148 106 Q148 123 131 123 Q114 123 114 106 Z");

        // 뒷모습은 앞섶의 V자 대신 둥근 등판이다
        String body = back ? (slim ? SLIM_BACK : WIDE_BACK) : slim ? SLIM_BODY : WIDE_BODY;
        fill(g, back ? p.coat.darker() : p.coat, body);
        g.setPaint(new GradientPaint(0, 124, new Color(255, 255, 255, 15), 0, 202, new Color(0, 0, 0, 90)));
        g.fill(path(body));

        if (back) {
            // 뒷모습: 목 뒤로 세운 옷깃과 등 가운데 솔기
            fill(g, p.skin.darker(), "M86 96 L86 128 Q100 136 114 128 L114 96 Z");
            fill(g, p.coat.darker().darker(), "M80 128 Q100 120 120 128 L122 138 Q100 130 78 138 Z");
            stroke(g, new Color(0, 0, 0, 50), 1.4f, "M100 136 L100 202");
            if (!fem) {
                g.fill(new Ellipse2D.Double(64, 81, 10, 18));
                g.fill(new Ellipse2D.Double(126, 81, 10, 18));
            }
            fill(g, p.hair, "M68 84 Q64 44 100 40 Q136 44 132 84 L130 104 Q120 122 100 124 Q80 122 70 104 Z");
            // 긴 머리는 뒤에서 보면 귀와 목을 덮는다
            if (p.style == Hair.LONG) {
                fill(g, p.hair, "M62 80 Q60 38 100 36 Q140 38 138 80 Q142 108 136 126 Q120 140 100 134 Q80 140 64 126 Q58 108 62 80 Z");
                stroke(g, new Color(0, 0, 0, 60), 1.4f, "M84 60 Q78 96 82 130 M100 56 Q98 96 100 132 M116 60 Q122 96 118 130");
                stroke(g, new Color(255, 240, 220, 26), 2f, "M76 70 Q72 96 74 118");
            }
            if (p.style == Hair.PONY) fill(g, p.hair, "M64 84 Q62 40 100 38 Q138 40 136 84 L134 108 Q120 124 100 126 Q80 124 66 108 Z M86 112 Q100 104 114 112 L112 140 Q100 146 88 140 Z");
            stroke(g, new Color(255, 240, 220, 28), 2f, "M82 52 Q100 46 118 52");
            drawHat(g, p);
            return;
        }

        if (p.extra == Extra.TURTLE) {
            fill(g, c(0x4A201D), "M82 118 Q100 128 118 118 L120 140 Q100 150 80 140 Z");
        } else {
            fill(g, p.shirt, open ? "M84 124 L100 170 L116 124 L111 120 L100 134 L89 120 Z" : "M84 124 L100 162 L116 124 L111 120 L100 134 L89 120 Z");
            fill(g, new Color(0, 0, 0, 72), slim ? "M66 134 L84 124 L100 172 L84 152 Z M134 134 L116 124 L100 172 L116 152 Z"
                    : "M60 132 L84 124 L100 172 L84 152 Z M140 132 L116 124 L100 172 L116 152 Z");
            if (p.tie != null) fill(g, p.tie, "M96 136 L104 136 L107 176 L100 184 L93 176 Z");
            if (p.extra == Extra.BOW) {
                fill(g, c(0x6E2A22), "M100 136 L86 129 L86 143 Z M100 136 L114 129 L114 143 Z");
                g.setColor(c(0x4E1D18));
                g.fill(new Ellipse2D.Double(97, 133, 6, 6));
            }
        }
        if (p.hat == Hat.CAP) fill(g, c(0x8A6E3C), "M78 122 Q100 140 122 122 L127 138 Q100 156 73 138 Z M106 142 L118 140 L122 178 L109 178 Z");

        fill(g, p.skin, "M86 96 L86 128 Q100 136 114 128 L114 96 Z");
        fill(g, new Color(25, 16, 10, 97), "M86 110 L114 110 L114 128 Q100 136 86 128 Z");
        g.setColor(p.skin);
        g.fill(new Ellipse2D.Double(64, 81, 10, 18));
        g.fill(new Ellipse2D.Double(126, 81, 10, 18));
        Path2D faceShape = path("M70 78 Q70 50 100 48 Q130 50 130 78 L129 100 Q126 118 112 126 Q100 132 88 126 Q74 118 71 100 Z");
        g.fill(faceShape);

        // 왼쪽 조명, 오른쪽 그늘 (프로필 사진의 반쪽 그림자 초상)
        Graphics2D shade = (Graphics2D) g.create();
        shade.clip(faceShape);
        shade.setPaint(new GradientPaint(98, 0, new Color(26, 16, 10, 0), 112, 0, new Color(26, 16, 10, 110)));
        shade.fill(new Rectangle2D.Double(96, 40, 40, 100));
        stroke(shade, new Color(255, 226, 180, 70), 3f, "M66 70 Q70 52 86 48");
        shade.setColor(new Color(200, 110, 90, 26));
        shade.fill(new Ellipse2D.Double(77, 101, 18, 10));
        shade.dispose();

        drawFace(g, p, face, fem, blinking(p));
        drawHair(g, p);

        if (p.extra == Extra.GLASSES) {
            g.setColor(new Color(240, 230, 210, 26));
            g.fill(new Ellipse2D.Double(78.5, 77.5, 19, 19));
            g.fill(new Ellipse2D.Double(102.5, 77.5, 19, 19));
            g.setColor(c(0x15100C));
            g.setStroke(new BasicStroke(2.4f));
            g.draw(new Ellipse2D.Double(78.5, 77.5, 19, 19));
            g.draw(new Ellipse2D.Double(102.5, 77.5, 19, 19));
            g.draw(path("M97.5 86 L102.5 86 M78.5 86 L70 84 M121.5 86 L130 84"));
        }
        if (p.style == Hair.PONY) {
            g.setColor(c(0xC9A45C));
            g.fill(new Ellipse2D.Double(66, 99, 6, 6));
            g.fill(new Ellipse2D.Double(128, 99, 6, 6));
        }
        if (p.extra == Extra.MONOCLE) {
            g.setColor(new Color(240, 230, 210, 30));
            g.fill(new Ellipse2D.Double(102.5, 77.5, 19, 19));
            g.setColor(c(0xC9A45C));
            g.setStroke(new BasicStroke(2.2f));
            g.draw(new Ellipse2D.Double(102.5, 77.5, 19, 19));
            stroke(g, c(0xC9A45C), 1.3f, "M121 90 Q130 118 120 146");
        }
        if (p.extra == Extra.STACHE) fill(g, p.hair, "M86 108 Q93 102 100 106 Q107 102 114 108 Q107 111 100 108.5 Q93 111 86 108 Z");
        drawHat(g, p);
        if (face == Face.POINTED) drawSweat(g);
    }

    // 사람마다 다른 때에 3.6초에 한 번 눈을 감는다 (데모의 깜빡임)
    private static boolean blinking(Look p) {
        long phase = (System.nanoTime() / 1_000_000L + Math.abs(p.skin.getRGB() % 3600)) % 3600;
        return phase < 130;
    }

    private static void drawFace(Graphics2D g, Look p, Face face, boolean fem, boolean blink) {
        float brow = fem ? 2.4f : 3.4f;
        g.setColor(INK);
        if (face == Face.POINTED) {
            // 지목당하면 눈을 가늘게 뜨고 눈썹 안쪽이 올라간다 (억울한 얼굴)
            g.fill(path("M82 88 Q88 85 94 88 Q88 89.5 82 88 Z M106 88 Q112 85 118 88 Q112 89.5 106 88 Z"));
            stroke(g, p.hair, brow, "M80 80 L95 75 M105 75 L120 80");
        } else if (face == Face.SMIRK) {
            // 들킨 라이어: 눈을 반쯤 내리깔고 눈썹 안쪽을 내려 비웃는 얼굴
            g.fill(path("M82 88 Q88 86.2 94 88 Q88 90.2 82 88 Z M106 88 Q112 86.2 118 88 Q112 90.2 106 88 Z"));
            stroke(g, INK, 1.6f, "M81 86.5 L95 86.5 M105 86.5 L119 86.5");
            stroke(g, p.hair, brow, "M80 76 L95 81 M105 81 L120 76");
        } else if (blink) {
            stroke(g, INK, 2f, "M82 88 Q88 89.5 94 88 M106 88 Q112 89.5 118 88");
            stroke(g, p.hair, fem ? 2.4f : 3.6f, fem ? "M80 79 L95 77 M105 77 L120 79" : "M80 78 L95 76.5 M105 76.5 L120 78");
        } else {
            g.fill(path("M82 87 Q88 82.5 94 87 Q88 89.5 82 87 Z M106 87 Q112 82.5 118 87 Q112 89.5 106 87 Z"));
            stroke(g, p.hair, fem ? 2.4f : 3.6f, fem ? "M80 79 L95 77 M105 77 L120 79" : "M80 78 L95 76.5 M105 76.5 L120 78");
        }
        stroke(g, new Color(60, 35, 25, 150), 1.8f, "M100 88 L97 103 Q100 105 104 103");

        Color lip = p.lip != null ? p.lip : c(0x5A3628);
        switch (face) {
            case TALKING -> {
                // 장면 시계가 32ms마다 다시 그리므로 시간만 보고 입을 여닫는다
                double open = (System.nanoTime() / 140_000_000L) % 2 == 0 ? 7 : 3.5;
                Ellipse2D mouth = new Ellipse2D.Double(94, 113 - open / 2, 12, open);
                g.setColor(c(0x3A1E16));
                g.fill(mouth);
                g.setColor(lip);
                g.setStroke(round(1.4f));
                g.draw(mouth);
            }
            case POINTED -> stroke(g, lip, 2f, "M91 115 Q94 112 97 114.5 Q100 117 103 114.5 Q106 112 109 115");
            case SMIRK -> stroke(g, lip, 2.2f, "M92 114 Q99 115.5 105 112.5 Q108 110.8 110 108.5");   // 한쪽 입꼬리만 올라간다
            default -> stroke(g, lip, fem ? 3f : 2f, fem ? "M92 113 Q100 116 108 113" : "M92 113 Q100 114.5 108 113");
        }
    }

    private static void drawHair(Graphics2D g, Look p) {
        switch (p.style) {
            case LONG -> fill(g, p.hair, "M68 86 Q64 44 100 42 Q136 44 133 86 Q128 62 106 58 Q86 66 68 86 Z");
            case PONY -> {
                fill(g, p.hair, "M65 90 Q58 36 100 34 Q142 36 135 90 Q134 76 128 70 Q118 58 100 54 Q82 58 72 70 Q66 76 65 90 Z");
                stroke(g, new Color(0, 0, 0, 70), 1.4f, "M100 36 L100 54 M96 40 Q80 46 72 66 M104 40 Q120 46 128 66");
            }
            case MESSY -> fill(g, p.hair, "M67 84 Q60 46 82 42 L86 36 L94 42 L102 34 L108 42 L118 38 L120 46 Q138 50 133 84 Q128 64 116 60 Q100 68 82 60 Q72 66 67 84 Z");
            case SLICK -> {
                fill(g, p.hair, "M68 82 Q64 44 100 40 Q136 44 132 82 Q130 62 122 58 Q96 52 76 62 Q70 70 68 82 Z");
                stroke(g, new Color(255, 255, 255, 30), 2f, "M84 50 Q100 44 120 50");
            }
            case WAVE -> {
                fill(g, p.hair, "M66 96 L66 82 L72 82 L72 100 Z M134 96 L134 82 L128 82 L128 100 Z");
                fill(g, p.hair, "M66 86 Q58 42 92 34 Q124 28 136 52 Q140 68 134 86 Q131 66 121 58 Q110 64 98 56 Q86 62 76 58 Q69 68 66 86 Z");
                stroke(g, new Color(0, 0, 0, 90), 1.6f, "M80 40 Q74 50 76 58");
            }
            default -> {
                if (p.hat == Hat.NONE) fill(g, p.hair, "M68 84 Q64 44 100 40 Q136 44 132 84 Q128 64 118 60 Q100 66 80 60 Q72 66 68 84 Z");
            }
        }
    }

    private static void drawHat(Graphics2D g, Look p) {
        switch (p.hat) {
            case FEDORA -> {
                fill(g, p.hair, "M67 88 Q64 66 72 60 L128 60 Q136 66 133 88 Q130 74 124 68 L76 68 Q70 74 67 88 Z");
                fill(g, c(0x2B241E), "M67 66 Q66 30 100 28 Q134 30 133 66 Z");
                stroke(g, new Color(0, 0, 0, 100), 3f, "M84 30 Q100 38 116 30");
                g.setColor(c(0x5C4A36));
                g.fill(new Rectangle2D.Double(67, 56, 66, 9));
                g.setColor(c(0x211B16));
                g.fill(new Ellipse2D.Double(43, 57, 114, 20));
            }
            case BERET -> {
                Graphics2D r = (Graphics2D) g.create();
                r.rotate(Math.toRadians(-10), 94, 50);
                r.setColor(c(0x5E1F1C));
                r.fill(new Ellipse2D.Double(52, 37, 84, 26));
                r.dispose();
                g.setColor(c(0x5E1F1C));
                g.fill(new Ellipse2D.Double(93, 33, 6, 6));
            }
            case CAP -> {
                fill(g, p.hair, "M67 90 Q64 70 72 66 L128 66 Q136 70 133 90 Q130 78 124 72 L76 72 Q70 78 67 90 Z");
                fill(g, c(0x3A3430), "M62 72 Q61 36 102 34 Q141 36 140 70 Q100 82 62 72 Z");
                stroke(g, new Color(0, 0, 0, 64), 2f, "M84 40 Q104 34 126 44");
                fill(g, c(0x262120), "M60 70 Q100 80 142 68 L145 76 Q100 90 57 78 Z");
            }
            default -> {}
        }
    }

    private static void drawSweat(Graphics2D g) {
        fill(g, SWEAT, "M137 62 Q131 73 131 78 Q131 84 137 84 Q143 84 143 78 Q143 73 137 62 Z");
        g.setColor(new Color(255, 255, 255, 140));
        g.fill(new Ellipse2D.Double(134, 75, 2.5, 4));
    }

    private static void fill(Graphics2D g, Color color, String d) {
        g.setColor(color);
        g.fill(path(d));
    }

    private static void stroke(Graphics2D g, Color color, float width, String d) {
        g.setColor(color);
        g.setStroke(round(width));
        g.draw(path(d));
    }

    private static BasicStroke round(float width) {
        return new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    }

    private static Color c(int rgb) { return new Color(rgb); }

    /** 사진 그릴 때 쓴 SVG 경로(M, L, Q, Z)를 그대로 읽는다. 매 프레임 다시 만들지 않으려고 저장해 둔다. */
    private static Path2D path(String d) {
        return PATHS.computeIfAbsent(d, key -> {
            Path2D.Double p = new Path2D.Double();
            List<String> tokens = new ArrayList<>();
            for (String s : key.split("\\s+|(?=[MLQZ])|(?<=[MLQZ])")) if (!s.isBlank()) tokens.add(s);
            char cmd = 'M';
            int i = 0;
            while (i < tokens.size()) {
                String s = tokens.get(i);
                if (Character.isLetter(s.charAt(0))) {
                    cmd = s.charAt(0);
                    if (cmd == 'Z') p.closePath();
                    i++;
                } else if (cmd == 'Q') {
                    p.quadTo(num(tokens, i), num(tokens, i + 1), num(tokens, i + 2), num(tokens, i + 3));
                    i += 4;
                } else {
                    if (cmd == 'M') p.moveTo(num(tokens, i), num(tokens, i + 1));
                    else p.lineTo(num(tokens, i), num(tokens, i + 1));
                    cmd = 'L';
                    i += 2;
                }
            }
            return p;
        });
    }

    private static double num(List<String> tokens, int i) { return Double.parseDouble(tokens.get(i)); }
}
