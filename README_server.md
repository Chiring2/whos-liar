# Who's Liar 서버 개발 기록

서버·계정·마이페이지를 만들면서 주차별로 정리한 기록입니다. 게임 소개와 실행 방법은 [`README.md`](README.md), 통신 규약은 [`docs/WhosLiar_Protocol.md`](docs/WhosLiar_Protocol.md)를 봅니다. "서버 GUI"부터 아래의 주차별 내용은 만들 당시의 기록이라 그때 기준으로 적혀 있습니다.

## 서버 폴더 구조 (최종)

```
src/common/Protocol.java        서버·클라이언트 공용 상수 (명령어, 포트, 구분자, split)
src/server/Server.java          서버 본체: 접속 받기(accept), 접속자·방 목록, 봇 실행, 로비 방 목록 자동 전송
src/server/ServerFrame.java     서버 GUI: 로그 창, 접속자 목록, 시작/종료 버튼
src/server/ServerListener.java  서버 → 화면 알림 약속 (로그, 접속자 목록, 실행 상태)
src/server/ClientHandler.java   접속 1개당 스레드 1개, 받은 메시지 처리 (로그인, 방, 채팅, 게임, 봇, 마이페이지)
src/server/Room.java            방: 참가자, 방장, 설정, 대기/게임 상태
src/server/RoomState.java       WAIT / PLAY
src/server/Countdown.java       게임 시작 카운트다운 (5→1초)
src/server/Game.java            방마다 게임 진행 스레드 (카드 → 발언 → 자유 채팅 → 투표 → 정체 공개 → 정답 → 결과)
src/server/GamePhase.java       게임 단계
src/server/GameRules.java       제시어(words.txt), 라이어·스파이 배정, 투표 집계, 모드별 승패·점수 계산
src/server/Player.java          방 안의 플레이어 (봇 여부 포함)
src/server/Account.java         계정 하나
src/server/AccountManager.java  회원가입·로그인, 전적·프로필·친구 저장 (accounts.txt, friends.txt)
src/bot/                        AI 봇 (BotClient 접속, AIBrain 두뇌)
src/client/                     클라이언트 GUI
src/test/                       자동 테스트, TestClient(콘솔 클라이언트), LoadServer·LoadTest(부하 테스트)
```

## 컴파일과 실행 (명령 프롬프트, 프로젝트 최상위 폴더에서)

```
javac -encoding UTF-8 -d out src\common\*.java src\server\*.java src\client\*.java src\client\anim\*.java src\bot\*.java src\test\*.java
java -cp out server.ServerFrame     (서버 GUI, "서버 시작" 버튼을 눌러야 켜짐)
java -cp out server.Server          (GUI 없이 콘솔로 바로 실행)
java -cp out client.MainFrame       (클라이언트)
```

이클립스: `server/ServerFrame.java` 우클릭 → Run As → Java Application → "서버 시작" 클릭

## 서버 GUI (2주차, 조현규)

- **서버 시작:** 새 Server를 만들고 별도 스레드에서 실행 (accept() 대기 때문에 화면이 멈추지 않게)
- **서버 종료:** 서버 소켓을 닫아 accept()를 깨우고, 접속한 모든 클라이언트를 끊음. 다시 시작 가능
- **로그 창:** 콘솔에 찍히던 로그가 그대로 보임 (비밀번호는 ****)
- **접속자 목록:** 로그인한 닉네임과 인원 수, 로그인·종료 때마다 갱신
- 포트 5000이 이미 쓰이고 있으면 로그에 "서버 시작 실패"가 뜨고 시작 버튼이 다시 켜짐
- 창을 닫으면 서버도 정상 종료

다른 명령 프롬프트 창을 열어서 테스트 클라이언트 실행 (여러 개 띄워도 됨):

```
java -cp out test.TestClient
```

입력 예시:

```
/LOGIN|현규|1234
/ROOM_LIST
/quit
```

## 1주차 구현 범위

