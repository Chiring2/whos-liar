package client;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Cursor;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.ButtonModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * 로그인·회원가입 화면이 같이 쓰는 틀 (6주차).
 * 왼쪽에 키아트(수사 보드), 오른쪽에 밝은 '사건 서류철'을 그리고 실패 흔들림·성공 도장·종이 넘김 연출을 맡는다.
 * 두 화면이 모양은 같고 입력칸과 버튼만 달라서, 그리는 코드를 한곳에 모아 두 번 쓰지 않게 했다.
 */
public abstract class PaperFormPanel extends JPanel {

    protected static final int NO_ERROR = -1;

    private static final int PAPER_W = 440;
    private static final int PAPER_H = 596;
    private static final int TAB_H = 30;          // 서류철 위에 튀어나온 탭 높이
    private static final int RIGHT_MARGIN = 48;
    private static final int FIELD_X = 56;
    private static final int FIELD_W = PAPER_W - FIELD_X * 2;
    private static final int[] FIELD_Y = {190, 264, 338};   // 각 입력칸 라벨의 글자 기준선 (서류 위쪽 기준)
    private static final int TURN_DISTANCE = 520;             // 종이 넘길 때 새 서류가 오른쪽 바깥에서 들어오는 거리

    // 밝은 종이 위에서 쓰는 색. Theme의 밝은 글자색은 종이 위에서 안 보여서 따로 정했다.
    protected static final Color PAPER = new Color(0xEADFC6);
    protected static final Color INK = new Color(0x2A231D);
    protected static final Color INK_SUB = new Color(0x6B5B47);
    protected static final Color INK_BRASS = new Color(0x7A5A22);   // 황동(#C9A45C)은 종이 위에서 흐려서 어둡게 눌렀다
    private static final Color PAPER_EDGE = new Color(0xB9A47E);
    private static final Color INK_FAINT = new Color(0x9A8A70);
    private static final Color LINE = new Color(0xBFAE8C);
    private static final Color STAMP = new Color(0x4F6E3E);         // 시민색을 종이 위에서 또렷하게 보이도록 어둡게 했다
    private static final Color SHADE = new Color(0x14110E);

    // 두 화면이 같은 그림을 쓰므로 한 번만 읽는다.
    private static final BufferedImage ART = loadImage("keyart_board.png");

    private final String tabText;
    private final String title;
    private final String subtitle;
    private final String[] labels;
    private final String[] english;
    private final String[] hints;
    private final String stampText;
    private final String stampSub;
    private final JTextField[] fields;

    private final Dossier dossier = new Dossier();
    private BufferedImage scaledArt;

    private String errorMessage = "";
    private int errorField = NO_ERROR;

    // 연출 상태: 좌우 흔들림, 도장 크기, 종이 넘김(나가는 서류 그림과 진행 정도)
    private int shakeOffset = 0;
    private int slideOffset = 0;
    private float stampScale = 0f;
    private BufferedImage leavingPaper;
    private float turn = 1f;
    private Timer effectTimer;

    protected PaperFormPanel(String tabText, String title, String subtitle,
            String[] labels, String[] english, String[] hints,
            String stampText, String stampSub, JTextField... fields) {
        this.tabText = tabText;
        this.title = title;
        this.subtitle = subtitle;
        this.labels = labels;
        this.english = english;
        this.hints = hints;
        this.stampText = stampText;
        this.stampSub = stampSub;
        this.fields = fields;

        setLayout(null);
        setBackground(Theme.BACKGROUND);
        for (int i = 0; i < fields.length; i++) {
            styleField(fields[i]);
            fields[i].setBounds(FIELD_X, TAB_H + FIELD_Y[i] + 10, FIELD_W, 32);
            dossier.add(fields[i]);
        }
        add(dossier);
    }

    /** 입력칸 너비에 꽉 차는 진한 갈색 버튼을 서류 아래쪽에 단다. */
    protected JButton addMainButton(String text) {
        JButton button = new PaperButton(text);
        button.setBounds(FIELD_X, TAB_H + PAPER_H - 142, FIELD_W, 50);
        dossier.add(button);
        return button;
    }

