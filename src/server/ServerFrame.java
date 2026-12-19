package server;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.ButtonModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import javax.swing.text.TabSet;
import javax.swing.text.TabStop;

import common.Protocol;

/*
 * 서버 GUI
 *
 *  - 시작 버튼: 새 Server를 만들고 별도 스레드에서 start() 실행 (accept()가 화면을 멈추지 않게)
 *  - 종료 버튼: server.stop() → 서버 소켓을 닫고 모든 접속을 끊음
 *  - 로그 창: Server.log()로 찍히는 내용
 *  - 접속자 목록: 로그인한 닉네임
 *
 * Server는 다른 스레드(접속 스레드들)에서 화면 갱신을 요청하므로,
 * 화면을 바꾸는 코드는 전부 SwingUtilities.invokeLater로 이벤트 스레드(EDT)에서 실행한다.
 *
 * (12/17) 게임 화면과 같은 어두운 책상 + 종이 느낌으로 꾸몄다. 서버가 client 패키지에 기대지 않게
 * 색과 폰트는 여기서 따로 정한다 (값은 client.Theme, PaperDesk와 같다).
 *
 * 실행: java -cp out server.ServerFrame
 */
public class ServerFrame extends JFrame implements ServerListener {

    private static final long serialVersionUID = 1L;

    private static final Color TEXT = new Color(0xF1E6D0);
    private static final Color MUTED = new Color(0xA8977F);
    private static final Color BRASS = new Color(0xC9A45C);
    private static final Color PAPER = new Color(0xEADFC6);
    private static final Color PAPER_EDGE = new Color(0xB9A47E);
    private static final Color INK = new Color(0x2A231D);
    private static final Color INK_BRASS = new Color(0x7A5A22);
    private static final Color INK_FAINT = new Color(0x9A8A70);
    private static final Color LINE = new Color(0xBFAE8C);
    private static final Color RED = new Color(0x9E3B2E);

    private final JTextPane logArea = new JTextPane();
    private final DefaultListModel<String> userModel = new DefaultListModel<>();
    private final JLabel userTitle = new JLabel("접속자 0명");
    private final StatusLamp status = new StatusLamp();
    private final JButton startButton = new DeskButton("서버 시작", true);
    private final JButton stopButton = new DeskButton("서버 종료", false);

    private Server server; // 시작할 때마다 새로 만든다 (계정 파일도 다시 읽음)

