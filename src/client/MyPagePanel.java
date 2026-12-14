package client;

import static client.PaperDesk.*;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ButtonModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.AbstractAction;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import common.Protocol;

/*
 * 마이페이지 (최예린, 6주차)
 * 서버와 주고받는 내용과 MainFrame이 부르는 메서드(setRecord, setFriends 등)는 5주차 그대로다.
 */
public class MyPagePanel extends JPanel {

    private static final int PAD = 34;             // 서류 안쪽 여백
    private static final int LEFT_COL = 300;       // 서류 왼쪽 칸(사진) 너비
    private static final int SLIDE = 520;          // 들어올 때 서류가 오른쪽에서 밀려 오는 거리

    private final Consumer<String> send;
    private final Runnable back;

    private final RecordCard card = new RecordCard();
    private final IdCard idCard = new IdCard();
    private final JButton backButton = new KeyTag();

    private final JButton refresh = linkButton("전적 새로고침");
    private final PhotoStrip strip = new PhotoStrip();
    private final JButton saveAvatar = new PaperButton("사진 저장", true);
    private final JTextField newNick = new JTextField();
    private final JPasswordField password = new JPasswordField();
    private final JButton change = new PaperButton("변경", true);
    private final JButton cancel = new PaperButton("취소", false);
    private final JButton pencil = new PencilButton();
    private final NickEditor nickEditor = new NickEditor();
    private final JPanel requestBox = new JPanel();
    private final JPanel friendGrid = new JPanel(new GridLayout(0, 2, 18, 0));
    private final JScrollPane requestScroll;
    private final JScrollPane friendScroll;
    private final JTextField target = new JTextField();
    private final JButton request = new PaperButton("친구 요청", false);
    private final InboxButton inbox = new InboxButton();
    private final JPanel inboxPopup = new InboxPopup();

    private final List<String> friends = new ArrayList<>();    // "닉네임:ON" 모양 그대로 둔다
    private final List<String> requests = new ArrayList<>();

    private String nickname = "";
    private int avatar = 0;
    private int selected = 1;
    private int games = -1;                         // -1이면 아직 전적을 못 받은 것
    private int wins;
    private int liarWins;
    private String status = " ";
    private boolean statusError;
    // 안내 문구를 방금 쓴 기능 바로 아래에 띄우려고 어디서 생긴 문구인지 기억해 둔다
    private static final int NEAR_BOTTOM = 0;
    private static final int NEAR_FRIEND = 1;
    private static final int NEAR_PHOTO = 2;
    private int statusNear = NEAR_BOTTOM;

    // 저장 버튼을 누른 뒤에 온 AVATAR_OK에만 도장을 찍으려고 둔다 (로그인 직후에도 AVATAR_OK가 온다)
    private boolean avatarSaving;
    private String stampText;
    private int stampX;
    private int stampY;
    private float stampScale;
    private Timer stampTimer;

    private int slide = 0;
    private Timer slideTimer;

