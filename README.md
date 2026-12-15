# whos-liar
네트워크프로그래밍 팀 프로젝트 - 라이어 게임 (Who's Liar)

- 프로토콜 명세: `docs/WhosLiar_Protocol.md` (명세는 이 파일 하나로만 관리)
- 서버·계정 설명과 컴파일·실행 방법: `README_server.md`
- 폴더: `src/common`(공용 상수) · `src/server` · `src/client` · `src/test`

## AI 봇 (Gemini) 설정

키가 없어도 게임은 돌아간다 (봇이 hints.txt 문장으로 말함).
진짜 AI로 말하게 하려면 각자 무료 키를 받아 넣는다.

1. https://aistudio.google.com/apikey 에서 구글 로그인 → Create API key → 키 복사
2. 프로젝트 최상위 폴더(src 옆)에 api_key.txt 만들고 첫 줄에 키만 붙여 넣기
3. 이클립스에서 프로젝트 우클릭 → Refresh(F5)
4. 확인: src/test/AIBrainTest.java 우클릭 → Run As → Java Application
   → Console 마지막 줄 "결과: 통과 38 / 실패 0"

※ api_key.txt는 .gitignore에 들어 있어서 커밋되지 않는다.
  키는 개인 것이니 카톡 등으로 공유하지 말 것.