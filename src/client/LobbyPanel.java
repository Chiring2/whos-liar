package client;

import static client.PaperDesk.*;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.ButtonModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/*
 * 로비 (6주차 리디자인, 최예린)
 * 마이페이지와 같은 책상·종이 틀에 방 목록을 한 줄씩 적고, 오른쪽 위에 요원 신분증, 그 아래 방 만들기 서류철을 둔다.
 * 방은 두 번 누르면 들어가고, 위 검색칸에 방 제목 일부를 적으면 목록이 바로 줄어든다.
 * MainFrame이 부르는 메서드(updateRoomList, setMyInfo, clearRooms)는 예전과 같다.
 */
public class LobbyPanel extends JPanel {

    private static final int PAD = 34;      // 종이 안쪽 여백
    private static final int ROW_H = 60;

    /** 서버 방 목록 한 칸 (번호,제목,인원,상태,비공개) */
    private static final class Room {
        final String id;
        final String title;
        final int players;
        final int max;
        final boolean playing;
        final boolean locked;

        Room(String id, String title, int players, int max, boolean playing, boolean locked) {
            this.id = id;
            this.title = title;
            this.players = players;
            this.max = max;
            this.playing = playing;
            this.locked = locked;
        }
    }

    private final MainFrame mainFrame;
    private final List<Room> rooms = new ArrayList<>();
    private final List<Room> shown = new ArrayList<>();   // 검색어에 맞는 방만

    private final Sheet sheet = new Sheet();
    private final IdCard idCard = new IdCard();
    private final RoomList roomList = new RoomList();
    private final JScrollPane roomScroll;
    private final JTextField search = new JTextField();
    private final JButton refresh = linkButton("새로고침");
    private final JButton create = new FolderButton();
    private final JButton logout = linkButton("로그아웃");