    public MyPagePanel(Consumer<String> send, Runnable back) {
        this.send = send;
        this.back = back;
        setLayout(null);
        setBackground(Theme.BACKGROUND);

        card.setLayout(null);
        card.setOpaque(false);
        add(card);
        add(idCard);
        add(backButton);
        backButton.addActionListener(e -> leave());

        refresh.addActionListener(e -> send.accept(Protocol.RECORD_REQ));
        card.add(refresh);

        card.add(strip);
        saveAvatar.addActionListener(e -> {
            avatarSaving = true;
            statusNear = NEAR_PHOTO;
            send.accept(Protocol.make(Protocol.AVATAR, String.valueOf(selected)));
        });
        card.add(saveAvatar);

        styleField(newNick);
        styleField(password);
        styleField(target);
        nickEditor.add(newNick);
        nickEditor.add(password);
        nickEditor.add(change);
        nickEditor.add(cancel);
        nickEditor.setVisible(false);
        card.add(nickEditor, 0);   // 다른 칸 위에 떠야 해서 0번에 넣는다 (Swing은 앞 번호를 위에 그린다)
        change.addActionListener(e -> changeNickname());
        newNick.addActionListener(e -> password.requestFocusInWindow());
        password.addActionListener(e -> changeNickname());
        cancel.addActionListener(e -> closeEditor());
        pencil.addActionListener(e -> openEditor());
        card.add(pencil);

        requestBox.setLayout(new BoxLayout(requestBox, BoxLayout.Y_AXIS));
        requestBox.setOpaque(false);
        requestScroll = paperScroll(requestBox);
        inboxPopup.add(requestScroll);
        inboxPopup.setVisible(false);
        card.add(inboxPopup, 0);
        inbox.addActionListener(e -> {
            inboxPopup.setVisible(!inboxPopup.isVisible());
            card.repaint();
        });
        card.add(inbox);
        friendGrid.setOpaque(false);
        JPanel friendHolder = new JPanel(new BorderLayout());
        friendHolder.setOpaque(false);
        friendHolder.add(friendGrid, BorderLayout.NORTH);   // 친구가 적어도 줄 높이가 늘어나지 않게 위로 붙인다
        friendScroll = paperScroll(friendHolder);
        card.add(friendScroll);

        card.add(target);
        request.addActionListener(e -> requestFriend());
        card.add(request);

        // CardLayout으로 이 화면이 보일 때마다 서류가 넘어오게 한다
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                playEnter();
            }
        });
        reset();
    }

    // ---------------- 배치 ----------------

    @Override
    public void doLayout() {
        int w = getWidth();
        int h = getHeight();
        int sideX = w - MARGIN - SIDE_W;
        int paperW = sideX - 28 - MARGIN;
        int paperH = h - TOP - 30;
        card.setBounds(MARGIN + slide, TOP - TAB_H, paperW + 16, paperH + TAB_H + 16);   // +16은 그림자 자리
        card.layoutInside(paperW, paperH);
        idCard.setBounds(sideX - 4, TOP - 14, SIDE_W + 12, ID_H + 30);
        // 신분증 아래 책상에 놓인 열쇠 꼬리표가 로비로 가는 버튼이다
        backButton.setBounds(sideX + 30, TOP + ID_H + 150, 250, 150);
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = smooth(g0);
        int w = getWidth();
        int h = getHeight();
        drawDesk(g, w, h);

        // 신분증만 덩그러니 있지 않게 책상에 돋보기와 만년필을 둔다 (누를 수 없는 장식)
        int sideX = w - MARGIN - SIDE_W;
        drawMagnifier(g, sideX + 70, TOP + ID_H + 96);
        drawPen(g, sideX + 120, h - 62);
        g.dispose();
    }

    // ---------------- 동작 ----------------

    private void leave() {
        password.setText("");
        back.run();
    }

    private void changeNickname() {
        String n = newNick.getText().trim();
        char[] chars = password.getPassword();
        String pw = new String(chars);
        Arrays.fill(chars, '\0');
        password.setText("");
        if (!validNick(n) || n.equals(nickname)) {
            setError("올바르지 않은 닉네임입니다.");
            return;
        }
        if (!pw.matches(Protocol.PW_PATTERN)) {
            setError("비밀번호가 틀렸습니다.");
            return;
        }
        if (JOptionPane.showConfirmDialog(this, "닉네임을 '" + n + "'(으)로 바꿀까요?", "확인",
                JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            send.accept(Protocol.make(Protocol.NICK_CHANGE, n, pw));
        }
    }

    private void requestFriend() {
        String n = target.getText().trim();
        statusNear = NEAR_FRIEND;
        // 서버까지 안 가도 알 수 있는 건 여기서 바로 알려 준다
        if (!validNick(n)) {
            setError("닉네임은 2~8자로 입력해 주세요.");
            return;
        }
        if (n.equals(nickname)) {
            setError("본인에게는 요청할 수 없어요.");
            return;
        }
        send.accept(Protocol.make(Protocol.FRIEND_ADD, n));
        target.setText("");
    }

    private void removeFriend(String name) {
        if (JOptionPane.showConfirmDialog(this, name + "님을 친구 목록에서 삭제할까요?", "확인",
                JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            statusNear = NEAR_FRIEND;
            send.accept(Protocol.make(Protocol.FRIEND_REMOVE, name));
        }
    }

    private boolean validNick(String n) {
        return n.length() >= 2 && n.length() <= 8 && n.matches(Protocol.NICK_PATTERN)
            && !Protocol.NONE.equals(n);
    }

    private void setError(String message) {
        status = message;
        statusError = true;
        card.repaint();
    }

    private void clearError() {
        if (!statusError) return;
        status = " ";
        statusError = false;
        card.repaint();
    }

    private void openEditor() {
        newNick.setText(nickname);
        password.setText("");
        clearError();
        nickEditor.setVisible(true);
        newNick.requestFocusInWindow();
        newNick.selectAll();
        card.repaint();
    }

    private void closeEditor() {
        nickEditor.setVisible(false);
        newNick.setText("");
        password.setText("");
        clearError();
        card.repaint();
    }

    private void select(int number) {
        selected = number;
        refreshAvatarButtons();
    }

    private void refreshAvatarButtons() {
        boolean same = selected == avatar;
        saveAvatar.setText(same ? "현재 사진" : "이 사진으로 변경");
        saveAvatar.setEnabled(!same);
        strip.repaint();
        card.repaint();
    }

    private int rate() {
        return games <= 0 ? 0 : (int) Math.round(100.0 * wins / games);
    }

    // ---------------- MainFrame이 부르는 메서드 (5주차와 같음) ----------------

    public void setIdentity(String name) {
        nickname = name == null ? "" : name;
        revalidate();   // 연필 자리가 닉네임 길이를 따라가야 한다
        idCard.setNickname(nickname);
        card.repaint();
    }

    public void setRecord(int games, int wins, int liarWins) {
        this.games = games;
        this.wins = wins;
        this.liarWins = liarWins;
        idCard.setRecord(games, wins, liarWins);
        card.repaint();
    }

    public void setAvatar(int n) {
        if (n < 1 || n > Protocol.AVATAR_COUNT) return;
        avatar = n;
        selected = n;
        refreshAvatarButtons();
        idCard.setAvatar(n);
        if (avatarSaving) {
            avatarSaving = false;
            playStamp("저장 완료", PAD + 120, TAB_H + 290);
        }
    }

    public void setFriends(String list, String pending) {
        friends.clear();
        requests.clear();
        for (String v : list.split(",")) {
            if (v.lastIndexOf(':') > 0 && (v.endsWith(":" + Protocol.ON) || v.endsWith(":OFF"))) {
                friends.add(v);
            }
        }
        for (String n : pending.split(",")) {
            if (!n.isBlank() && !requests.contains(n)) requests.add(n);
        }
        rebuildFriends();
    }

    public void addRequest(String n) {
        if (!n.isBlank() && !requests.contains(n)) {
            requests.add(n);
            rebuildFriends();
        }
    }

    public void setStatus(String message) {
        status = message == null || message.isEmpty() ? " " : message;
        statusError = status.contains("실패") || status.contains("오류");
        if (statusNear == NEAR_FRIEND) {
            String friendly = friendMessage(status);
            if (friendly != null) {
                statusError = !friendly.equals(SENT);
                status = friendly;
            }
        }
        card.repaint();
    }

    private static final String SENT = "친구 요청을 보냈어요.";

    // 서버 문구(AccountManager의 ERR_...)는 MainFrame을 거쳐 그대로 오므로 친구 칸에 맞는 말로 바꿔 보여 준다
    private static String friendMessage(String raw) {
        if (raw.contains("친구 요청 처리 완료")) return SENT;
        if (raw.contains("존재하지 않는 닉네임")) return "해당 닉네임의 요원을 찾을 수 없어요.";
        if (raw.contains("자기 자신에게는")) return "본인에게는 요청할 수 없어요.";
        if (raw.contains("이미 친구 요청을 보냈")) return "이미 요청을 보냈어요.";
        if (raw.contains("이미 친구입니다")) return "이미 친구인 요원이에요.";
        if (raw.contains("닉네임은")) return "닉네임은 2~8자로 입력해 주세요.";
        return null;
    }

    public void nicknameChanged(String name) {
        setIdentity(name);
        newNick.setText("");
        password.setText("");
        closeEditor();
        setStatus(" ");   // "변경 완료" 도장으로 알려 주니 글씨는 따로 안 띄운다
        playStamp("변경 완료", PAD + 230, TAB_H + 52);
    }

    public void reset() {
        avatar = 0;
        selected = 1;
        games = -1;
        avatarSaving = false;
        nickname = "";
        friends.clear();
        requests.clear();
        newNick.setText("");
        password.setText("");
        target.setText("");
        status = " ";
        statusError = false;
        statusNear = NEAR_BOTTOM;
        stampText = null;
        refreshAvatarButtons();
        rebuildFriends();
        idCard.clear();
    }

    // ---------------- 연출 ----------------

    private void playEnter() {
        if (slideTimer != null) slideTimer.stop();
        int total = 18;
        int[] frame = {0};
        slide = SLIDE;
        revalidate();
        slideTimer = new Timer(16, e -> {
            frame[0]++;
            float t = frame[0] / (float) total;
            float eased = 1 - (1 - t) * (1 - t) * (1 - t);   // 끝에서 천천히 멈추게
            slide = Math.round(SLIDE * (1 - eased));
            revalidate();
            repaint();
            if (frame[0] >= total) ((Timer) e.getSource()).stop();
        });
        slideTimer.start();
    }

    // 도장은 크게 내려찍듯 줄어든 뒤 잠깐 보여 주고 사라진다
    private void playStamp(String text, int x, int y) {
        if (stampTimer != null) stampTimer.stop();
        stampText = text;
        stampX = x;
        stampY = y;
        int[] frame = {0};
        stampTimer = new Timer(16, e -> {
            frame[0]++;
            stampScale = frame[0] < 8 ? 1.8f - 0.8f * frame[0] / 8f : 1f;
            if (frame[0] > 110) {
                stampText = null;
                ((Timer) e.getSource()).stop();
            }
            card.repaint();
        });
        stampTimer.start();
    }

    // ---------------- 친구 목록 ----------------

    private void rebuildFriends() {
        requestBox.removeAll();
        if (requests.isEmpty()) {
            requestBox.add(new NoteRow("받은 친구 요청이 없습니다."));
        }
        for (String n : requests) {
            requestBox.add(new RequestRow(n));
        }
        friendGrid.removeAll();
        if (friends.isEmpty()) {
            friendGrid.add(new NoteRow("아직 친구가 없습니다."));
        }
        for (String v : friends) {
            int k = v.lastIndexOf(':');
            friendGrid.add(new FriendRow(v.substring(0, k), Protocol.ON.equals(v.substring(k + 1))));
        }
        inbox.repaint();
        requestBox.revalidate();
        friendGrid.revalidate();
        card.repaint();
    }

    private class RequestRow extends JPanel {
        private final String name;
        private final JButton accept = new PaperButton("수락", true);
        private final JButton reject = new PaperButton("거절", false);

        RequestRow(String name) {
            this.name = name;
            setLayout(null);
            setOpaque(false);
            setPreferredSize(new Dimension(10, 40));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
            accept.addActionListener(e -> {
                statusNear = NEAR_FRIEND;
                send.accept(Protocol.make(Protocol.FRIEND_ACCEPT, name));
            });
            reject.addActionListener(e -> {
                statusNear = NEAR_FRIEND;
                send.accept(Protocol.make(Protocol.FRIEND_REJECT, name));
            });
            add(accept);
            add(reject);
        }

        @Override
        public void doLayout() {
            reject.setBounds(getWidth() - 62, 8, 52, 25);
            accept.setBounds(getWidth() - 120, 8, 52, 25);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            g.setColor(new Color(0xC9, 0xA4, 0x5C, 46));
            g.fillRect(0, 2, getWidth() - 1, getHeight() - 5);
            g.setColor(INK_BRASS);
            g.setStroke(dashed());
            g.drawRect(0, 2, getWidth() - 1, getHeight() - 5);
            g.setFont(Theme.font(Font.BOLD, 13));
            g.setColor(INK);
            g.drawString(name, 12, 25);
            int nw = g.getFontMetrics().stringWidth(name);
            g.setFont(Theme.font(Font.PLAIN, 11));
            g.setColor(INK_SUB);
            g.drawString("님이 친구 요청을 보냈습니다", 16 + nw, 25);
            g.dispose();
        }
    }

    private class FriendRow extends JPanel {
        private final String name;
        private final boolean online;
        private final JButton cut = linkButton("끊기");

        FriendRow(String name, boolean online) {
            this.name = name;
            this.online = online;
            setLayout(null);
            setOpaque(false);
            setPreferredSize(new Dimension(10, 36));
            cut.setForeground(INK_FAINT);
            cut.setFont(Theme.font(Font.PLAIN, 11));
            cut.addActionListener(e -> removeFriend(name));
            add(cut);
        }

        @Override
        public void doLayout() {
            cut.setBounds(getWidth() - 32, 8, 30, 20);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            // 친구의 사진 번호는 서버가 보내 주지 않아서 이름 첫 글자를 동그랗게 찍어 대신한다
            g.setColor(online ? new Color(0x5A4A3A) : new Color(0xB7A887));
            g.fill(new Ellipse2D.Float(0, 6, 24, 24));
            g.setColor(PAPER);
            g.setFont(Theme.titleFont(Font.BOLD, 12));
            String first = name.substring(0, 1);
            g.drawString(first, 12 - g.getFontMetrics().stringWidth(first) / 2f, 23);
            g.setFont(Theme.font(Font.BOLD, 13));
            g.setColor(online ? INK : INK_FAINT);
            g.drawString(name, 32, 23);
            g.setFont(Theme.font(online ? Font.BOLD : Font.PLAIN, 11));
            String state = online ? "접속 중" : "오프라인";
            int sx = getWidth() - 44 - g.getFontMetrics().stringWidth(state);
            g.setColor(online ? STAMP : INK_FAINT);
            g.drawString(state, sx, 22);
            if (online) g.fill(new Ellipse2D.Float(sx - 10, 14, 6, 6));
            g.setColor(LINE);
            g.setStroke(dashed());
            g.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
            g.dispose();
        }
    }

    private static class NoteRow extends JComponent {
        private final String text;

        NoteRow(String text) {
            this.text = text;
            setPreferredSize(new Dimension(10, 36));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            g.setFont(Theme.font(Font.PLAIN, 12));
            g.setColor(INK_FAINT);
            g.drawString(text, 2, 23);
            g.dispose();
        }
    }

    // ---------------- 큰 종이 ----------------

    private class RecordCard extends JPanel {
        private int pw;
        private int ph;
        private int rightX;
        private int rightW;

        void layoutInside(int paperW, int paperH) {
            pw = paperW;
            ph = paperH;
            int top = TAB_H;
            rightX = PAD + LEFT_COL + 28;
            rightW = pw - rightX - PAD;

            refresh.setBounds(pw - PAD - 120, top + 64, 120, 24);

            strip.setBounds(PAD, top + 392, LEFT_COL, 40);
            saveAvatar.setBounds(PAD, top + 444, LEFT_COL, 38);

            // 닉네임 바로 오른쪽에 연필을 붙인다 (닉네임 길이가 바뀌면 자리도 따라 움직인다)
            FontMetrics fm = getFontMetrics(Theme.titleFont(Font.BOLD, 28));
            int nameW = fm.stringWidth(nickname.isEmpty() ? "-" : nickname);
            pencil.setBounds(PAD + nameW + 8, top + 34, 30, 30);
            nickEditor.setBounds(PAD, top + 96, 420, 186);

            inbox.setBounds(rightX + rightW - 118, top + 216, 118, 28);
            inboxPopup.setBounds(rightX - 12, top + 248, rightW + 22, 210);
            int friendBottom = top + ph - 92;
            friendScroll.setBounds(rightX, top + 256, rightW, Math.max(40, friendBottom - (top + 256)));
            target.setBounds(rightX, friendBottom + 14, rightW - 112, 28);
            request.setBounds(pw - PAD - 96, friendBottom + 10, 96, 32);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            int top = TAB_H;
            drawPaper(g, pw, ph, top, "MY PAGE");

            g.setFont(Theme.titleFont(Font.BOLD, 28));
            g.setColor(INK);
            g.drawString(nickname.isEmpty() ? "-" : nickname, PAD, top + 58);
            g.setFont(Theme.font(Font.PLAIN, 12));
            g.setColor(INK_SUB);
            g.drawString("마이페이지", PAD, top + 82);
            drawRule(g, PAD, pw - PAD, top + 100);

            // 왼쪽: 증명사진
            heading(g, "증명사진", "PHOTO", PAD, top + 130);
            drawPhoto(g, PAD + (LEFT_COL - 200) / 2, top + 148);

            // 오른쪽: 전적
            heading(g, "수사 전적", "RECORD", rightX, top + 130);
            String[] keys = {"전체 게임", "승리", "승률", "라이어 승리"};
            String[] values = games < 0 ? new String[] {"-", "-", "-", "-"}
                : new String[] {String.valueOf(games), String.valueOf(wins), String.valueOf(rate()), String.valueOf(liarWins)};
            String[] units = {"회", "회", "%", "회"};
            int boxW = (rightW - 24) / 4;
            for (int i = 0; i < 4; i++) {
                int bx = rightX + i * (boxW + 8);
                int by = top + 144;
                g.setColor(new Color(255, 255, 255, 64));
                g.fillRect(bx, by, boxW, 58);
                g.setColor(new Color(0xCDBC98));
                g.drawRect(bx, by, boxW, 58);
                g.setFont(Theme.font(Font.BOLD, 10));
                g.setColor(INK_SUB);
                g.drawString(keys[i], bx + 10, by + 17);
                g.setFont(Theme.titleFont(Font.BOLD, 26));
                g.setColor(i == 3 ? Theme.DANGER : INK);
                g.drawString(values[i], bx + 10, by + 48);
                if (games >= 0) {
                    int vw = g.getFontMetrics().stringWidth(values[i]);
                    g.setFont(Theme.font(Font.PLAIN, 12));
                    g.setColor(INK_SUB);
                    g.drawString(units[i], bx + 13 + vw, by + 47);
                }
            }

            heading(g, "친구", "FRIENDS", rightX, top + 236);
            underline(g, target);
            if (target.getText().isEmpty() && !target.isFocusOwner()) {
                g.setFont(Theme.font(Font.PLAIN, 13));
                g.setColor(INK_FAINT);
                g.drawString("친구 닉네임", target.getX() + 2, target.getY() + 19);
            }

            // 맨 아래 알림 한 줄 (닉네임 창이 열려 있으면 거기에 대신 적는다)
            if (nickEditor.isVisible()) {
                g.dispose();
                return;
            }
            g.setFont(Theme.font(statusError ? Font.BOLD : Font.PLAIN, 12));
            g.setColor(statusError ? Theme.DANGER : STAMP);
            if (statusNear == NEAR_FRIEND) {
                g.drawString(status, target.getX(), target.getY() + target.getHeight() + 18);
            } else if (statusNear == NEAR_PHOTO) {
                FontMetrics fm = g.getFontMetrics();
                g.drawString(status, PAD + (LEFT_COL - fm.stringWidth(status)) / 2f,
                    saveAvatar.getY() + saveAvatar.getHeight() + 22);
            } else {
                g.drawString(status, PAD, top + ph - 24);
            }
            g.dispose();
        }

        // 도장은 입력칸 위에 찍혀야 해서 자식들을 다 그린 뒤에 그린다
        @Override
        protected void paintChildren(Graphics g0) {
            super.paintChildren(g0);
            if (stampText == null) return;
            Graphics2D g = smooth(g0);
            float alpha = Math.min(1f, 0.1f + 0.9f * (1.8f - stampScale) / 0.8f);
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha * 0.9f));
            g.translate(stampX, stampY);
            g.rotate(Math.toRadians(-10));
            g.scale(stampScale, stampScale);
            g.setFont(Theme.titleFont(Font.BOLD, 22));
            int tw = g.getFontMetrics().stringWidth(stampText);
            g.setColor(STAMP);
            g.setStroke(new BasicStroke(3f));
            g.draw(new RoundRectangle2D.Float(-tw / 2f - 14, -20, tw + 28, 38, 4, 4));
            g.drawString(stampText, -tw / 2f, 8);
            g.dispose();
        }

        // 큰 사진 한 장 + 아래에 번호와 "사용 중" 표시
        private void drawPhoto(Graphics2D g, int x, int y) {
            g.setColor(new Color(0, 0, 0, 50));
            g.fillRect(x + 4, y + 6, 200, 200);
            g.drawImage(AvatarManager.icon(selected, 200).getImage(), x, y, null);
            g.setColor(new Color(0xA8956F));
            g.drawRect(x - 1, y - 1, 201, 201);

            String number = selected + " / " + AvatarManager.count();
            String state = selected == avatar ? "  ·  사용 중" : "";
            g.setFont(Theme.font(Font.BOLD, 13));
            int nw = g.getFontMetrics().stringWidth(number);
            g.setFont(Theme.font(Font.BOLD, 12));
            int sw = g.getFontMetrics().stringWidth(state);
            int sx = x + 100 - (nw + sw) / 2;
            g.setFont(Theme.font(Font.BOLD, 13));
            g.setColor(INK);
            g.drawString(number, sx, y + 228);
            g.setFont(Theme.font(Font.BOLD, 12));
            g.setColor(STAMP);
            g.drawString(state, sx + nw, y + 228);
        }

        private void heading(Graphics2D g, String text, String eng, int x, int y) {
            g.setColor(INK_BRASS);
            g.fillRect(x, y - 14, 4, 16);
            g.setFont(Theme.titleFont(Font.BOLD, 16));
            g.setColor(INK);
            g.drawString(text, x + 12, y);
            int tw = g.getFontMetrics().stringWidth(text);
            g.setFont(Theme.font(Font.PLAIN, 9));
            g.setColor(INK_FAINT);
            g.drawString(eng, x + 20 + tw, y - 1);
        }

        private void underline(Graphics2D g, JComponent field) {
            boolean focus = field.isFocusOwner();
            g.setColor(focus ? INK_BRASS : LINE);
            g.setStroke(new BasicStroke(focus ? 2f : 1.5f));
            int y = field.getY() + field.getHeight();
            g.drawLine(field.getX(), y, field.getX() + field.getWidth(), y);
            g.setStroke(new BasicStroke(1f));
        }
    }

    // ---------------- 작은 부품 ----------------

    /** 큰 사진 아래 작은 사진 8장. 누르면 위의 큰 사진이 그 사진으로 바뀐다 */
    private class PhotoStrip extends JComponent {
        private static final int THUMB = 32;
        private int hover = 0;

        PhotoStrip() {
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            MouseAdapter mouse = new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    int n = at(e.getX());
                    if (n > 0) select(n);
                }

                @Override
                public void mouseMoved(MouseEvent e) {
                    setHover(at(e.getX()));
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    setHover(0);
                }
            };
            addMouseListener(mouse);
            addMouseMotionListener(mouse);
        }

        private int gap() {
            return (getWidth() - THUMB * AvatarManager.count()) / (AvatarManager.count() - 1);
        }

        private int at(int x) {
            int n = x / (THUMB + gap()) + 1;
            return n <= AvatarManager.count() && x % (THUMB + gap()) < THUMB ? n : 0;
        }

        private void setHover(int n) {
            if (n != hover) {
                hover = n;
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            int y = 3;
            for (int i = 1; i <= AvatarManager.count(); i++) {
                int x = (i - 1) * (THUMB + gap());
                g.drawImage(AvatarManager.icon(i, THUMB).getImage(), x, y, null);
                if (i != selected && i != hover) {
                    // 고르지 않은 사진은 살짝 흐리게 해서 고른 사진이 눈에 띄게 한다
                    g.setColor(new Color(0xEA, 0xDF, 0xC6, 90));
                    g.fillRect(x, y, THUMB, THUMB);
                }
                g.setStroke(new BasicStroke(i == selected ? 2.5f : 1f));
                g.setColor(i == selected ? INK_BRASS : new Color(0xBCA983));
                g.drawRect(x, y, THUMB, THUMB);
                if (i == avatar) {   // 지금 쓰는 사진은 아래에 초록 점
                    g.setColor(STAMP);
                    g.fill(new Ellipse2D.Float(x + THUMB / 2f - 3, y + THUMB + 3, 6, 6));
                }
            }
            g.dispose();
        }
    }

    /** 닉네임 옆 연필을 누르면 뜨는 작은 종이. 평소엔 숨겨 둬서 화면이 덜 복잡하다. */
    private class NickEditor extends JPanel {
        NickEditor() {
            setLayout(null);
            setOpaque(false);
            // Esc로도 닫히게 한다
            getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke("ESCAPE"), "close");
            getActionMap().put("close", new AbstractAction() {
                @Override
                public void actionPerformed(java.awt.event.ActionEvent e) {
                    closeEditor();
                }
            });
            // 뒤에 있는 사진 칸이 눌리지 않게 클릭을 여기서 받는다
            addMouseListener(new MouseAdapter() {
            });
        }

        @Override
        public void doLayout() {
            int w = getWidth() - 10;
            int fieldW = (w - 20 * 2 - 16) / 2;
            newNick.setBounds(20, 62, fieldW, 28);
            password.setBounds(20 + fieldW + 16, 62, fieldW, 28);
            change.setBounds(w - 20 - 60, getHeight() - 10 - 48, 60, 32);
            cancel.setBounds(w - 20 - 60 - 8 - 60, getHeight() - 10 - 48, 60, 32);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            int w = getWidth() - 10;
            int h = getHeight() - 10;
            g.setColor(new Color(0, 0, 0, 90));
            g.fillRect(6, 8, w, h);
            g.setColor(new Color(0xF4ECD9));
            g.fillRect(0, 0, w, h);
            g.setColor(INK_BRASS);
            g.setStroke(new BasicStroke(1.5f));
            g.drawRect(0, 0, w - 1, h - 1);

            g.setFont(Theme.titleFont(Font.BOLD, 15));
            g.setColor(INK);
            g.drawString("닉네임 변경", 20, 28);
            g.setFont(Theme.font(Font.BOLD, 12));
            g.drawString("새 닉네임", 20, 56);
            g.drawString("현재 비밀번호", password.getX(), 56);
            for (JComponent f : new JComponent[] {newNick, password}) {
                boolean focus = f.isFocusOwner();
                g.setColor(focus ? INK_BRASS : LINE);
                g.setStroke(new BasicStroke(focus ? 2f : 1.5f));
                g.drawLine(f.getX(), f.getY() + f.getHeight(), f.getX() + f.getWidth(), f.getY() + f.getHeight());
            }
            g.setFont(Theme.font(statusError ? Font.BOLD : Font.PLAIN, 11));
            g.setColor(statusError ? Theme.DANGER : INK_SUB);
            g.drawString(statusError ? status : "※ 2~8자 · 바꾸려면 현재 비밀번호가 필요해요", 20, 112);
            g.dispose();
        }
    }

    /** 받은 친구 요청함. 요청이 있으면 빨간 숫자가 붙어서 들어오자마자 눈에 띈다. */
    private class InboxButton extends JButton {
        InboxButton() {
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
            boolean open = inboxPopup.isVisible();
            int w = getWidth();
            int h = getHeight();
            if (open || m.isRollover()) {
                g.setColor(new Color(0x7A, 0x5A, 0x22, open ? 60 : 30));
                g.fillRect(0, 0, w, h);
            }
            g.setColor(new Color(0x6A5844));
            g.setStroke(new BasicStroke(1.3f));
            g.drawRect(0, 0, w - 1, h - 1);

            // 봉투 그림
            int ex = 10;
            int ey = 8;
            g.setColor(INK);
            g.drawRect(ex, ey, 16, 12);
            Path2D flap = new Path2D.Float();
            flap.moveTo(ex, ey);
            flap.lineTo(ex + 8, ey + 7);
            flap.lineTo(ex + 16, ey);
            g.draw(flap);

            g.setFont(Theme.font(Font.BOLD, 12));
            g.drawString("받은 요청", ex + 24, 19);

            int n = requests.size();
            if (n > 0) {
                String count = n > 9 ? "9+" : String.valueOf(n);
                g.setFont(Theme.font(Font.BOLD, 11));
                int cw = Math.max(18, g.getFontMetrics().stringWidth(count) + 10);
                g.setColor(Theme.DANGER);
                g.fill(new RoundRectangle2D.Float(w - cw - 6, 5, cw, 18, 18, 18));
                g.setColor(Color.WHITE);
                g.drawString(count, w - 6 - cw / 2f - g.getFontMetrics().stringWidth(count) / 2f, 18);
            }
            g.dispose();
        }
    }

    /** 요청함을 누르면 친구 목록 위에 뜨는 작은 종이. 여기서 바로 수락·거절한다. */
    private class InboxPopup extends JPanel {
        private final JButton close = linkButton("닫기");

        InboxPopup() {
            setLayout(null);
            setOpaque(false);
            close.addActionListener(e -> {
                setVisible(false);
                card.repaint();
            });
            add(close);
            addMouseListener(new MouseAdapter() {
            });   // 뒤에 있는 친구 줄이 눌리지 않게 클릭을 여기서 받는다
        }

        @Override
        public void doLayout() {
            int w = getWidth() - 10;
            close.setBounds(w - 16 - 40, 12, 40, 20);
            requestScroll.setBounds(14, 42, w - 28, getHeight() - 10 - 54);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            int w = getWidth() - 10;
            int h = getHeight() - 10;
            g.setColor(new Color(0, 0, 0, 90));
            g.fillRect(6, 8, w, h);
            g.setColor(new Color(0xF4ECD9));
            g.fillRect(0, 0, w, h);
            g.setColor(INK_BRASS);
            g.setStroke(new BasicStroke(1.5f));
            g.drawRect(0, 0, w - 1, h - 1);
            g.setFont(Theme.titleFont(Font.BOLD, 15));
            g.setColor(INK);
            g.drawString("받은 친구 요청 " + requests.size() + "개", 16, 28);
            g.dispose();
        }
    }

    /** 닉네임 옆 연필 아이콘 버튼 */
    private static class PencilButton extends JButton {
        PencilButton() {
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setToolTipText("닉네임 변경");
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = smooth(g0);
            ButtonModel m = getModel();
            if (m.isRollover() || isFocusOwner()) {
                g.setColor(new Color(0x7A, 0x5A, 0x22, 40));
                g.fill(new Ellipse2D.Float(0, 0, getWidth(), getHeight()));
            }
            // 45도 기운 연필: 몸통, 지우개 쪽 띠, 깎은 끝
            g.translate(getWidth() / 2.0, getHeight() / 2.0);
            g.rotate(Math.toRadians(45));
            Color ink = m.isRollover() ? INK : INK_BRASS;
            g.setColor(ink);
            g.fill(new RoundRectangle2D.Float(-3.5f, -10f, 7f, 14f, 2f, 2f));
            g.fillRect(-3, -12, 6, 2);
            Path2D tip = new Path2D.Float();
            tip.moveTo(-3.5, 5);
            tip.lineTo(3.5, 5);
            tip.lineTo(0, 11);
            tip.closePath();
            g.fill(tip);
            g.setColor(new Color(0xF4ECD9));
            g.fillRect(-3, -8, 6, 1);
            g.dispose();
        }
    }

    /** 책상 위 열쇠에 달린 "로비로 가기" 꼬리표. 꼬리표나 열쇠를 누르면 로비로 돌아간다 (6주차) */
    private static class KeyTag extends JButton {
        KeyTag() {
            super("로비로 가기");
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
            Color brass = hot ? new Color(0xD8B46A) : BRASS;

            // 열쇠
            Graphics2D k = (Graphics2D) g.create();
            k.translate(34, 34);
            k.rotate(Math.toRadians(-8));
            k.setColor(new Color(0, 0, 0, 110));
            k.setStroke(new BasicStroke(8f));
            k.draw(new Ellipse2D.Float(-18 + 2, -18 + 5, 36, 36));
            k.fillRect(18 + 2, -5 + 5, 104, 10);
            k.setColor(brass);
            k.draw(new Ellipse2D.Float(-18, -18, 36, 36));
            k.fillRect(18, -5, 104, 10);
            k.fillRect(100, 5, 8, 16);
            k.fillRect(113, 5, 8, 11);
            k.dispose();

            // 열쇠고리에서 꼬리표 구멍까지 이어진 끈
            g.setColor(new Color(0x8C7A5C));
            g.setStroke(new BasicStroke(1.4f));
            Path2D cord = new Path2D.Float();
            cord.moveTo(24, 52);
            cord.curveTo(20, 92, 52, 104, 84, 96);
            g.draw(cord);

            // 꼬리표
            Graphics2D t = (Graphics2D) g.create();
            t.translate(76, 70);
            t.rotate(Math.toRadians(6));
            Path2D tag = new Path2D.Float();
            tag.moveTo(0, 12);
            tag.lineTo(18, 0);
            tag.lineTo(156, 0);
            tag.lineTo(156, 60);
            tag.lineTo(18, 60);
            tag.lineTo(0, 48);
            tag.closePath();
            t.translate(2, 5);
            t.setColor(new Color(0, 0, 0, 110));
            t.fill(tag);
            t.translate(-2, -5);
            t.setColor(m.isPressed() ? new Color(0xDCCFB2) : hot ? new Color(0xF6EFDD) : PAPER);
            t.fill(tag);
            t.setColor(new Color(0x8C7A5C));
            t.setStroke(new BasicStroke(1f));
            t.draw(tag);
            t.setColor(new Color(0x3A302A));
            t.fill(new Ellipse2D.Float(13, 25, 9, 9));
            t.setColor(BRASS);
            t.setStroke(new BasicStroke(1.5f));
            t.draw(new Ellipse2D.Float(11, 23, 13, 13));
            t.setFont(Theme.titleFont(Font.BOLD, 20));
            t.setColor(INK);
            FontMetrics fm = t.getFontMetrics();
            t.drawString(getText(), 30 + (126 - fm.stringWidth(getText())) / 2f, 30 + (fm.getAscent() - fm.getDescent()) / 2f);
            t.dispose();
            g.dispose();
        }

        // 빈 투명 칸까지 눌리지 않게 열쇠와 꼬리표 근처만 버튼으로 친다
        @Override
        public boolean contains(int x, int y) {
            return new Rectangle(8, 8, 130, 52).contains(x, y) || new Rectangle(70, 64, 170, 80).contains(x, y);
        }
    }

    // 상자 테두리 대신 서류 칸처럼 밑줄만 쓴다 (밑줄은 RecordCard가 그린다)
    private void styleField(JTextField field) {
        field.setOpaque(false);
        field.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 2));
        field.setFont(Theme.font(Font.PLAIN, 14));
        field.setForeground(INK);
        field.setCaretColor(INK_BRASS);
        field.setSelectionColor(new Color(0xD8C49A));
        field.setSelectedTextColor(INK);
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                card.repaint();
            }

            @Override
            public void focusLost(FocusEvent e) {
                card.repaint();
            }
        });
        // 다시 입력하기 시작하면 빨간 알림은 지운다
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                clearError();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                clearError();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        });
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            Theme.install();
            JFrame f = new JFrame("마이페이지 미리보기");
            MyPagePanel p = new MyPagePanel(msg -> System.out.println("보냄: " + msg), f::dispose);
            p.setIdentity("예린");
            p.setRecord(12, 7, 3);
            p.setAvatar(2);
            p.setFriends("현규:ON,지호:ON,서연:OFF,민수:OFF", "도윤");
            f.setContentPane(p);
            f.setSize(Theme.WINDOW_WIDTH, Theme.WINDOW_HEIGHT);
            f.setResizable(false);
            f.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            f.setLocationRelativeTo(null);
            f.setVisible(true);
        });
    }
}
