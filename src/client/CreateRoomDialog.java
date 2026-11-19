
package client;

import java.awt.*;
import java.text.ParseException;
import java.util.Arrays;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

public class CreateRoomDialog extends JDialog {

    private final MainFrame mainFrame;

    private final JTextField titleField = new JTextField(22);

    private final JSpinner maxPlayersSpinner =
        new JSpinner(new SpinnerNumberModel(6, 3, 8, 1));

    private final JSpinner roundSpinner =
        new JSpinner(new SpinnerNumberModel(3, 1, 10, 1));

    private final JSpinner timeSpinner =
        new JSpinner(new SpinnerNumberModel(30, 10, 60, 1));

    private final JComboBox<String> modeBox =
        new JComboBox<>(new String[]{
            "기본 (NORMAL)", "FOOL", "SPY"
        });

    private final JPasswordField passwordField =
        new JPasswordField(22);

    public CreateRoomDialog(MainFrame owner) {

        super(owner, "방 만들기", true);
        this.mainFrame = owner;

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(
            new EmptyBorder(18, 20, 10, 20)
        );

        // 방 설정 입력 항목
        addRow(form, "방 제목 (1~20자)", titleField, 0);
        addRow(form, "최대 인원 (3~8명)", maxPlayersSpinner, 1);
        addRow(form, "라운드 (1~10)", roundSpinner, 2);
        addRow(form, "턴 제한 시간 (10~60초)", timeSpinner, 3);
        addRow(form, "게임 모드", modeBox, 4);
        addRow(form, "비밀번호 (숫자 4자리 / 선택)",
               passwordField, 5);

        // 하단 버튼
        JPanel buttons = new JPanel(
            new FlowLayout(FlowLayout.CENTER, 12, 10)
        );

        JButton createButton = new JButton("방 생성");
        JButton cancelButton = new JButton("취소");

        buttons.add(createButton);
        buttons.add(cancelButton);

        createButton.addActionListener(e -> createRoom());
        cancelButton.addActionListener(e -> dispose());

        JPanel root = new JPanel(new BorderLayout());

        root.add(form, BorderLayout.CENTER);
        root.add(buttons, BorderLayout.SOUTH);

        setContentPane(root);

        // Enter 키로 방 생성
        getRootPane().setDefaultButton(createButton);

        pack();
        setMinimumSize(new Dimension(520, 350));
        setLocationRelativeTo(owner);
        setResizable(false);
    }

    // 입력 항목을 같은 행에 배치
    private void addRow(
            JPanel panel, String label,
            JComponent field, int row) {

        GridBagConstraints c = new GridBagConstraints();

        c.gridy = row;
        c.insets = new Insets(6, 5, 6, 5);
        c.anchor = GridBagConstraints.WEST;

        c.gridx = 0;
        panel.add(new JLabel(label), c);

        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;

        panel.add(field, c);
    }

    // 방 생성 버튼 클릭
    private void createRoom() {

    	String title = titleField.getText().trim();

    	// 방 제목 검사
    	if (title.length() < 1 || title.length() > 20
    	        || title.contains("|")
    	        || title.contains(";")
    	        || title.contains(",")
    	        || title.contains("\n")
    	        || title.contains("\r")) {

    	    JOptionPane.showMessageDialog(
    	        this,
    	        "방 제목은 1~20자이며 쉼표(,), |, ; 기호를 사용할 수 없습니다."
    	    );
    	    return;
    	}

        // 숫자 입력값 확인
        try {
            maxPlayersSpinner.commitEdit();
            roundSpinner.commitEdit();
            timeSpinner.commitEdit();

        } catch (ParseException e) {
            JOptionPane.showMessageDialog(
                this,
                "인원·라운드·제한시간에 숫자를 입력해주세요."
            );
            return;
        }

        int maxPlayers =
            (Integer) maxPlayersSpinner.getValue();

        int rounds =
            (Integer) roundSpinner.getValue();

        int seconds =
            (Integer) timeSpinner.getValue();

        // 설정 범위 검사
        if (maxPlayers < 3 || maxPlayers > 8
                || rounds < 1 || rounds > 10
                || seconds < 10 || seconds > 60) {

            JOptionPane.showMessageDialog(
                this, "방 설정 범위를 확인해주세요."
            );
            return;
        }

        // 게임 모드 변환
        String mode;

        switch (modeBox.getSelectedIndex()) {
            case 1:
                mode = "FOOL";
                break;
            case 2:
                mode = "SPY";
                break;
            default:
                mode = "NORMAL";
        }

        // 방 비밀번호 검사
        char[] chars = passwordField.getPassword();
        String password = new String(chars);

        Arrays.fill(chars, '\0');

        if (!password.isEmpty()
                && !password.matches("[0-9]{4}")) {

            JOptionPane.showMessageDialog(
                this,
                "비밀번호는 빈칸 또는 숫자 4자리여야 합니다."
            );
            return;
        }

        // 서버에 방 생성 요청
        if (mainFrame.createRoom(
                title,
                maxPlayers,
                rounds,
                seconds,
                mode,
                password)) {

            // 요청 전송 성공 시 입력창 닫기
            dispose();
        }
    }
}
