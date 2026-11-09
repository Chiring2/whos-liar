package server;

import java.util.List;

/**
 * 서버에서 일어난 일을 화면(ServerFrame)에 알려 주기 위한 약속.
 * Server는 화면 클래스를 직접 알지 않고 이 인터페이스로만 알린다.
 * (콘솔로 실행할 때는 리스너가 없으므로 아무것도 안 함)
 */
public interface ServerListener {

    /** 로그 한 줄이 생겼을 때 */
    void onLog(String line);

    /** 로그인한 접속자 목록이 바뀌었을 때 (닉네임 목록) */
    void onOnlineChanged(List<String> nicknames);

    /** 서버가 켜지거나 꺼졌을 때 */
    void onRunningChanged(boolean running);
}
