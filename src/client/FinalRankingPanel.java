package client;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import javax.swing.ButtonModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/*
 * 최종 순위 화면 (최예린, 6주차)
 * 수사 보드에 뒤집혀 꽂힌 사진이 꼴등부터 한 장씩 앞면으로 돌아가고 1위는 마지막에 나온다.
 * 게임 화면 대신 창 전체를 쓴다 (MainFrame "RANKING" 카드).
 */
public class FinalRankingPanel extends JPanel {

    private static final int AUTO_RETURN = 15;
    private static final int FIRST_DELAY = 600;     // 화면이 뜨고 첫 장을 뒤집기까지 (ms)
    private static final int STEP_DELAY = 700;      // 한 장 뒤집고 다음 장까지 (ms)
    private static final int FLIP_TIME = 240;       // 한 장 뒤집는 데 걸리는 시간 (ms)
    private static final int LAST_PAUSE = 600;      // 1위만 조금 더 뜸 들인다 (ms)
    private static final int BOTTOM = 96;           // 아래쪽 버튼 자리

    private static final Color PAPER = new Color(0xEADFC6);
    private static final Color PHOTO_PAPER = new Color(0xF4ECD9);
    private static final Color PHOTO_BACK = new Color(0xD9CFB8);
    private static final Color PHOTO_EDGE = new Color(0xA8956F);
    private static final Color INK = new Color(0x2A231D);
    private static final Color INK_SUB = new Color(0x6B5B47);
    private static final Color INK_BRASS = new Color(0x7A5A22);
    private static final Color THREAD = new Color(0x8E3A2E);
    private static final Color PIN = new Color(0xB8914A);

    // 사진 크기와 자리는 1020x540 보드 기준으로 정해 두고 창 크기에 맞춰 늘리고 줄인다
    private static final int BASE_W = 1020;
    private static final int BASE_H = 540;
    private static final int[] PHOTO_SIZE = {150, 118, 104};
    private static final double[] ROW_Y = {0.05, 0.34, 0.64};

    private static class Entry {
        final int rank;
        final String name;
        final int score;

        Entry(int rank, String name, int score) {
            this.rank = rank;
            this.name = name;
            this.score = score;
        }
    }

    private final List<Entry> rankings = new ArrayList<>();
    // 다른 사람 사진 번호는 아직 서버가 보내 주지 않아서 아는 것만 넣어 둔다 (없으면 실루엣)
    private final Map<String, Integer> avatars = new HashMap<>();
    private String myName = "";

    private final JButton returnButton = new DeskButton("대기실로 돌아가기", true);
    private final JButton leaveButton = new DeskButton("방 나가기", false);
    private String autoReturnText = "";

    private Runnable onReturn;
    private Runnable onAutoReturn;
    private Runnable onLeave;
    private Timer autoReturnTimer;
    private int autoReturnSeconds = AUTO_RETURN;

    // revealed = 앞면이 보이는 장 수 (꼴등부터 센다), flip = 지금 뒤집히는 장의 진행 정도 (0~1, 없으면 -1)
    private Timer revealTimer;
    private long revealStart;
    private int revealed;
    private double flip = -1;

    private BufferedImage cork;

    public FinalRankingPanel() {
        setOpaque(true);
        setLayout(null);
        setPreferredSize(new Dimension(Theme.WINDOW_WIDTH, Theme.WINDOW_HEIGHT));

        returnButton.setEnabled(false);
        returnButton.addActionListener(e -> {
            if (onReturn != null) {
                onReturn.run();
            }
        });

        leaveButton.setEnabled(false);
        leaveButton.addActionListener(e -> {
            stopAutoReturn();
            if (onLeave != null) {
                onLeave.run();
            }
        });

        add(returnButton);
        add(leaveButton);
    }

    public void setReturnAction(Runnable action) {
        onReturn = action;
    }

    public void setLeaveAction(Runnable action) {
        onLeave = action;
    }

    // 15초 만료는 서버에서도 자동 복귀 처리하므로 재요청을 보내지 않는다.
    public void setAutoReturnAction(Runnable action) {
        onAutoReturn = action;
    }

