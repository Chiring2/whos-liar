
package client;

import java.awt.*;
import java.text.ParseException;
import java.util.Arrays;

import javax.swing.*;
import javax.swing.border.EmptyBorder;

import common.Protocol;

public class CreateRoomDialog extends JDialog {

    private final MainFrame mainFrame;

    // 방 설정 입력 항목
    private final JTextField titleField = new JTextField(22);

    private final JSpinner maxPlayersSpinner =
        new JSpinner(new SpinnerNumberModel(6, 3, 8, 1));

    private final JSpinner roundSpinner =
        new JSpinner(new SpinnerNumberModel(3, 1, 10, 1));

    private final JSpinner timeSpinner =
        new JSpinner(new SpinnerNumberModel(30, 10, 60, 1));

    // 게임 모드 선택
    private final JComboBox<String> modeBox =
        new JComboBox<>(new String[]{
            "일반 (NORMAL)",
            "바보 (FOOL)",
            "스파이 (SPY)"
        });

    // 선택한 모드의 규칙 설명
    private final JLabel modeDescriptionLabel =
        new JLabel();

    private final JPasswordField passwordField =
        new JPasswordField(22);

    // (6주차 화면 구성) 종이 색 — PaperFormPanel·대기실 채팅과 같은 값
    private static final Color FOLDER = new Color(0xB9A47E);
    private static final Color PAPER = new Color(0xEADFC6);
    private static final Color INK = new Color(0x2A231D);
    private static final Color INK_SUB = new Color(0x6B5B47);
    private static final Color INK_FAINT = new Color(0x9A8A70);
    private static final Color SEAL = new Color(0x9E3B2E);

    private final JButton[] modeButtons = new JButton[3];

