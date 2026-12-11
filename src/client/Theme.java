package client;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Rectangle;

import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.plaf.ColorUIResource;
import javax.swing.plaf.FontUIResource;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicGraphicsUtils;

/** 6주차 공통 디자인. 화면 표시만 담당하며 서버/게임 로직에는 관여하지 않는다. */
public final class Theme {
    private Theme() {}

    public static final int WINDOW_WIDTH = 1200;
    public static final int WINDOW_HEIGHT = 750;
    public static final int GAP = 12;
    public static final int PADDING = 20;
    public static final int RADIUS = 12;

    public static final Color NAVY = new Color(0x192338);
    public static final Color BACKGROUND = new Color(0xF3F5FA);
    public static final Color SURFACE = Color.WHITE;
    public static final Color PRIMARY = new Color(0x6952C5);
    public static final Color DANGER = new Color(0xC0394B);
    public static final Color SUCCESS = new Color(0x237A57);
    public static final Color INFO = new Color(0x2864AE);
    public static final Color BORDER = new Color(0xDCE2EC);
    public static final Color TEXT = NAVY;
    public static final Color MUTED = new Color(0x64748B);
    public static final Color DISABLED_BG = new Color(0xE4E8F0);
    public static final Color DISABLED_TEXT = new Color(0x64748B);
    public static final Color SELECTION = new Color(0xE5DFFF);
    public static final Color LIAR = DANGER;
    public static final Color CITIZEN = SUCCESS;
    public static final Color SPY = INFO;

    public static final Font TITLE_FONT = font(Font.BOLD, 28);
    public static final Font SECTION_FONT = font(Font.BOLD, 20);
    public static final Font BODY_FONT = font(Font.PLAIN, 14);
    public static final Font BUTTON_FONT = font(Font.BOLD, 14);
    public static final Font SMALL_FONT = font(Font.PLAIN, 12);
    public static final Font TIMER_FONT = font(Font.BOLD, 22);

    public enum ButtonType { PRIMARY, SECONDARY, DANGER, SUCCESS }

    public static Font font(int style, int size) {
        return new Font("SansSerif", style, size);
    }

    /** MainFrame에서 Swing 화면을 만들기 전에 EDT에서 한 번 호출한다. */
    public static void install() {
        String[] normal = {"Label", "TextField", "PasswordField", "TextArea",
            "Table", "List", "ComboBox", "Spinner", "TabbedPane", "CheckBox",
            "RadioButton", "TextPane", "FormattedTextField", "MenuItem"};
        for (String key : normal) putFont(key + ".font", BODY_FONT);
        putFont("Button.font", BUTTON_FONT);
        putFont("TableHeader.font", BUTTON_FONT);
        putFont("TitledBorder.font", BUTTON_FONT);
        putFont("OptionPane.messageFont", BODY_FONT);
        putFont("OptionPane.buttonFont", BUTTON_FONT);

        String[] backgrounds = {"Panel", "OptionPane", "Viewport", "ScrollPane"};
        for (String key : backgrounds) putColor(key + ".background", BACKGROUND);
        String[] surfaces = {"TextField", "PasswordField", "TextArea", "TextPane",
            "List", "Table", "ComboBox", "FormattedTextField", "Button"};
        for (String key : surfaces) putColor(key + ".background", SURFACE);
        for (String key : normal) putColor(key + ".foreground", TEXT);
        putColor("Button.foreground", TEXT);
        putColor("Button.disabledText", DISABLED_TEXT);
        putColor("TableHeader.background", NAVY);
        putColor("TableHeader.foreground", Color.WHITE);
        putColor("TitledBorder.titleColor", TEXT);
        putColor("Table.gridColor", BORDER);
        putColor("Separator.foreground", BORDER);
        String[] selections = {"List", "Table", "TextField", "PasswordField", "TextArea"};
        for (String key : selections) {
            putColor(key + ".selectionBackground", SELECTION);
            putColor(key + ".selectionForeground", TEXT);
        }
    }

    private static void putFont(String key, Font value) {
        UIManager.put(key, new FontUIResource(value));
    }

    private static void putColor(String key, Color value) {
        UIManager.put(key, new ColorUIResource(value));
    }

    public static Border padding(int size) {
        return BorderFactory.createEmptyBorder(size, size, size, size);
    }