    // 내 사진에 "(나)"를 붙이고 내 프로필 사진을 쓰려고 받는다
    public void setMe(String nickname, int avatar) {
        myName = nickname == null ? "" : nickname;
        if (avatar > 0) {
            avatars.put(myName, avatar);
        }
    }

    public void setAvatar(String nickname, int avatar) {
        if (nickname != null && avatar > 0) {
            avatars.put(nickname, avatar);
        }
    }

    public void stopAutoReturn() {
        if (autoReturnTimer != null) {
            autoReturnTimer.stop();
            autoReturnTimer = null;
        }
    }

    private void startAutoReturn(int seconds) {
        stopAutoReturn();
        autoReturnSeconds = seconds;
        autoReturnText = seconds + "초 후 자동으로 대기실로 돌아갑니다.";
        autoReturnTimer = new Timer(1000, e -> {
            autoReturnSeconds--;
            autoReturnText = autoReturnSeconds + "초 후 자동으로 대기실로 돌아갑니다.";
            repaint();
            if (autoReturnSeconds <= 0) {
                stopAutoReturn();
                if (onAutoReturn != null) {
                    onAutoReturn.run();
                }
            }
        });
        autoReturnTimer.start();
    }

    // /GAME_OVER|닉네임:점수,닉네임:점수,... (서버가 점수 높은 순으로 보낸다)
    public void showRankings(String scores) {
        rankings.clear();
        int position = 0;
        int rank = 0;
        Integer previousScore = null;

        if (scores != null && !scores.trim().isEmpty()) {
            for (String entry : scores.split(",")) {
                int separator = entry.lastIndexOf(':');
                if (separator <= 0) {
                    continue;
                }
                String nickname = entry.substring(0, separator).trim();
                String scoreText = entry.substring(separator + 1).trim();
                try {
                    int score = Integer.parseInt(scoreText);
                    if (nickname.isEmpty()) {
                        continue;
                    }
                    position++;
                    // 같은 점수라면 공동 순위
                    if (previousScore == null || previousScore != score) {
                        rank = position;
                    }
                    previousScore = score;
                    rankings.add(new Entry(rank, nickname, score));
                } catch (NumberFormatException e) {
                    System.out.println("잘못된 최종 점수: " + entry);
                }
            }
        }
        // 보드 자리가 6칸이라 7명 이상이 오면 6위까지만 꽂는다
        while (rankings.size() > 6) {
            rankings.remove(rankings.size() - 1);
        }

        returnButton.setEnabled(true);
        leaveButton.setEnabled(true);
        startAutoReturn(AUTO_RETURN);
        startReveal();
    }

    // 다음 게임을 위한 초기화
    public void reset() {
        stopAutoReturn();
        stopReveal();
        rankings.clear();
        revealed = 0;
        returnButton.setEnabled(false);
        leaveButton.setEnabled(false);
        autoReturnText = "";
        repaint();
    }

    private void stopReveal() {
        if (revealTimer != null) {
            revealTimer.stop();
            revealTimer = null;
        }
        flip = -1;
    }

    // 꼴등부터 한 장씩 뒤집는다. 컴퓨터가 느려 타이머가 밀려도 같은 속도로 보이게 흐른 시간으로 계산한다
    private void startReveal() {
        stopReveal();
        revealed = 0;
        revealStart = System.currentTimeMillis();
        revealTimer = new Timer(16, e -> {
            long elapsed = System.currentTimeMillis() - revealStart;
            int n = rankings.size();
            revealed = 0;
            flip = -1;
            for (int k = 0; k < n; k++) {
                long begin = flipBegin(k, n);
                if (elapsed >= begin + FLIP_TIME) {
                    revealed = k + 1;
                } else {
                    if (elapsed >= begin) {
                        flip = (elapsed - begin) / (double) FLIP_TIME;
                    }
                    break;
                }
            }
            if (revealed >= n) {
                stopReveal();
            }
            repaint();
        });
        revealTimer.start();
        repaint();
    }

    // 꼴등부터 k번째 장이 뒤집히기 시작하는 시각 (ms)
    private static long flipBegin(int k, int n) {
        long begin = FIRST_DELAY + (long) k * (STEP_DELAY + FLIP_TIME);
        return k == n - 1 && n > 1 ? begin + LAST_PAUSE : begin;
    }

