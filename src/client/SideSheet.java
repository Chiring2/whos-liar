package client;

import java.awt.*;
import java.awt.geom.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

import client.anim.CharacterArt;
import client.anim.TableScene;

/**
 * 게임 화면 오른쪽 종이 한 장: 위는 참가자 점수, 아래는 사건 기록.
 * 어두운 무대 옆에 회색 상자 두 개가 있으면 따로 놀아서 책상 위 서류처럼 한 장으로 묶었다.
 */
final class SideSheet extends JPanel {
    private static final int ROW_H = 30;
    private static final Color PAPER = PaperDesk.PAPER;
    private static final Color INK = PaperDesk.INK;
    private static final Color INK_SUB = PaperDesk.INK_SUB;
    private static final Color BRASS = PaperDesk.INK_BRASS;

    private final List<String> names = new ArrayList<>();
    private final List<Integer> points = new ArrayList<>();
    private final JComponent scoreList = new ScoreList();

    // 사건 기록 거르기: null=전체, SPEECH=발언만
    private static final String SPEECH = "[발언]";
    private final List<String> entries = new ArrayList<>();
    private final JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
    private JTextPane log;
    private String filter;

    SideSheet(JComponent info, JTextPane log) {
        super(new BorderLayout(0, 0));
        setOpaque(false);
        // 종이 가장자리와 클립 자리만큼 안쪽으로 띄운다
        setBorder(BorderFactory.createEmptyBorder(40, 22, 24, 20));

        // 위쪽 바를 없애서 시간·라운드·제시어도 이 종이 맨 위로 옮겨 왔다
        JPanel scores = new JPanel(new BorderLayout(0, 6));
        scores.setOpaque(false);
        scores.add(heading("점수"), BorderLayout.NORTH);
        scores.add(scoreList, BorderLayout.CENTER);
        JPanel top = new JPanel(new BorderLayout(0, 0));
        top.setOpaque(false);
        top.add(info, BorderLayout.NORTH);
        top.add(new Rule(), BorderLayout.CENTER);
        top.add(scores, BorderLayout.SOUTH);

        this.log = log;
        log.setOpaque(false);
        log.setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 6));
        JScrollPane scroll = PaperDesk.paperScroll(log);
        JPanel bottom = new JPanel(new BorderLayout(0, 6));
        bottom.setOpaque(false);
        JPanel logHead = new JPanel(new BorderLayout());
        logHead.setOpaque(false);
        logHead.add(new Rule(), BorderLayout.NORTH);
        JPanel titleRow = new JPanel(new BorderLayout());
        titleRow.setOpaque(false);
        titleRow.add(heading("사건 기록"), BorderLayout.WEST);
        filterBar.setOpaque(false);
        titleRow.add(filterBar, BorderLayout.EAST);
        logHead.add(titleRow, BorderLayout.SOUTH);
        rebuildFilterBar();
        bottom.add(logHead, BorderLayout.NORTH);
        // 기록은 종이 안에 한 칸 더 들어간 상자로 묶어서 위 정보와 구분한다
        JPanel box = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g0) {
                Graphics2D g = PaperDesk.smooth(g0);
                RoundRectangle2D r = new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
                g.setColor(new Color(0xF6EFE0)); // 종이보다 밝게 해서 글씨가 또렷하게
                g.fill(r);
                g.setColor(PaperDesk.PAPER_EDGE);
                g.draw(r);
                g.dispose();
            }
        };
        box.setOpaque(false);
        box.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 4));
        box.add(scroll, BorderLayout.CENTER);
        bottom.add(box, BorderLayout.CENTER);

        add(top, BorderLayout.NORTH);
        add(bottom, BorderLayout.CENTER);
    }

    void clearLog() {
        entries.clear();
        render();
    }

    void appendLog(String text) {
        entries.add(text);
        if (shows(text)) {
            write(text);
            log.setCaretPosition(log.getDocument().getLength());
        }
    }

    private void setFilter(String value) {
        filter = value;
        rebuildFilterBar();
        render();
    }

    private boolean shows(String text) {
        if (filter == null) return true;
        return text.startsWith(SPEECH);
    }

    private void render() {
        log.setText("");
        boolean any = false;
        for (String text : entries) {
            if (!shows(text)) continue;
            write(text);
            any = true;
        }
        if (!any && filter != null) {
            EmojiBar.appendStyled(log, "아직 발언이 없어요.", Theme.SMALL_FONT, INK_SUB, false);
        }
        log.setCaretPosition(log.getDocument().getLength());
    }

    // [발언] 같은 머리말은 황동색 굵은 글씨로 나눠 줄이 한눈에 구분되게 한다
    private void write(String text) {
        int close = text.startsWith("[") ? text.indexOf(']') : -1;
        if (close > 0) {
            EmojiBar.appendStyled(log, text.substring(0, close + 1), Theme.BUTTON_FONT, BRASS, true);
            text = text.substring(close + 1);
        }
        EmojiBar.appendStyled(log, text + "\n", Theme.BODY_FONT, INK, false);
    }

    private void rebuildFilterBar() {
        filterBar.removeAll();
        filterBar.add(pill("전체", filter == null, () -> setFilter(null)));
        filterBar.add(pill("발언", SPEECH.equals(filter), () -> setFilter(SPEECH)));
        filterBar.revalidate();
        filterBar.repaint();
    }

    // 누를 수 있다는 게 보이게 테두리 있는 작은 알약 모양으로 그린다
    private JLabel pill(String text, boolean on, Runnable action) {
        JLabel pill = new JLabel(text, SwingConstants.CENTER) {
            @Override protected void paintComponent(Graphics g0) {
                Graphics2D g = PaperDesk.smooth(g0);
                RoundRectangle2D r = new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, getHeight(), getHeight());
                g.setColor(on ? PaperDesk.BUTTON : new Color(0xF6EFE0));
                g.fill(r);
                g.setColor(on ? PaperDesk.BUTTON : PaperDesk.PAPER_EDGE);
                g.draw(r);
                g.dispose();
                super.paintComponent(g0);
            }
        };
        pill.setFont(Theme.font(Font.BOLD, 11));
        pill.setForeground(on ? PaperDesk.PAPER : INK_SUB);
        pill.setBorder(BorderFactory.createEmptyBorder(3, 9, 3, 9));
        pill.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        if (action != null) {
            pill.addMouseListener(new java.awt.event.MouseAdapter() {
                @Override public void mouseClicked(java.awt.event.MouseEvent e) { action.run(); }
            });
        }
        return pill;
    }

    private static JLabel heading(String text) {
        JLabel label = new JLabel(text);
        label.setFont(Theme.font(Font.BOLD, 16));
        label.setForeground(BRASS);
        return label;
    }

    void clearScores() {
        names.clear();
        points.clear();
        scoreList.revalidate();
        scoreList.repaint();
    }

    /** 점수가 높은 사람이 위로 오게 끼워 넣는다. */
    void addScore(String name, int value) {
        int at = 0;
        while (at < points.size() && points.get(at) >= value) at++;
        names.add(at, name);
        points.add(at, value);
        scoreList.revalidate();
        scoreList.repaint();
    }

    @Override protected void paintComponent(Graphics g0) {
        Graphics2D g = PaperDesk.smooth(g0);
        int w = getWidth(), h = getHeight();
        // 종이 그림자와 바랜 가장자리 (마이페이지 종이와 같은 색)
        g.setColor(new Color(0, 0, 0, 110));
        g.fillRect(6, 18, w - 6, h - 18);
        Rectangle2D body = new Rectangle2D.Float(0, 12, w - 6, h - 20);
        g.setColor(PAPER);
        g.fill(body);
        g.setPaint(new RadialGradientPaint(new Point2D.Float(w / 2f, h / 2f), Math.max(w, h) * .7f,
            new float[]{.45f, 1f}, new Color[]{new Color(0x8A, 0x6A, 0x2E, 0), new Color(0x8A, 0x6A, 0x2E, 70)}));
        g.fill(body);
        g.setColor(PaperDesk.PAPER_EDGE);
        g.draw(body);

        // 위쪽 집게: 종이가 책상에 꽂혀 있는 느낌
        int cx = (w - 6) / 2;
        g.setColor(new Color(0x2A231D));
        g.fill(new RoundRectangle2D.Float(cx - 46, 0, 92, 24, 8, 8));
        g.setColor(new Color(0xB8914A));
        g.fill(new RoundRectangle2D.Float(cx - 40, 5, 80, 12, 6, 6));
        g.setColor(new Color(0x7A5A22));
        g.draw(new RoundRectangle2D.Float(cx - 40, 5, 80, 12, 6, 6));
        g.dispose();
    }

    /** 칸 사이 가운데 마름모 구분선 (마이페이지 종이와 같은 모양). */
    private static final class Rule extends JComponent {
        @Override public Dimension getPreferredSize() { return new Dimension(10, 22); }

        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = PaperDesk.smooth(g0);
            PaperDesk.drawRule(g, 0, getWidth() - 4, getHeight() / 2);
            g.dispose();
        }
    }

    /** 사건 기록 자리를 넓히려고 점수는 두 칸씩 얇은 줄로 놓는다. */
    private final class ScoreList extends JComponent {
        @Override public Dimension getPreferredSize() {
            return new Dimension(200, Math.max(1, (names.size() + 1) / 2) * ROW_H);
        }

        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = PaperDesk.smooth(g0);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            int w = getWidth(), gap = 10, cw = (w - gap) / 2;
            if (names.isEmpty()) {
                g.setFont(Theme.SMALL_FONT);
                g.setColor(INK_SUB);
                g.drawString("아직 점수가 없어요.", 2, 20);
            }
            int rows = (names.size() + 1) / 2;
            g.setColor(PaperDesk.LINE);
            g.setStroke(PaperDesk.dashed());
            for (int r = 1; r < rows; r++) g.drawLine(0, r * ROW_H, w, r * ROW_H);
            if (names.size() > 1) g.drawLine(cw + gap / 2, 4, cw + gap / 2, rows * ROW_H - 4);
            g.setStroke(new BasicStroke(1));

            for (int i = 0; i < names.size(); i++) {
                int x = (i % 2) * (cw + gap), y = (i / 2) * ROW_H;
                String name = names.get(i);
                // 내 닉네임은 테이블 장면이 이미 알고 있어서 거기서 받는다
                if (name.equals(TableScene.lastMe())) {
                    g.setColor(new Color(0xC9, 0xA4, 0x5C, 70));
                    g.fill(new RoundRectangle2D.Float(x - 2, y + 3, cw + 4, ROW_H - 6, 8, 8));
                }
                // 같은 점수는 같은 등수
                int rank = i == 0 || !points.get(i).equals(points.get(i - 1)) ? i + 1 : rankAt(i - 1);
                g.setFont(Theme.font(Font.BOLD, 11));
                g.setColor(rank == 1 ? BRASS : INK_SUB);
                g.drawString(String.valueOf(rank), x + 2, y + 19);

                Image photo = AvatarManager.circleIcon(CharacterArt.numberOf(name), 20).getImage();
                g.drawImage(photo, x + 12, y + 5, 20, 20, null);
                g.setColor(PaperDesk.PAPER_EDGE);
                g.draw(new Ellipse2D.Float(x + 12, y + 5, 20, 20));

                String score = String.valueOf(points.get(i));
                g.setFont(Theme.font(Font.BOLD, 14));
                FontMetrics sm = g.getFontMetrics();
                int sw = sm.stringWidth(score);
                g.setColor(rank == 1 && points.get(i) > 0 ? BRASS : INK);
                g.drawString(score, x + cw - 2 - sw, y + 20);

                g.setFont(Theme.font(Font.BOLD, 13));
                g.setColor(INK);
                g.drawString(fit(g.getFontMetrics(), name, cw - 38 - sw - 6), x + 37, y + 20);
            }
            g.dispose();
        }

        private String fit(FontMetrics m, String text, int width) {
            if (m.stringWidth(text) <= width) return text;
            int end = text.length();
            while (end > 1 && m.stringWidth(text.substring(0, end) + "…") > width) end--;
            return text.substring(0, end) + "…";
        }

        private int rankAt(int index) {
            int rank = index + 1;
            while (index > 0 && points.get(index).equals(points.get(index - 1))) {
                index--;
                rank = index + 1;
            }
            return rank;
        }
    }
}
