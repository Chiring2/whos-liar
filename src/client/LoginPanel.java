
package client;

import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;

public class LoginPanel extends JPanel {

    private final JTextField serverField;
    private final JTextField nicknameField;
    private final JPasswordField passwordField;
    private final JButton loginButton;
    private final JButton registerButton;

    public LoginPanel(MainFrame mainFrame) {

        // 폼 전체를 창 중앙에 배치
        setLayout(new GridBagLayout());

        JPanel formPanel = new JPanel(new GridBagLayout());
        formPanel.setBorder(new EmptyBorder(20, 25, 20, 25));

        // 제목
        JLabel titleLabel = new JLabel(
            "WHO'S LIAR?", SwingConstants.CENTER
        );
        titleLabel.setFont(
            new Font("SansSerif", Font.BOLD, 28)
        );

        // 서버 주소 (다른 컴퓨터의 서버에 접속할 때 IP를 입력, 같은 컴퓨터면 localhost)
        JLabel serverLabel = new JLabel(
            "서버 주소", SwingConstants.CENTER
        );

        serverField = new JTextField("localhost", 26);
        serverField.setPreferredSize(
            new Dimension(460, 38)
        );

        // 닉네임
        JLabel nicknameLabel = new JLabel(
            "닉네임", SwingConstants.CENTER
        );

        nicknameField = new JTextField(26);
        nicknameField.setPreferredSize(
            new Dimension(460, 38)
        );

        // 비밀번호
        JLabel passwordLabel = new JLabel(
            "비밀번호", SwingConstants.CENTER
        );

        passwordField = new JPasswordField(26);
        passwordField.setPreferredSize(
            new Dimension(460, 38)
        );

        // 입력 규칙
        JLabel ruleLabel = new JLabel(
            "<html><center>"
            + "닉네임: 한글(자음·모음 포함)·영문·숫자 2~8자 (NONE 불가, 대소문자 구분)"
            + "<br>비밀번호: 영문·숫자 4~12자"
            + "</center></html>",
            SwingConstants.CENTER
        );

        ruleLabel.setFont(
            new Font("SansSerif", Font.PLAIN, 12)
        );

        // 버튼
        loginButton = new JButton("로그인");
        registerButton = new JButton("회원가입");

        // 로그인 버튼
        loginButton.addActionListener(
            e -> submitLogin(mainFrame)
        );

        // Enter 키 로그인
        nicknameField.addActionListener(
            e -> loginButton.doClick()
        );

        passwordField.addActionListener(
            e -> loginButton.doClick()
        );

        // 회원가입 화면 이동 (입력한 서버 주소를 회원가입에도 쓰도록 저장)
        registerButton.addActionListener(e -> {
            mainFrame.setServerHost(serverField.getText());
            mainFrame.showRegister();
        });

        // 화면 배치
        addRow(formPanel, titleLabel, 0, 0, 25);

        addRow(formPanel, serverLabel, 1, 0, 3);
        addRow(formPanel, serverField, 2, 0, 14);

        addRow(formPanel, nicknameLabel, 3, 0, 3);
        addRow(formPanel, nicknameField, 4, 0, 14);

        addRow(formPanel, passwordLabel, 5, 0, 3);
        addRow(formPanel, passwordField, 6, 0, 16);

        addRow(formPanel, ruleLabel, 7, 0, 20);

        addRow(formPanel, centerButton(loginButton), 8, 0, 8);
        addRow(formPanel, centerButton(registerButton), 9, 0, 0);

        add(formPanel);
    }

    // 모든 요소를 같은 가로 기준으로 배치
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

    // 버튼 중앙 정렬
    private static JPanel centerButton(JButton button) {

        JPanel panel = new JPanel(
            new FlowLayout(FlowLayout.CENTER, 0, 0)
        );

        panel.add(button);
        return panel;
    }

    // 서버 로그인 요청
    private void submitLogin(MainFrame mainFrame) {

        String nickname = nicknameField.getText().trim();
        String password = new String(
            passwordField.getPassword()
        );

        if (nickname.isEmpty() || password.isEmpty()) {

            JOptionPane.showMessageDialog(
                this,
                "닉네임과 비밀번호를 입력해주세요."
            );

            return;
        }

        mainFrame.setServerHost(serverField.getText());
        mainFrame.login(nickname, password);
    }

    // 회원가입 완료 후 닉네임 표시
    public void setNickname(String nickname) {

        nicknameField.setText(nickname);
        passwordField.setText("");
    }

    // 서버 요청 중 입력 방지
    public void setBusy(boolean busy) {

        serverField.setEnabled(!busy);
        nicknameField.setEnabled(!busy);
        passwordField.setEnabled(!busy);

        loginButton.setEnabled(!busy);
        registerButton.setEnabled(!busy);

        loginButton.setText(
            busy ? "접속 중..." : "로그인"
        );
    }
}
