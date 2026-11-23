
package client;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;

public class CardSelectionPanel extends JPanel {

    private final JPanel cardsPanel =
        new JPanel(new FlowLayout(FlowLayout.CENTER, 15, 20));

    private final JLabel statusLabel =
        new JLabel("카드를 선택하세요.", SwingConstants.CENTER);

    private final JLabel roleLabel =
        new JLabel(" ", SwingConstants.CENTER);

    private final JLabel hintLabel =
        new JLabel(" ", SwingConstants.CENTER);

    private JButton[] cardButtons = new JButton[0];
    private boolean[] taken = new boolean[0];

    private boolean requestPending = false;
    private boolean roleReceived = false;

    private Consumer<Integer> onPick;

    public CardSelectionPanel() {

        setLayout(new BorderLayout(10, 16));
        setBorder(new EmptyBorder(20, 20, 20, 20));

        // 제목
        JLabel title = new JLabel(
            "카드 선택", SwingConstants.CENTER
        );

        title.setFont(
            new Font("SansSerif", Font.BOLD, 24)
        );

        JPanel top = new JPanel(
            new BorderLayout(0, 10)
        );

        top.add(title, BorderLayout.NORTH);
        top.add(statusLabel, BorderLayout.CENTER);

        add(top, BorderLayout.NORTH);

        // 카드 표시 영역
        add(cardsPanel, BorderLayout.CENTER);

        // 내 역할과 제시어 표시
        roleLabel.setFont(
            new Font("SansSerif", Font.BOLD, 22)
        );

        hintLabel.setFont(
            new Font("SansSerif", Font.PLAIN, 17)
        );

        JPanel rolePanel = new JPanel(
            new BorderLayout(0, 8)
        );

        rolePanel.add(roleLabel, BorderLayout.NORTH);
        rolePanel.add(hintLabel, BorderLayout.SOUTH);

        add(rolePanel, BorderLayout.SOUTH);
    }

    // 카드 선택 단계 시작
    // /CARD_START|카드수|제한시간 수신 시 사용
    public void startSelection(
            int cardCount,
            Consumer<Integer> pickAction) {

        if (cardCount < 1 || cardCount > 20) {
            throw new IllegalArgumentException(
                "카드 수가 올바르지 않습니다."
            );
        }

        onPick = pickAction;

        requestPending = false;
        roleReceived = false;

        cardButtons = new JButton[cardCount];
        taken = new boolean[cardCount];

        cardsPanel.removeAll();

        roleLabel.setText(" ");
        hintLabel.setText(" ");

        statusLabel.setText(
            "카드를 한 장 선택하세요. "
            + "(선택된 카드는 다시 고를 수 없습니다.)"
        );

        // 참가자 수만큼 카드 생성
        for (int i = 0; i < cardCount; i++) {

            final int number = i + 1;

            JButton button = new JButton(
                "카드 " + number
            );

            button.setPreferredSize(
                new Dimension(125, 155)
            );

            button.setFont(
                new Font("SansSerif", Font.BOLD, 18)
            );

            // 카드 선택 이벤트
            button.addActionListener(
                e -> selectCard(number)
            );

            cardButtons[i] = button;
            cardsPanel.add(button);
        }

        revalidate();
        repaint();
    }

    // 카드 클릭
    private void selectCard(int number) {

        // 중복 선택 방지
        if (requestPending
                || roleReceived
                || taken[number - 1]) {
            return;
        }

        requestPending = true;

        statusLabel.setText(
            number + "번 카드 선택 요청 중..."
        );

        refreshButtons();

        // 추후 서버에 /CARD_PICK 전송
        if (onPick != null) {
            onPick.accept(number);
        }
    }

    // 서버에서 카드 선택 현황 수신
    // /CARD_TAKEN|카드번호|닉네임
    public void markTaken(
            int number,
            String nickname) {

        if (number < 1 || number > taken.length) {
            return;
        }

        taken[number - 1] = true;

     // 카드 번호와 선택 상태를 두 줄로 표시
        cardButtons[number - 1].setText(
            "<html><center>카드 " + number
            + "<br>선택됨</center></html>"
        );

        cardButtons[number - 1].setToolTipText(
            nickname + "님이 선택한 카드"
        );

        refreshButtons();
    }

    // 본인 역할 정보 표시
    // /ROLE|CITIZEN|사과
    // /ROLE|LIAR|과일
    public void showMyRole(
            String role,
            String value) {

        roleReceived = true;
        requestPending = false;

        statusLabel.setText(
            "카드 선택이 완료되었습니다."
        );

        if ("CITIZEN".equals(role)) {

            roleLabel.setText("내 역할: 시민");

            hintLabel.setText(
                "제시어: " + value
            );

        } else if ("LIAR".equals(role)) {

            roleLabel.setText("내 역할: 라이어");

            hintLabel.setText(
                "카테고리: " + value
                + " (제시어는 공개되지 않습니다)"
            );

        } else {

            roleLabel.setText(
                "역할 정보를 확인할 수 없습니다."
            );

            hintLabel.setText(" ");
        }

        refreshButtons();
    }

    // 서버가 카드 선택을 거부한 경우
    public void retrySelection() {

        if (!roleReceived) {

            requestPending = false;

            statusLabel.setText(
                "다른 카드를 선택해주세요."
            );

            refreshButtons();
        }
    }

    // 선택 완료한 카드 비활성화
    private void refreshButtons() {

        for (int i = 0; i < cardButtons.length; i++) {

            cardButtons[i].setEnabled(
                !taken[i]
                && !requestPending
                && !roleReceived
            );
        }
    }

    // 서버 없이 실행하는 미리보기
    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            JFrame frame = new JFrame(
                "Who's Liar - 카드 선택 미리보기"
            );

            CardSelectionPanel panel =
                new CardSelectionPanel();

            // 참가자 3명의 카드
            panel.startSelection(3, number -> {

                // 선택한 카드를 선택 완료 처리
                panel.markTaken(number, "테스트A");

                // 미리보기용 역할 정보
                panel.showMyRole(
                    "CITIZEN",
                    "사과"
                );
            });

            // 다른 참가자가 이미 선택한 카드
            panel.markTaken(2, "테스트B");

            frame.setContentPane(panel);

            frame.setSize(820, 480);
            frame.setLocationRelativeTo(null);

            frame.setDefaultCloseOperation(
                JFrame.DISPOSE_ON_CLOSE
            );

            frame.setVisible(true);
        });
    }
}
