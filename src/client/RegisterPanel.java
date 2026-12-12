package client;

import java.util.Arrays;

import javax.swing.JButton;
import javax.swing.JPasswordField;
import javax.swing.JTextField;

import common.Protocol;

/**
 * 회원가입 화면. (6주차) 로그인과 같은 서류철 모양으로 바꾸고, 오른쪽 서류만 넘겨서 두 화면을 오가게 했다.
 * 입력 검사 규칙은 예전 그대로이고, 틀리면 알림창 대신 해당 칸을 빨갛게 표시한다.
 */
public class RegisterPanel extends PaperFormPanel {

    private static final int NICKNAME = 0;
    private static final int PASSWORD = 1;
    private static final int CONFIRM = 2;

    private final JTextField nicknameField;
    private final JPasswordField passwordField;
    private final JPasswordField confirmField;

    private final JButton registerButton;
    private final JButton backButton;

    public RegisterPanel(MainFrame mainFrame) {
        this(mainFrame, new JTextField(), new JPasswordField(), new JPasswordField());
    }

    // 부모 생성자에 입력칸을 넘겨야 해서 칸을 먼저 만들어 받는다.
    private RegisterPanel(MainFrame mainFrame, JTextField nickname, JPasswordField password, JPasswordField confirm) {
        super("CASE FILE · 신원 등록", "신원 등록", "새 요원의 신원을 수사 기록에 올립니다",
            new String[] {"요원명", "암호", "암호 확인"},
            new String[] {"NICKNAME", "PASSWORD", "CONFIRM"},
            new String[] {"※ 요원명: 2~8자", "※ 암호: 영문·숫자 4~12자 (기호·한글·공백 불가)"},
            "등 록", "REGISTERED",
            nickname, password, confirm);
        nicknameField = nickname;
        passwordField = password;
        confirmField = confirm;
        passwordField.setEchoChar('•');
        confirmField.setEchoChar('•');

        registerButton = addMainButton("가입하기");
        backButton = addFooterLink("이미 등록하셨나요?", "로그인");

        registerButton.addActionListener(e -> submitRegister(mainFrame));
        confirmField.addActionListener(e -> registerButton.doClick());
        backButton.addActionListener(e -> mainFrame.showLogin());
    }

    // 회원가입 요청
    private void submitRegister(MainFrame mainFrame) {
        String nickname = nicknameField.getText().trim();
        char[] password = passwordField.getPassword();
        char[] confirm = confirmField.getPassword();

        try {
            if (nickname.isEmpty()) {
                showError("닉네임을 입력해주세요.", NICKNAME);
                return;
            }
            if (password.length == 0) {
                showError("비밀번호를 입력해주세요.", PASSWORD);
                return;
            }
            // 서버도 같은 규칙으로 막지만, 보내기 전에 알려 주면 바로 고칠 수 있다.
            if (!new String(password).matches(Protocol.PW_PATTERN)) {
                showError("비밀번호는 영문·숫자 4~12자로 입력해주세요.", PASSWORD);
                return;
            }
            if (!Arrays.equals(password, confirm)) {
                showError("비밀번호 확인이 일치하지 않습니다.", CONFIRM);
                return;
            }

            // 비밀번호는 출력하지 않음
            System.out.println("[GUI] 회원가입 요청: " + nickname);
            mainFrame.register(nickname, new String(password));

        } finally {
            Arrays.fill(password, '\0');
            Arrays.fill(confirm, '\0');
        }
    }

    /** 서버가 거절했거나 연결이 안 됐을 때. 서버 문구에 비밀번호가 들어 있으면 암호 칸, 아니면 요원명 칸을 표시한다. */
    public void showError(String message) {
        showError(message, message.contains("비밀번호") ? PASSWORD : NICKNAME);
    }

    /** 가입 성공 시 "등록" 도장을 찍고, 잠깐 보여 준 다음 로그인 화면으로 넘긴다. */
    public void playSuccess(Runnable afterStamp) {
        registerButton.setText("등록 완료");
        playStamp(afterStamp);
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
        registerButton.setText(busy ? "등록 중..." : "가입하기");
    }
}
