
package client;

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
import javax.swing.Timer;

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

        setLayout(new FlowLayout(
            FlowLayout.LEFT, 5, 4
        ));

        add(new JLabel("이모티콘:"));

        // 이모티콘 버튼 생성
        for (int i = 0; i < EMOJIS.length; i++) {

            final String emoji = EMOJIS[i];

            JButton button = new JButton(emoji);

            button.setFont(
                new Font("Segoe UI Emoji", Font.PLAIN, 18)
            );

            button.setPreferredSize(
                new Dimension(42, 32)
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

        cooldownLabel.setFont(
            new Font("SansSerif", Font.PLAIN, 12)
        );

        add(cooldownLabel);

        cooldown.register(this);

        refreshButtons();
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
}
