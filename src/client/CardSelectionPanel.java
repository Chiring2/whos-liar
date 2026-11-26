
package client;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;

public class CardSelectionPanel extends JPanel {

    // 카드 크기 및 간격
    private static final int CARD_WIDTH = 100;
    private static final int CARD_HEIGHT = 125;
    private static final int CARD_GAP = 10;

    // 창 크기에 따라 카드 배치를 자동 조정
    private final JPanel cardsPanel =
        new JPanel(new GridLayout(0, 1, CARD_GAP, CARD_GAP));

    private final JPanel cardsWrapper =
        new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 8));

    // 카드가 많거나 창이 좁을 때 세로 스크롤
    private final JScrollPane cardsScrollPane = new JScrollPane(
        cardsWrapper,
        JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
        JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
    );

    // 안내 문구
    private final JLabel statusLabel =
        new JLabel("카드를 선택하세요.", SwingConstants.CENTER);

    // 내 역할 및 제시어
    private final JLabel roleLabel =
        new JLabel(" ", SwingConstants.CENTER);

    private final JLabel hintLabel =
        new JLabel(" ", SwingConstants.CENTER);

    // 카드 선택 상태
    private JButton[] cardButtons = new JButton[0];
    private boolean[] taken = new boolean[0];

    private int currentColumns = 1;

    private boolean requestPending = false;
    private boolean roleReceived = false;

    // 서버에 카드 선택을 요청할 동작
    private Consumer<Integer> onPick;

    // ==============================
    // 생성자
    // ==============================

    public CardSelectionPanel() {

        setLayout(new BorderLayout(8, 8));
        setBorder(new EmptyBorder(8, 8, 8, 8));

        // 상단 제목
        JLabel titleLabel = new JLabel(
            "카드 선택",
            SwingConstants.CENTER
        );

        titleLabel.setFont(
            new Font("SansSerif", Font.BOLD, 21)
        );

        statusLabel.setFont(
            new Font("SansSerif", Font.PLAIN, 13)
        );

        JPanel topPanel =
            new JPanel(new BorderLayout(0, 6));

        topPanel.add(titleLabel, BorderLayout.NORTH);
        topPanel.add(statusLabel, BorderLayout.CENTER);

        add(topPanel, BorderLayout.NORTH);

        // ==============================
        // 중앙 카드 선택 영역
        // ==============================

        cardsWrapper.add(cardsPanel);

        cardsScrollPane.setBorder(null);

        cardsScrollPane.getVerticalScrollBar()
            .setUnitIncrement(16);

        add(cardsScrollPane, BorderLayout.CENTER);

        // 창 크기 변경 시 카드 열 개수 자동 조정
        cardsScrollPane.getViewport().addComponentListener(
            new ComponentAdapter() {

                @Override
                public void componentResized(ComponentEvent e) {
                    updateCardColumns();
                }
            }
        );

        // ==============================
        // 하단 역할 및 제시어
        // ==============================

        roleLabel.setFont(
            new Font("SansSerif", Font.BOLD, 17)
        );

        hintLabel.setFont(
            new Font("SansSerif", Font.PLAIN, 14)
        );

        JPanel rolePanel =
            new JPanel(new BorderLayout(0, 4));

        rolePanel.add(roleLabel, BorderLayout.NORTH);
        rolePanel.add(hintLabel, BorderLayout.SOUTH);

        add(rolePanel, BorderLayout.SOUTH);
    }

    // ==============================
    // 카드 선택 시작
    // /CARD_START|카드수|제한시간
    // ==============================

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
            "<html><center>카드를 한 장 선택하세요.<br>"
            + "선택된 카드는 다시 고를 수 없습니다."
            + "</center></html>"
        );

        // 참가자 수만큼 카드 생성
        for (int i = 0; i < cardCount; i++) {

            final int number = i + 1;

            JButton button = new JButton(
                "카드 " + number
            );

            // 기존보다 작은 카드
            button.setPreferredSize(
                new Dimension(CARD_WIDTH, CARD_HEIGHT)
            );

            button.setFont(
                new Font("SansSerif", Font.BOLD, 15)
            );

            button.setFocusPainted(false);

            // 카드 선택 이벤트
            button.addActionListener(
                e -> selectCard(number)
            );

            cardButtons[i] = button;
            cardsPanel.add(button);
        }

        cardsPanel.revalidate();
        cardsWrapper.revalidate();

        revalidate();
        repaint();

        // 카드 생성 후 현재 창 크기에 맞게 배치
        SwingUtilities.invokeLater(() -> {

            updateCardColumns();

            cardsScrollPane.getVerticalScrollBar()
                .setValue(0);
        });
    }

    // ==============================
    // 창 크기에 따른 카드 배치 조정
    // ==============================

    private void updateCardColumns() {

        if (cardButtons.length == 0) {
            return;
        }

        int viewportWidth =
            cardsScrollPane.getViewport().getWidth();

        if (viewportWidth <= 0) {
            return;
        }

        int usableWidth = Math.max(
            1,
            viewportWidth - 12
        );

        // 현재 화면에 들어갈 수 있는 카드 수 계산
        int columns = Math.max(
            1,
            (usableWidth + CARD_GAP)
                / (CARD_WIDTH + CARD_GAP)
        );

        // 한 줄에는 최대 4장까지 배치
        columns = Math.min(
            columns,
            Math.min(cardButtons.length, 4)
        );

        // 열 개수가 바뀔 때만 레이아웃 변경
        if (columns != currentColumns) {

            currentColumns = columns;

            cardsPanel.setLayout(
                new GridLayout(
                    0,
                    columns,
                    CARD_GAP,
                    CARD_GAP
                )
            );

            cardsPanel.revalidate();
            cardsWrapper.revalidate();
            cardsWrapper.repaint();
        }
    }

    // ==============================
    // 카드 클릭
    // ==============================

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

        // 서버에 /CARD_PICK 전송 요청
        if (onPick != null) {
            onPick.accept(number);
        }
    }

    // ==============================
    // 선택된 카드 표시
    // /CARD_TAKEN|카드번호|닉네임
    // ==============================

    public void markTaken(
            int number,
            String nickname) {

        if (number < 1 || number > taken.length) {
            return;
        }

        taken[number - 1] = true;

        // 카드 번호와 상태를 두 줄로 표시
        cardButtons[number - 1].setText(
            "<html><center>카드 " + number
            + "<br>선택됨</center></html>"
        );

        cardButtons[number - 1].setToolTipText(
            nickname + "님이 선택한 카드"
        );

        refreshButtons();
    }

    // ==============================
    // 본인 역할 및 제시어 표시
    // /ROLE|CITIZEN|제시어
    // /ROLE|LIAR|카테고리
    // ==============================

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
                "<html><center>카테고리: "
                + escapeHtml(value)
                + "<br>(제시어는 공개되지 않습니다)"
                + "</center></html>"
            );

        } else {

            roleLabel.setText(
                "역할 정보를 확인할 수 없습니다."
            );

            hintLabel.setText(" ");
        }

        refreshButtons();
    }

    // ==============================
    // 카드 선택 거부 시 재선택
    // ==============================

    public void retrySelection() {

        if (!roleReceived) {

            requestPending = false;

            statusLabel.setText(
                "다른 카드를 선택해주세요."
            );

            refreshButtons();
        }
    }

    // ==============================
    // 카드 버튼 활성화 상태 갱신
    // ==============================

    private void refreshButtons() {

        for (int i = 0; i < cardButtons.length; i++) {

            cardButtons[i].setEnabled(
                !taken[i]
                && !requestPending
                && !roleReceived
            );
        }
    }

    // HTML 안내 문구에 표시할 문자열 처리
    private static String escapeHtml(String text) {

        if (text == null) {
            return "";
        }

        return text.replace("&", "&amp;")
                   .replace("<", "&lt;")
                   .replace(">", "&gt;");
    }

    // ==============================
    // 서버 없이 GUI 미리보기
    // ==============================

    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            JFrame frame = new JFrame(
                "Who's Liar - 카드 선택 미리보기"
            );

            CardSelectionPanel panel =
                new CardSelectionPanel();

            // 참가자 3명의 카드
            panel.startSelection(3, number -> {

                panel.markTaken(
                    number,
                    "테스트A"
                );

                panel.showMyRole(
                    "CITIZEN",
                    "사과"
                );
            });

            // 2번 카드는 다른 참가자가 선택한 상태
            panel.markTaken(2, "테스트B");

            frame.setContentPane(panel);

            frame.setSize(650, 480);
            frame.setLocationRelativeTo(null);

            frame.setDefaultCloseOperation(
                JFrame.DISPOSE_ON_CLOSE
            );

            frame.setVisible(true);
        });
    }
}
