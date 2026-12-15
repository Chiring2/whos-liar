
package client;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Insets;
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

    // 전송 가능한 이모티콘
    private static final String[] EMOJIS = {
        "😊", "😂", "🤔", "😮", "👍", "😭"
    };

    private static final String[] DESCRIPTIONS = {
        "웃음", "폭소", "의심", "놀람", "동의", "슬픔"
    };

    private final JButton[] buttons =
        new JButton[EMOJIS.length];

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

        // 이모티콘 버튼 생성
        for (int i = 0; i < EMOJIS.length; i++) {

            final String emoji = EMOJIS[i];

            JButton button = new JButton();

            Theme.styleButton(
                button,
                Theme.ButtonType.SECONDARY
            );

            // 이모지 글꼴이 없는 컴퓨터(리눅스·맥 일부)에서는 빈 네모 대신 글자로 보여 준다.
            // 서버로 보내는 값은 어느 쪽이든 같은 이모티콘이다.
            if (EMOJI_FONT.canDisplayUpTo(emoji) == -1) {

                button.setText(emoji);
                button.setFont(EMOJI_FONT);

            } else {

                button.setText(DESCRIPTIONS[i]);
                button.setFont(Theme.SMALL_FONT);
            }

            button.setBorder(
                javax.swing.BorderFactory.createEmptyBorder(2, 4, 2, 4)
            );

            button.setPreferredSize(
                new Dimension(46, 34)
            );

            button.setMargin(
                new Insets(0, 0, 0, 0)
            );

            button.setFocusPainted(false);

            button.setToolTipText(
                DESCRIPTIONS[i]
            );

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
        for (JButton button : buttons) {
            if (on) {
                StagePaper.chip(button);
            } else {
                Font keep = button.getFont();
                Theme.styleButton(button, Theme.ButtonType.SECONDARY);
                button.setFont(keep);
            }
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

        for (JButton button : buttons) {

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
    static void appendStyled(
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
}
