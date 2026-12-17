
package client;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextPane;
import javax.swing.Timer;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;

public class EmojiBar extends JPanel {

    private final EmoteButton[] buttons =
        new EmoteButton[Emotes.count()];

    private final JLabel cooldownLabel =
        new JLabel("전송 가능");

    private final Cooldown cooldown;
    private final Consumer<String> onSend;

    private boolean active = false;
    private boolean paper = false;
    private final JLabel title = new JLabel("이모티콘");

    // Pretendard에는 이모지가 없어서 이모지 부분만 이 글꼴로 그린다 (윈도우 기본 이모지 글꼴)
    static final Font EMOJI_FONT =
        new Font("Segoe UI Emoji", Font.PLAIN, 18);

    // 대기실과 자유 채팅에서 공유하는 전송 제한
    public static class Cooldown {

        private static final long COOLDOWN_NANOS =
            3_000_000_000L;

        private final List<EmojiBar> bars =
            new ArrayList<>();

        private long deadline;
        private boolean cooling = false;

        private final Timer timer =
            new Timer(100, e -> refresh());

        private void register(EmojiBar bar) {
            bars.add(bar);
        }

        // 남은 대기시간 계산
        private int remainingSeconds() {

            if (!cooling) {
                return 0;
            }

            long remaining =
                Math.max(0L, deadline - System.nanoTime());

            return (int) (
                (remaining + 999_999_999L)
                / 1_000_000_000L
            );
        }

        // 전송 요청 및 3초 제한 시작
        private void send(
                String emoji,
                Consumer<String> action) {

            if (remainingSeconds() > 0) {
                return;
            }

            cooling = true;

            deadline =
                System.nanoTime() + COOLDOWN_NANOS;

            refresh();
            timer.start();

            // 채팅 입력창을 거치지 않고 바로 전송
            action.accept(emoji);
        }

        // 공유 중인 모든 이모티콘 버튼 갱신
        private void refresh() {

            int remaining = remainingSeconds();

            if (remaining == 0) {

                cooling = false;
                timer.stop();
            }

            for (EmojiBar bar : bars) {
                bar.refreshButtons();
            }
        }
    }

    public EmojiBar(
            Cooldown cooldown,
            Consumer<String> onSend) {

        this.cooldown = cooldown;
        this.onSend = onSend;

        // (6주차) 느와르 테마: 배경은 감싸는 패널 색을 그대로 쓰고, 버튼은 Theme의 보조 버튼 모양
        setOpaque(false);

        setLayout(new FlowLayout(
            FlowLayout.LEFT, 6, 4
        ));

        Theme.styleHint(title);
        add(title);

        // 이모티콘 버튼 생성: 그림 + 짧은 말 (12/17 예린 선택 "방식 2")
        for (int i = 0; i < Emotes.count(); i++) {

            final String emoji = Emotes.code(i);

            EmoteButton button = new EmoteButton(i);

            button.addActionListener(e -> {

                if (active && onSend != null) {

                    cooldown.send(
                        emoji,
                        onSend
                    );
                }
            });

            buttons[i] = button;

            add(button);
        }

        Theme.styleHint(cooldownLabel);

        add(cooldownLabel);

        cooldown.register(this);

        refreshButtons();
    }

    // 게임 화면 아래 종이 띠에 놓일 때는 잉크색 글자와 테두리 버튼으로 바꾼다 (12/16)
    public void setPaper(boolean on) {
        paper = on;
        title.setForeground(on ? PaperDesk.INK_SUB : Theme.MUTED);
        title.setVisible(!on);   // 종이 띠에서는 왼쪽 제목(자유 채팅)이 있어서 뺀다
        for (EmoteButton button : buttons) {
            button.paper = on;
        }
        refreshButtons();
        repaint();
    }

    // 현재 채팅 가능 여부 변경
    public void setActive(boolean active) {

        this.active = active;

        refreshButtons();
    }

    // 남은 시간에 따라 버튼 활성화
    private void refreshButtons() {

        int remaining =
            cooldown.remainingSeconds();

        boolean enabled =
            active && remaining == 0;

        for (EmoteButton button : buttons) {

            button.setEnabled(enabled);
        }

        if (paper) {
            cooldownLabel.setForeground(active && remaining > 0 ? PaperDesk.INK_BRASS : PaperDesk.INK_SUB);
        } else {
            cooldownLabel.setForeground(active && remaining > 0 ? Theme.PRIMARY : Theme.MUTED);
        }

        if (!active) {

            cooldownLabel.setText("전송 불가");

        } else if (remaining > 0) {

            cooldownLabel.setText(
                remaining + "초 후 전송 가능"
            );

        } else {

            cooldownLabel.setText("전송 가능");
        }
    }

