package client;

import static client.PaperDesk.*;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.geom.Ellipse2D;
import java.util.Arrays;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.ButtonModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;

import common.Protocol;

/*
 * 방 만들기 창 (6주차, 현규 서류철 버전 + 예린 종이 버전을 합침)
 * 탭 달린 서류철 위에 종이 한 장. 모드 카드와 '선택' 도장은 현규 버전에서,
 * −/+ 숫자칸·종이 안 빨간 오류 글씨·Esc 닫기는 예린 버전에서 가져왔다.
 * 숫자는 −/+로만 바꾸게 해서 범위를 벗어난 값이 들어올 수 없다.
 */
public class CreateRoomDialog extends JDialog {

    private static final int PW = 560;          // 종이 크기
    private static final int PH = 600;
    private static final int PAD = 32;

    private static final String[] MODE_NAMES = {"일반", "바보", "스파이"};
    private static final String[] MODE_SHORT = {"시민 vs 라이어", "라이어만 다른 제시어", "라이어 편 스파이"};
    private static final String[] MODES = {Protocol.MODE_NORMAL, Protocol.MODE_FOOL, Protocol.MODE_SPY};
    private static final Color[] MODE_COLORS = {STAMP, INK_BRASS, Theme.INFO};
    private static final String[][] MODE_TEXT = {
        {"시민은 제시어를, 라이어는 카테고리만 알아요.", "동점이거나 아무도 안 뽑으면 라이어가 이겨요.", "3명부터 시작할 수 있어요."},
        {"라이어는 시민과 다른 제시어를 받아서 자기가 라이어인지 몰라요.", "동점이거나 아무도 안 뽑으면 라이어가 이겨요.", "3명부터 시작할 수 있어요."},
        {"스파이 1명이 몰래 라이어를 도와요.", "동점이면 더 이야기하고 다시 투표해요. 또 동점이면 그 라운드는 무효예요.", "4명부터 시작할 수 있어요."},
    };

    private final MainFrame mainFrame;

    private final JTextField titleField = new JTextField();
    private final JPasswordField passwordField = new JPasswordField();
    private final Stepper players = new Stepper("최대 인원", 3, 8, 1, 6, "명");
    private final Stepper rounds = new Stepper("라운드", 1, 10, 1, 3, "판");
    private final Stepper seconds = new Stepper("턴 시간", 10, 60, 5, 30, "초");
    private final ModeCard[] modeCards = new ModeCard[MODES.length];
    private int mode = 0;
    private String error = "";

    private final Sheet sheet = new Sheet();