| 일차 | 내용 | 상태 |
| --- | --- | --- |
| 3일차 | ServerSocket(5000), 클라이언트별 스레드 | 완료 |
| 4일차 | 메시지 파서(switch), 접속자 목록(ConcurrentHashMap) | 완료 |
| 5일차 | 브로드캐스트 뼈대, 접속 종료 처리, 예외 처리 | 완료 |
| 6일차 | 예린 AccountManager 연결 | 완료 |

## 동작 확인한 것

- 로그인 전 /LOGIN 외 명령 → `/ERROR|로그인이 필요합니다`
- 닉네임·비밀번호 형식 검사는 회원가입 때만 한다 (닉네임 한글·영문·숫자 2~8자, NONE 금지, 비밀번호 영문·숫자 4~12자) → `/REGISTER_FAIL|사유`
- 같은 닉네임 중복 접속 → `/LOGIN_FAIL|이미 접속 중` (5개 동시 접속에서도 1개만 성공)
- 접속 종료(정상 종료, 강제 끊김) 후 같은 닉네임으로 다시 로그인 가능
- /ROOM_LIST → 방이 없으므로 `/ROOM_LIST|`

## 회원가입 서버 처리 (2주차, 조현규)

- `/REGISTER|닉네임|비밀번호` → 규칙 검사 후 `AccountManager.register()` → `/REGISTER_OK` 또는 `/REGISTER_FAIL|사유`
- `/LOGIN`은 가입한 닉네임만 가능 (자동 등록 없음). 없는 닉네임 → `/LOGIN_FAIL|존재하지 않는 닉네임입니다`
- 로그인 전에도 `/REGISTER`는 받음. 로그인한 뒤 `/REGISTER`는 `/ERROR|이미 로그인했습니다`
- 규칙: 닉네임 `Protocol.NICK_PATTERN` 2~8자, NONE 불가 / 비밀번호 `Protocol.PW_PATTERN` (영문·숫자만 4~12자)
- 규칙 검사는 가입할 때만. 로그인은 빈 값만 확인하고 AccountManager에 맡김
- 로그에는 `/REGISTER|닉|****`처럼 비밀번호를 가림
- `AccountManager.register()` / `login()`: 조현규 임시 구현 → 최예린 확인·정리 완료 (기존 `checkAccount()` 삭제)

회원가입 화면이 나오기 전 테스트: TestClient에서 `/REGISTER|현규|ab12` 입력 후 GUI로 로그인

## 계정·로그인 (최예린)

```
src/server/Account.java          계정 하나 (닉네임, 솔트, 비밀번호 해시)
src/server/AccountManager.java   회원가입(register)·로그인 확인(login), accounts.txt 저장·불러오기
src/test/AccountManagerTest.java AccountManager 단독 테스트
```

- `/REGISTER` → `AccountManager.register()`, `/LOGIN` → `AccountManager.login()` 호출 (성공 null, 실패 사유)
- 실패 사유 문자열은 `AccountManager.ERR_*` 상수로 모아둠
- 형식 검사·중복 접속 검사는 서버(ClientHandler, `addOnline()`), 계정 파일과 비밀번호 검증은 AccountManager가 맡는다
- `accounts.txt`는 서버를 실행한 폴더에 생기며 깃에 올리지 않는다 (.gitignore)

단독 테스트: `java -cp out test.AccountManagerTest` (회원가입·로그인·대소문자·솔트·로그인 실패 제한, 28개 항목)

비밀번호 규칙이 바뀌어서(영문·숫자만 4~12자) 예전 `accounts.txt`의 계정은 새로 가입하는 게 좋다. 테스트 전에 파일을 지우고 시작할 것.

## 2주차 전 정리 (최예린)