    private boolean allRevealed() {
        return !rankings.isEmpty() && revealed >= rankings.size();
    }

    @Override
    public void doLayout() {
        int y = getHeight() - 62;
        int right = getWidth() - 40;
        leaveButton.setBounds(right - 150, y, 150, 42);
        returnButton.setBounds(right - 150 - 12 - 180, y, 180, 42);
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = smooth(g0);
        int w = getWidth();
        int h = getHeight();

        g.setPaint(new RadialGradientPaint(new Point2D.Float(w * 0.5f, h * 0.45f), Math.max(w, h) * 0.65f,
            new float[] {0f, 0.45f, 1f},
            new Color[] {new Color(0x3B312A), new Color(0x2A231E), new Color(0x17130F)}));
        g.fillRect(0, 0, w, h);

        int bx = 50;
        int by = 34;
        int bw = w - 100;
        int bh = h - by - BOTTOM - 10;
        drawBoard(g, bx, by, bw, bh);

        double scale = Math.min(bw / (double) BASE_W, bh / (double) BASE_H);
        int[][] spots = spots(bx, by, bw, bh);

        drawNote(g, bx + 30, by + 22, scale);

        // 실을 먼저 그려야 사진이 그 위에 덮인다
        g.setColor(THREAD);
        g.setStroke(new BasicStroke(1.6f));
        for (int i = 1; i < rankings.size(); i++) {
            int p = parent(i);
            g.drawLine(spots[p][0], spots[p][1] + 4, spots[i][0], spots[i][1] + 4);
        }
        g.setStroke(new BasicStroke(1f));

        for (int i = rankings.size() - 1; i >= 0; i--) {
            int size = (int) Math.round(PHOTO_SIZE[row(i)] * scale);
            drawPhoto(g, i, spots[i][0], spots[i][1], size);
        }

        g.setFont(Theme.font(Font.PLAIN, 12));
        g.setColor(Theme.MUTED);
        FontMetrics fm = g.getFontMetrics();
        int textX = getWidth() - 40 - (180 + 12 + 150) / 2 - fm.stringWidth(autoReturnText) / 2;
        g.drawString(autoReturnText, textX, h - 74);
        g.dispose();
    }

    // 1위 한 장, 2~3위 두 장, 4~6위 세 장으로 세 줄을 만든다
    private static int row(int index) {
        return index == 0 ? 0 : index <= 2 ? 1 : 2;
    }

    private int parent(int index) {
        if (index <= 2) {
            return 0;
        }
        int p = index <= 4 ? 1 : 2;
        return p < rankings.size() ? p : 0;
    }

    // 각 사진의 핀 자리 (가운데 x, 위쪽 y)
    private int[][] spots(int bx, int by, int bw, int bh) {
        int n = rankings.size();
        int[][] spots = new int[n][2];
        int[] start = {0, 1, 3};
        int[] count = {Math.min(n, 1), Math.max(0, Math.min(n, 3) - 1), Math.max(0, n - 3)};
        for (int i = 0; i < n; i++) {
            int r = row(i);
            int k = i - start[r];
            double fx = count[r] == 1 ? 0.5 : (r == 1 ? 0.31 + 0.38 * k : 0.15 + 0.35 * k * 2 / (count[r] - 1.0));
            if (r == 2 && count[r] == 2) {
                fx = 0.3 + 0.4 * k;
            }
            spots[i][0] = bx + (int) Math.round(bw * fx);
            spots[i][1] = by + (int) Math.round(bh * ROW_Y[r]) + 18;
        }
        return spots;
    }

    private void drawBoard(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(new Color(0, 0, 0, 120));
        g.fillRect(x + 8, y + 10, w, h);
        g.setColor(new Color(0x4A3A2A));
        g.fillRect(x - 10, y - 10, w + 20, h + 20);
        if (cork == null || cork.getWidth() != w || cork.getHeight() != h) {
            cork = makeCork(w, h);
        }
        g.drawImage(cork, x, y, null);
    }

