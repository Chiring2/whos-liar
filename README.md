# Who's Liar

네트워크프로그래밍 7팀 팀 프로젝트 · 자바 소켓으로 만든 멀티플레이 라이어 게임

서버 하나에 여러 클라이언트가 TCP 소켓(포트 5000)으로 접속해 방을 만들고 함께 라이어 게임을 합니다. 카드를 골라 역할(시민·라이어)과 제시어를 받고, 차례대로 설명한 뒤 자유 채팅과 투표로 라이어를 찾습니다. 지목된 라이어는 제시어를 맞히면 역전승합니다.

## 주요 기능

- **계정:** 회원가입·로그인 (솔트 + SHA-256 해시 저장, 5번 틀리면 30초 잠금)
- **로비:** 방 목록 자동 갱신, 방 만들기(인원 3~8명, 라운드, 턴 시간, 모드, 비밀번호), 방을 더블클릭해 입장(비밀방은 비밀번호 입력)
- **대기실:** 방별 채팅, 이모티콘, 방장 위임, 빈 방 자동 삭제
- **게임:** 카드 선택 → 역할·제시어 배정 → 차례 발언 → 자유 채팅 → 익명 투표 → 정체 공개 → 라이어 정답 맞히기 → 라운드 점수 → 최종 순위
- **모드:** 일반 / 바보(라이어가 다른 단어를 받음) / 스파이(라이어 편 스파이, 4명 이상)
- **AI 봇:** 방장이 대기실 빈자리에 봇을 추가 (사람 1명 + 봇으로도 게임 가능, Gemini 또는 기본 두뇌)
- **애니메이션:** 라운드 시작, 카드 선택, 역할 공개, 설명 클로즈업, 투표·개표, 정체 공개 장면
- **마이페이지:** 전적, 프로필 그림, 닉네임 변경, 친구 요청·수락·목록(접속 상태)
- **안정성:** 방마다 게임 스레드가 따로 돌아 여러 방 동시 진행, 접속이 끊긴 사람 정리 (방 100개 부하 테스트: `docs/loadtest`)

## 실행 방법

### 이클립스

1. **서버:** `src/server/ServerFrame.java` 우클릭 → Run As → Java Application → [서버 시작]
2. **클라이언트:** `src/client/MainFrame.java` 우클릭 → Run As → Java Application (여러 개 실행 가능)
3. 로그인 화면의 **서버 주소**에 서버 컴퓨터의 IP를 입력 (같은 컴퓨터면 `localhost` 그대로) → 회원가입 후 로그인

서버는 한 컴퓨터에서만 켭니다. 다른 컴퓨터에서 접속하려면 같은 와이파이(또는 핫스팟)에 연결하고, 서버 컴퓨터에서 `ipconfig`로 확인한 IPv4 주소를 입력합니다. 서버를 처음 켤 때 Windows 방화벽 창이 뜨면 Java를 허용해야 합니다.

### 명령 프롬프트 (프로젝트 최상위 폴더에서)

```
javac -encoding UTF-8 -d out src\common\*.java src\server\*.java src\client\*.java src\client\anim\*.java src\bot\*.java src\test\*.java
java -cp out server.ServerFrame
java -cp out client.MainFrame
```

`images`, `fonts` 폴더와 `src/server/words.txt`, `src/bot/hints.txt`를 프로젝트 최상위 폴더 기준으로 찾기 때문에, 반드시 최상위 폴더에서 실행합니다.

## 폴더 구조

```
src/common/        Protocol.java (서버·클라이언트 공용 명령어·포트·구분자)
src/server/        Server, ServerFrame, ClientHandler(접속마다 스레드), Room, Game(방마다 진행 스레드),
                   Countdown, GameRules(제시어·모드별 규칙·점수), AccountManager(계정·전적·친구), words.txt(제시어)
src/client/        MainFrame(화면 전환·메시지 처리), ClientConnection(소켓·수신 스레드),
                   Login·Register·Lobby·WaitingRoom·Game·MyPage·FinalRanking 화면, Theme(글꼴·색)
src/client/anim/   Scene·Animator와 장면들(라운드 시작, 카드, 역할 공개, 설명, 자유 채팅, 투표, 결과)
src/bot/           BotClient(AI 봇 접속), AIBrain·GeminiBrain·SimpleBrain(봇 두뇌), hints.txt
src/test/          기능별 자동 테스트, TestClient(콘솔 클라이언트), LoadServer·LoadTest(부하 테스트)
images/            프로필 그림, 이모티콘, 화면 이미지      fonts/  Pretendard 등 글꼴
docs/              WhosLiar_Protocol.md(통신 프로토콜 명세), images(구성도·흐름도), loadtest(부하 테스트 결과)
```

## 문서

- **통신 프로토콜:** [`docs/WhosLiar_Protocol.md`](docs/WhosLiar_Protocol.md) (명세는 이 파일 하나로 관리, 흐름도 포함)
- **서버 개발 기록:** [`README_server.md`](README_server.md) (서버·계정·마이페이지 주차별 정리)
- **부하 테스트:** [`docs/loadtest/LoadTest_result.md`](docs/loadtest/LoadTest_result.md)

![시스템 구성도](docs/images/architecture.png)

## AI 봇 (Gemini) 설정

키가 없어도 게임은 돌아간다 (봇이 hints.txt 문장으로 말함).
진짜 AI로 말하게 하려면 각자 무료 키를 받아 넣는다.

1. https://aistudio.google.com/apikey 에서 구글 로그인 → Create API key → 키 복사
2. 프로젝트 최상위 폴더(src 옆)에 api_key.txt 만들고 첫 줄에 키만 붙여 넣기
3. 이클립스에서 프로젝트 우클릭 → Refresh(F5)
4. 확인: src/test/AIBrainTest.java 우클릭 → Run As → Java Application
   → Console 마지막 줄 "결과: 통과 N / 실패 0"

※ api_key.txt는 .gitignore에 들어 있어서 커밋되지 않는다.
  키는 개인 것이니 카톡 등으로 공유하지 말 것.