    public CreateRoomDialog(MainFrame owner) {
        super(owner, "방 만들기", true);
        this.mainFrame = owner;
        setUndecorated(true);   // 기본 창 테두리 대신 서류철만 보이게

        sheet.setLayout(null);
        setContentPane(sheet);

        styleField(titleField);
        styleField(passwordField);
        sheet.add(titleField);
        sheet.add(passwordField);
        sheet.add(players);
        sheet.add(rounds);
        sheet.add(seconds);
        for (int i = 0; i < MODES.length; i++) {
            int n = i;
            modeCards[i] = new ModeCard(i);
            modeCards[i].addActionListener(e -> selectMode(n));
            sheet.add(modeCards[i]);
        }

        JButton create = new PaperButton("방 만들기", true);
        JButton cancel = new PaperButton("취소", false);
        create.addActionListener(e -> createRoom());
        cancel.addActionListener(e -> dispose());
        sheet.add(create);
        sheet.add(cancel);

        int x = PAD;
        int w = PW - PAD * 2;
        titleField.setBounds(x, 110, w, 30);
        int sw = (w - 24) / 3;
        players.setBounds(x, 172, sw, 64);
        rounds.setBounds(x + sw + 12, 172, sw, 64);
        seconds.setBounds(x + (sw + 12) * 2, 172, sw, 64);
        for (int i = 0; i < MODES.length; i++) {
            modeCards[i].setBounds(x + i * (sw + 12), 278, sw, 72);
        }
        passwordField.setBounds(x, 452, 200, 30);
        cancel.setBounds(PW - PAD - 150 - 10 - 80, PH - PAD - 42, 80, 42);
        create.setBounds(PW - PAD - 150, PH - PAD - 42, 150, 42);

        getRootPane().setDefaultButton(create);   // Enter로 바로 만들기
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
            .put(KeyStroke.getKeyStroke("ESCAPE"), "close");
        getRootPane().getActionMap().put("close", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                dispose();
            }
        });

        selectMode(0);
        setSize(PW, PH);
        setLocationRelativeTo(owner);
    }

    private void selectMode(int n) {
        mode = n;
        for (ModeCard card : modeCards) {
            card.repaint();
        }
        clearError();
        sheet.repaint();
    }

    private void setError(String message) {
        error = message;
        sheet.repaint();
    }

    private void clearError() {
        if (error.isEmpty()) return;
        error = "";
        sheet.repaint();
    }

    // 방 만들기 버튼 클릭
    private void createRoom() {
        String title = titleField.getText().trim();
        // 프로토콜 구분 문자가 방 제목에 들어가면 방 목록이 깨진다
        if (title.isEmpty() || title.length() > 20 || title.matches(".*[|;,\\r\\n].*")) {
            setError("방 제목은 1~20자로, 쉼표(,) | ; 없이 적어 주세요.");
            titleField.requestFocusInWindow();
            return;
        }
        String chosen = MODES[mode];
        if (Protocol.MODE_SPY.equals(chosen) && players.value < 4) {
            setError("스파이 모드는 최대 인원이 4명 이상이어야 해요.");
            return;
        }
        char[] chars = passwordField.getPassword();
        String password = new String(chars);
        Arrays.fill(chars, '\0');
        if (!password.isEmpty() && !password.matches("[0-9]{4}")) {
            setError("비밀번호는 비워 두거나 숫자 4자리로 적어 주세요.");
            passwordField.requestFocusInWindow();
            return;
        }
        if (mainFrame == null) {   // 미리보기에서는 서버가 없다
            dispose();
            return;
        }
        if (mainFrame.createRoom(title, players.value, rounds.value, seconds.value, chosen, password)) {
            dispose();
        }
    }

    // 상자 테두리 대신 밑줄만 쓴다 (밑줄은 Sheet가 그린다)
    private void styleField(JTextComponent field) {
        field.setOpaque(false);
        field.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 2));
        field.setFont(Theme.font(Font.BOLD, 16));
        field.setForeground(INK);
        field.setCaretColor(INK_BRASS);
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                sheet.repaint();
            }

            @Override
            public void focusLost(FocusEvent e) {
                sheet.repaint();
            }
        });
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                clearError();
                sheet.repaint();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                clearError();
                sheet.repaint();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        });
    }

    // ---------------- 서류철과 종이 ----------------

    private class Sheet extends JPanel {
        @Override
        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            Graphics2D g = smooth(g0);
            int px = 0;
            int py = 0;
            g.setColor(PAPER);
            g.fillRect(px, py, PW, PH);
            g.setColor(PAPER_EDGE);
            g.drawRect(px, py, PW - 1, PH - 1);
            g.setColor(new Color(0x8A, 0x6A, 0x2E, 90));
            g.drawRect(px + 8, py + 8, PW - 17, PH - 17);

            int x = px + PAD;
            g.setFont(Theme.titleFont(Font.BOLD, 26));
            g.setColor(INK);
            g.drawString("새 방 만들기", x, py + 58);
            int tw = g.getFontMetrics().stringWidth("새 방 만들기");
            g.setFont(Theme.font(Font.PLAIN, 12));
            g.setColor(INK_SUB);
            g.drawString("만들면 대기실로 바로 들어가요", x + tw + 12, py + 57);
            drawRule(g, x, px + PW - PAD, py + 76);

            label(g, "방 제목 (1~20자)", titleField.getY() - 10);
            underline(g, titleField);
            if (titleField.getText().isEmpty()) hint(g, titleField, "예) 초보만 오세요");

            label(g, "게임 모드", modeCards[0].getY() - 10);
            g.setFont(Theme.font(Font.PLAIN, 12));
            g.setColor(INK_SUB);
            int ty = modeCards[0].getY() + modeCards[0].getHeight() + 24;
            for (String line : MODE_TEXT[mode]) {
                g.drawString(line, x + 2, ty);
                ty += 19;
            }

            label(g, "비밀번호", passwordField.getY() - 10);
            underline(g, passwordField);
            if (passwordField.getPassword().length == 0) hint(g, passwordField, "숫자 4자리");
            g.setFont(Theme.font(Font.PLAIN, 11));
            g.setColor(INK_FAINT);
            g.drawString("비워 두면 누구나 들어올 수 있는 공개방이 돼요", passwordField.getX() + 214, passwordField.getY() + 21);

            if (!error.isEmpty()) {
                g.setFont(Theme.font(Font.BOLD, 12));
                g.setColor(Theme.DANGER);
                g.drawString(error, x, py + PH - PAD - 60);
            }
            g.dispose();
        }

        private void label(Graphics2D g, String text, int y) {
            g.setFont(Theme.font(Font.BOLD, 12));
            g.setColor(INK_SUB);
            g.drawString(text, PAD, y);
        }

        private void underline(Graphics2D g, JComponent f) {
            boolean focus = f.isFocusOwner();
            g.setColor(focus ? INK_BRASS : INK_FAINT);
            g.setStroke(new BasicStroke(2f));
            g.drawLine(f.getX(), f.getY() + f.getHeight(), f.getX() + f.getWidth(), f.getY() + f.getHeight());
        }

        private void hint(Graphics2D g, JComponent f, String text) {
            g.setFont(Theme.font(Font.PLAIN, 15));
            g.setColor(INK_FAINT);
            g.drawString(text, f.getX() + 3, f.getY() + 21);
        }
    }

    // ---------------- 작은 부품 ----------------

    /** 이름 + [−] 숫자 [+]. 정해진 범위 끝에 닿으면 그쪽 버튼이 흐려진다 */
    private class Stepper extends JPanel {
        private final String name;
        private final String unit;
        private final int min;
        private final int max;
        int value;
        private final JButton minus = new RoundButton(false);
        private final JButton plus = new RoundButton(true);

        Stepper(String name, int min, int max, int step, int start, String unit) {
            this.name = name;
            this.min = min;
            this.max = max;
            this.unit = unit;
            value = start;
            setLayout(null);
            setOpaque(false);
            add(minus);
            add(plus);
            minus.addActionListener(e -> change(-step));
            plus.addActionListener(e -> change(step));
            refresh();
        }

        private void change(int d) {
            value = Math.max(min, Math.min(max, value + d));
            clearError();
            refresh();
        }

        private void refresh() {
            minus.setEnabled(value > min);
            plus.setEnabled(value < max);
            repaint();
        }

        @Override
        public void doLayout() {
            minus.setBounds(0, 26, 30, 30);
            plus.setBounds(getWidth() - 30, 26, 30, 30);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            g.setFont(Theme.font(Font.BOLD, 12));
            g.setColor(INK_SUB);
            g.drawString(name + " (" + min + "~" + max + ")", 0, 12);
            String v = String.valueOf(value);
            g.setFont(Theme.titleFont(Font.BOLD, 22));
            int vw = g.getFontMetrics().stringWidth(v);
            g.setFont(Theme.font(Font.BOLD, 12));
            int uw = g.getFontMetrics().stringWidth(unit);
            int x = (getWidth() - vw - 4 - uw) / 2;
            g.setFont(Theme.titleFont(Font.BOLD, 22));
            g.setColor(INK);
            g.drawString(v, x, 49);
            g.setFont(Theme.font(Font.BOLD, 12));
            g.setColor(INK_SUB);
            g.drawString(unit, x + vw + 4, 49);
            g.setColor(INK_FAINT);
            g.setStroke(new BasicStroke(2f));
            g.drawLine(0, 62, getWidth(), 62);
            g.dispose();
        }
    }

    private static class RoundButton extends JButton {
        private final boolean plus;

        RoundButton(boolean plus) {
            this.plus = plus;
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            getAccessibleContext().setAccessibleName(plus ? "늘리기" : "줄이기");
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            ButtonModel m = getModel();
            int d = Math.min(getWidth(), getHeight()) - 2;
            if (isEnabled() && m.isRollover()) {
                g.setColor(new Color(0xD8C49A));
                g.fill(new Ellipse2D.Float(1, 1, d, d));
            }
            g.setColor(isEnabled() ? INK_SUB : LINE);
            g.setStroke(new BasicStroke(1.5f));
            g.draw(new Ellipse2D.Float(1, 1, d, d));
            g.setColor(isEnabled() ? INK : LINE);
            g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            int c = d / 2 + 1;
            g.drawLine(c - 6, c, c + 6, c);
            if (plus) g.drawLine(c, c - 6, c, c + 6);
            g.dispose();
        }
    }

    /** 게임 모드 카드. 고른 카드에는 모드 색으로 동그란 '선택' 도장을 찍는다 */
    private class ModeCard extends JButton {
        private final int index;

        ModeCard(int index) {
            this.index = index;
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            getAccessibleContext().setAccessibleName(MODE_NAMES[index] + " 모드");
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            boolean selected = mode == index;
            Color color = MODE_COLORS[index];
            int w = getWidth();
            int h = getHeight();

            g.setColor(selected ? new Color(0xF4ECDA) : getModel().isRollover() ? new Color(0xE8DCC2) : new Color(0xE2D5B8));
            g.fillRect(0, 0, w - 1, h - 1);
            g.setColor(selected ? color : LINE);
            g.setStroke(new BasicStroke(selected ? 2f : 1.2f));
            g.drawRect(1, 1, w - 3, h - 3);

            g.setFont(Theme.titleFont(Font.BOLD, 17));
            g.setColor(INK);
            FontMetrics f1 = g.getFontMetrics();
            g.drawString(MODE_NAMES[index], (w - f1.stringWidth(MODE_NAMES[index])) / 2, 32);
            g.setFont(Theme.font(Font.PLAIN, 11));
            g.setColor(INK_SUB);
            FontMetrics f2 = g.getFontMetrics();
            g.drawString(MODE_SHORT[index], (w - f2.stringWidth(MODE_SHORT[index])) / 2, 54);

            if (selected) {
                Graphics2D s = (Graphics2D) g.create();
                s.translate(w - 22, 18);
                s.rotate(Math.toRadians(-14));
                s.setColor(color);
                s.setStroke(new BasicStroke(2.2f));
                s.drawOval(-20, -20, 40, 40);
                s.setFont(Theme.titleFont(Font.BOLD, 11));
                FontMetrics sf = s.getFontMetrics();
                s.drawString("선택", -sf.stringWidth("선택") / 2f, 4);
                s.dispose();
            }
            g.dispose();
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            Theme.install();
            new CreateRoomDialog(null).setVisible(true);
        });
    }
}
