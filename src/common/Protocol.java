package common;

/*
 * 서버와 클라이언트가 같이 쓰는 프로토콜 상수 모음
 * 명령어 문자열을 코드 곳곳에 직접 쓰지 말고 반드시 여기 상수를 쓴다.
 * 메시지 형식: /명령어|값1|값2  (한 줄 = 메시지 하나, readLine()/println()으로 주고받음)
 */
public class Protocol {

    // ===== 기본 설정 =====
    public static final int PORT = 5000;
    public static final String SEP = "|";          // 값 구분자
    public static final String SEP_REGEX = "\\|";  // split용 (| 는 정규식 특수문자라 이스케이프 필요)
    public static final String ENCODING = "UTF-8";
    public static final int MAX_TEXT = 100;        // 채팅·발언 최대 길이
    public static final int MAX_LINE = 500;        // 클라이언트가 보내는 한 줄(메시지)의 최대 길이. 넘으면 서버가 연결을 끊음
    public static final String LIST_SEP = ",";     // 목록 구분 (닉1,닉2)
    public static final String ROOM_SEP = ";";     // 방 목록 구분 (방1;방2)
    public static final String SCORE_SEP = ":";    // 닉네임:점수
    public static final String NONE = "NONE";      // 투표 동점 표시용 예약어 (닉네임으로 사용 불가)
    // 닉네임 허용 문자: 한글 자음·모음(ㄱ~ㅎ, ㅏ~ㅣ), 한글 완성형(가~힣), 영문, 숫자. 클라이언트에서 미리 검사할 때도 사용
    public static final String NICK_PATTERN = "[\\u3131-\\u3163\\uAC00-\\uD7A3a-zA-Z0-9]+";
    // 비밀번호 규칙 (2주차 회의): 영문·숫자만 4~12자 (섞는 방식은 자유, 기호·한글·공백 불가)
    public static final String PW_PATTERN = "[A-Za-z0-9]{4,12}";

    // ===== 회원가입 (2주차) =====
    public static final String REGISTER = "/REGISTER";            // C→S  /REGISTER|닉네임|비밀번호
    public static final String REGISTER_OK = "/REGISTER_OK";      // S→C  /REGISTER_OK
    public static final String REGISTER_FAIL = "/REGISTER_FAIL";  // S→C  /REGISTER_FAIL|사유

    // ===== 로그인 =====
    public static final String LOGIN = "/LOGIN";             // C→S  /LOGIN|닉네임|비밀번호 (가입한 닉네임만)
    public static final String LOGIN_OK = "/LOGIN_OK";       // S→C  /LOGIN_OK|닉네임
    public static final String LOGIN_FAIL = "/LOGIN_FAIL";   // S→C  /LOGIN_FAIL|사유

    // ===== 로비 =====
    public static final String ROOM_LIST = "/ROOM_LIST";           // C→S  /ROOM_LIST,  S→C  /ROOM_LIST|방1;방2;...
    public static final String ROOM_CREATE = "/ROOM_CREATE";       // C→S  /ROOM_CREATE|제목|최대인원|라운드|제한시간|모드|비밀번호
    public static final String ROOM_JOIN = "/ROOM_JOIN";           // C→S  /ROOM_JOIN|방번호|비밀번호
    public static final String ROOM_JOIN_OK = "/ROOM_JOIN_OK";     // S→C  /ROOM_JOIN_OK|방번호
    public static final String ROOM_JOIN_FAIL = "/ROOM_JOIN_FAIL"; // S→C  /ROOM_JOIN_FAIL|사유

    // ===== 대기실 =====
    public static final String ROOM_INFO = "/ROOM_INFO";           // S→방  /ROOM_INFO|제목|최대인원|라운드|제한시간|모드|방장
    public static final String PLAYERS = "/PLAYERS";               // S→방  /PLAYERS|닉1,닉2,...
    public static final String PLAYER_AVATARS = "/PLAYER_AVATARS"; // S→방  /PLAYER_AVATARS|닉1:번호,닉2:번호,... (/PLAYERS 바로 뒤, 6주차)
    public static final String ROOM_LEAVE = "/ROOM_LEAVE";         // C→S  /ROOM_LEAVE
    public static final String ROOM_LEFT = "/ROOM_LEFT";           // S→C  /ROOM_LEFT
    public static final String BACK_TO_ROOM = "/BACK_TO_ROOM";   // C→S  최종 순위 확인 후 대기실 복귀 (서버: ClientHandler.handleBackToRoom → Room.backToRoom)
    public static final String CHAT = "/CHAT";                     // C→S  /CHAT|내용,  S→방  /CHAT|닉네임|내용