    public LobbyPanel(MainFrame mainFrame) {
        this.mainFrame = mainFrame;
        setLayout(null);
        setBackground(Theme.BACKGROUND);

        sheet.setLayout(null);
        sheet.setOpaque(false);
        add(sheet);
        add(idCard);
        add(create);
        add(logout);

        idCard.setOnClick(() -> mainFrame.showMyPage());
        create.addActionListener(e -> new CreateRoomDialog(mainFrame).setVisible(true));
        logout.setForeground(Theme.MUTED);
        logout.addActionListener(e -> mainFrame.logout());
        refresh.addActionListener(e -> mainFrame.requestRoomList());

        search.setOpaque(false);
        search.setBorder(BorderFactory.createEmptyBorder(0, 24, 0, 2));   // 왼쪽은 돋보기 그림 자리
        search.setFont(Theme.font(Font.PLAIN, 14));
        search.setForeground(INK);
        search.setCaretColor(INK_BRASS);
        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                filter();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                filter();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        });
        search.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                sheet.repaint();
            }

            @Override
            public void focusLost(FocusEvent e) {
                sheet.repaint();
            }
        });
        sheet.add(search);
        sheet.add(refresh);

        roomScroll = paperScroll(roomList);
        sheet.add(roomScroll);
    }

    @Override
    public void doLayout() {
        int w = getWidth();
        int h = getHeight();
        int sideX = w - MARGIN - SIDE_W;
        int paperW = sideX - 28 - MARGIN;
        int paperH = h - TOP - 30;
        sheet.setBounds(MARGIN, TOP - TAB_H, paperW + 16, paperH + TAB_H + 16);   // +16은 그림자 자리
        sheet.layoutInside(paperW, paperH);
        idCard.setBounds(sideX - 4, TOP - 14, SIDE_W + 12, ID_H + 30);
        create.setBounds(sideX + 22, TOP + ID_H + 74, 272, 200);
        logout.setBounds(w - MARGIN - 80, 30, 80, 24);
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = smooth(g0);
        drawDesk(g, getWidth(), getHeight());
        g.setFont(Theme.font(Font.BOLD, 11));
        g.setColor(Theme.MUTED);
        String hint = "신분증을 누르면 마이페이지로 가요";
        int sideX = getWidth() - MARGIN - SIDE_W;
        g.drawString(hint, sideX + (SIDE_W - g.getFontMetrics().stringWidth(hint)) / 2, TOP + ID_H + 40);
        drawPen(g, sideX + 120, getHeight() - 62);
        g.dispose();
    }

    // ---------------- MainFrame이 부르는 메서드 ----------------

    // 서버에서 전달된 방 목록 갱신 ("번호,제목,현재/최대,WAIT|PLAY,Y|N"를 ;로 이은 것)
    public void updateRoomList(String data) {
        rooms.clear();
        if (data != null && !data.isEmpty()) {
            for (String room : data.split(";")) {
                String[] f = room.split(",", 5);
                if (f.length != 5) continue;
                int players = 0;
                int max = 6;
                String[] count = f[2].split("/");
                try {
                    players = Integer.parseInt(count[0].trim());
                    if (count.length > 1) max = Integer.parseInt(count[1].trim());
                } catch (NumberFormatException e) {
                    // 인원 칸이 이상하면 0/6으로 보여 준다
                }
                rooms.add(new Room(f[0], f[1], players, max, "PLAY".equals(f[3]), "Y".equals(f[4])));
            }
        }
        filter();
    }

    public void setMyInfo(String nickname, int avatar) {
        if (nickname == null || nickname.isEmpty()) {
            idCard.clear();   // 로그아웃하면 전적까지 지운다
            return;
        }
        idCard.setNickname(nickname);
        idCard.setAvatar(avatar);
    }

    /** 신분증에 보여 줄 전적 (MainFrame이 RECORD를 받으면 부른다) */
    public void setRecord(int games, int wins, int liarWins) {
        idCard.setRecord(games, wins, liarWins);
    }

    // 로비 목록 초기화
    public void clearRooms() {
        rooms.clear();
        search.setText("");
        filter();
    }

    // ---------------- 동작 ----------------

    private void filter() {
        String word = search.getText().trim().toLowerCase();
        Room keep = roomList.selected;
        shown.clear();
        roomList.selected = null;
        for (Room r : rooms) {
            if (!word.isEmpty() && !r.title.toLowerCase().contains(word)) continue;
            shown.add(r);
            // 목록을 새로 받아도 같은 번호의 방은 계속 골라져 있게 한다
            if (keep != null && r.id.equals(keep.id)) roomList.selected = r;
        }
        roomList.hover = null;
        roomList.revalidate();
        roomList.repaint();
    }

    private void enter(Room room) {
        if (room.playing) {
            JOptionPane.showMessageDialog(this, "게임 중인 방에는 입장할 수 없습니다.");
            return;
        }
        String password = "";
        if (room.locked) {
            JPasswordField field = new JPasswordField(12);
            int result = JOptionPane.showConfirmDialog(this, field, "방 비밀번호 (숫자 4자리)",
                JOptionPane.OK_CANCEL_OPTION);
            if (result != JOptionPane.OK_OPTION) return;
            password = new String(field.getPassword());
            if (!password.matches("[0-9]{4}")) {
                JOptionPane.showMessageDialog(this, "방 비밀번호는 숫자 4자리여야 합니다.");
                return;
            }
        }
        mainFrame.joinRoom(room.id, password);
    }

    // ---------------- 큰 종이 ----------------

    private class Sheet extends JPanel {
        private int pw;
        private int ph;

        void layoutInside(int paperW, int paperH) {
            pw = paperW;
            ph = paperH;
            int top = TAB_H;
            refresh.setBounds(pw - PAD - 70, top + 64, 70, 24);
            search.setBounds(pw - PAD - 70 - 24 - 220, top + 60, 220, 28);
            roomScroll.setBounds(PAD, top + 140, pw - PAD * 2, ph - 140 - PAD);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            int top = TAB_H;
            drawPaper(g, pw, ph, top, "LOBBY");

            g.setFont(Theme.titleFont(Font.BOLD, 28));
            g.setColor(INK);
            g.drawString("방 목록", PAD, top + 58);
            g.setFont(Theme.font(Font.PLAIN, 12));
            g.setColor(INK_SUB);
            g.drawString("들어갈 방을 두 번 누르세요", PAD, top + 82);

            // 검색칸: 밑줄 + 돋보기, 비어 있으면 흐린 안내 글자
            int sx = search.getX();
            int sy = search.getY();
            boolean focus = search.isFocusOwner();
            g.setColor(focus ? INK_BRASS : LINE);
            g.setStroke(new BasicStroke(focus ? 2f : 1.5f));
            g.drawLine(sx, sy + search.getHeight(), sx + search.getWidth(), sy + search.getHeight());
            g.setColor(focus ? INK_BRASS : INK_SUB);
            g.setStroke(new BasicStroke(1.6f));
            g.draw(new Ellipse2D.Float(sx + 3, sy + 8, 11, 11));
            g.drawLine(sx + 13, sy + 18, sx + 17, sy + 22);
            if (search.getText().isEmpty()) {
                g.setFont(Theme.font(Font.PLAIN, 14));
                g.setColor(INK_FAINT);
                g.drawString("방 제목 검색", sx + 26, sy + 19);
            }

            drawRule(g, PAD, pw - PAD, top + 100);

            int x = PAD;
            int w = (roomList.getWidth() > 0 ? roomList.getWidth() : pw - PAD * 2) - 8;   // 줄과 같은 너비로 맞춘다
            g.setFont(Theme.font(Font.BOLD, 10));
            g.setColor(INK_FAINT);
            g.drawString("번호", x + 10, top + 130);
            g.drawString("방 제목", x + 80, top + 130);
            g.drawString("인원", x + w - 300, top + 130);
            g.drawString("상태", x + w - 112, top + 130);
            g.dispose();
        }
    }

    // ---------------- 방 목록 ----------------

    private class RoomList extends JComponent {
        Room selected;
        Room hover;

        RoomList() {
            MouseAdapter mouse = new MouseAdapter() {
                @Override
                // 두 번째 누름에서 바로 들어간다. mouseClicked는 누르는 사이 손이 1픽셀만 밀려도 오지 않아서 쓰지 않는다
                public void mousePressed(MouseEvent e) {
                    Room r = at(e.getY());
                    boolean again = r != null && r == selected;
                    selected = r;
                    repaint();
                    if (again && e.getClickCount() >= 2 && SwingUtilities.isLeftMouseButton(e)) enter(r);
                }

                @Override
                public void mouseMoved(MouseEvent e) {
                    Room r = at(e.getY());
                    if (r != hover) {
                        hover = r;
                        setCursor(Cursor.getPredefinedCursor(r == null ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
                        repaint();
                    }
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = null;
                    repaint();
                }
            };
            addMouseListener(mouse);
            addMouseMotionListener(mouse);
        }

        private Room at(int y) {
            int i = y / ROW_H;
            return i >= 0 && i < shown.size() ? shown.get(i) : null;
        }

        @Override
        public Dimension getPreferredSize() {
            // 줄 수만큼 길어져야 스크롤이 생긴다
            return new Dimension(0, Math.max(ROW_H, shown.size() * ROW_H));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            int w = getWidth() - 8;   // 오른쪽은 스크롤 막대 자리
            if (shown.isEmpty()) {
                g.setFont(Theme.font(Font.PLAIN, 14));
                g.setColor(INK_FAINT);
                g.drawString(rooms.isEmpty() ? "아직 열린 방이 없어요. 오른쪽에서 방을 만들어 보세요."
                    : "'" + search.getText().trim() + "'(이)가 들어간 방이 없어요.", 10, 34);
                g.dispose();
                return;
            }
            for (int i = 0; i < shown.size(); i++) {
                drawRow(g, shown.get(i), i * ROW_H, w);
            }
            g.dispose();
        }

        private void drawRow(Graphics2D g, Room r, int y, int w) {
            int h = ROW_H - 2;
            if (r == selected || r == hover) {
                g.setColor(new Color(0xC9, 0xA4, 0x5C, r == selected ? 60 : 28));
                g.fillRect(0, y, w, h);
            }
            if (r == selected) {
                g.setColor(INK_BRASS);
                g.fillRect(0, y, 4, h);
            }
            g.setColor(LINE);
            g.setStroke(dashed());
            g.drawLine(0, y + h, w, y + h);
            g.setStroke(new BasicStroke(1f));

            // 게임 중인 방은 들어갈 수 없어서 흐리게 둔다
            Color ink = r.playing ? INK_FAINT : INK;
            g.setFont(Theme.titleFont(Font.BOLD, 20));
            g.setColor(r.playing ? INK_FAINT : INK_BRASS);
            g.drawString(r.id.length() == 1 ? "0" + r.id : r.id, 10, y + 37);

            g.setFont(Theme.titleFont(Font.BOLD, 18));
            g.setColor(ink);
            String title = fit(g.getFontMetrics(), r.title, w - 300 - 80 - 40);
            g.drawString(title, 80, y + 36);
            if (r.locked) {
                drawLock(g, 80 + g.getFontMetrics().stringWidth(title) + 10, y + 22, ink);
            }

            int dx = w - 300;
            int max = Math.min(r.max, 8);
            for (int k = 0; k < max; k++) {
                Ellipse2D dot = new Ellipse2D.Float(dx + k * 16, y + 24, 10, 10);
                if (k < r.players) {
                    g.setColor(ink);
                    g.fill(dot);
                } else {
                    g.setColor(LINE);
                    g.setStroke(new BasicStroke(1.3f));
                    g.draw(dot);
                }
            }
            g.setFont(Theme.font(Font.BOLD, 12));
            g.setColor(r.playing ? INK_FAINT : INK_SUB);
            g.drawString(r.players + " / " + r.max, dx + max * 16 + 8, y + 34);

            drawStamp(g, w - 112, y + 15, r.playing ? "게임 중" : "대기 중", r.playing ? Theme.DANGER : STAMP);
        }

        // 제목이 너무 길면 끝을 …로 줄여 인원 칸을 침범하지 않게 한다
        private String fit(FontMetrics fm, String text, int width) {
            if (fm.stringWidth(text) <= width) return text;
            String cut = text;
            while (!cut.isEmpty() && fm.stringWidth(cut + "…") > width) {
                cut = cut.substring(0, cut.length() - 1);
            }
            return cut + "…";
        }
    }

    /** 책상 위 빈 서류철. 누르면 방 만들기 창이 뜬다 (새 서류철을 연다는 뜻) */
    private static class FolderButton extends JButton {
        FolderButton() {
            super("방 만들기");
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
            boolean hot = m.isRollover() || isFocusOwner();
            int x = 10;
            int y = 12;
            int w = 250;
            int h = 170;
            g.rotate(Math.toRadians(-3), x + w / 2.0, y + h / 2.0);

            g.setColor(new Color(0, 0, 0, 110));
            g.fillRect(x + 4, y + 24, w, h - 18);
            Color kraft = m.isPressed() ? new Color(0xB89D6E) : hot ? new Color(0xD6BC8C) : new Color(0xC9AE7E);
            Color edge = new Color(0x8C7350);
            Path2D tab = new Path2D.Float();
            tab.moveTo(x + 14, y + 20);
            tab.lineTo(x + 24, y);
            tab.lineTo(x + 110, y);
            tab.lineTo(x + 120, y + 20);
            tab.closePath();
            g.setColor(kraft);
            g.fill(tab);
            g.setColor(edge);
            g.draw(tab);
            g.setColor(kraft);
            g.fillRect(x, y + 18, w, h - 18);
            g.setColor(edge);
            g.drawRect(x, y + 18, w, h - 18);
            g.setColor(new Color(0xB79A6A));
            g.drawLine(x + 8, y + 30, x + w - 8, y + 30);
            g.setFont(Theme.titleFont(Font.BOLD, 12));
            g.setColor(INK);
            g.drawString("새 방", x + 48, y + 15);

            // 서류철 가운데 붙은 이름표
            g.setColor(hot ? new Color(0xF4ECD8) : PAPER);
            g.fillRect(x + 40, y + 72, w - 80, 58);
            g.setColor(new Color(0x8C7A5C));
            g.drawRect(x + 40, y + 72, w - 80, 58);
            g.setFont(Theme.titleFont(Font.BOLD, 20));
            g.setColor(INK);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(getText(), x + (w - fm.stringWidth(getText())) / 2f, y + 108);
            g.setFont(Theme.font(Font.PLAIN, 10));
            g.setColor(INK_SUB);
            String sub = "눌러서 새 방 열기";
            fm = g.getFontMetrics();
            g.drawString(sub, x + (w - fm.stringWidth(sub)) / 2f, y + 124);
            g.dispose();
        }
    }

    private static void drawLock(Graphics2D g, int x, int y, Color c) {
        g.setColor(c);
        g.setStroke(new BasicStroke(1.8f));
        g.draw(new Arc2D.Float(x + 2, y - 1, 10, 12, 0, 180, Arc2D.OPEN));
        g.fillRect(x, y + 5, 14, 10);
        g.setStroke(new BasicStroke(1f));
    }

    // 대기 중/게임 중은 살짝 기울어진 고무도장처럼 찍는다
    private static void drawStamp(Graphics2D g0, int x, int y, String text, Color c) {
        Graphics2D g = (Graphics2D) g0.create();
        g.rotate(Math.toRadians(-6), x + 45, y + 14);
        g.setColor(c);
        g.setStroke(new BasicStroke(1.8f));
        g.drawRoundRect(x, y, 90, 28, 6, 6);
        g.setFont(Theme.titleFont(Font.BOLD, 14));
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, x + (90 - fm.stringWidth(text)) / 2, y + 19);
        g.dispose();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            Theme.install();
            JFrame f = new JFrame("로비 미리보기");
            LobbyPanel p = new LobbyPanel(null);
            p.setMyInfo("예린", 2);
            p.setRecord(12, 7, 3);
            p.updateRoomList("1,초보만 오세요,3/6,WAIT,N;2,친구들끼리,6/6,PLAY,Y;3,한 판 하실 분,1/6,WAIT,N;"
                + "4,라이어 고수방,4/6,WAIT,Y;5,점심시간 한 판,5/6,PLAY,N");
            f.setContentPane(p);
            f.setSize(Theme.WINDOW_WIDTH, Theme.WINDOW_HEIGHT);
            f.setLocationRelativeTo(null);
            f.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            f.setVisible(true);
        });
    }
}
