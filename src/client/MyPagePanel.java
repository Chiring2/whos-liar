package client;

import java.awt.*;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import common.Protocol;

public class MyPagePanel extends JPanel {
    private final Consumer<String> send;
    private final JLabel identity = new JLabel();
    private final JLabel status = new JLabel(" ");
    private final JLabel[] records = new JLabel[4];
    private final JTextField newNick = new JTextField(16);
    private final JPasswordField password = new JPasswordField(16);
    private final JTextField target = new JTextField(16);
    private final JLabel preview = new JLabel("", SwingConstants.CENTER);
    private final DefaultListModel<String> friends = new DefaultListModel<>();
    private final DefaultListModel<String> requests = new DefaultListModel<>();
    private final JList<String> friendList = new JList<>(friends);
    private final JList<String> requestList = new JList<>(requests);
    private final JTabbedPane tabs = new JTabbedPane();
    private String nickname = "";
    private int avatar = 0, selected = 1;

    public MyPagePanel(Consumer<String> send, Runnable back) {
        this.send = send;
        setLayout(new BorderLayout(12, 12));
        setBorder(new EmptyBorder(20,20,20,20));
        JPanel header = new JPanel(new BorderLayout());
        JLabel title = new JLabel("마이페이지");
        title.setFont(new Font("SansSerif", Font.BOLD, 26));
        JPanel left = new JPanel(new GridLayout(2,1));
        left.add(title); left.add(identity);
        header.add(left, BorderLayout.WEST);
        JButton exit = new JButton("로비로 돌아가기");
        exit.addActionListener(e -> { password.setText(""); back.run(); });
        header.add(exit, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);
        tabs.addTab("전적", recordPanel());
        tabs.addTab("닉네임 수정", nicknamePanel());
        tabs.addTab("프로필", avatarPanel());
        tabs.addTab("친구", friendsPanel());
        add(tabs, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
        reset();
    }

    private JPanel recordPanel() {
        JPanel p = new JPanel(new BorderLayout(12,12));
        p.setBorder(new EmptyBorder(20,20,20,20));
        JPanel grid = new JPanel(new GridLayout(2,2,12,12));
        String[] names = {"전체 게임 수","승리 수","승률","라이어 승리 수"};
        for (int i=0;i<4;i++) {
            JPanel cell = new JPanel(new GridLayout(2,1));
            cell.setBorder(BorderFactory.createTitledBorder(names[i]));
            records[i] = new JLabel("-", SwingConstants.CENTER);
            records[i].setFont(new Font("SansSerif",Font.BOLD,30));
            cell.add(records[i]);
            grid.add(cell);
        }
        p.add(grid, BorderLayout.CENTER);
        JButton refresh = new JButton("전적 새로고침");
        refresh.addActionListener(e -> send.accept(Protocol.RECORD_REQ));
        p.add(refresh, BorderLayout.SOUTH);
        return p;
    }

    private JPanel nicknamePanel() {
        JPanel outer = new JPanel(new GridBagLayout());
        JPanel p = new JPanel(new GridLayout(0,1,8,8));
        p.add(new JLabel("새 닉네임 (2~8자, 한글·영문·숫자)"));
        p.add(newNick);
        p.add(new JLabel("현재 비밀번호"));
        p.add(password);
        JButton save = new JButton("닉네임 변경");
        save.addActionListener(e -> {
            String n = newNick.getText().trim();
            char[] chars = password.getPassword();
            String pw = new String(chars);
            java.util.Arrays.fill(chars, '\0');
            password.setText("");
            if (!validNick(n) || n.equals(nickname)) {
                setStatus("새 닉네임을 확인해주세요."); return;
            }
            if (!pw.matches(Protocol.PW_PATTERN)) {
                setStatus("현재 비밀번호를 확인해주세요."); return;
            }
            if (JOptionPane.showConfirmDialog(this,
                    "닉네임을 변경하시겠습니까?", "확인",
                    JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION)
                send.accept(Protocol.make(Protocol.NICK_CHANGE,n,pw));
        });
        p.add(save);
        outer.add(p);
        return outer;
    }

    private JPanel avatarPanel() {
        JPanel p = new JPanel(new BorderLayout(10,10));
        p.setBorder(new EmptyBorder(20,20,20,20));
        preview.setFont(new Font("SansSerif",Font.BOLD,20));
        p.add(preview, BorderLayout.NORTH);
        JPanel grid = new JPanel(new GridLayout(2,4,10,10));
        for (int i=1;i<=Protocol.AVATAR_COUNT;i++) {
            final int number=i;
            JButton b = new JButton(number+"번", AvatarManager.icon(number,64));
            b.setVerticalTextPosition(SwingConstants.BOTTOM);
            b.setHorizontalTextPosition(SwingConstants.CENTER);
            b.addActionListener(e -> {selected=number; updatePreview();});
            grid.add(b);
        }
        p.add(grid,BorderLayout.CENTER);
        JButton save = new JButton("프로필 저장");
        save.addActionListener(e -> send.accept(Protocol.make(Protocol.AVATAR,
                String.valueOf(selected))));
        p.add(save,BorderLayout.SOUTH);
        return p;
    }

    private JPanel friendsPanel() {
        JPanel p = new JPanel(new BorderLayout(10,10));
        p.setBorder(new EmptyBorder(12,12,12,12));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("상대 닉네임")); top.add(target);
        JButton add = new JButton("친구 요청");
        add.addActionListener(e -> {
            String n=target.getText().trim();
            if (!validNick(n) || n.equals(nickname)) {
                setStatus("상대 닉네임을 확인해주세요."); return;
            }
            send.accept(Protocol.make(Protocol.FRIEND_ADD,n));
        });
        top.add(add);
        JButton refresh = new JButton("새로고침");
        refresh.addActionListener(e -> send.accept(Protocol.FRIEND_LIST));
        top.add(refresh); p.add(top,BorderLayout.NORTH);
        friendList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        requestList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        friendList.setCellRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> l,Object v,int i,boolean sel,boolean focus) {
                super.getListCellRendererComponent(l,v,i,sel,focus);
                String value=String.valueOf(v);
                int k=value.lastIndexOf(':');
                if(k>0) setText(value.substring(0,k)+"  ·  "+
                    (Protocol.ON.equals(value.substring(k+1))?"접속 중":"오프라인"));
                return this;
            }
        });
        JPanel a=new JPanel(new BorderLayout(6,6));
        a.setBorder(BorderFactory.createTitledBorder("친구 목록"));
        a.add(new JScrollPane(friendList));
        JButton remove=new JButton("선택한 친구 끊기");
        remove.addActionListener(e -> {
            String value=friendList.getSelectedValue();
            if(value==null) {setStatus("친구를 선택해주세요.");return;}
            String n=value.substring(0,value.lastIndexOf(':'));
            if(JOptionPane.showConfirmDialog(this,n+"님을 친구 목록에서 삭제할까요?",
                "확인",JOptionPane.YES_NO_OPTION)==JOptionPane.YES_OPTION)
                send.accept(Protocol.make(Protocol.FRIEND_REMOVE,n));
        });
        a.add(remove,BorderLayout.SOUTH);
        JPanel b=new JPanel(new BorderLayout(6,6));
        b.setBorder(BorderFactory.createTitledBorder("받은 친구 요청"));
        b.add(new JScrollPane(requestList));
        JPanel actions=new JPanel(new FlowLayout());
        for(String cmd:new String[]{Protocol.FRIEND_ACCEPT,Protocol.FRIEND_REJECT}) {
            JButton button=new JButton(cmd.equals(Protocol.FRIEND_ACCEPT)?"수락":"거절");
            button.addActionListener(e -> {
                String n=requestList.getSelectedValue();
                if(n==null) {setStatus("친구 요청을 선택해주세요.");return;}
                send.accept(Protocol.make(cmd,n));
            });
            actions.add(button);
        }
        b.add(actions,BorderLayout.SOUTH);
        JPanel both=new JPanel(new GridLayout(1,2,10,0));
        both.add(a);both.add(b);p.add(both);
        return p;
    }

    private boolean validNick(String n) {
        return n.length()>=2 && n.length()<=8 && n.matches(Protocol.NICK_PATTERN)
            && !Protocol.NONE.equals(n);
    }
    public void setIdentity(String name) {
        nickname=name;
        identity.setText("닉네임: "+name);
        identity.setIcon(avatar==0?null:AvatarManager.icon(avatar,32));
    }
    public void setRecord(int games,int wins,int liarWins) {
        records[0].setText(games+"회");
        records[1].setText(wins+"회");
        records[2].setText(String.format("%.2f%%",games==0?0.0:100.0*wins/games));
        records[3].setText(liarWins+"회");
    }
    public void setAvatar(int n) {
        if(n<1 || n>Protocol.AVATAR_COUNT)return;
        avatar=n;selected=n;setIdentity(nickname);updatePreview();
    }
    private void updatePreview() {
        preview.setIcon(AvatarManager.icon(selected,80));
        preview.setText("선택: "+selected+"번 / 저장: "+(avatar==0?"미조회":avatar+"번"));
    }
    public void setFriends(String list,String pending) {
        friends.clear();requests.clear();
        for(String v:list.split(",")) {
            int k=v.lastIndexOf(':');
            if(k>0 && (v.endsWith(":ON")||v.endsWith(":OFF"))) friends.addElement(v);
        }
        for(String n:pending.split(",")) if(!n.isBlank()&&!requests.contains(n)) requests.addElement(n);
    }
    public void addRequest(String n) {
        if(!n.isBlank()&&!requests.contains(n))requests.addElement(n);
    }
    public void setStatus(String message) {status.setText(message);}
    public void nicknameChanged(String name) {setIdentity(name);newNick.setText("");password.setText("");setStatus("닉네임 변경 완료");}
    public void reset() {
        avatar=0;selected=1;setIdentity("");updatePreview();
        for(JLabel l:records)l.setText("-");
        friends.clear();requests.clear();newNick.setText("");password.setText("");target.setText("");
        setStatus(" ");tabs.setSelectedIndex(0);
    }
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame f=new JFrame("마이페이지 미리보기");
            MyPagePanel p=new MyPagePanel(msg -> JOptionPane.showMessageDialog(f,
                Protocol.NICK_CHANGE.equals(Protocol.command(msg))?"닉네임 변경 요청 (미리보기)":msg), f::dispose);
            p.setIdentity("테스트A");p.setRecord(20,12,5);p.setAvatar(1);
            p.setFriends("테스트B:ON,테스트C:OFF","테스트D");
            f.setContentPane(p);f.setSize(1200,750);f.setResizable(false);
            f.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);f.setLocationRelativeTo(null);f.setVisible(true);
        });
    }
}