    // ===== AI 봇 (6주차, 현규 몸 · 예린 두뇌) =====
    public static final String BOT_ADD = "/BOT_ADD";               // C→S  /BOT_ADD                (방장만, 대기실에서, 빈 자리가 있을 때)
    public static final String BOT_REMOVE = "/BOT_REMOVE";         // C→S  /BOT_REMOVE|봇닉네임     (방장만, 대기실에서)
    public static final String BOT_LOGIN = "/BOT_LOGIN";           // 봇→S /BOT_LOGIN|봇닉네임|토큰|방번호 (서버가 띄운 봇만 씀. 토큰은 서버가 켜질 때 만든 비밀 값)
    public static final String BOT_PREFIX = "봇탐정";               // 봇 닉네임 앞부분 (봇탐정1, 봇탐정2, ...). 사람은 이 이름으로 가입·변경할 수 없다
    public static final String SYSTEM = "/SYSTEM";                 // S→방  /SYSTEM|내용
    public static final String GAME_START = "/GAME_START";         // C→S  /GAME_START (방장, 3명 이상, WAIT)

    // ===== 게임 진행 =====
    public static final String COUNTDOWN = "/COUNTDOWN";           // S→방  /COUNTDOWN|초 (0이면 취소)
    public static final String ROUND = "/ROUND";                   // S→방  /ROUND|현재|총|닉1:점수,닉2:점수
    public static final String CARD_START = "/CARD_START";
    public static final String CARD_PICK = "/CARD_PICK";
    public static final String CARD_TAKEN = "/CARD_TAKEN";         // S→방  /CARD_TAKEN|카드번호|닉네임
    public static final String ROLE = "/ROLE";                     // S→1명 /ROLE|CITIZEN|제시어, /ROLE|LIAR|카테고리, /ROLE|SPY|제시어 (4주차)
    public static final String TURN = "/TURN";                     // S→방  /TURN|닉네임|제한시간
    public static final String SPEAK = "/SPEAK";
    public static final String SPEECH = "/SPEECH";                 // S→방  /SPEECH|닉네임|내용
    public static final String FREE_CHAT = "/FREE_CHAT";
    public static final String VOTE_START = "/VOTE_START";         // S→방  /VOTE_START|제한시간|ANON (4주차 재투표: 끝에 |후보1,후보2)
    public static final String VOTE = "/VOTE";                     // C→S  /VOTE|닉네임
    public static final String VOTE_STATUS = "/VOTE_STATUS";
    public static final String VOTE_RESULT = "/VOTE_RESULT";       // S→방  /VOTE_RESULT|닉1:표수,닉2:표수 (3주차 추가: 투표가 끝나면 사람별 득표수, 표 많은 순)
    public static final String REVEAL = "/REVEAL";                 // S→방  /REVEAL|닉네임|득표수|정체 (정체 LIAR/CITIZEN/SPY, 동점이면 NONE)
    public static final String GUESS_START = "/GUESS_START";       // S→방  /GUESS_START|라이어닉네임|제한시간
    public static final String GUESS = "/GUESS";
    public static final String ROUND_RESULT = "/ROUND_RESULT";     // S→방  /ROUND_RESULT|승리팀|라이어|제시어|닉:+점수,…|라이어가받은단어|스파이|라이어의답 (4주차: 받은단어·스파이 칸 추가, 해당 모드가 아니면 빈 값 / 12/17: 라이어의 답 칸 추가, 답을 안 냈으면 빈 값)
    public static final String GAME_OVER = "/GAME_OVER";

