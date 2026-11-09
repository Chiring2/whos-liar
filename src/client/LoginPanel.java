
package client;

import java.awt.*;
import javax.swing.*;

public class LoginPanel extends JPanel {

    private JTextField nicknameField;
    private JPasswordField passwordField;
    private JButton loginButton;

    // 로그인 화면 생성자
    public LoginPanel(MainFrame mainFrame) {

        setLayout(new GridBagLayout());

        // 로그인 입력 영역
        JPanel formPanel = new JPanel();
        formPanel.setLayout(
            new BoxLayout(formPanel, BoxLayout.Y_AXIS)
        );
        formPanel.setPreferredSize(new Dimension(300, 300));

        // 게임 제목
        JLabel titleLabel = new JLabel("WHO'S LIAR?");
        titleLabel.setFont(
            new Font("SansSerif", Font.BOLD, 28)
        );
        titleLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        // 닉네임 입력
        JLabel nicknameLabel = new JLabel("닉네임");

        nicknameField = new JTextField();
        nicknameField.setMaximumSize(
            new Dimension(300, 35)
        );

        // 비밀번호 입력
        JLabel passwordLabel = new JLabel("비밀번호");

        passwordField = new JPasswordField();
        passwordField.setMaximumSize(
            new Dimension(300, 35)
        );

        // 로그인 버튼
        loginButton = new JButton("로그인");
        loginButton.setAlignmentX(Component.CENTER_ALIGNMENT);

        // 로그인 버튼 클릭 이벤트
        loginButton.addActionListener(e -> {

            String nickname = nicknameField.getText().trim();
            String password =
                new String(passwordField.getPassword());

            // 입력값 확인
            if (nickname.isEmpty() || password.isEmpty()) {

                JOptionPane.showMessageDialog(
                    this,
                    "닉네임과 비밀번호를 입력해주세요."
                );

                return;
            }

            // 서버에 실제 로그인 요청
            mainFrame.login(nickname, password);
        });

        // 컴포넌트 배치
        formPanel.add(titleLabel);
        formPanel.add(Box.createVerticalStrut(30));

        formPanel.add(nicknameLabel);
        formPanel.add(nicknameField);
        formPanel.add(Box.createVerticalStrut(15));

        formPanel.add(passwordLabel);
        formPanel.add(passwordField);
        formPanel.add(Box.createVerticalStrut(25));

        formPanel.add(loginButton);

        add(formPanel);
    }

    // 서버 연결 중 버튼과 입력창 제어
    public void setBusy(boolean busy) {

        // 접속 중에는 입력 및 로그인 버튼 비활성화
        loginButton.setEnabled(!busy);
        nicknameField.setEnabled(!busy);
        passwordField.setEnabled(!busy);

        // 버튼 글자 변경
        loginButton.setText(
            busy ? "접속 중..." : "로그인"
        );
    }
}
