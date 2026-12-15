package bot;

import java.util.List;

/*
 * 봇 두뇌와 몸(BotClient)이 주고받는 약속 (6주차, 최예린·조현규)
 *
 * 몸은 서버 메시지를 받으면 여기 메서드를 부르고, 돌려받은 값을 그대로 서버에 보낸다.
 * 모든 메서드는 실패해도 예외 없이 바로 쓸 수 있는 값을 돌려준다 (LLM이 안 되면 대체 두뇌가 답한다).
 */
public interface AIBrain {

    // /ROLE|역할|단어 를 받았을 때. role은 CITIZEN / LIAR / SPY, 라이어면 카테고리가 들어온다
    void onRole(String role, String wordOrCategory);

    // /SPEECH, /CHAT 으로 누가 무슨 말을 했는지 (봇 자신의 말도 들어와도 된다)
    void onSpeech(String nickname, String text);

    int pickCard(List<Integer> remaining);

    // 내 차례 설명 한 문장 (100자 이내)
    String speak();

    // 자유 토론 한마디. 라운드에 한 번만 부르는 것을 전제로 투표할 사람도 이때 같이 정해 둔다
    String chat();

    String vote(List<String> candidates);

    // 라이어로 지목됐을 때 제시어 추측
    String guessWord();

    // 게임이 끝나면 부른다
    void reset();
}