    // ===== 마이페이지 (5주차, 노션 초안 기준. 회의에서 이름이 바뀌면 여기만 고친다) =====
    // C→S 요청은 로비에서만 받는다 (방·게임 중이면 /ERROR). S→C 알림은 어디에 있든 보낸다
    public static final String RECORD_REQ = "/RECORD_REQ";            // C→S  /RECORD_REQ
    public static final String RECORD = "/RECORD";                    // S→C  /RECORD|게임수|승리수|라이어승리수 (승률은 화면에서 계산)
    public static final String NICK_CHANGE = "/NICK_CHANGE";          // C→S  /NICK_CHANGE|새닉네임|현재비밀번호
    public static final String NICK_CHANGE_OK = "/NICK_CHANGE_OK";    // S→C  /NICK_CHANGE_OK|새닉네임
    public static final String NICK_CHANGE_FAIL = "/NICK_CHANGE_FAIL";// S→C  /NICK_CHANGE_FAIL|사유
    public static final String AVATAR = "/AVATAR";                    // C→S  /AVATAR|번호 (1~AVATAR_COUNT)
    public static final String AVATAR_OK = "/AVATAR_OK";              // S→C  /AVATAR_OK|번호
    public static final String FRIEND_ADD = "/FRIEND_ADD";            // C→S  /FRIEND_ADD|닉네임
    public static final String FRIEND_ADD_OK = "/FRIEND_ADD_OK";      // S→C  /FRIEND_ADD_OK|닉네임 (요청을 보냄)
    public static final String FRIEND_REQUEST = "/FRIEND_REQUEST";    // S→C  /FRIEND_REQUEST|보낸사람 (접속 중인 상대에게 바로 알림)
    public static final String FRIEND_ACCEPT = "/FRIEND_ACCEPT";      // C→S  /FRIEND_ACCEPT|보낸사람
    public static final String FRIEND_REJECT = "/FRIEND_REJECT";      // C→S  /FRIEND_REJECT|보낸사람
    public static final String FRIEND_REMOVE = "/FRIEND_REMOVE";      // C→S  /FRIEND_REMOVE|닉네임
    public static final String FRIEND_LIST = "/FRIEND_LIST";          // C→S  /FRIEND_LIST
                                                                      // S→C  /FRIEND_LIST|닉:ON,닉:OFF,…|받은요청1,받은요청2,…
    public static final String ON = "ON";
    public static final String OFF = "OFF";
    public static final int AVATAR_COUNT = 8;                         // 기본 프로필 그림 수 (번호만 저장)

    // ===== 공통 =====
    public static final String ERROR = "/ERROR";                   // S→C  /ERROR|메시지

    // ===== 값 =====
    public static final String CITIZEN = "CITIZEN";
    public static final String LIAR = "LIAR";
    public static final String SPY = "SPY";        // 역할·정체 값이자 승리팀 값(스파이 적발), 게임 모드 값 (4주차)
    public static final String VOID = "VOID";      // 승리팀 값: 재투표까지 동점이라 라운드 무효 (4주차)

    // 게임 모드 (/ROOM_CREATE, /ROOM_INFO의 모드 칸)
    public static final String MODE_NORMAL = "NORMAL";
    public static final String MODE_FOOL = "FOOL";
    public static final String MODE_SPY = SPY;

    // 명령어별 값 개수·의미는 docs/WhosLiar_Protocol.md 참고

    /*
     * 메시지를 정해진 개수로 나눈다. 메시지는 반드시 이 함수로만 나눈다.
     * 개수를 제한하기 때문에 마지막 값(채팅 내용 등)에 | 가 섞여 있어도 잘리지 않는다.
     * 예) split("/CHAT|안녕|하세요", 2) → ["/CHAT", "안녕|하세요"]
     *
     * 개수를 제한하면 끝이 빈 값이어도 배열 길이가 유지된다.
     * 예) split("/ROOM_JOIN|1|", 3) → ["/ROOM_JOIN", "1", ""]
     */
    public static String[] split(String line, int count) {
        return line.split(SEP_REGEX, count);
    }

    // 명령어(맨 앞 값)만 꺼낸다. 예) "/LOGIN|현규|1234" → "/LOGIN" 
    public static String command(String line) {
        return split(line, 2)[0];
    }

    // 값들을 | 로 이어서 메시지 한 줄로 만든다. 예) make(LOGIN_OK, "현규") → "/LOGIN_OK|현규" 
    public static String make(String cmd, String... values) {
        StringBuilder sb = new StringBuilder(cmd);
        for (String v : values) {
            sb.append(SEP).append(v);
        }
        return sb.toString();
    }

    //자유 입력(채팅·발언)을 정리한다. 줄바꿈 제거 + 최대 길이로 자르기
    public static String clean(String text) {
        String t = text.replace("\r", " ").replace("\n", " ").trim();
        if (t.length() > MAX_TEXT) {
            t = t.substring(0, MAX_TEXT);
        }
        return t;
    }
}
