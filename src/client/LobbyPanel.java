
package client;

import java.awt.*;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import javax.swing.border.EmptyBorder;

public class LobbyPanel extends JPanel {

    private JTable roomTable;
    private DefaultTableModel tableModel;

    public LobbyPanel(MainFrame mainFrame) {

        setLayout(new BorderLayout(15, 15));
        setBorder(new EmptyBorder(20, 20, 20, 20));

        // 상단 제목
        JLabel titleLabel = new JLabel("WHO'S LIAR? - 로비");
        titleLabel.setFont(new Font("SansSerif", Font.BOLD, 26));

        // 상단 버튼 영역
        JPanel buttonPanel = new JPanel(new FlowLayout());

        JButton createButton = new JButton("방 만들기");
        JButton joinButton = new JButton("방 입장");
        JButton refreshButton = new JButton("새로고침");

        buttonPanel.add(createButton);
        buttonPanel.add(joinButton);
        buttonPanel.add(refreshButton);

        JPanel topPanel = new JPanel(new BorderLayout());
        topPanel.add(titleLabel, BorderLayout.WEST);
        topPanel.add(buttonPanel, BorderLayout.EAST);

        add(topPanel, BorderLayout.NORTH);

        // 방 목록 테이블
        String[] columns = {
            "방 번호", "방 제목", "인원", "상태"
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

        JScrollPane scrollPane = new JScrollPane(roomTable);
        add(scrollPane, BorderLayout.CENTER);

        // 방 만들기 버튼
        createButton.addActionListener(e -> {
            JOptionPane.showMessageDialog(
                this,
                "방 만들기 기능은 2주차에 구현합니다."
            );
        });

        // 방 입장 버튼
        joinButton.addActionListener(e -> {

            int selectedRow = roomTable.getSelectedRow();

            if (selectedRow == -1) {
                JOptionPane.showMessageDialog(
                    this,
                    "입장할 방을 선택해주세요."
                );
                return;
            }

            String roomNumber = tableModel.getValueAt(
                roomTable.convertRowIndexToModel(selectedRow), 0
            ).toString();

            JOptionPane.showMessageDialog(
                this,
                roomNumber + "번 방 입장은 2주차에 구현합니다."
            );
        });

        // 새로고침 버튼
        refreshButton.addActionListener(e -> {
            mainFrame.requestRoomList();
        });

        // 하단 버튼
        JButton backButton = new JButton("로그아웃");

        backButton.addActionListener(e -> {
            mainFrame.logout();
        });

        add(backButton, BorderLayout.SOUTH);
    }

 // 서버에서 받은 실제 방 목록 표시
    public void updateRoomList(String data) {

        tableModel.setRowCount(0);

        if (data == null || data.isEmpty()) {
            return;
        }

        for (String room : data.split(";")) {

            String[] fields = room.split(",", 5);

            if (fields.length < 5) {
                continue;
            }

            String state = "WAIT".equals(fields[3])
                    ? "대기 중" : "게임 중";

            tableModel.addRow(new Object[]{
                fields[0],
                fields[1],
                fields[2],
                state
            });
        }
    }

    // 방 목록 초기화
    public void clearRooms() {
        tableModel.setRowCount(0);
    }
}