    // (6주차) 채팅창에 한 줄을 덧붙인다. Pretendard로 못 그리는 글자(이모지)만 이모지 글꼴로 바꿔서
    // 테마 글꼴을 쓰면서도 이모티콘이 빈 네모로 나오지 않게 한다. 대기실·자유 채팅이 같이 쓴다.
    // 이모티콘 글자는 그림 + 짧은 말로 바꿔 넣고 나머지 글은 아래 appendText로 넣는다 (12/17)
    static void appendStyled(
            JTextPane pane,
            String text,
            Font font,
            Color color,
            boolean bold) {

        int from = 0;
        int[] hit;
        while ((hit = Emotes.find(text, from)) != null) {
            appendText(pane, text.substring(from, hit[0]), font, color, bold);
            appendEmote(pane, hit[1], font, color);
            from = hit[0] + Emotes.code(hit[1]).length();
        }
        appendText(pane, text.substring(from), font, color, bold);
    }

    private static void appendEmote(JTextPane pane, int index, Font font, Color color) {
        StyledDocument doc = pane.getStyledDocument();
        try {
            if (Emotes.image(index) != null) {
                SimpleAttributeSet picture = new SimpleAttributeSet();
                StyleConstants.setIcon(picture, Emotes.icon(index, font.getSize() + 3));   // 글자보다 많이 크면 그 줄만 위로 벌어진다
                doc.insertString(doc.getLength(), " ", picture);
            }
            SimpleAttributeSet words = new SimpleAttributeSet();
            StyleConstants.setFontFamily(words, font.getFamily());
            StyleConstants.setFontSize(words, font.getSize());
            StyleConstants.setBold(words, true);
            StyleConstants.setForeground(words, color);
            doc.insertString(doc.getLength(), " " + Emotes.label(index), words);
        } catch (BadLocationException ignored) {
            // 끝에 붙이기만 하므로 일어나지 않는다
        }
    }

    private static void appendText(
            JTextPane pane,
            String text,
            Font font,
            Color color,
            boolean bold) {

        StyledDocument doc = pane.getStyledDocument();

        int i = 0;

        while (i < text.length()) {

            boolean normal = canDraw(font, text.codePointAt(i));
            int j = i;

            while (j < text.length()
                    && canDraw(font, text.codePointAt(j)) == normal) {

                j += Character.charCount(text.codePointAt(j));
            }

            SimpleAttributeSet attr = new SimpleAttributeSet();

            StyleConstants.setFontFamily(
                attr,
                normal ? font.getFamily() : EMOJI_FONT.getFamily()
            );

            StyleConstants.setFontSize(attr, font.getSize());
            StyleConstants.setBold(attr, bold);
            StyleConstants.setForeground(attr, color);

            try {

                doc.insertString(
                    doc.getLength(),
                    text.substring(i, j),
                    attr
                );

            } catch (BadLocationException ignored) {
                // 끝에 붙이기만 하므로 일어나지 않는다
            }

            i = j;
        }
    }

    private static boolean canDraw(Font font, int codePoint) {

        return codePoint < 0x2000 || font.canDisplay(codePoint);
    }

    /** 그림 위, 짧은 말 아래. 대기실(어두운 칸)과 게임 종이 띠 두 곳에서 같이 쓴다. */
    private static final class EmoteButton extends JButton {
        private final int index;
        private boolean paper;

        EmoteButton(int index) {
            this.index = index;
            setToolTipText(Emotes.label(index));
            getAccessibleContext().setAccessibleName(Emotes.label(index));
            setPreferredSize(new Dimension(62, 58));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        }

        @Override protected void paintComponent(java.awt.Graphics g0) {
            java.awt.Graphics2D g = PaperDesk.smooth(g0);
            int w = getWidth(), h = getHeight();
            boolean on = isEnabled();
            boolean hot = on && getModel().isRollover();
            if (paper) {
                if (hot) {
                    g.setColor(new Color(90, 75, 60, 30));
                    g.fillRect(0, 0, w, h);
                }
                g.setColor(hot ? PaperDesk.INK_BRASS : on ? new Color(0x8C7A62) : new Color(0xC9B99A));
                g.drawRect(0, 0, w - 1, h - 1);
            } else {
                g.setColor(hot ? Theme.SURFACE.brighter() : Theme.SURFACE);
                g.fillRoundRect(0, 0, w - 1, h - 1, Theme.RADIUS, Theme.RADIUS);
                g.setColor(Theme.BORDER);
                g.drawRoundRect(0, 0, w - 1, h - 1, Theme.RADIUS, Theme.RADIUS);
            }
            // 보낼 수 없을 때(3초 제한)는 그림을 흐리게
            if (!on) g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, .4f));
            Emotes.draw(g, index, (w - 32) / 2.0, 4, 32);
            g.setFont(Theme.font(Font.BOLD, 11));
            g.setColor(paper ? PaperDesk.INK : Theme.TEXT);
            java.awt.FontMetrics fm = g.getFontMetrics();
            String label = Emotes.label(index);
            g.drawString(label, (w - fm.stringWidth(label)) / 2f, h - 7);
            g.dispose();
        }
    }
}