    public ServerFrame() {
        setTitle("Who's Liar 서버");
        setSize(880, 580);
        setMinimumSize(new Dimension(700, 460));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        JPanel desk = new Desk();
        desk.setLayout(new BorderLayout(0, 14));
        desk.setBorder(BorderFactory.createEmptyBorder(18, 26, 24, 26));
        setContentPane(desk);

        // ----- 위: 제목, 상태, 버튼 -----
        JLabel title = new JLabel("WHO'S LIAR");
        title.setFont(font(true, Font.BOLD, 24));
        title.setForeground(BRASS);
        JLabel sub = new JLabel("서버 · 포트 " + Protocol.PORT);
        sub.setFont(font(false, Font.PLAIN, 13));
        sub.setForeground(MUTED);
        JPanel titles = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 6));
        titles.setOpaque(false);
        titles.add(title);
        titles.add(sub);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        controls.setOpaque(false);
        controls.add(status);
        controls.add(Box.createHorizontalStrut(6));
        controls.add(startButton);
        controls.add(stopButton);

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(titles, BorderLayout.WEST);
        top.add(controls, BorderLayout.EAST);

        // ----- 가운데 왼쪽: 로그 종이 -----
        logArea.setEditable(false);
        logArea.setOpaque(false);
        logArea.setCaretColor(PAPER);   // 마지막 줄로 내리려고 커서를 옮기는데, 깜빡이는 커서는 안 보이게
        logArea.setFont(font(false, Font.PLAIN, 13));
        // 시간 글자 폭이 숫자마다 달라 내용이 들쭉날쭉해서, 탭 자리를 정해 내용 시작을 맞춘다
        SimpleAttributeSet tabs = new SimpleAttributeSet();
        StyleConstants.setTabSet(tabs, new TabSet(new TabStop[] {new TabStop(76)}));
        logArea.setParagraphAttributes(tabs, false);
        Sheet logSheet = new Sheet("서버 로그");
        logSheet.add(paperScroll(logArea), BorderLayout.CENTER);

        // ----- 가운데 오른쪽: 접속자 종이 -----
        JList<String> userList = new JList<>(userModel);
        userList.setOpaque(false);
        userList.setFocusable(false);
        userList.setCellRenderer(new UserCell());
        userTitle.setFont(font(true, Font.BOLD, 16));
        userTitle.setForeground(INK);
        userTitle.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
        Sheet userSheet = new Sheet(null);
        userSheet.add(userTitle, BorderLayout.NORTH);
        userSheet.add(paperScroll(userList), BorderLayout.CENTER);
        userSheet.setPreferredSize(new Dimension(210, 0));

        JPanel body = new JPanel(new BorderLayout(16, 0));
        body.setOpaque(false);
        body.add(logSheet, BorderLayout.CENTER);
        body.add(userSheet, BorderLayout.EAST);

        desk.add(top, BorderLayout.NORTH);
        desk.add(body, BorderLayout.CENTER);

        // ----- 버튼 동작 -----
        startButton.addActionListener(e -> startServer());
        stopButton.addActionListener(e -> stopServer());

        // 창을 닫을 때 서버도 정상 종료 (접속자들에게 연결 종료가 전달되게)
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                stopServer();
            }
        });

        Server.setListener(this);
        onRunningChanged(false);
    }

    private void startServer() {
        startButton.setEnabled(false); // 시작 중 두 번 누르기 방지
        server = new Server();
        // accept()는 접속이 올 때까지 멈추므로 화면 스레드가 아닌 별도 스레드에서 실행
        Thread t = new Thread(server::start, "server-accept");
        t.setDaemon(true);
        t.start();
    }

    private void stopServer() {
        if (server != null) {
            server.stop();
        }
    }

    // ===================== ServerListener (다른 스레드에서 호출됨) =====================

    @Override
    public void onLog(String line) {
        SwingUtilities.invokeLater(() -> {
            appendLog(line);
            logArea.setCaretPosition(logArea.getDocument().getLength()); // 항상 마지막 줄 보이게
        });
    }

    @Override
    public void onOnlineChanged(List<String> nicknames) {
        SwingUtilities.invokeLater(() -> {
            userModel.clear();
            for (String n : nicknames) {
                userModel.addElement(n);
            }
            userTitle.setText("접속자 " + nicknames.size() + "명");
        });
    }

    @Override
    public void onRunningChanged(boolean running) {
        SwingUtilities.invokeLater(() -> {
            status.setRunning(running);
            startButton.setEnabled(!running);
            stopButton.setEnabled(running);
            if (!running) {
                userModel.clear();
                userTitle.setText("접속자 0명");
            }
        });
    }

    // ===================== 로그 꾸미기 =====================

    // 시간은 흐리게, [계정] 같은 머리말은 황동색, 실패·오류 줄은 빨갛게 해서 긴 로그에서도 문제가 눈에 띄게 한다
    private void appendLog(String line) {
        String time = "";
        String rest = line;
        if (rest.startsWith("[") && rest.indexOf(']') > 0) {
            time = rest.substring(0, rest.indexOf(']') + 1);
            rest = rest.substring(time.length()).trim();
        }
        String tag = "";
        if (rest.startsWith("[") && rest.indexOf(']') > 0) {
            tag = rest.substring(0, rest.indexOf(']') + 1) + " ";
            rest = rest.substring(tag.length() - 1).trim();
        }
        boolean bad = rest.contains("실패") || rest.contains("오류") || rest.contains("예외");
        StyledDocument doc = logArea.getStyledDocument();
        try {
            if (doc.getLength() > 0) doc.insertString(doc.getLength(), "\n", style(INK, false));
            doc.insertString(doc.getLength(), time + "\t", style(INK_FAINT, false));
            if (!tag.isEmpty()) doc.insertString(doc.getLength(), tag, style(INK_BRASS, true));
            doc.insertString(doc.getLength(), rest, style(bad ? RED : INK, bad));
        } catch (BadLocationException ignored) {
            // 끝에 붙이기만 하므로 일어나지 않는다
        }
    }

    private SimpleAttributeSet style(Color color, boolean bold) {
        SimpleAttributeSet s = new SimpleAttributeSet();
        Font f = logArea.getFont();
        StyleConstants.setFontFamily(s, f.getFamily());
        StyleConstants.setFontSize(s, f.getSize());
        StyleConstants.setForeground(s, color);
        StyleConstants.setBold(s, bold);
        return s;
    }

    // 종이 위에 기본 스크롤바가 뜨면 너무 튀어서 가는 황동 막대로 바꾼다 (로비·마이페이지와 같은 모양)
    private static JScrollPane paperScroll(JComponent view) {
        JScrollPane scroll = new JScrollPane(view, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        JScrollBar bar = scroll.getVerticalScrollBar();
        bar.setOpaque(false);
        bar.setPreferredSize(new Dimension(6, 0));
        bar.setUnitIncrement(14);
        bar.setUI(new BasicScrollBarUI() {
            @Override
            protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
            }

            @Override
            protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
                g.setColor(new Color(0x7A, 0x5A, 0x22, 150));
                g.fillRect(r.x + 1, r.y, r.width - 2, r.height);
            }

            @Override
            protected JButton createDecreaseButton(int orientation) {
                return zeroButton();
            }

            @Override
            protected JButton createIncreaseButton(int orientation) {
                return zeroButton();
            }
        });
        return scroll;
    }

    private static JButton zeroButton() {
        JButton b = new JButton();
        b.setPreferredSize(new Dimension(0, 0));
        return b;
    }

    private static Graphics2D smooth(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return g;
    }

    // ===================== 화면 조각 =====================

    /** 스탠드 불빛이 가운데를 비추는 어두운 책상. */
    private static final class Desk extends JPanel {
        private static final long serialVersionUID = 1L;

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            int w = getWidth(), h = getHeight();
            g.setPaint(new RadialGradientPaint(new Point2D.Float(w * 0.42f, h * 0.45f), Math.max(w, h) * 0.65f,
                    new float[] {0f, 0.45f, 1f},
                    new Color[] {new Color(0x3B312A), new Color(0x2A231E), new Color(0x17130F)}));
            g.fillRect(0, 0, w, h);
            g.dispose();
        }
    }

    /** 그림자가 깔린 종이 한 장. 제목이 있으면 위에 제목과 밑줄을 그린다. */
    private static final class Sheet extends JPanel {
        private static final long serialVersionUID = 1L;
        private final String title;

        Sheet(String title) {
            super(new BorderLayout());
            this.title = title;
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(title == null ? 18 : 54, 22, 20, 16));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            int w = getWidth() - 6, h = getHeight() - 6;
            g.setColor(new Color(0, 0, 0, 90));
            g.fillRect(4, 6, w, h);
            g.setColor(PAPER);
            g.fillRect(0, 0, w, h);
            // 가장자리가 살짝 바랜 종이
            g.setColor(new Color(PAPER_EDGE.getRed(), PAPER_EDGE.getGreen(), PAPER_EDGE.getBlue(), 70));
            g.setStroke(new BasicStroke(6f));
            g.drawRect(3, 3, w - 7, h - 7);
            if (title != null) {
                g.setFont(font(true, Font.BOLD, 16));
                g.setColor(INK);
                g.drawString(title, 22, 33);
                g.setColor(LINE);
                g.setStroke(new BasicStroke(1f));
                g.drawLine(22, 43, w - 22, 43);
            }
            g.dispose();
        }
    }

    /** 접속자 한 줄: 이름 첫 글자 동그라미 + 닉네임. */
    private static final class UserCell extends DefaultListCellRenderer {
        private static final long serialVersionUID = 1L;
        private String name = "";

        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                boolean selected, boolean focus) {
            name = String.valueOf(value);
            setPreferredSize(new Dimension(160, 38));
            setOpaque(false);
            return this;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            g.setColor(new Color(0x5A4A3A));
            g.fill(new Ellipse2D.Float(2, 6, 26, 26));
            g.setFont(font(false, Font.BOLD, 13));
            g.setColor(TEXT);
            String first = name.isEmpty() ? "" : name.substring(0, 1);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(first, 15 - fm.stringWidth(first) / 2f, 24);
            g.setFont(font(false, Font.PLAIN, 14));
            g.setColor(INK);
            g.drawString(name, 38, 24);
            g.setColor(new Color(LINE.getRed(), LINE.getGreen(), LINE.getBlue(), 120));
            g.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
            g.dispose();
        }
    }

    /** 작은 램프 + 상태 글자. 실행 중이면 초록 불이 은은하게 번진다. */
    private static final class StatusLamp extends JComponent {
        private static final long serialVersionUID = 1L;
        private boolean running;

        StatusLamp() {
            setPreferredSize(new Dimension(92, 38));
        }

        void setRunning(boolean running) {
            this.running = running;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            float cy = getHeight() / 2f;
            if (running) {
                g.setPaint(new RadialGradientPaint(new Point2D.Float(12, cy), 12,
                        new float[] {0f, 1f}, new Color[] {new Color(111, 143, 91, 150), new Color(111, 143, 91, 0)}));
                g.fill(new Ellipse2D.Float(0, cy - 12, 24, 24));
            }
            g.setColor(running ? new Color(0x8FBF73) : new Color(0x5A4E44));
            g.fill(new Ellipse2D.Float(7, cy - 5, 10, 10));
            g.setFont(font(false, Font.BOLD, 14));
            g.setColor(running ? TEXT : MUTED);
            g.drawString(running ? "실행 중" : "정지됨", 26, cy + 5);
            g.dispose();
        }
    }

    /** 황동색 채운 버튼 / 가는 테두리 버튼. 누를 수 없을 땐 책상 색에 묻히게 한다. */
    private static final class DeskButton extends JButton {
        private static final long serialVersionUID = 1L;
        private final boolean filled;

        DeskButton(String text, boolean filled) {
            super(text);
            this.filled = filled;
            setFont(font(false, Font.BOLD, 14));
            setPreferredSize(new Dimension(108, 38));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            ButtonModel m = getModel();
            int w = getWidth(), h = getHeight();
            Color off = new Color(0x6B5E50);
            if (filled) {
                g.setColor(!isEnabled() ? new Color(0x2E2722)
                        : m.isPressed() ? new Color(0x8E7340)
                        : m.isRollover() ? new Color(0xD6B36E) : BRASS);
                g.fillRect(0, 0, w, h);
                g.setColor(isEnabled() ? INK : off);
            } else {
                if (isEnabled() && m.isRollover()) {
                    g.setColor(new Color(241, 230, 208, 24));
                    g.fillRect(0, 0, w, h);
                }
                g.setColor(isEnabled() ? new Color(0x8A7458) : new Color(0x4A3F35));
                g.setStroke(new BasicStroke(1.4f));
                g.drawRect(1, 1, w - 2, h - 2);
                g.setColor(isEnabled() ? TEXT : off);
            }
            g.setFont(getFont());
            FontMetrics fm = g.getFontMetrics();
            g.drawString(getText(), (w - fm.stringWidth(getText())) / 2f, (h + fm.getAscent() - fm.getDescent()) / 2f);
            g.dispose();
        }
    }

    // ===================== 폰트 =====================

    private static final String[] TITLE = {"MaruBuri", "MaruBuriOTF", "마루 부리"};
    private static final String[] BODY = {"Pretendard"};
    private static List<String> families;

    // 게임 화면처럼 마루 부리·Pretendard를 쓰고, PC에 없으면 프로젝트의 fonts 폴더에서 읽는다.
    // 굵은 글꼴은 "Pretendard Bold"처럼 따로 된 이름으로 잡히는 PC가 있어서 그 이름을 먼저 찾는다 (client.Theme와 같은 방식)
    private static Font font(boolean title, int style, int size) {
        for (String name : title ? TITLE : BODY) {
            if ((style & Font.BOLD) != 0 && families().contains(name + " Bold")) {
                return new Font(name + " Bold", style & ~Font.BOLD, size);
            }
            if (families().contains(name)) return new Font(name, style, size);
        }
        return new Font(title ? Font.SERIF : Font.SANS_SERIF, style, size);
    }

    private static synchronized List<String> families() {
        if (families != null) return families;
        GraphicsEnvironment env = GraphicsEnvironment.getLocalGraphicsEnvironment();
        for (String file : new String[] {"MaruBuri-Bold.ttf", "Pretendard-Regular.ttf", "Pretendard-Bold.ttf"}) {
            try (InputStream in = openFont(file)) {
                if (in != null) env.registerFont(Font.createFont(Font.TRUETYPE_FONT, in));
            } catch (IOException | FontFormatException e) {
                // 폰트를 못 읽어도 서버는 돌아가야 하므로 기본 폰트로 넘어간다
                System.err.println("[서버 화면] 폰트를 불러오지 못했다: " + file);
            }
        }
        families = Arrays.asList(env.getAvailableFontFamilyNames());
        return families;
    }

    private static InputStream openFont(String file) throws IOException {
        InputStream in = ServerFrame.class.getResourceAsStream("/fonts/" + file);
        if (in != null) return in;
        Path path = Paths.get("fonts", file);
        return Files.exists(path) ? Files.newInputStream(path) : null;
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ServerFrame().setVisible(true));
    }
}
