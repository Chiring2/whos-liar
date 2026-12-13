package client;

import javax.swing.JButton;
import javax.swing.JPasswordField;
import javax.swing.JTextField;

/**
 * 로그인 화면. (6주차) 느와르 탐정 테마로 바꾸면서 왼쪽 키아트 + 오른쪽 '사건 서류철' 모양으로 그렸다.
 * 그리는 부분은 PaperFormPanel이 맡고, 여기서는 입력값을 모아 서버로 보내는 일만 한다.
 */
public class LoginPanel extends PaperFormPanel {

    private final JTextField serverField;
    private final JTextField nicknameField;
    private final JPasswordField passwordField;
    private final JButton loginButton;
    private final JButton registerButton;

    public LoginPanel(MainFrame mainFrame) {
        this(mainFrame, new JTextField("localhost"), new JTextField(), new JPasswordField());
    }

    // 부모 생성자에 입력칸을 넘겨야 해서 칸을 먼저 만들어 받는다.
    private LoginPanel(MainFrame mainFrame, JTextField server, JTextField nickname, JPasswordField password) {
        super("CASE FILE · 접속 기록", "신원 조회", "수사에 참여할 요원의 신원을 확인합니다",
            new String[] {"서버 주소", "요원명", "암호"},
            new String[] {"SERVER", "NICKNAME", "PASSWORD"},
            new String[] {"※ 요원명: 2~8자", "※ 암호: 영문·숫자 4~12자"},
            "통 과", "ACCESS GRANTED",
            server, nickname, password);
        serverField = server;
        nicknameField = nickname;
        passwordField = password;
        passwordField.setEchoChar('•');

        loginButton = addMainButton("로그인");
        registerButton = addFooterLink("처음 오셨나요?", "회원가입");

        loginButton.addActionListener(e -> submitLogin(mainFrame));
        nicknameField.addActionListener(e -> loginButton.doClick());
        passwordField.addActionListener(e -> loginButton.doClick());

        // 회원가입 화면 이동 (입력한 서버 주소를 회원가입에도 쓰도록 저장)
        registerButton.addActionListener(e -> {
            mainFrame.setServerHost(serverField.getText());
            mainFrame.showRegister();
        });
    }

    // 서버 로그인 요청
    private void submitLogin(MainFrame mainFrame) {
        String nickname = nicknameField.getText().trim();
        String password = new String(passwordField.getPassword());

        if (nickname.isEmpty() || password.isEmpty()) {
            showError("닉네임과 비밀번호를 입력해주세요.");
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
        loginButton.setText(busy ? "접속 중..." : "로그인");
    }

    /**
     * 실패 이유를 화면 안에 적고 폼을 흔든다.
     * 예전에는 알림창을 띄웠는데, 매번 확인을 눌러야 해서 화면 안에서 알려 주도록 바꿨다.
     */
    public void showError(String message) {
        // 서버가 보내는 실패 이유 문구로 어느 칸이 문제인지 짐작해서 그 칸 밑줄만 빨갛게 한다.
        int field = 2;
        if (message.contains("서버") || message.contains("연결")) {
            field = 0;
        } else if (message.contains("닉네임") && !message.contains("비밀번호")) {
            field = 1;
        }
        showError(message, field);
    }

    /** 로그인 성공 시 "통과" 도장을 찍고, 잠깐 보여 준 다음 다음 화면으로 넘긴다. */
    public void playSuccess(Runnable afterStamp) {
        loginButton.setText("확인 완료");
        playStamp(afterStamp);
    }
}