    // 코르크 알갱이는 매번 찍으면 무거워서 크기가 바뀔 때만 한 번 그려 둔다
    private static BufferedImage makeCork(int w, int h) {
        BufferedImage img = new BufferedImage(Math.max(1, w), Math.max(1, h), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setPaint(new RadialGradientPaint(new Point2D.Float(w / 2f, h * 0.4f), Math.max(w, h) * 0.7f,
            new float[] {0f, 1f}, new Color[] {new Color(0x7A6248), new Color(0x4E3E2E)}));
        g.fillRect(0, 0, w, h);
        Random random = new Random(3);
        for (int i = 0; i < w * h / 250; i++) {
            g.setColor(new Color(0, 0, 0, random.nextInt(40)));
            g.fillRect(random.nextInt(w), random.nextInt(h), 2, 2);
        }
        g.dispose();
        return img;
    }

    // 왼쪽 위 메모: 다 뒤집히기 전엔 궁금하게, 다 뒤집히면 제목으로 바뀐다
    private void drawNote(Graphics2D g0, int x, int y, double scale) {
        Graphics2D g = (Graphics2D) g0.create();
        int w = (int) (200 * scale);
        int h = (int) (56 * scale);
        g.rotate(Math.toRadians(-2), x + w / 2.0, y + h / 2.0);
        g.setColor(new Color(0, 0, 0, 110));
        g.fillRect(x + 4, y + 6, w, h);
        g.setColor(PAPER);
        g.fillRect(x, y, w, h);
        g.setColor(new Color(0xB9A47E));
        g.drawRect(x, y, w, h);
        String text = allRevealed() ? "최종 순위" : "누가 1위일까?";
        g.setFont(Theme.titleFont(Font.BOLD, (int) (20 * scale)));
        g.setColor(INK);
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, x + (w - fm.stringWidth(text)) / 2f, y + h / 2f + (fm.getAscent() - fm.getDescent()) / 2f + 2);
        g.dispose();
        drawPin(g0, x + w / 2, y + 6);
    }

    // index번째 사진 한 장. 앞면인지, 뒤집히는 중인지는 revealed와 flip으로 정한다
    private void drawPhoto(Graphics2D g0, int index, int cx, int top, int size) {
        Entry e = rankings.get(index);
        boolean first = index == 0;
        int pad = Math.max(6, size / 16);
        int caption = first ? 40 : 34;
        int fw = size + pad * 2;
        int fh = size + pad + caption;
        int x = cx - fw / 2;

        int fromBottom = rankings.size() - 1 - index;   // 꼴등이 0
        boolean front = fromBottom < revealed;
        double squash = 1;
        if (fromBottom == revealed && flip >= 0) {
            double t = flip;
            squash = Math.abs(Math.cos(Math.PI * t));
            front = t >= 0.5;
        }

        Graphics2D g = (Graphics2D) g0.create();
        double tilt = ((index * 37) % 5 - 2) * 0.012;    // 사진마다 조금씩 삐뚤게 꽂는다
        g.rotate(tilt, cx, top + fh / 2.0);
        g.translate(cx, 0);
        g.scale(Math.max(0.02, squash), 1);
        g.translate(-cx, 0);

        g.setColor(new Color(0, 0, 0, 110));
        g.fillRect(x + 4, top + 6, fw, fh);
        if (front) {
            g.setColor(PHOTO_PAPER);
            g.fillRect(x, top, fw, fh);
            g.setColor(PHOTO_EDGE);
            g.drawRect(x, top, fw, fh);
            drawFace(g, e.name, x + pad, top + pad, size);
            String label = e.rank + "위 " + label(e.name) + " · " + e.score + "점";
            g.setFont(Theme.font(Font.BOLD, first ? 14 : 12));
            g.setColor(first ? INK_BRASS : INK);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(label, cx - fm.stringWidth(label) / 2f, top + size + pad + caption / 2f + 6);
        } else {
            g.setColor(PHOTO_BACK);
            g.fillRect(x, top, fw, fh);
            g.setColor(new Color(0xB9A47E));
            g.drawRect(x, top, fw, fh);
            g.setFont(Theme.titleFont(Font.BOLD, size / 2));
            g.setColor(new Color(0x8C7A5C));
            FontMetrics fm = g.getFontMetrics();
            g.drawString("?", cx - fm.stringWidth("?") / 2f, top + pad + size / 2f + fm.getAscent() / 3f);
            String rank = e.rank + "위";
            g.setFont(Theme.titleFont(Font.BOLD, 16));
            g.setColor(INK);
            fm = g.getFontMetrics();
            g.drawString(rank, cx - fm.stringWidth(rank) / 2f, top + size + pad + caption / 2f + 6);
        }
        g.dispose();
        drawPin(g0, cx, top + 4);
    }