계정·서버 보안
- **솔트:** 계정마다 랜덤 솔트를 붙여서 SHA-256 해시를 저장한다. 같은 비밀번호도 저장값이 달라진다. 계정 파일 형식은 `닉네임:솔트:해시값`. 솔트가 없던 옛날 줄(`닉네임:해시값`)은 지원하지 않고 읽을 때 무시한다 (서버 로그에 개수가 찍힘). 옛날 `accounts.txt`는 지우고 새로 가입할 것
- **로그인 실패 제한:** 같은 닉네임으로 비밀번호를 5번 연속 틀리면 30초 동안 로그인이 막힌다 (맞는 비밀번호도 거절). 로그인에 성공하면 실패 횟수가 초기화된다. 없는 닉네임은 기록하지 않는다
- **한 줄 길이 제한:** 클라이언트가 보내는 한 줄은 최대 500자(`Protocol.MAX_LINE`). 넘으면 서버가 `/ERROR|메시지가 너무 깁니다 (최대 500자)`를 보내고 연결을 끊는다
- **닉네임 대소문자 구분:** `Abc`와 `abc`는 서로 다른 계정이다 (그대로 유지, 테스트 15~19번)

2주차 준비
- `ClientHandler`의 `currentRoom`, `player`를 `volatile`로 바꿈 (다른 스레드가 방을 읽을 수 있으므로)
- 방 번호는 `Server.issueRoomId()`로 받는다 (`incrementAndGet()`이라 첫 방이 1번)
- 클라이언트: 서버가 `/ERROR`를 보내도 로그인 후에는 연결을 끊지 않고 안내창만 띄운다 (`MainFrame`)
- 클라이언트: 로그인 화면에서 서버 주소(IP)를 입력할 수 있다. 같은 컴퓨터면 `localhost` 그대로 두면 된다

## 5주차 마이페이지 데이터 (최예린)

조현규 임시 `MyPageStore`(메모리 전용)를 지우고 `AccountManager`로 옮겼다. 서버 연결 코드는 그대로 두고 부르는 대상만 바꿈.

- **전적:** `/RECORD_REQ` → `getRecord()` 값을 `/RECORD|게임수|승리수|라이어승리수`로 보냄
- **닉네임 변경:** `changeNickname(옛닉, 비밀번호, 새닉)`
  - 형식 검사는 가입과 같은 `AccountManager.checkNicknameFormat()` (가입 검사도 이걸 쓰도록 바꿈, 문구 그대로)
  - 비밀번호 확인은 `login()`을 그대로 써서 5번 틀리면 30초 잠금도 똑같이 걸림
  - 계정(솔트·해시)·전적·프로필·친구·받은/보낸 요청을 새 닉네임으로 옮기고 두 파일 모두 저장. 저장 실패 시 메모리도 되돌림
  - 같은 닉네임으로 동시에 가입·변경: `register()`와 `changeNickname()`이 같은 잠금(synchronized)이라 하나만 성공. 접속 중인 닉네임은 서버가 접속자 목록에 먼저 잡아 둠(`reserveNickname`)
- **프로필:** `getAvatar()` / `setAvatar()`. 계정 파일 7번째 칸. 예전 6칸(4주차)·3칸(3주차) 줄은 1번으로 읽음. 로그인 직후 서버가 `/AVATAR_OK|번호`를 보내서 다시 로그인해도 고른 그림이 보임
- **친구:** `requestFriend / acceptFriend / rejectFriend / removeFriend / friendsOf / requestsTo / requestsFrom`
  - 거절: 없는 닉네임, 나 자신, 이미 친구, 이미 보낸 요청
  - 서로 요청(A→B 후 B→A)이면 바로 친구
  - `friends.txt`에 따로 저장 (`F:닉1:닉2` 친구, `R:보낸사람:받은사람` 요청). 오프라인인 사람에게 보낸 요청도 남아 있다가 접속하면 친구 목록의 받은 요청 칸으로 감
  - 없는 계정이 들어 있는 줄은 읽을 때 무시
- `Server(계정파일, 친구파일)` 생성자 추가: 테스트가 실제 `accounts.txt`·`friends.txt`를 건드리지 않게
- `friends.txt`도 `.gitignore`에 추가

테스트
- `java -cp out test.AccountManagerTest` → 113개 (45~113번이 5주차: 프로필, 친구·요청 저장·재시작, 오프라인 요청, 닉네임 변경 후 전적·친구·요청 이전, 동시 가입·변경)
- `java -cp out test.MyPageFlowTest` → 38개 (8번 묶음 추가: 서버 재시작 후 새 닉네임·프로필·친구·오프라인 요청 유지)
