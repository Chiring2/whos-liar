package server;

/**
 * 방 상태. /ROOM_LIST의 상태 값과 같다.
 * 3주차 게임 단계(CARD, TURN, FREE_CHAT, VOTE, GUESS ...)는 GamePhase enum을 따로 만들어 추가
 */
public enum RoomState {
    WAIT,   // 대기 중 (입장 가능)
    PLAY    // 게임 중 (입장 불가)
}