    public static Border surfaceBorder(int pad) {
        return BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(BORDER, 1, true), padding(pad));
    }

    public static void stylePanel(JPanel panel) {
        panel.setOpaque(true);
        panel.setBackground(BACKGROUND);
    }

    public static void styleSurface(JPanel panel) {
        panel.setOpaque(true);
        panel.setBackground(SURFACE);
        panel.setBorder(surfaceBorder(GAP));
    }

    public static void styleTitle(JLabel label) {
        label.setFont(TITLE_FONT);
        label.setForeground(TEXT);
    }

    public static void styleSection(JLabel label) {
        label.setFont(SECTION_FONT);
        label.setForeground(TEXT);
    }

    public static void styleHint(JLabel label) {
        label.setFont(SMALL_FONT);
        label.setForeground(MUTED);
    }

    /** JPasswordField도 JTextField의 하위 클래스이므로 동일하게 사용 가능하다. */
    public static void styleInput(JTextField field) {
        field.setFont(BODY_FONT);
        field.setBackground(SURFACE);
        field.setForeground(TEXT);
        field.setCaretColor(TEXT);
        field.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(BORDER, 1, true),
            BorderFactory.createEmptyBorder(8, 10, 8, 10)));
    }

    public static void styleTextArea(JTextArea area) {
        area.setFont(BODY_FONT);
        area.setBackground(SURFACE);
        area.setForeground(TEXT);
        area.setCaretColor(TEXT);
        area.setBorder(padding(10));
    }

    public static void styleScroll(JScrollPane scroll) {
        scroll.setBorder(BorderFactory.createLineBorder(BORDER, 1, true));
        scroll.getViewport().setBackground(SURFACE);
    }

    public static JButton button(String text, ButtonType type) {
        JButton button = new JButton(text);
        styleButton(button, type);
        return button;
    }

    /** 기존 JButton을 그대로 꾸민다. 클릭 리스너, 활성 상태, 크기 지정은 유지한다. */
    public static void styleButton(JButton button, ButtonType type) {
        Color base = switch (type) {
            case PRIMARY -> PRIMARY;
            case SECONDARY -> SURFACE;
            case DANGER -> DANGER;
            case SUCCESS -> SUCCESS;
        };
        Color foreground = type == ButtonType.SECONDARY ? TEXT : Color.WHITE;
        button.setUI(new RoundedButtonUI(base, type == ButtonType.SECONDARY));
        button.setFont(BUTTON_FONT);
        button.setForeground(foreground);
        button.setBackground(base);
        button.setOpaque(false);
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setRolloverEnabled(true);
        button.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));
        button.setMargin(new Insets(0, 0, 0, 0));
    }

    private static final class RoundedButtonUI extends BasicButtonUI {
        private final Color base;
        private final boolean secondary;

        RoundedButtonUI(Color base, boolean secondary) {
            this.base = base;
            this.secondary = secondary;
        }

        @Override
        public void paint(Graphics graphics, JComponent component) {
            AbstractButton button = (AbstractButton) component;
            ButtonModel model = button.getModel();
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
                Color fill = !button.isEnabled() ? DISABLED_BG
                    : model.isPressed() && model.isArmed() ? (secondary ? SELECTION : base.darker())
                    : model.isRollover() ? (secondary ? BACKGROUND : base.darker()) : base;
                int w = button.getWidth();
                int h = button.getHeight();
                if (w > 1 && h > 1) {
                    g.setColor(fill);
                    g.fillRoundRect(0, 0, w - 1, h - 1, RADIUS, RADIUS);
                    if (secondary || !button.isEnabled()) {
                        g.setColor(BORDER);
                        g.drawRoundRect(0, 0, w - 1, h - 1, RADIUS, RADIUS);
                    }
                    if (button.isEnabled() && button.hasFocus() && button.isFocusPainted()
                            && w > 7 && h > 7) {
                        g.setColor(secondary ? PRIMARY : Color.WHITE);
                        g.drawRoundRect(3, 3, w - 7, h - 7, RADIUS - 3, RADIUS - 3);
                    }
                }
            } finally {
                g.dispose();
            }
            super.paint(graphics, component);
        }

        @Override
        protected void paintText(Graphics g, AbstractButton button, Rectangle textRect, String text) {
            if (button.isEnabled()) {
                super.paintText(g, button, textRect, text);
            } else {
                g.setColor(DISABLED_TEXT);
                BasicGraphicsUtils.drawStringUnderlineCharAt(g, text,
                    button.getDisplayedMnemonicIndex(), textRect.x,
                    textRect.y + g.getFontMetrics().getAscent());
            }
        }
    }

    /** 서버 없이 디자인을 확인하는 독립 실행용 미리보기. */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            install();
            JFrame frame = new JFrame("Who's Liar - Theme 미리보기");
            JPanel root = new JPanel(new java.awt.BorderLayout(GAP, GAP));
            stylePanel(root);
            root.setBorder(padding(PADDING));

            JPanel header = new JPanel(new java.awt.BorderLayout(0, 6));
            header.setBackground(NAVY);
            header.setBorder(padding(PADDING));
            JLabel title = new JLabel("WHO'S LIAR?");
            title.setFont(TITLE_FONT);
            title.setForeground(Color.WHITE);
            header.add(title, java.awt.BorderLayout.NORTH);
            JLabel subtitle = new JLabel("누군가는 거짓말을 하고 있다.");
            subtitle.setForeground(new Color(0xD0C3FF));
            header.add(subtitle, java.awt.BorderLayout.SOUTH);
            root.add(header, java.awt.BorderLayout.NORTH);

            JPanel content = new JPanel();
            content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
            styleSurface(content);
            JLabel section = new JLabel("공통 UI 스타일");
            styleSection(section);
            section.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);
            content.add(section);
            JPanel buttons = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, GAP, GAP));
            buttons.setOpaque(false);
            buttons.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);
            buttons.add(button("게임 시작", ButtonType.PRIMARY));
            buttons.add(button("돌아가기", ButtonType.SECONDARY));
            buttons.add(button("방 나가기", ButtonType.DANGER));
            buttons.add(button("수락", ButtonType.SUCCESS));
            JButton disabled = button("전송 불가", ButtonType.PRIMARY);
            disabled.setEnabled(false);
            buttons.add(disabled);
            content.add(buttons);
            JTextField input = new JTextField("닉네임 입력 예시");
            styleInput(input);
            input.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE, 42));
            input.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);
            content.add(input);
            content.add(Box.createVerticalStrut(GAP));
            JLabel hint = new JLabel("버튼 위에 마우스를 올리거나 Tab 키로 이동해 보세요.");
            styleHint(hint);
            hint.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);
            content.add(hint);
            content.add(Box.createVerticalGlue());
            root.add(content, java.awt.BorderLayout.CENTER);
            frame.setContentPane(root);
            frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            frame.setResizable(false);
            frame.setSize(WINDOW_WIDTH, WINDOW_HEIGHT);
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
}
