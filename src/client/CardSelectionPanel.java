
package client;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.function.Consumer;

import javax.swing.*;

import common.Protocol;

public class CardSelectionPanel extends JPanel {

    // 카드 크기 및 간격
    private static final int CARD_WIDTH = 124;
    private static final int CARD_HEIGHT = 94;
    private static final int CARD_GAP = 10;

    private final JPanel cardsPanel =
        new JPanel(new GridLayout(0, 1, CARD_GAP, CARD_GAP));

    private final JPanel cardsWrapper =
        new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 8));

    // 창이 좁아질 경우 세로 스크롤 사용
    private final JScrollPane cardsScrollPane =
        new JScrollPane(
            cardsWrapper,
            JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
            JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
        );

    // 안내 문구
    private final JLabel statusLabel =
        new JLabel("카드를 선택하세요.", SwingConstants.CENTER);

    // 본인의 역할 및 제시어
    private final JLabel roleLabel =
        new JLabel(" ", SwingConstants.CENTER);

    private final JLabel hintLabel =
        new JLabel(" ", SwingConstants.CENTER);
    private final JPanel rolePanel = new JPanel(new BorderLayout(0, 4));

    // 카드 선택 상태
    private JButton[] cardButtons = new JButton[0];
    private boolean[] taken = new boolean[0];

    private int currentColumns = 1;

    private boolean requestPending = false;
    private boolean roleReceived = false;

    private Consumer<Integer> onPick;

    public CardSelectionPanel() {

        setLayout(new BorderLayout(Theme.GAP, Theme.GAP));
        Theme.stylePanel(this);
        setBorder(Theme.padding(Theme.GAP));

        // 상단 제목
        JLabel titleLabel = new JLabel(
            "사건 파일 선택",
            SwingConstants.CENTER
        );

        Theme.styleTitle(titleLabel);
        statusLabel.setFont(Theme.BODY_FONT);
        statusLabel.setForeground(Theme.MUTED);

        JPanel topPanel =
            new JPanel(new BorderLayout(0, 6));

        topPanel.add(titleLabel, BorderLayout.NORTH);
        topPanel.add(statusLabel, BorderLayout.CENTER);

        add(topPanel, BorderLayout.NORTH);

        // 중앙 카드 선택 영역
        cardsWrapper.add(cardsPanel);
        Theme.stylePanel(cardsWrapper);
        cardsPanel.setOpaque(false);
        Theme.styleScroll(cardsScrollPane);
        cardsScrollPane.setBorder(null);

        cardsScrollPane.getVerticalScrollBar()
            .setUnitIncrement(16);

        add(cardsScrollPane, BorderLayout.CENTER);

        // 창 크기에 따라 카드 배치 자동 조정
        cardsScrollPane.getViewport().addComponentListener(
            new ComponentAdapter() {

                @Override
                public void componentResized(ComponentEvent e) {

                    updateCardColumns();
                }
            }
        );

        // 하단 역할 및 제시어
        Theme.styleSection(roleLabel);
        roleLabel.setForeground(Theme.PRIMARY);
        hintLabel.setFont(Theme.BODY_FONT);
        Theme.styleSurface(rolePanel);
        rolePanel.setVisible(false);

        rolePanel.add(roleLabel, BorderLayout.NORTH);
        rolePanel.add(hintLabel, BorderLayout.SOUTH);

        add(rolePanel, BorderLayout.SOUTH);
    }

    // 카드 선택 단계 시작
    // /CARD_START|카드수|제한시간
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
        rolePanel.setVisible(false);

        roleLabel.setText(" ");
        hintLabel.setText(" ");

        statusLabel.setText(
            "아직 열리지 않은 파일을 한 장 선택하세요."
        );

        // 참가자 수만큼 카드 생성
        for (int i = 0; i < cardCount; i++) {

            final int number = i + 1;

            JButton button = new PaperCard("파일 열기");
            button.getAccessibleContext().setAccessibleName(number + "번 파일 열기");

            button.setPreferredSize(
                new Dimension(CARD_WIDTH, CARD_HEIGHT)
            );

            button.setFont(Theme.BUTTON_FONT);

            button.addActionListener(
                e -> selectCard(number)
            );

            cardButtons[i] = button;
            JLabel tab = new JLabel(String.format("CASE %02d", number));
            tab.setFont(Theme.BUTTON_FONT);
            tab.setForeground(Theme.TEXT);
            tab.setBackground(Theme.SELECTION);
            tab.setOpaque(true);
            tab.setBorder(BorderFactory.createEmptyBorder(3, 9, 3, 9));
            JPanel tabRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
            tabRow.setOpaque(false);
            tabRow.add(tab);
            JPanel folder = new JPanel(new BorderLayout());
            folder.setOpaque(false);
            folder.add(tabRow, BorderLayout.NORTH);
            folder.add(button, BorderLayout.CENTER);
            cardsPanel.add(folder);
        }

        cardsPanel.revalidate();
        cardsWrapper.revalidate();

        revalidate();
        repaint();

        SwingUtilities.invokeLater(() -> {

            updateCardColumns();

            cardsScrollPane.getVerticalScrollBar()
                .setValue(0);
        });
    }

    // 창 크기에 따른 카드 배치 조정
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

        int columns = Math.max(
            1,
            (usableWidth + CARD_GAP)
                / (CARD_WIDTH + CARD_GAP)
        );

        // 한 줄에는 최대 4장 배치
        columns = Math.min(
            columns,
            Math.min(cardButtons.length, 4)
        );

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

    // 무대(CardScene)에서 카드를 눌렀을 때도 같은 확인을 거쳐 보낸다
    public void pick(int number) {
        selectCard(number);
    }

    // 카드 선택
    private void selectCard(int number) {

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

        // 서버에 카드 선택 요청
        if (onPick != null) {

            onPick.accept(number);
        }
    }

    // 선택된 카드 표시
    // /CARD_TAKEN|카드번호|닉네임
    public void markTaken(
            int number,
            String nickname) {

        if (number < 1 || number > taken.length) {
            return;
        }

        taken[number - 1] = true;

        cardButtons[number - 1].setText(
            "선택 완료"
        );

        cardButtons[number - 1].setToolTipText(
            nickname + "님이 선택한 카드"
        );

        refreshButtons();
    }

    // 본인 역할 및 제시어 표시
    // /ROLE|CITIZEN|제시어
    // /ROLE|LIAR|카테고리
    // /ROLE|SPY|제시어
    public void showMyRole(
            String role,
            String value) {

        roleReceived = true;
        rolePanel.setVisible(true);
        requestPending = false;

        statusLabel.setText(
            "카드 선택이 완료되었습니다."
        );

        if (Protocol.CITIZEN.equals(role)) {

            roleLabel.setText("내 역할: 시민");

            hintLabel.setText(
                "제시어: " + value
            );

        } else if (Protocol.SPY.equals(role)) {

            // 4주차: 스파이 역할 표시
            roleLabel.setText("내 역할: 스파이");

            hintLabel.setText(
                "제시어: " + value
            );

        } else if (Protocol.LIAR.equals(role)) {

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

    // 카드 선택 거부 시 재선택
    public void retrySelection() {

        if (!roleReceived) {

            requestPending = false;

            statusLabel.setText(
                "다른 카드를 선택해주세요."
            );

            refreshButtons();
        }
    }

    // 카드 버튼 활성화 상태 갱신
    private void refreshButtons() {

        for (int i = 0; i < cardButtons.length; i++) {

            cardButtons[i].setEnabled(
                !taken[i]
                && !requestPending
                && !roleReceived
            );
        }
    }

    // HTML 안내 문구에 사용할 문자열 처리
    private static String escapeHtml(String text) {

        if (text == null) {
            return "";
        }

        return text.replace("&", "&amp;")
                   .replace("<", "&lt;")
                   .replace(">", "&gt;");
    }

    // 서버 없이 스파이 카드 선택 화면 확인
    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            Theme.install();
            JFrame frame = new JFrame(
                "Who's Liar - 카드 선택 미리보기"
            );

            CardSelectionPanel panel =
                new CardSelectionPanel();

            // 스파이 모드 참가자 4명
            panel.startSelection(4, number -> {

                panel.markTaken(
                    number,
                    "테스트A"
                );

                // 미리보기에서는 스파이 역할 부여
                panel.showMyRole(
                    Protocol.SPY,
                    "사과"
                );
            });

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
