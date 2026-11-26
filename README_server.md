# Who's Liar 서버 (1주차, 조현규)

## 폴더 구조

```
docs/                         프로토콜 명세서
src/common/Protocol.java      서버·클라이언트 공용 상수 (명령어, 포트, split)
src/server/Server.java        서버 본체: 접속 받기, 접속자 목록, 브로드캐스트, 시작/종료
src/server/ServerFrame.java   서버 GUI: 로그 창, 접속자 목록, 시작/종료 버튼 (2주차)
src/server/ServerListener.java 서버 → 화면 알림 약속 (로그, 접속자 목록, 실행 상태)
src/server/ClientHandler.java 접속 1개당 스레드 1개, 메시지 처리, 로그인
src/server/Room.java          방 (2주차에 채움)
src/server/RoomState.java     WAIT / PLAY
src/server/Player.java        방 안의 게임 정보 (2~3주차에 채움)
src/client/                   클라이언트 GUI (김지호)
src/test/TestClient.java      GUI 없이 테스트하는 콘솔 클라이언트
```

## 컴파일과 실행 (명령 프롬프트, 프로젝트 최상위 폴더에서)

```
javac -encoding UTF-8 -d out src\common\*.java src\server\*.java src\client\*.java src\test\*.java
java -cp out server.ServerFrame     (서버 GUI, "서버 시작" 버튼을 눌러야 켜짐)
java -cp out server.Server          (GUI 없이 콘솔로 바로 실행)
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

## 게임 규칙·데이터와 로비 자동 갱신 (3주차, 최예린)

```
src/server/GameRules.java     제시어·라이어 고르기, 투표 집계, 정답 판정, 점수 계산 (Game이 불러서 씀)
src/server/words.txt          제시어 목록 (카테고리 7개, 단어 84개). "카테고리: 단어, 단어" 형식
src/server/Room.java          startGame()/endGame()/getPlayers()/getRounds() 추가
src/server/Server.java        roomListChanged(): 로비 방 목록 자동 갱신
src/test/GameRulesTest.java   판정 함수 단독 테스트 (29개)
src/test/GameFlowTest.java    서버를 띄우고 3명이 2라운드를 끝까지 하는 통합 테스트 (29개, 약 40초)
```

- **방 상태:** `startGame()`은 대기 중일 때만 게임 중으로 바꾸고 true (이미 게임 중이면 false라서 시작이 두 번 되지 않음). 게임 중에는 `join()`이 "게임 중인 방입니다"로 거부. `endGame()`으로 대기 중으로 돌아오면 다시 입장 가능
- **제시어:** `pickWord()`는 같은 게임에서 이미 나온 단어를 다시 고르지 않는다. 단어를 다 쓰면 처음부터 다시
- **제시어 파일 위치:** ① 클래스 경로의 `server/words.txt` (IntelliJ는 src 안의 txt를 자동으로 복사) ② 실행 폴더의 `src/server/words.txt` ③ 실행 폴더의 `words.txt` ④ 모두 없으면 코드 안 기본 단어 15개. 서버 로그에 몇 개 불러왔는지 찍힌다
- **투표 집계:** 최다 득표자. 1등이 동점이거나 아무도 투표 안 하면 `NONE`. 투표 안 한 사람은 세지 않는다
- **정답 판정:** 띄어쓰기·영어 대소문자 무시 (`김치 찌개` = `김치찌개`). 시간 초과(null)·빈 답은 오답
- **점수:** 시민 승리 → 시민 각 +1, 라이어 승리 → 라이어 +2. 라이어가 나가서 없으면 남은 사람 모두 시민
- **로비 자동 갱신:** 방 생성·입장·퇴장·게임 시작/종료·방 삭제 때 로비에 있는 사람(로그인했고 방에 없는 사람)에게 `/ROOM_LIST`. 전송은 전용 스레드 하나가 하고(방을 잠근 채 다른 방 목록을 읽다 멈추는 일 방지), 짧은 시간에 여러 번 바뀌면 한 번으로 합친다
- 역할 전송(`/ROLE`)은 Game(조현규)이 카드를 고른 본인에게만 보낸다. GameFlowTest 3-7/4-7에서 라이어가 결과 전까지 어떤 메시지로도 제시어를 받지 않는 것을 확인

테스트 실행 (다른 서버를 끈 상태에서): `java -cp out test.GameRulesTest`, `java -cp out test.GameFlowTest`

## 게임 종료 후 결과 화면 복귀 (3주차 테스트 후, 최예린)

게임이 끝나자마자 방장이 시작을 누르면 최종 순위를 보던 사람까지 다음 게임으로 끌려가던 문제를 막는다.

- `Room.endGame()`: 방을 대기 중으로 돌리면서 그 순간의 참가자 전원을 "결과 화면에 있는 사람"으로 기록
- `Room.backToRoom(Player)`: `/BACK_TO_ROOM`을 받으면 그 사람을 뺀다. 방을 나간 사람(`leave`)도 빠진다
- `Room.isEveryoneBack()`: 모두 돌아왔으면 true. 게임 종료 후 `Room.RESULT_WAIT_MILLIS`(15초)가 지나면 남은 사람도 돌아온 것으로 본다 (한 명이 자리를 비워 영영 시작 못 하는 일 방지)
- `Room.countViewingResult()`: 아직 결과 화면에 있는 인원 수
- 단독 테스트: `java -cp out test.RoomResultTest` (13개)

**조현규 님이 붙일 것 (두 군데)**

```java
// ClientHandler 명령 분기
case Protocol.BACK_TO_ROOM:
    if (currentRoom != null && player != null) {
        currentRoom.backToRoom(player);
    }
    break;

// handleGameStart()의 synchronized (room) 안, "이미 게임 중입니다" 검사 다음
if (!room.isEveryoneBack()) {
    sendError("아직 결과 화면에 있는 사람이 있습니다");
    return;
}
```