    private String label(String name) {
        return name.equals(myName) ? name + " (나)" : name;
    }

    // 사진 번호를 모르는 사람은 그림자 실루엣으로 대신한다
    private void drawFace(Graphics2D g, String name, int x, int y, int size) {
        Integer number = avatars.get(name);
        if (number != null) {
            g.drawImage(AvatarManager.icon(number, size).getImage(), x, y, null);
            return;
        }
        Graphics2D s = (Graphics2D) g.create();
        s.clipRect(x, y, size, size);
        s.setPaint(new GradientPaint(x, y, new Color(0x3A302A), x, y + size, new Color(0x241D18)));
        s.fillRect(x, y, size, size);
        s.setColor(new Color(0x5A4A3A));
        s.fill(new Ellipse2D.Float(x + size * 0.32f, y + size * 0.2f, size * 0.36f, size * 0.42f));
        s.fill(new RoundRectangle2D.Float(x + size * 0.14f, y + size * 0.66f, size * 0.72f, size * 0.5f,
            size * 0.4f, size * 0.4f));
        s.dispose();
    }

    private static void drawPin(Graphics2D g, int x, int y) {
        g.setColor(new Color(0, 0, 0, 90));
        g.fillOval(x - 5, y - 3, 12, 12);
        g.setColor(PIN);
        g.fillOval(x - 6, y - 6, 12, 12);
        g.setColor(new Color(255, 255, 255, 90));
        g.fillOval(x - 3, y - 4, 4, 4);
    }

    private static Graphics2D smooth(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        return g;
    }

    // 어두운 책상 위 버튼: 밝은 종이색으로 채운 것 / 테두리만 있는 것
    private static class DeskButton extends JButton {
        private final boolean filled;

        DeskButton(String text, boolean filled) {
            super(text);
            this.filled = filled;
            setFont(Theme.BUTTON_FONT);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            ButtonModel m = getModel();
            if (filled) {
                g.setColor(!isEnabled() ? new Color(0x8A7C69)
                    : m.isPressed() ? new Color(0xCDBE9E)
                    : m.isRollover() ? new Color(0xF4ECD9) : PAPER);
                g.fillRect(0, 0, getWidth(), getHeight());
            } else {
                if (m.isRollover()) {
                    g.setColor(new Color(255, 245, 225, 20));
                    g.fillRect(0, 0, getWidth(), getHeight());
                }
                g.setColor(new Color(0x8C7A5C));
                g.setStroke(new BasicStroke(1.4f));
                g.drawRect(1, 1, getWidth() - 2, getHeight() - 2);
            }
            g.setFont(getFont());
            g.setColor(filled ? INK : isEnabled() ? Theme.TEXT : Theme.DISABLED_TEXT);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(getText(), (getWidth() - fm.stringWidth(getText())) / 2f,
                (getHeight() + fm.getAscent() - fm.getDescent()) / 2f);
            g.dispose();
        }
    }

    // 서버 없이 화면 미리보기
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            Theme.install();
            JFrame frame = new JFrame("Who's Liar - 최종 순위 미리보기");
            FinalRankingPanel panel = new FinalRankingPanel();
            panel.setReturnAction(() ->
                JOptionPane.showMessageDialog(panel, "대기실 복귀 버튼 클릭 (미리보기)"));
            panel.setMe("테스트C", 2);
            panel.showRankings("테스트A:7,테스트B:5,테스트C:5,테스트D:3,테스트E:2,테스트F:0");
            frame.setContentPane(panel);
            frame.setSize(Theme.WINDOW_WIDTH, Theme.WINDOW_HEIGHT);
            frame.setLocationRelativeTo(null);
            frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            frame.setVisible(true);
        });
    }
}