    // 생성자
    public CreateRoomDialog(MainFrame owner) {

        super(owner, "방 만들기", true);
        this.mainFrame = owner;

        /*
         * (6주차 화면 구성, 현규) 탭 달린 서류철 모양. 종이 위에 밑줄 입력칸,
         * 숫자는 −/+ 버튼, 모드는 카드 세 장 중 고른 카드에 '선택' 도장.
         * 입력 항목(titleField, 스피너, modeBox, passwordField)과 createRoom() 검사는 그대로다.
         */
        JPanel paper = new JPanel(new GridBagLayout());
        paper.setOpaque(false);
        paper.setBorder(new EmptyBorder(22, 30, 20, 30));

        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridwidth = 3;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.anchor = GridBagConstraints.WEST;

        // 제목
        JLabel heading = new JLabel("새 사건 열기");
        heading.setFont(Theme.titleFont(Font.BOLD, 26));
        heading.setForeground(INK);

        JLabel sub = new JLabel("방 설정을 적으면 대기실로 바로 들어갑니다");
        sub.setFont(Theme.font(Font.PLAIN, 12));
        sub.setForeground(INK_SUB);

        JPanel head = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        head.setOpaque(false);
        head.add(heading);
        head.add(Box.createHorizontalStrut(12));
        head.add(sub);
        head.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 2, 0, INK),
            new EmptyBorder(0, 0, 10, 0)));

        c.gridy = 0;
        c.insets = new Insets(0, 0, 16, 0);
        paper.add(head, c);

        // 방 제목
        styleLine(titleField);
        c.gridy = 1;
        c.insets = new Insets(0, 0, 14, 0);
        paper.add(field("사건명 (방 제목, 1~20자)", titleField), c);

        // 숫자 세 개
        JPanel numbers = new JPanel(new GridLayout(1, 3, 22, 0));
        numbers.setOpaque(false);
        numbers.add(field("최대 인원 (3~8명)", stepper(maxPlayersSpinner, "명")));
        numbers.add(field("라운드 (1~10)", stepper(roundSpinner, "")));
        numbers.add(field("턴 제한 (10~60초)", stepper(timeSpinner, "초")));

        c.gridy = 2;
        paper.add(numbers, c);

        // 게임 모드 카드
        String[][] modes = {
            {"일반", "시민 vs 라이어"},
            {"바보", "라이어만 다른 제시어"},
            {"스파이", "라이어 편 스파이"}
        };

        JPanel modeRow = new JPanel(new GridLayout(1, 3, 12, 0));
        modeRow.setOpaque(false);

        for (int i = 0; i < modes.length; i++) {

            final int index = i;

            modeButtons[i] = new ModeCard(modes[i][0], modes[i][1], index);
            modeButtons[i].addActionListener(e -> {
                modeBox.setSelectedIndex(index);
                for (JButton b : modeButtons) {
                    b.repaint();
                }
            });

            modeRow.add(modeButtons[i]);
        }

        c.gridy = 3;
        c.insets = new Insets(0, 0, 8, 0);
        paper.add(field("게임 모드", modeRow), c);

        // 모드 설명 (종이 위 잉크 글씨)
        modeDescriptionLabel.setFont(Theme.font(Font.PLAIN, 12));
        modeDescriptionLabel.setForeground(INK);

        c.gridy = 4;
        c.insets = new Insets(0, 2, 14, 0);
        paper.add(modeDescriptionLabel, c);

        // 비밀번호 + 기밀 도장
        styleLine(passwordField);

        JPanel pwRow = new JPanel(new BorderLayout(16, 0));
        pwRow.setOpaque(false);
        pwRow.add(field("비밀번호 (숫자 4자리, 공개방은 비워두기)", passwordField), BorderLayout.CENTER);
        pwRow.add(new SealLabel(), BorderLayout.EAST);

        c.gridy = 5;
        c.insets = new Insets(0, 0, 18, 0);
        paper.add(pwRow, c);

        // 모드를 변경하면 설명도 변경
        modeBox.addActionListener(
            e -> updateModeDescription()
        );

        updateModeDescription();

        // 하단 버튼
        JButton cancelButton = new InkButton("취소", false);
        JButton createButton = new InkButton("사건 열기", true);

        cancelButton.setPreferredSize(new Dimension(96, 42));
        createButton.setPreferredSize(new Dimension(150, 42));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        buttons.setOpaque(false);
        buttons.add(cancelButton);
        buttons.add(createButton);

        c.gridy = 6;
        c.insets = new Insets(0, 0, 0, 0);
        paper.add(buttons, c);

        createButton.addActionListener(e -> createRoom());
        cancelButton.addActionListener(e -> dispose());

        // 서류철 (탭 + 종이)
        FolderPanel folder = new FolderPanel();
        folder.add(paper, BorderLayout.CENTER);

        JPanel root = new JPanel(new BorderLayout());
        Theme.stylePanel(root);
        root.setBorder(new EmptyBorder(14, 14, 14, 14));
        root.add(folder, BorderLayout.CENTER);

        setContentPane(root);

        // Enter 키로 방 생성
        getRootPane().setDefaultButton(createButton);

        pack();
        setLocationRelativeTo(owner);
        setResizable(false);
    }

    // 작은 회색 이름표 + 그 아래 입력 칸
    private static JPanel field(String label, JComponent input) {

        JLabel name = new JLabel(label);
        name.setFont(Theme.font(Font.PLAIN, 12));
        name.setForeground(INK_SUB);

        JPanel box = new JPanel(new BorderLayout(0, 4));
        box.setOpaque(false);
        box.add(name, BorderLayout.NORTH);
        box.add(input, BorderLayout.CENTER);
        return box;
    }

    // 종이 위 밑줄 입력칸
    private static void styleLine(JTextField field) {

        field.setOpaque(false);
        field.setFont(Theme.font(Font.BOLD, 17));
        field.setForeground(INK);
        field.setCaretColor(INK);
        field.setSelectionColor(new Color(0xD8C49A));
        field.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 2, 0, INK_FAINT),
            new EmptyBorder(5, 2, 5, 2)));
    }

    /*
     * 숫자칸: 스피너는 그대로 쓰되 화살표는 숨기고, 옆에 동그란 −/+ 버튼을 둔다.
     * 값 범위는 스피너 모델(SpinnerNumberModel)이 그대로 지킨다.
     */
    private static JPanel stepper(JSpinner spinner, String unit) {

        spinner.setUI(new javax.swing.plaf.basic.BasicSpinnerUI() {
            @Override
            protected Component createNextButton() {
                return hidden();
            }

            @Override
            protected Component createPreviousButton() {
                return hidden();
            }

            private Component hidden() {
                JButton b = new JButton();
                b.setPreferredSize(new Dimension(0, 0));
                b.setVisible(false);
                return b;
            }
        });

        spinner.setOpaque(false);
        spinner.setBorder(BorderFactory.createEmptyBorder());

        JFormattedTextField text =
            ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();

        text.setOpaque(false);
        text.setFont(Theme.font(Font.BOLD, 17));
        text.setForeground(INK);
        text.setCaretColor(INK);
        text.setHorizontalAlignment(JTextField.RIGHT);
        text.setColumns(2);
        text.setBorder(new EmptyBorder(5, 2, 5, 0));
        spinner.getEditor().setOpaque(false);

        JLabel unitLabel = new JLabel(unit);
        unitLabel.setFont(Theme.font(Font.BOLD, 17));
        unitLabel.setForeground(INK);

        JPanel value = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        value.setOpaque(false);
        value.add(spinner);
        value.add(unitLabel);

        JButton minus = new RoundButton("−");
        JButton plus = new RoundButton("+");

        minus.addActionListener(e -> {
            Object v = spinner.getPreviousValue();
            if (v != null) spinner.setValue(v);
        });

        plus.addActionListener(e -> {
            Object v = spinner.getNextValue();
            if (v != null) spinner.setValue(v);
        });

        JPanel steps = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        steps.setOpaque(false);
        steps.add(minus);
        steps.add(plus);

        JPanel row = new JPanel(new BorderLayout());
        row.setOpaque(false);
        row.setBorder(BorderFactory.createMatteBorder(0, 0, 2, 0, INK_FAINT));
        row.add(value, BorderLayout.CENTER);
        row.add(steps, BorderLayout.EAST);
        return row;
    }

    // ===================== 직접 그리는 부품 =====================

    // 탭 달린 서류철: 뒤판(황토색) + 앞의 종이
    private static class FolderPanel extends JPanel {

        private static final int TAB_H = 34;

        FolderPanel() {
            super(new BorderLayout());
            setOpaque(false);
            setBorder(new EmptyBorder(TAB_H + 12, 12, 12, 12));
        }

        @Override
        protected void paintComponent(Graphics graphics) {

            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int w = getWidth(), h = getHeight();

            g.setColor(FOLDER);
            g.fillRoundRect(0, 0, 230, TAB_H + 12, 12, 12);
            g.fillRoundRect(0, TAB_H, w, h - TAB_H, 12, 12);

            g.setColor(INK);
            g.setFont(Theme.font(Font.BOLD, 12));
            g.drawString("CASE FILE · 새 사건", 18, 22);

            g.setColor(PAPER);
            g.fillRect(12, TAB_H + 12, w - 24, h - TAB_H - 24);

            g.dispose();
        }
    }

    // 게임 모드 카드: 고른 카드에 모드 색 '선택' 도장
    private class ModeCard extends JButton {

        private final String name;
        private final String desc;
        private final int index;

        ModeCard(String name, String desc, int index) {
            this.name = name;
            this.desc = desc;
            this.index = index;
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(0, 72));
            getAccessibleContext().setAccessibleName(name + " 모드");
        }

        @Override
        protected void paintComponent(Graphics graphics) {

            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            boolean selected = modeBox.getSelectedIndex() == index;
            Color modeColor = index == 2 ? Theme.INFO
                : index == 1 ? new Color(0x7A5A22) : new Color(0x4F6E3E);

            int w = getWidth(), h = getHeight();

            g.setColor(selected ? new Color(0xF4ECDA)
                : getModel().isRollover() ? new Color(0xE8DCC2) : new Color(0xE2D5B8));
            g.fillRect(0, 0, w - 1, h - 1);
            g.setColor(selected ? modeColor : new Color(0xBFAE8C));
            g.setStroke(new BasicStroke(selected ? 2f : 1.2f));
            g.drawRect(1, 1, w - 3, h - 3);

            g.setColor(INK);
            g.setFont(Theme.titleFont(Font.BOLD, 17));
            FontMetrics f1 = g.getFontMetrics();
            g.drawString(name, (w - f1.stringWidth(name)) / 2, 32);

            g.setColor(INK_SUB);
            g.setFont(Theme.font(Font.PLAIN, 11));
            FontMetrics f2 = g.getFontMetrics();
            g.drawString(desc, (w - f2.stringWidth(desc)) / 2, 54);

            if (selected) {
                // 기울어진 동그란 '선택' 도장
                Graphics2D s = (Graphics2D) g.create();
                s.translate(w - 22, 18);
                s.rotate(Math.toRadians(-14));
                s.setColor(modeColor);
                s.setStroke(new BasicStroke(2.2f));
                s.drawOval(-20, -20, 40, 40);
                s.setFont(Theme.titleFont(Font.BOLD, 11));
                FontMetrics sf = s.getFontMetrics();
                s.drawString("선택", -sf.stringWidth("선택") / 2, 4);
                s.dispose();
            }

            g.dispose();
        }
    }

    // 동그란 −/+ 버튼
    private static class RoundButton extends JButton {

        RoundButton(String text) {
            super(text);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setPreferredSize(new Dimension(28, 28));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            getAccessibleContext().setAccessibleName("+".equals(text) ? "늘리기" : "줄이기");
        }

        @Override
        protected void paintComponent(Graphics graphics) {

            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int d = Math.min(getWidth(), getHeight()) - 2;

            if (getModel().isRollover()) {
                g.setColor(new Color(0xD8C49A));
                g.fillOval(1, 1, d, d);
            }

            g.setColor(INK_SUB);
            g.setStroke(new BasicStroke(1.5f));
            g.drawOval(1, 1, d, d);

            g.setColor(INK);
            g.setStroke(new BasicStroke(2f));
            int c = d / 2 + 1, r = 5;
            g.drawLine(c - r, c, c + r, c);
            if ("+".equals(getText())) {
                g.drawLine(c, c - r, c, c + r);
            }

            g.dispose();
        }
    }

    // 종이 위 버튼: 진한 잉크(사건 열기) / 잉크 테두리(취소)
    private static class InkButton extends JButton {

        private final boolean filled;

        InkButton(String text, boolean filled) {
            super(text);
            this.filled = filled;
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setFont(Theme.font(Font.BOLD, 14));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override
        protected void paintComponent(Graphics graphics) {

            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int w = getWidth(), h = getHeight();
            boolean hot = getModel().isRollover() || isFocusOwner();

            if (filled) {
                g.setColor(getModel().isPressed() ? new Color(0x241D18)
                    : hot ? new Color(0x4A3F35) : new Color(0x3A302A));
                g.fillRoundRect(0, 0, w, h, 6, 6);
                g.setColor(PAPER);
            } else {
                if (hot) {
                    g.setColor(new Color(0xE2D5B8));
                    g.fillRoundRect(0, 0, w - 1, h - 1, 6, 6);
                }
                g.setColor(INK);
                g.setStroke(new BasicStroke(1.5f));
                g.drawRoundRect(1, 1, w - 3, h - 3, 6, 6);
            }

            g.setFont(getFont());
            FontMetrics fm = g.getFontMetrics();
            g.drawString(getText(), (w - fm.stringWidth(getText())) / 2,
                (h + fm.getAscent() - fm.getDescent()) / 2);

            g.dispose();
        }
    }

    // 비밀번호 옆 빨간 '기밀' 봉인 (장식)
    private static class SealLabel extends JComponent {

        SealLabel() {
            setPreferredSize(new Dimension(64, 64));
        }

        @Override
        protected void paintComponent(Graphics graphics) {

            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            g.translate(32, 32);
            g.rotate(Math.toRadians(-10));
            g.setColor(SEAL);
            g.fillOval(-29, -29, 58, 58);
            g.setColor(new Color(0x7E2E23));
            g.setStroke(new BasicStroke(3));
            g.drawOval(-25, -25, 50, 50);
            g.setColor(PAPER);
            g.setFont(Theme.titleFont(Font.BOLD, 14));
            FontMetrics fm = g.getFontMetrics();
            g.drawString("기밀", -fm.stringWidth("기밀") / 2, 5);

            g.dispose();
        }
    }

    // 선택한 게임 모드 반환
    private String getSelectedMode() {

        switch (modeBox.getSelectedIndex()) {

            case 1:
                return Protocol.MODE_FOOL;

            case 2:
                return Protocol.MODE_SPY;

            default:
                return Protocol.MODE_NORMAL;
        }
    }

    // 게임 모드별 규칙 설명
    private void updateModeDescription() {

        switch (getSelectedMode()) {

            case Protocol.MODE_FOOL:

                modeDescriptionLabel.setText(
                    "<html>"
                    + "라이어는 시민과 다른 제시어를 받습니다.<br>"
                    + "자신이 라이어인지 알 수 없습니다.<br>"
                    + "동점 또는 무투표 시 라이어 승리<br>"
                    + "<b>게임 시작: 3명 이상</b>"
                    + "</html>"
                );

                break;

            case Protocol.MODE_SPY:

                modeDescriptionLabel.setText(
                    "<html>"
                    + "스파이 1명이 라이어의 승리를 돕습니다.<br>"
                    + "동점이면 추가 자유 채팅 후 재투표합니다.<br>"
                    + "재투표도 동점이면 라운드가 무효 처리됩니다.<br>"
                    + "<b>게임 시작: 4명 이상</b>"
                    + "</html>"
                );

                break;

            default:

                modeDescriptionLabel.setText(
                    "<html>"
                    + "시민은 제시어를 알고 있습니다.<br>"
                    + "라이어는 카테고리만 알고 있습니다.<br>"
                    + "동점 또는 무투표 시 라이어 승리<br>"
                    + "<b>게임 시작: 3명 이상</b>"
                    + "</html>"
                );

                break;
        }
    }

    // 방 생성 버튼 클릭
    private void createRoom() {

        String title = titleField.getText().trim();

        // 프로토콜 구분 문자가 방 제목에 포함되지 않도록 검사
        if (title.length() < 1
                || title.length() > 20
                || title.contains("|")
                || title.contains(";")
                || title.contains(",")
                || title.contains("\n")
                || title.contains("\r")) {

            GameDialog.notice(
                this, "방 설정 확인",
                "방 제목은 1~20자이며 "
                + "쉼표(,), |, ; 기호를 사용할 수 없습니다."
            );

            return;
        }

        // 숫자 입력값 확인
        try {

            maxPlayersSpinner.commitEdit();
            roundSpinner.commitEdit();
            timeSpinner.commitEdit();

        } catch (ParseException e) {

            GameDialog.notice(
                this, "방 설정 확인",
                "인원·라운드·제한시간에 숫자를 입력해주세요."
            );

            return;
        }

        int maxPlayers =
            (Integer) maxPlayersSpinner.getValue();

        int rounds =
            (Integer) roundSpinner.getValue();

        int seconds =
            (Integer) timeSpinner.getValue();

        // 설정 범위 검사
        if (maxPlayers < 3 || maxPlayers > 8
                || rounds < 1 || rounds > 10
                || seconds < 10 || seconds > 60) {

            GameDialog.notice(
                this, "방 설정 확인",
                "방 설정 범위를 확인해주세요."
            );

            return;
        }

        String mode = getSelectedMode();

        // 스파이 모드는 최소 4명이 필요
        if (Protocol.MODE_SPY.equals(mode)
                && maxPlayers < 4) {

            GameDialog.notice(
                this, "방 설정 확인",
                "스파이 모드는 최대 인원을 "
                + "4명 이상으로 설정해야 합니다."
            );

            return;
        }

        // 방 비밀번호 검사
        char[] chars = passwordField.getPassword();
        String password = new String(chars);

        Arrays.fill(chars, '\0');

        if (!password.isEmpty()
                && !password.matches("[0-9]{4}")) {

            GameDialog.notice(
                this, "방 설정 확인",
                "비밀번호는 빈칸 또는 숫자 4자리여야 합니다."
            );

            return;
        }

        // 서버에 방 생성 요청
        if (mainFrame.createRoom(
                title,
                maxPlayers,
                rounds,
                seconds,
                mode,
                password)) {

            dispose();
        }
    }
}
