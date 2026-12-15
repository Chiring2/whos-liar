package bot;

/*
 * 봇 두뇌 만들기 (6주차, 최예린)
 * BotClient는 이것만 부르면 된다. api_key.txt가 있으면 Gemini 두뇌, 없으면 대체 두뇌.
 */
public class BrainFactory {

    public static final String KEY_FILE = "api_key.txt";   // 서버를 켜는 폴더(프로젝트 최상위)에 둔다. 깃허브에 올리지 않는다

    private static GeminiClient shared;
    private static boolean loaded;

    public static AIBrain create(String myNick) {
        GeminiClient client = sharedClient();
        return client == null ? new SimpleBrain(myNick) : new GeminiBrain(myNick, client);
    }

    // 봇마다 따로 만들면 요청 간격을 지킬 수 없어서 하나를 같이 쓴다
    private static synchronized GeminiClient sharedClient() {
        if (!loaded) {
            shared = GeminiClient.fromKeyFile(KEY_FILE);
            loaded = true;
            System.out.println(shared == null
                    ? "[봇 두뇌] " + KEY_FILE + " 없음, 대체 두뇌로 움직입니다"
                    : "[봇 두뇌] Gemini 사용 (" + shared.model() + ")");
        }
        return shared;
    }
}
