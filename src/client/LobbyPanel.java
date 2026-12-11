
package client;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

public class LobbyPanel extends JPanel {

    private final JLabel myInfo = new JLabel();
    private final JTable roomTable;
    private final DefaultTableModel tableModel;

    public LobbyPanel(MainFrame mainFrame) {

        setLayout(new BorderLayout(15, 15));
        setBorder(new EmptyBorder(20, 20, 20, 20));

        // 상단 제목
        JLabel titleLabel = new JLabel("WHO'S LIAR? - 로비");
        titleLabel.setFont(
            new Font("SansSerif", Font.BOLD, 26)
        );

        // 상단 버튼
        JPanel buttonPanel = new JPanel(
            new FlowLayout(FlowLayout.RIGHT)
        );

        JButton createButton = new JButton("방 만들기");
        JButton joinButton = new JButton("선택한 방 입장");
        JButton joinNumberButton = new JButton("번호로 입장");
        JButton refreshButton = new JButton("새로고침");

        JButton myPageButton = new JButton("마이페이지");
        myPageButton.addActionListener(e -> mainFrame.showMyPage());
        buttonPanel.add(myPageButton);
        buttonPanel.add(createButton);
        buttonPanel.add(joinButton);
        buttonPanel.add(joinNumberButton);
        buttonPanel.add(refreshButton);

        JPanel topPanel = new JPanel(new BorderLayout());
        JPanel titleBox = new JPanel(new GridLayout(2,1));
        titleBox.add(titleLabel);
        titleBox.add(myInfo);
        topPanel.add(titleBox, BorderLayout.WEST);
        topPanel.add(buttonPanel, BorderLayout.EAST);

        add(topPanel, BorderLayout.NORTH);

        // 방 목록 테이블
        String[] columns = {
            "방 번호", "방 제목", "인원", "상태", "공개 여부"
        };

        tableModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        roomTable = new JTable(tableModel);
        roomTable.setRowHeight(35);
        roomTable.setSelectionMode(
            ListSelectionModel.SINGLE_SELECTION
        );

        roomTable.getTableHeader().setReorderingAllowed(false);

        add(new JScrollPane(roomTable), BorderLayout.CENTER);

     // 방 만들기 대화상자 열기
        createButton.addActionListener(e -> {
            new CreateRoomDialog(mainFrame).setVisible(true);
        });

        // 선택한 방 입장
        joinButton.addActionListener(e -> {

            int selectedRow = roomTable.getSelectedRow();

            if (selectedRow < 0) {
                JOptionPane.showMessageDialog(
                    this, "입장할 방을 선택해주세요."
                );
                return;
            }

            int row = roomTable.convertRowIndexToModel(selectedRow);

            String roomId = tableModel.getValueAt(row, 0).toString();
            String state = tableModel.getValueAt(row, 3).toString();
            String privacy = tableModel.getValueAt(row, 4).toString();

            // 게임 중인 방 입장 방지
            if ("게임 중".equals(state)) {
                JOptionPane.showMessageDialog(
                    this,
                    "게임 중인 방에는 입장할 수 없습니다."
                );
                return;
            }

            String password = "";

            // 비공개 방은 비밀번호 입력
            if ("비공개".equals(privacy)) {

                JPasswordField field = new JPasswordField(12);

                int result = JOptionPane.showConfirmDialog(
                    this,
                    field,
                    "방 비밀번호 (숫자 4자리)",
                    JOptionPane.OK_CANCEL_OPTION
                );

                if (result != JOptionPane.OK_OPTION) {
                    return;
                }

                password = new String(field.getPassword());
            }

            sendJoin(mainFrame, roomId, password);
        });

        // 방 번호로 직접 입장
        joinNumberButton.addActionListener(e -> {

            JTextField idField = new JTextField();
            JPasswordField pwField = new JPasswordField();

            JPanel form = new JPanel(
                new GridLayout(0, 1, 5, 5)
            );

            form.add(new JLabel("방 번호"));
            form.add(idField);

            form.add(new JLabel("방 비밀번호 (공개방이면 빈칸)"));
            form.add(pwField);

            int result = JOptionPane.showConfirmDialog(
                this,
                form,
                "번호로 방 입장",
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE
            );

            if (result != JOptionPane.OK_OPTION) {
                return;
            }

            sendJoin(
                mainFrame,
                idField.getText().trim(),
                new String(pwField.getPassword())
            );
        });

        // 새로고침
        refreshButton.addActionListener(e -> {
            mainFrame.requestRoomList();
        });

        // 로그아웃
        JButton logoutButton = new JButton("로그아웃");

        logoutButton.addActionListener(e -> {
            mainFrame.logout();
        });

        add(logoutButton, BorderLayout.SOUTH);
    }

    // 방 입장 전 기본 입력 검사
    private void sendJoin(
        MainFrame mainFrame,
        String roomId,
        String password
    ) {

        try {
            if (Integer.parseInt(roomId) <= 0) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(
                this, "방 번호는 1 이상의 숫자여야 합니다."
            );
            return;
        }

        if (!password.isEmpty()
                && !password.matches("[0-9]{4}")) {

            JOptionPane.showMessageDialog(
                this, "방 비밀번호는 숫자 4자리여야 합니다."
            );
            return;
        }

        mainFrame.joinRoom(roomId, password);
    }

    // 서버에서 전달된 방 목록 갱신
    public void updateRoomList(String data) {

        tableModel.setRowCount(0);

        if (data == null || data.isEmpty()) {
            return;
        }

        for (String room : data.split(";")) {

            String[] fields = room.split(",", 5);

            if (fields.length != 5) {
                continue;
            }

            String state;

            if ("WAIT".equals(fields[3])) {
                state = "대기 중";
            } else if ("PLAY".equals(fields[3])) {
                state = "게임 중";
            } else {
                state = fields[3];
            }

            String privacy;

            if ("Y".equals(fields[4])) {
                privacy = "비공개";
            } else if ("N".equals(fields[4])) {
                privacy = "공개";
            } else {
                privacy = "알 수 없음";
            }

            tableModel.addRow(new Object[] {
                fields[0],
                fields[1],
                fields[2],
                state,
                privacy
            });
        }
    }

    public void setMyInfo(String nickname, int avatar) {
        myInfo.setText(nickname.isEmpty() ? "" : "내 정보: " + nickname);
        myInfo.setIcon(avatar > 0 ? AvatarManager.icon(avatar, 32) : null);
    }

    // 로비 목록 초기화
    public void clearRooms() {
        tableModel.setRowCount(0);
    }
}
