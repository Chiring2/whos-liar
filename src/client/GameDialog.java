package client;

import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

/** 게임 화면에서 띄우는 안내와 방 입장 폼. 창을 닫거나 Esc를 누르면 취소한다. */
final class GameDialog extends JPanel {
    private final String title;
    private final JButton primary;
    private final JButton cancel;

    private GameDialog(String title, JComponent content, boolean entry) {
        this(title, content, entry ? "입장" : "확인", entry ? "취소" : null);
    }

    private GameDialog(String title, JComponent content, String primaryText, String cancelText) {
        super(new BorderLayout(0, Theme.GAP));
        this.title = title;
        Theme.stylePanel(this);
        setBorder(Theme.padding(Theme.PADDING));
        JLabel heading = new JLabel(title);
        Theme.styleSection(heading);
        add(heading, BorderLayout.NORTH);
        JPanel paper = new JPanel(new BorderLayout());
        paper.setBackground(PaperFormPanel.PAPER);
        paper.setBorder(Theme.padding(16));
        paper.add(content);
        add(paper, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 0, 0));
        actions.setOpaque(false);
        cancel = cancelText != null ? Theme.button(cancelText, Theme.ButtonType.SECONDARY) : null;
        if (cancel != null) {
            actions.add(cancel);
            actions.add(Box.createHorizontalStrut(8));
        }
        primary = Theme.button(primaryText, Theme.ButtonType.PRIMARY);
        actions.add(primary);
        add(actions, BorderLayout.SOUTH);
    }

    static void notice(Component parent, String message) {
        notice(parent, "게임 안내", message);
    }

    static void notice(Component parent, String title, String message) {
        messagePanel(title, message).open(parent, Dialog.ModalityType.APPLICATION_MODAL, null);
    }

    static void friendRequest(Component parent, String nickname) {
        messagePanel("친구 요청", nickname + "님의 친구 요청이 도착했습니다.")
            .open(parent, Dialog.ModalityType.MODELESS, null);
    }

    /**
     * 예/아니오를 묻는 확인 창. JOptionPane 기본 창은 윈도우 기본 모양이라 게임 테마와 안 맞아서 같은 틀로 띄운다 (12/16).
     * @return 확인(yes) 버튼을 누르면 true, 취소·Esc·창 닫기는 false
     */
    static boolean confirm(Component parent, String title, String message, String yes) {
        return new GameDialog(title, messageBody(title, message), yes, "취소")
            .open(parent, Dialog.ModalityType.APPLICATION_MODAL, null);
    }

    static GameDialog messagePanel(String title, String message) {
        return new GameDialog(title, messageBody(title, message), false);
    }

    private static JScrollPane messageBody(String title, String message) {
        JTextArea text = new JTextArea(message);
        text.setFont(Theme.BODY_FONT);
        text.setForeground(PaperFormPanel.INK);
        text.setOpaque(false);
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setBorder(null);
        text.getAccessibleContext().setAccessibleName(title);
        text.setSize(320, Short.MAX_VALUE);
        int height = Math.max(34, Math.min(180, text.getPreferredSize().height + 4));
        JScrollPane scroll = new JScrollPane(text, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
            JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setPreferredSize(new Dimension(320, height));
        return scroll;
    }

    static boolean enterRoom(Component parent, JTextField roomNumber, JPasswordField password) {
        return entryPanel(roomNumber, password).open(parent, Dialog.ModalityType.APPLICATION_MODAL,
            roomNumber == null ? password : roomNumber);
    }

    static GameDialog entryPanel(JTextField roomNumber, JPasswordField password) {
        JPanel fields = new JPanel();
        fields.setOpaque(false);
        fields.setLayout(new BoxLayout(fields, BoxLayout.Y_AXIS));
        if (roomNumber != null) {
            addField(fields, "방 번호", roomNumber);
            fields.add(Box.createVerticalStrut(Theme.GAP));
        }
        addField(fields, roomNumber == null ? "비밀번호 (숫자 4자리)" : "비밀번호 (공개방은 비워 두세요)", password);
        return new GameDialog(roomNumber == null ? "비공개 방 입장" : "번호로 입장", fields, true);
    }

    private static void addField(JPanel fields, String label, JTextField field) {
        JLabel caption = new JLabel(label);
        caption.setFont(Theme.BUTTON_FONT);
        caption.setForeground(PaperFormPanel.INK_SUB);
        caption.setLabelFor(field);
        caption.setAlignmentX(LEFT_ALIGNMENT);
        fields.add(caption);
        fields.add(Box.createVerticalStrut(5));
        Theme.styleInput(field);
        field.setColumns(24);
        field.setAlignmentX(LEFT_ALIGNMENT);
        fields.add(field);
    }

    /**
     * 게임 창 가운데에 띄운다. 창을 띄우는 순간 운영체제가 안내 창을 화면 왼쪽 위(0,0)로 옮겨 버리는 경우가 있어
     * 뜬 직후에 정한 자리로 한 번 더 옮긴다. 게임 창이 최소화돼 화면 밖(-32000)에 있으면 화면 가운데에 둔다.
     */
    private static void placeOnScreen(JDialog dialog, Component parent, Window owner) {
        if (owner instanceof Frame frame && (frame.getExtendedState() & Frame.ICONIFIED) != 0) {
            frame.setExtendedState(frame.getExtendedState() & ~Frame.ICONIFIED);
        }
        boolean ownerVisible = owner != null && owner.isShowing()
            && owner.getGraphicsConfiguration().getBounds().intersects(owner.getBounds());
        Point target;
        if (ownerVisible) {
            dialog.setLocationRelativeTo(parent);
            target = dialog.getLocation();
        } else {
            Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            target = new Point(screen.x + (screen.width - dialog.getWidth()) / 2, screen.y + (screen.height - dialog.getHeight()) / 2);
            dialog.setLocation(target);
        }
        dialog.addWindowListener(new WindowAdapter() {
            @Override public void windowOpened(WindowEvent event) {
                if (!dialog.getLocation().equals(target)) dialog.setLocation(target);
            }
        });
    }

    private boolean open(Component parent, Dialog.ModalityType modality, JComponent initialFocus) {
        Window owner = parent instanceof Window ? (Window) parent : SwingUtilities.getWindowAncestor(parent);
        JDialog dialog = new JDialog(owner, title, modality);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        dialog.setContentPane(this);
        boolean[] accepted = {false};
        primary.addActionListener(e -> {
            accepted[0] = true;
            dialog.dispose();
        });
        if (cancel != null) cancel.addActionListener(e -> dialog.dispose());
        dialog.getRootPane().setDefaultButton(primary);
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
            KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        if (initialFocus != null) {
            dialog.addWindowListener(new WindowAdapter() {
                @Override public void windowOpened(WindowEvent event) {
                    initialFocus.requestFocusInWindow();
                }
            });
        }
        dialog.pack();
        dialog.setResizable(false);
        placeOnScreen(dialog, parent, owner);
        dialog.setVisible(true);
        return accepted[0];
    }
}
