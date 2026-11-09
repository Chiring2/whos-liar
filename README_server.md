# Who's Liar 서버 (1주차, 조현규)

## 폴더 구조

```
docs/                         프로토콜 명세서
src/common/Protocol.java      서버·클라이언트 공용 상수 (명령어, 포트, split)
src/server/Server.java        서버 시작점, 접속자 목록, 브로드캐스트
src/server/ClientHandler.java 접속 1개당 스레드 1개, 메시지 처리, 로그인
src/server/Room.java          방 (2주차에 채움)
src/server/RoomState.java     WAIT / PLAY
src/server/Player.java        방 안의 게임 정보 (2~3주차에 채움)
src/client/                   클라이언트 GUI (김지호)
src/test/TestClient.java      GUI 없이 테스트하는 콘솔 클라이언트
```

## 컴파일과 실행 (명령 프롬프트, 프로젝트 최상위 폴더에서)

```
javac -encoding UTF-8 -d out src\common\*.java src\server\*.java src\test\*.java
java -cp out server.Server
```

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
- 닉네임 2~8자, `| , ; :` 금지, NONE 금지, 비밀번호 4~20자 검사 → `/LOGIN_FAIL|사유`
- 같은 닉네임 중복 접속 → `/LOGIN_FAIL|이미 접속 중` (5개 동시 접속에서도 1개만 성공)
- 접속 종료(정상 종료, 강제 끊김) 후 같은 닉네임으로 다시 로그인 가능
- /ROOM_LIST → 방이 없으므로 `/ROOM_LIST|`

## 계정·로그인 (최예린)

```
src/server/Account.java          계정 하나 (닉네임, 비밀번호 SHA-256 해시)
src/server/AccountManager.java   계정 등록·비밀번호 검증, accounts.txt 저장·불러오기
src/test/AccountManagerTest.java AccountManager 단독 테스트
```

- `ClientHandler.checkAccount()` → `AccountManager.checkAccount()` 호출로 연결됨
- 형식 검사·중복 접속 검사는 서버(ClientHandler, `addOnline()`), 계정 파일과 비밀번호 검증은 AccountManager가 맡는다
- `accounts.txt`는 서버를 실행한 폴더에 생기며 깃에 올리지 않는다 (.gitignore)

단독 테스트: `java -cp out test.AccountManagerTest`
