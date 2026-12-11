package client;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Rectangle;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.plaf.ColorUIResource;
import javax.swing.plaf.FontUIResource;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicGraphicsUtils;

/**
 * 6주차 공통 디자인. 화면 표시만 담당하며 서버/게임 로직에는 관여하지 않는다.
 * (6주차) 팀 투표로 정한 '느와르 탐정' 팔레트와 마루 부리(제목)·Pretendard(본문) 폰트를 적용했다.
 */
public final class Theme {
    private Theme() {}

    public static final int WINDOW_WIDTH = 1200;
    public static final int WINDOW_HEIGHT = 750;
    public static final int GAP = 12;
    public static final int PADDING = 20;
    public static final int RADIUS = 12;

    // 느와르 탐정 팔레트(라이어게임_UI_팔레트_후보비교.pdf 후보 1). 상수 이름은 그대로 두어 화면 코드는 고칠 필요가 없다.
    public static final Color BACKGROUND = new Color(0x1E1A16);    // 어두운 호두나무
    public static final Color SURFACE = new Color(0x2E2722);       // 낡은 가죽 (패널·카드·입력칸)
    public static final Color TEXT = new Color(0xF1E6D0);          // 누런 서류
    public static final Color MUTED = new Color(0xA8977F);         // 빛바랜 잉크
    public static final Color PRIMARY = new Color(0xC9A45C);       // 황동
    public static final Color DANGER = new Color(0x9E3B2E);        // 녹슨 인장
    public static final Color SUCCESS = new Color(0x6F8F5B);       // 올리브 이끼
    // 아래는 팔레트에 없는 자리라 위 색에 맞춰 새로 골랐다.
    public static final Color NAVY = new Color(0x15120F);          // 상단 바·표 머리 (이름은 예전 코드 호환용)
    public static final Color INFO = new Color(0x4E6B80);          // 스파이용 청회색 (밝은 글자와 대비 4.5:1)
    public static final Color BORDER = new Color(0x4A3F35);        // MUTED를 그대로 테두리로 쓰면 화면이 너무 번잡해서 어둡게 낮췄다
    public static final Color DISABLED_BG = new Color(0x3A322B);
    public static final Color DISABLED_TEXT = new Color(0x8A7C69);
    public static final Color SELECTION = new Color(0x5A4A30);     // 황동을 어둡게 눌러 선택된 글자가 묻히지 않게 했다
    public static final Color LIAR = DANGER;
    public static final Color CITIZEN = SUCCESS;
    public static final Color SPY = INFO;

    // 제목은 마루 부리, 본문·버튼은 Pretendard. 이 클래스가 처음 쓰일 때 한 번만 찾아 둔다.
    private static final String[] TITLE_BOLD = {"MaruBuri Bold", "MaruBuriOTF Bold", "마루 부리 Bold"};
    private static final String[] TITLE_PLAIN = {"MaruBuri Regular", "MaruBuri", "MaruBuriOTF", "마루 부리"};
    private static final String[] BODY_BOLD = {"Pretendard Bold"};
    private static final String[] BODY_PLAIN = {"Pretendard"};
    private static final String[] BUNDLED_FONTS = {"MaruBuri-Regular.ttf", "MaruBuri-Bold.ttf",
        "Pretendard-Regular.ttf", "Pretendard-Bold.ttf"};
    private static final Set<String> FAMILIES = loadFontFamilies();

    public static final Font TITLE_FONT = titleFont(Font.BOLD, 28);
    public static final Font SECTION_FONT = titleFont(Font.BOLD, 20);
    public static final Font BODY_FONT = font(Font.PLAIN, 14);
    public static final Font BUTTON_FONT = font(Font.BOLD, 14);
    public static final Font SMALL_FONT = font(Font.PLAIN, 12);
    public static final Font TIMER_FONT = font(Font.BOLD, 22);

    public enum ButtonType { PRIMARY, SECONDARY, DANGER, SUCCESS }

    /** 본문·버튼용(Pretendard). */
    public static Font font(int style, int size) {
        return pickFont(BODY_BOLD, BODY_PLAIN, "SansSerif", style, size);
    }

    /** 제목·소제목용(마루 부리). */
    public static Font titleFont(int style, int size) {
        return pickFont(TITLE_BOLD, TITLE_PLAIN, "Serif", style, size);
    }

    // 마루 부리는 굵기마다 패밀리 이름이 따로라서 Bold 이름을 먼저 찾는다.
    // 그냥 Font.BOLD를 주면 Regular를 억지로 두껍게 그려 글자가 뭉개진다.
    private static Font pickFont(String[] boldNames, String[] plainNames, String fallback,
            int style, int size) {
        if ((style & Font.BOLD) != 0) {
            for (String name : boldNames) {
                if (FAMILIES.contains(name)) return new Font(name, style & ~Font.BOLD, size);
            }
        }
        for (String name : plainNames) {
            if (FAMILIES.contains(name)) return new Font(name, style, size);
        }
        // 논리 폰트(Serif/SansSerif)는 OS가 한글 폰트(바탕·맑은 고딕 등)로 이어 주므로 한글이 깨지지 않는다.
        return new Font(fallback, style, size);
    }

