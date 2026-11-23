package server;

/*
 * 게임 한 라운드 안의 진행 단계 (3주차, 조현규)
 * 방 상태(RoomState: WAIT/PLAY)와 따로 둔다. 방이 PLAY일 때 지금 어느 단계인지를 나타낸다.
 * 단계마다 받을 수 있는 요청이 다르다. (예: 카드는 CARD, 발언은 TURN, 채팅은 FREE_CHAT에서만)
 */
public enum GamePhase {
    ROUND_START, // 라운드 시작 (/ROUND 보내는 중)
    CARD,        // 카드 선택  /CARD_START → /CARD_PICK
    TURN,        // 차례대로 발언  /TURN → /SPEAK
    FREE_CHAT,   // 자유 채팅  /FREE_CHAT (이 단계에서만 /CHAT 허용)
    VOTE,        // 투표  /VOTE_START → /VOTE
    REVEAL,      // 투표 결과·정체 공개  /VOTE_RESULT, /REVEAL
    GUESS,       // 라이어 정답 기회  /GUESS_START → /GUESS
    RESULT,      // 라운드 결과  /ROUND_RESULT
    OVER         // 게임 종료  /GAME_OVER
}