    /** 서류 맨 아래 "처음 오셨나요? 회원가입" 같은 한 줄을 단다. 눌리는 글자 버튼을 돌려준다. */
    protected JButton addFooterLink(String question, String linkText) {
        JButton link = new JButton(linkText);
        link.setFont(Theme.font(Font.PLAIN, 14));
        link.setForeground(INK_BRASS);
        link.setContentAreaFilled(false);
        link.setBorderPainted(false);
        link.setFocusPainted(false);
        link.setMargin(new java.awt.Insets(0, 0, 0, 0));
        link.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        JLabel label = new JLabel(question);
        label.setFont(Theme.font(Font.PLAIN, 14));
        label.setForeground(INK_SUB);
        JPanel row = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 0));
        row.setOpaque(false);
        row.add(label);
        row.add(link);
        row.setBounds(0, TAB_H + PAPER_H - 70, PAPER_W, 28);
        dossier.add(row);
        return link;
    }

    // 테두리 상자 대신 서류 칸처럼 밑줄만 긋는다. 밑줄은 Dossier가 그리고 여기서는 칸을 투명하게만 만든다.
    private void styleField(JTextField field) {
        field.setOpaque(false);
        field.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 2));
        field.setFont(Theme.font(Font.PLAIN, 18));
        field.setForeground(INK);
        field.setCaretColor(INK_BRASS);
        field.setSelectionColor(new Color(0xD8C49A));
        field.setSelectedTextColor(INK);
        field.setDisabledTextColor(INK_FAINT);
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                dossier.repaint();
            }

            @Override
            public void focusLost(FocusEvent e) {
                dossier.repaint();
            }
        });
        // 다시 입력하기 시작하면 빨간 경고는 지운다.
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                clearError();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                clearError();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        });
    }

    @Override
    public void doLayout() {
        int x = getWidth() - PAPER_W - RIGHT_MARGIN + shakeOffset + slideOffset;
        dossier.setBounds(x, paperTop(), PAPER_W + 14, TAB_H + PAPER_H + 14);   // +14는 오른쪽·아래 그림자 자리
    }

    private int paperTop() {
        return (getHeight() - PAPER_H - TAB_H) / 2 + 6;
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int w = getWidth();
        int h = getHeight();
        int left = w - PAPER_W - RIGHT_MARGIN - 24;   // 서류철 왼쪽까지가 키아트 자리

        // 키아트는 처음부터 그림을 왼쪽에 모으고 오른쪽을 비워 두게 그렸다(폼 자리).
        scaledArt = coverImage(ART, scaledArt, w, h);
        if (scaledArt != null) {
            g.drawImage(scaledArt, 0, 0, null);
        } else {
            g.setFont(Theme.titleFont(Font.BOLD, 56));
            g.setColor(Theme.PRIMARY);
            FontMetrics fm = g.getFontMetrics();
            g.drawString("WHO'S LIAR", (left - fm.stringWidth("WHO'S LIAR")) / 2, h / 2);
        }
        // 창 크기에 따라 그림이 서류철 밑까지 들어와도 폼과 섞이지 않게 오른쪽을 한 번 더 어둡게 한다.
        g.setPaint(new GradientPaint(left - 60, 0, new Color(0x14, 0x11, 0x0E, 0), left + 40, 0,
            new Color(SHADE.getRed(), SHADE.getGreen(), SHADE.getBlue(), 160)));
        g.fillRect(left - 60, 0, w - left + 60, h);

        // 종이 넘김 중이면 앞 화면의 서류를 왼쪽으로 밀어내며 흐리게 그린다. 새 서류(자식)는 그 위에 그려진다.
        if (leavingPaper != null && turn < 1f) {
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 1f - turn));
            int x = w - PAPER_W - RIGHT_MARGIN - Math.round(220 * turn);
            g.rotate(Math.toRadians(-4 * turn), x + PAPER_W / 2.0, paperTop() + PAPER_H / 2.0);
            g.drawImage(leavingPaper, x, paperTop(), null);
        }
        g.dispose();
    }

    /** 지금 서류 모양을 그림으로 떠 둔다. 다른 화면으로 넘어갈 때 넘겨지는 종이로 쓴다. */
    public BufferedImage snapshotPaper() {
        if (dossier.getWidth() <= 0) return null;
        BufferedImage img = new BufferedImage(dossier.getWidth(), dossier.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        dossier.paint(g);
        g.dispose();
        return img;
    }

    /** 앞 화면 서류(previous)가 왼쪽으로 넘어가고 이 화면 서류가 오른쪽에서 들어온다. */
    public void playPageTurn(BufferedImage previous) {
        clearEffects();
        if (previous == null) return;
        leavingPaper = previous;
        int total = 18;
        int[] frame = {0};
        turn = 0f;
        slideOffset = TURN_DISTANCE;
        revalidate();
        startEffect(16, () -> {
            frame[0]++;
            float t = frame[0] / (float) total;
            turn = 1 - (1 - t) * (1 - t) * (1 - t);   // 끝에서 천천히 멈추게
            slideOffset = Math.round(TURN_DISTANCE * (1 - turn));
            revalidate();
            repaint();
            return frame[0] < total;
        }, () -> {
            leavingPaper = null;
            focusFirstEmpty();
        });
    }

    private void focusFirstEmpty() {
        for (JTextField field : fields) {
            if (field.getText().isEmpty()) {
                field.requestFocusInWindow();
                return;
            }
        }
    }

    /** 실패 이유를 서류 아래에 빨갛게 적고, 문제가 된 칸의 밑줄을 빨갛게 하고, 서류철을 좌우로 흔든다. */
    protected void showError(String message, int field) {
        errorMessage = message == null ? "" : message;
        errorField = field;
        dossier.repaint();

        int[] steps = {-12, 12, -9, 9, -5, 5, -2, 0};
        int[] i = {0};
        startEffect(35, () -> {
            shakeOffset = steps[i[0]++];
            revalidate();
            return i[0] < steps.length;
        }, null);
    }

    /** 성공 도장을 찍고, 잠깐 보여 준 다음 afterStamp를 부른다. */
    protected void playStamp(Runnable afterStamp) {
        clearError();
        int[] frame = {0};
        startEffect(16, () -> {
            frame[0]++;
            // 처음 8프레임 동안 크게 내려찍듯 줄어들고, 나머지는 도장을 보여 주며 기다린다.
            stampScale = frame[0] < 8 ? 1.8f - 0.8f * frame[0] / 8f : 1f;
            dossier.repaint();
            return frame[0] < 55;
        }, afterStamp);
    }

    /** 다른 화면에 갔다 돌아왔을 때 도장·흔들림이 남아 있지 않게 처음 상태로 돌린다. */
    public void clearEffects() {
        if (effectTimer != null) effectTimer.stop();
        shakeOffset = 0;
        slideOffset = 0;
        stampScale = 0f;
        leavingPaper = null;
        turn = 1f;
        clearError();
        revalidate();
        repaint();
    }

    private void clearError() {
        if (errorField == NO_ERROR && errorMessage.isEmpty()) return;
        errorField = NO_ERROR;
        errorMessage = "";
        dossier.repaint();
    }

    private interface Step {
        boolean next();   // 다음 프레임이 더 있으면 true
    }

    // 연출은 하나씩만 돌게 한다. 흔들리는 중에 또 실패하면 앞의 것을 멈추고 새로 시작한다.
    private void startEffect(int delay, Step step, Runnable done) {
        if (effectTimer != null) effectTimer.stop();
        effectTimer = new Timer(delay, null);
        effectTimer.addActionListener(e -> {
            if (!step.next()) {
                ((Timer) e.getSource()).stop();
                if (done != null) done.run();
            }
        });
        effectTimer.start();
    }

    // 창 비율과 그림 비율이 달라도 빈 곳이 없게 꽉 채우고 넘치는 부분은 잘라낸다.
    // 큰 원본을 매번 줄이면 화면이 버벅여서 크기가 바뀔 때만 다시 만든다.
    private static BufferedImage coverImage(BufferedImage src, BufferedImage cache, int w, int h) {
        if (src == null || w <= 0 || h <= 0) return null;
        if (cache != null && cache.getWidth() == w && cache.getHeight() == h) return cache;
        double scale = Math.max((double) w / src.getWidth(), (double) h / src.getHeight());
        int iw = (int) Math.round(src.getWidth() * scale);
        int ih = (int) Math.round(src.getHeight() * scale);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, (w - iw) / 2, (h - ih) / 2, iw, ih, null);
        g.dispose();
        return out;
    }

    // 패키지 리소스, 실행 폴더, 프로젝트 안의 컴파일 출력 위치 순서로 확인한다.
    private static BufferedImage loadImage(String file) {
        try (InputStream in = PaperFormPanel.class.getResourceAsStream("/images/" + file)) {
            if (in != null) {
                BufferedImage image = ImageIO.read(in);
                if (image != null) return image;
            }
        } catch (IOException e) {
            // 아래 폴더 경로로 다시 시도한다.
        }
        Path relative = Paths.get("images", file);
        BufferedImage image = readImage(relative);
        if (image != null) return image;
        // Eclipse 프로젝트가 저장소를 한 단계 감싸는 경우 (.classpath의 whos-liar/src).
        Path nestedProject = Paths.get("whos-liar");
        if (Files.isRegularFile(nestedProject.resolve("src/client/PaperFormPanel.java"))) {
            image = readImage(nestedProject.resolve(relative));
            if (image != null) return image;
        }
        try {
            java.security.CodeSource source = PaperFormPanel.class.getProtectionDomain().getCodeSource();
            if (source != null && "file".equals(source.getLocation().getProtocol())) {
                Path dir = Paths.get(source.getLocation().toURI());
                while (dir != null) {
                    if (Files.isRegularFile(dir.resolve("src/client/PaperFormPanel.java"))) {
                        image = readImage(dir.resolve(relative));
                        if (image != null) return image;
                        break;
                    }
                    dir = dir.getParent();
                }
            }
        } catch (java.net.URISyntaxException ignored) {
            // 파일 경로로 변환할 수 없는 실행 환경에서는 대체 제목을 표시한다.
        }
        System.err.println("[PaperFormPanel] 키아트를 찾지 못했습니다: " + relative.toAbsolutePath());
        return null;
    }

    private static BufferedImage readImage(Path path) {
        try {
            if (Files.isRegularFile(path)) return ImageIO.read(path.toFile());
        } catch (IOException e) {
            System.err.println("[PaperFormPanel] 이미지 읽기 실패: " + path + " (" + e.getMessage() + ")");
        }
        return null;
    }

    /** 입력칸 너비에 꽉 차는 진한 갈색 버튼. 종이와 키아트가 분위기를 잡아 줘서 버튼은 단순하게 했다. */
    private static class PaperButton extends JButton {

        PaperButton(String text) {
            super(text);
            setFont(Theme.font(Font.BOLD, 18));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            ButtonModel m = getModel();
            Color fill = !isEnabled() ? new Color(0x8A7C69)
                : m.isPressed() ? new Color(0x241D18)
                : m.isRollover() ? new Color(0x4A3F35) : new Color(0x3A302A);
            g.setColor(fill);
            g.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 6, 6));
            if (isFocusOwner()) {
                g.setColor(Theme.PRIMARY);
                g.setStroke(new BasicStroke(2f));
                g.draw(new RoundRectangle2D.Float(1, 1, getWidth() - 2, getHeight() - 2, 6, 6));
            }
            g.setFont(getFont());
            g.setColor(Theme.TEXT);
            FontMetrics fm = g.getFontMetrics();
            String text = getText();
            g.drawString(text, (getWidth() - fm.stringWidth(text)) / 2f,
                (getHeight() + fm.getAscent() - fm.getDescent()) / 2f);
            g.dispose();
        }
    }

    /** 서류철 본체. 입력칸·버튼을 자식으로 갖고 있어서 흔들거나 넘길 때 한꺼번에 움직인다. */
    private class Dossier extends JPanel {

        Dossier() {
            setLayout(null);
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            int top = TAB_H;
            RoundRectangle2D body = new RoundRectangle2D.Float(0, top, PAPER_W, PAPER_H, 6, 6);

            g.setColor(new Color(0, 0, 0, 110));
            g.fill(new RoundRectangle2D.Float(8, top + 12, PAPER_W, PAPER_H, 6, 6));

            Path2D tab = new Path2D.Float();
            tab.moveTo(24, top);
            tab.lineTo(30, 0);
            tab.lineTo(196, 0);
            tab.lineTo(204, top);
            tab.closePath();
            g.setColor(PAPER);
            g.fill(tab);
            g.setColor(PAPER_EDGE);
            g.draw(tab);
            g.setFont(Theme.font(Font.BOLD, 12));
            g.setColor(INK_BRASS);
            g.drawString(tabText, 46, top - 10);

            g.setColor(PAPER);
            g.fill(body);
            // 가장자리를 살짝 누렇게 바래게 해서 오래된 서류처럼 보이게 한다.
            g.setPaint(new RadialGradientPaint(new Point2D.Float(PAPER_W / 2f, top + PAPER_H / 2f), PAPER_H * 0.75f,
                new float[] {0.45f, 1f}, new Color[] {new Color(0x8A, 0x6A, 0x2E, 0), new Color(0x8A, 0x6A, 0x2E, 70)},
                MultipleGradientPaint.CycleMethod.NO_CYCLE));
            g.fill(body);
            g.setColor(PAPER_EDGE);
            g.draw(body);
            g.setColor(new Color(0x8A, 0x6A, 0x2E, 110));
            g.draw(new Rectangle2D.Float(12, top + 12, PAPER_W - 24, PAPER_H - 24));

            int cx = PAPER_W / 2;
            g.setFont(Theme.titleFont(Font.BOLD, 48));
            g.setColor(INK_BRASS);
            centered(g, title, cx, top + 92);
            g.setFont(Theme.titleFont(Font.PLAIN, 15));
            g.setColor(INK_SUB);
            centered(g, subtitle, cx, top + 122);

            g.setColor(new Color(0x8A, 0x6A, 0x2E, 170));
            g.drawLine(60, top + 148, cx - 10, top + 148);
            g.drawLine(cx + 10, top + 148, PAPER_W - 60, top + 148);
            Path2D diamond = new Path2D.Float();
            diamond.moveTo(cx, top + 143);
            diamond.lineTo(cx + 5, top + 148);
            diamond.lineTo(cx, top + 153);
            diamond.lineTo(cx - 5, top + 148);
            diamond.closePath();
            g.fill(diamond);

            for (int i = 0; i < fields.length; i++) {
                drawFieldLabel(g, labels[i], english[i], top + FIELD_Y[i], fields[i].isFocusOwner(), errorField == i);
            }

            int noteY = top + FIELD_Y[2] + 70;
            if (!errorMessage.isEmpty()) {
                g.setColor(Theme.DANGER);
                g.fill(new Ellipse2D.Float(FIELD_X, noteY - 10, 11, 11));
                g.setColor(PAPER);
                g.setFont(Theme.font(Font.BOLD, 10));
                g.drawString("!", FIELD_X + 4, noteY - 1);
                g.setColor(Theme.DANGER);
                g.setFont(Theme.font(Font.PLAIN, 13));
                g.drawString(errorMessage, FIELD_X + 18, noteY);
            } else {
                g.setColor(INK_SUB);
                g.setFont(Theme.font(Font.PLAIN, 12));
                for (int i = 0; i < hints.length; i++) {
                    g.drawString(hints[i], FIELD_X, noteY + i * 18);
                }
            }
            g.dispose();
        }

        private void drawFieldLabel(Graphics2D g, String label, String eng, int y, boolean focus, boolean error) {
            g.setFont(Theme.font(Font.BOLD, 13));
            g.setColor(error ? Theme.DANGER : (focus ? INK_BRASS : INK_SUB));
            g.drawString(label, FIELD_X, y);
            int lw = g.getFontMetrics().stringWidth(label);
            g.setFont(Theme.font(Font.PLAIN, 11));
            g.setColor(INK_FAINT);
            g.drawString(eng, FIELD_X + lw + 8, y);

            g.setColor(error ? Theme.DANGER : (focus ? INK_BRASS : LINE));
            g.setStroke(new BasicStroke(focus || error ? 2f : 1.2f));
            g.drawLine(FIELD_X, y + 44, FIELD_X + FIELD_W, y + 44);
            g.setStroke(new BasicStroke(1f));
        }

        // 도장은 입력칸 위에 찍혀야 해서 자식들을 다 그린 뒤에 그린다.
        @Override
        protected void paintChildren(Graphics g0) {
            super.paintChildren(g0);
            if (stampScale <= 0f) return;
            Graphics2D g = smooth(g0);
            float alpha = Math.min(1f, 0.1f + 0.9f * (1.8f - stampScale) / 0.8f);
            Composite base = g.getComposite();
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
            drawStamp(g, PAPER_W - 130, TAB_H + 330, stampScale);
            g.setComposite(base);
            g.dispose();
        }

        private void drawStamp(Graphics2D g, int cx, int cy, float scale) {
            g.translate(cx, cy);
            g.rotate(Math.toRadians(-14));
            g.scale(scale, scale);
            g.setColor(new Color(STAMP.getRed(), STAMP.getGreen(), STAMP.getBlue(), 225));
            g.setStroke(new BasicStroke(5f));
            g.draw(new RoundRectangle2D.Float(-120, -58, 240, 116, 14, 14));
            g.setStroke(new BasicStroke(1.6f));
            g.draw(new RoundRectangle2D.Float(-110, -48, 220, 96, 8, 8));
            g.setFont(Theme.titleFont(Font.BOLD, 50));
            centered(g, stampText, 0, 14);
            g.setFont(Theme.font(Font.BOLD, 11));
            centered(g, stampSub, 0, 36);
        }

        private Graphics2D smooth(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            return g;
        }

        private void centered(Graphics2D g, String text, int cx, int baseline) {
            g.drawString(text, cx - g.getFontMetrics().stringWidth(text) / 2f, baseline);
        }
    }
}
