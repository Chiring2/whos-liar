
package client;

import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.Arrays;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import common.Protocol;

public class RegisterPanel extends JPanel {

    private final JTextField nicknameField;
    private final JPasswordField passwordField;
    private final JPasswordField confirmField;

    private final JButton registerButton;
    private final JButton backButton;

    public RegisterPanel(MainFrame mainFrame) {

        
        setLayout(new GridBagLayout());

        JPanel formPanel = new JPanel(new GridBagLayout());
        formPanel.setBorder(new EmptyBorder(15, 25, 15, 25));

        // 제목
        JLabel titleLabel = new JLabel(
            "WHO'S LIAR? - 회원가입",
            SwingConstants.CENTER
        );

        titleLabel.setFont(
            new Font("SansSerif", Font.BOLD, 26)
        );

        // 닉네임 입력
        JLabel nicknameLabel = new JLabel(
            "닉네임", SwingConstants.CENTER
        );

        nicknameField = new JTextField(26);
        nicknameField.setPreferredSize(
            new Dimension(460, 38)
        );

        // 비밀번호 입력
        JLabel passwordLabel = new JLabel(
            "비밀번호", SwingConstants.CENTER
        );

        passwordField = new JPasswordField(26);
        passwordField.setPreferredSize(
            new Dimension(460, 38)
        );

        // 비밀번호 확인
        JLabel confirmLabel = new JLabel(
            "비밀번호 확인", SwingConstants.CENTER
        );

        confirmField = new JPasswordField(26);
        confirmField.setPreferredSize(
            new Dimension(460, 38)
        );

        // 입력 규칙 안내
        JLabel ruleLabel = new JLabel(
            "<html><center>"
            + "닉네임: 한글(자음·모음 포함)·영문·숫자 2~8자 (NONE 불가, 대소문자 구분)"
            + "<br>비밀번호: 영문·숫자 4~12자 (기호·한글·공백 불가)"
            + "</center></html>",
            SwingConstants.CENTER
        );

        ruleLabel.setFont(
            new Font("SansSerif", Font.PLAIN, 12)
        );

        // 버튼
        registerButton = new JButton("가입하기");
        backButton = new JButton("로그인으로 돌아가기");

        // 가입하기 클릭
        registerButton.addActionListener(
            e -> submitRegister(mainFrame)
        );

        // Enter 키로 회원가입
        confirmField.addActionListener(
            e -> registerButton.doClick()
        );

        // 로그인 화면으로 돌아가기
        backButton.addActionListener(
            e -> mainFrame.showLogin()
        );

        addRow(formPanel, titleLabel, 0, 0, 24);

        addRow(formPanel, nicknameLabel, 1, 0, 3);
        addRow(formPanel, nicknameField, 2, 0, 12);

        addRow(formPanel, passwordLabel, 3, 0, 3);
        addRow(formPanel, passwordField, 4, 0, 12);

        addRow(formPanel, confirmLabel, 5, 0, 3);
        addRow(formPanel, confirmField, 6, 0, 16);

        addRow(formPanel, ruleLabel, 7, 0, 22);

        addRow(formPanel, centerButton(registerButton), 8, 0, 9);
        addRow(formPanel, centerButton(backButton), 9, 0, 0);

        add(formPanel);
    }

    private static void addRow(
            JPanel panel,
            java.awt.Component item,
            int row,
            int top,
            int bottom) {

        GridBagConstraints c = new GridBagConstraints();

        c.gridx = 0;
        c.gridy = row;
        c.weightx = 1.0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(top, 0, bottom, 0);

        panel.add(item, c);
    }

    private static JPanel centerButton(JButton button) {

        JPanel panel = new JPanel(
            new FlowLayout(FlowLayout.CENTER, 0, 0)
        );

        panel.add(button);
        return panel;
    }

    // 회원가입 요청
    private void submitRegister(MainFrame mainFrame) {

        String nickname = nicknameField.getText().trim();

        char[] password = passwordField.getPassword();
        char[] confirm = confirmField.getPassword();

        try {

            // 빈 입력값 검사
            if (nickname.isEmpty() || password.length == 0) {

                JOptionPane.showMessageDialog(
                    this,
                    "닉네임과 비밀번호를 입력해주세요."
                );

                return;
            }
            

         // 비밀번호 형식 검사
         // 영문·숫자만 4~12자 허용
         if (!new String(password).matches(Protocol.PW_PATTERN)) {

             JOptionPane.showMessageDialog(
                 this,
                 "비밀번호는 영문·숫자만 4~12자로 입력해주세요.\n"
                 + "특수문자, 한글, 공백은 사용할 수 없습니다."
             );

             return;
         }


            // 비밀번호 일치 검사
            if (!Arrays.equals(password, confirm)) {

                JOptionPane.showMessageDialog(
                    this,
                    "비밀번호 확인이 일치하지 않습니다."
                );

                return;
            }

            // 비밀번호는 출력하지 않음
            System.out.println(
                "[GUI] 회원가입 요청: " + nickname
            );

            // 서버에 회원가입 요청
            mainFrame.register(
                nickname,
                new String(password)
            );

        } finally {

            Arrays.fill(password, '\0');
            Arrays.fill(confirm, '\0');
        }
    }

    // 입력창 초기화
    public void clearFields() {

        nicknameField.setText("");
        passwordField.setText("");
        confirmField.setText("");
    }

    // 요청 중 중복 입력 방지
    public void setBusy(boolean busy) {

        nicknameField.setEnabled(!busy);
        passwordField.setEnabled(!busy);
        confirmField.setEnabled(!busy);

        registerButton.setEnabled(!busy);
        backButton.setEnabled(!busy);

        
    }
}
