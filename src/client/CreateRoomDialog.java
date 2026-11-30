
package client;

import java.awt.*;
import java.text.ParseException;
import java.util.Arrays;

import javax.swing.*;
import javax.swing.border.EmptyBorder;

import common.Protocol;

public class CreateRoomDialog extends JDialog {

    private final MainFrame mainFrame;

    // 방 설정 입력 항목
    private final JTextField titleField = new JTextField(22);

    private final JSpinner maxPlayersSpinner =
        new JSpinner(new SpinnerNumberModel(6, 3, 8, 1));

    private final JSpinner roundSpinner =
        new JSpinner(new SpinnerNumberModel(3, 1, 10, 1));

    private final JSpinner timeSpinner =
        new JSpinner(new SpinnerNumberModel(30, 10, 60, 1));

    // 게임 모드 선택
    private final JComboBox<String> modeBox =
        new JComboBox<>(new String[]{
            "일반 (NORMAL)",
            "바보 (FOOL)",
            "스파이 (SPY)"
        });

    // 선택한 모드의 규칙 설명
    private final JLabel modeDescriptionLabel =
        new JLabel();

    private final JPasswordField passwordField =
        new JPasswordField(22);

    // 생성자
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

        // 모드별 설명
        modeDescriptionLabel.setFont(
            new Font("SansSerif", Font.PLAIN, 13)
        );

        addRow(form, "모드 설명", modeDescriptionLabel, 5);

        addRow(
            form,
            "비밀번호 (숫자 4자리 / 선택)",
            passwordField,
            6
        );

        // 모드를 변경하면 설명도 변경
        modeBox.addActionListener(
            e -> updateModeDescription()
        );

        updateModeDescription();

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

        // 전체 화면 배치
        JPanel root = new JPanel(new BorderLayout());

        root.add(form, BorderLayout.CENTER);
        root.add(buttons, BorderLayout.SOUTH);

        setContentPane(root);

        // Enter 키로 방 생성
        getRootPane().setDefaultButton(createButton);

        setMinimumSize(new Dimension(650, 460));

        pack();
        setLocationRelativeTo(owner);
        setResizable(false);
    }

    // 입력 항목을 같은 행에 배치
    private void addRow(
            JPanel panel,
            String label,
            JComponent field,
            int row) {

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

    // 선택한 게임 모드 반환
    private String getSelectedMode() {

        switch (modeBox.getSelectedIndex()) {

            case 1:
                return Protocol.MODE_FOOL;

            case 2:
                return Protocol.MODE_SPY;

            default:
                return Protocol.MODE_NORMAL;
        }
    }

    // 게임 모드별 규칙 설명
    private void updateModeDescription() {

        switch (getSelectedMode()) {

            case Protocol.MODE_FOOL:

                modeDescriptionLabel.setText(
                    "<html>"
                    + "라이어는 시민과 다른 제시어를 받습니다.<br>"
                    + "자신이 라이어인지 알 수 없습니다.<br>"
                    + "동점 또는 무투표 시 라이어 승리<br>"
                    + "<b>게임 시작: 3명 이상</b>"
                    + "</html>"
                );

                break;

            case Protocol.MODE_SPY:

                modeDescriptionLabel.setText(
                    "<html>"
                    + "스파이 1명이 라이어의 승리를 돕습니다.<br>"
                    + "동점이면 추가 자유 채팅 후 재투표합니다.<br>"
                    + "재투표도 동점이면 라운드가 무효 처리됩니다.<br>"
                    + "<b>게임 시작: 4명 이상</b>"
                    + "</html>"
                );

                break;

            default:

                modeDescriptionLabel.setText(
                    "<html>"
                    + "시민은 제시어를 알고 있습니다.<br>"
                    + "라이어는 카테고리만 알고 있습니다.<br>"
                    + "동점 또는 무투표 시 라이어 승리<br>"
                    + "<b>게임 시작: 3명 이상</b>"
                    + "</html>"
                );

                break;
        }
    }

    // 방 생성 버튼 클릭
    private void createRoom() {

        String title = titleField.getText().trim();

        // 프로토콜 구분 문자가 방 제목에 포함되지 않도록 검사
        if (title.length() < 1
                || title.length() > 20
                || title.contains("|")
                || title.contains(";")
                || title.contains(",")
                || title.contains("\n")
                || title.contains("\r")) {

            JOptionPane.showMessageDialog(
                this,
                "방 제목은 1~20자이며 "
                + "쉼표(,), |, ; 기호를 사용할 수 없습니다."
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
                this,
                "방 설정 범위를 확인해주세요."
            );

            return;
        }

        String mode = getSelectedMode();

        // 스파이 모드는 최소 4명이 필요
        if (Protocol.MODE_SPY.equals(mode)
                && maxPlayers < 4) {

            JOptionPane.showMessageDialog(
                this,
                "스파이 모드는 최대 인원을 "
                + "4명 이상으로 설정해야 합니다."
            );

            return;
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

            dispose();
        }
    }
}