    // PC에 설치된 폰트를 먼저 쓰고, 없을 때만 fonts 폴더의 파일을 등록한다.
    // 팀원 PC마다 폰트 설치 여부가 달라서 설치 없이도 같은 화면이 나오게 하려는 것이다.
    private static Set<String> loadFontFamilies() {
        GraphicsEnvironment env = GraphicsEnvironment.getLocalGraphicsEnvironment();
        Set<String> families = currentFamilies(env);
        boolean hasTitle = Arrays.stream(TITLE_PLAIN).anyMatch(families::contains);
        boolean hasBody = Arrays.stream(BODY_PLAIN).anyMatch(families::contains);
        for (String file : BUNDLED_FONTS) {
            boolean isTitle = file.startsWith("MaruBuri");
            if (isTitle ? hasTitle : hasBody) continue;
            registerBundledFont(env, file);
        }
        return currentFamilies(env);
    }

    // 한국어 윈도우에서는 패밀리 이름이 '마루 부리'처럼 한글로 나올 수 있어 영어 이름도 같이 모은다.
    private static Set<String> currentFamilies(GraphicsEnvironment env) {
        Set<String> families = new HashSet<>(Arrays.asList(env.getAvailableFontFamilyNames()));
        families.addAll(Arrays.asList(env.getAvailableFontFamilyNames(Locale.ENGLISH)));
        return families;
    }

    // jar 안(/fonts/)에서 먼저 찾고, 없으면 실행 위치의 fonts 폴더에서 찾는다(javac -d out으로는 폰트가 복사되지 않음).
    private static void registerBundledFont(GraphicsEnvironment env, String file) {
        try (InputStream in = openFontFile(file)) {
            if (in != null) env.registerFont(Font.createFont(Font.TRUETYPE_FONT, in));
        } catch (IOException | FontFormatException e) {
            // 폰트 하나 못 읽었다고 게임을 멈출 이유는 없어서 기본 폰트로 넘어간다.
            System.err.println("[Theme] 폰트를 불러오지 못했다: " + file + " (" + e.getMessage() + ")");
        }
    }

    private static InputStream openFontFile(String file) throws IOException {
        InputStream in = Theme.class.getResourceAsStream("/fonts/" + file);
        if (in != null) return in;
        Path path = Paths.get("fonts", file);
        return Files.exists(path) ? Files.newInputStream(path) : null;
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

        String[] backgrounds = {"Panel", "OptionPane", "Viewport", "ScrollPane",
            "CheckBox", "RadioButton", "TabbedPane"};
        for (String key : backgrounds) putColor(key + ".background", BACKGROUND);
        String[] surfaces = {"TextField", "PasswordField", "TextArea", "TextPane",
            "List", "Table", "ComboBox", "FormattedTextField", "Button"};
        for (String key : surfaces) putColor(key + ".background", SURFACE);
        for (String key : normal) putColor(key + ".foreground", TEXT);
        putColor("Button.foreground", TEXT);
        putColor("Button.disabledText", DISABLED_TEXT);
        putColor("TableHeader.background", NAVY);
        putColor("TableHeader.foreground", TEXT);
        putColor("OptionPane.messageForeground", TEXT);
        putColor("ToolTip.background", SURFACE);
        putColor("ToolTip.foreground", TEXT);
        putColor("TitledBorder.titleColor", TEXT);
        putColor("Table.gridColor", BORDER);
        putColor("Separator.foreground", BORDER);
        String[] selections = {"List", "Table", "TextField", "PasswordField", "TextArea"};
        for (String key : selections) {
            putColor(key + ".selectionBackground", SELECTION);
            putColor(key + ".selectionForeground", TEXT);
        }
        // 기본 커서가 검은색이라 어두운 입력칸에서 안 보인다.
        String[] carets = {"TextField", "PasswordField", "TextArea", "TextPane", "FormattedTextField"};
        for (String key : carets) putColor(key + ".caretForeground", TEXT);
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
        // 황동·올리브는 밝은 편이라 밝은 글자를 얹으면 대비가 3:1도 안 나와서 어두운 글자를 쓴다.
        Color foreground = switch (type) {
            case PRIMARY, SUCCESS -> BACKGROUND;
            case SECONDARY, DANGER -> TEXT;
        };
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
                    : model.isRollover() ? (secondary ? SURFACE.brighter() : base.darker()) : base;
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
                        g.setColor(secondary ? PRIMARY : button.getForeground());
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
            title.setForeground(PRIMARY);
            header.add(title, java.awt.BorderLayout.NORTH);
            JLabel subtitle = new JLabel("누군가는 거짓말을 하고 있다.");
            subtitle.setFont(titleFont(Font.PLAIN, 16));
            subtitle.setForeground(MUTED);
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
