package test;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;

import server.Server;

/*
 * 부하 테스트용 서버 실행기 (4주차, 최예린)
 *
 * 평소 서버(server.Server)를 그대로 띄우고, 1초마다 서버 메모리·스레드 수·접속자 수·방 수를 기록한다.
 * 5초마다 한 번은 System.gc() 뒤의 메모리도 따로 적는다. 그냥 잰 값은 아직 안 치운 쓰레기까지 들어 있어 들쭉날쭉하고,
 * GC 뒤 값이 "접속자·방이 실제로 붙잡고 있는 메모리"에 가깝다.
 * 서버 코드에 측정 코드를 넣지 않고 따로 만든 이유: 측정 때문에 실제 서버 동작이 바뀌면 안 되고,
 * 부하 테스트 클라이언트(LoadTest)와 같은 프로그램에서 재면 클라이언트 메모리까지 섞여서 서버만의 값을 알 수 없다.
 *
 * 실행 (명령 프롬프트 두 개):
 *   1) java -Xmx512m -cp out test.LoadServer [기록파일]     기본 기록파일: server_memory.csv
 *   2) java -cp out test.LoadTest 100
 * 끝나면 1)에서 Ctrl+C. 기록파일은 엑셀로 열어 그래프를 그릴 수 있다.
 * 주의: 실행한 폴더의 accounts.txt에 부하 테스트 계정(lt로 시작)이 생긴다. 따로 만든 폴더에서 실행하는 것을 권장.
 */
public class LoadServer {

    public static void main(String[] args) throws Exception {
        String file = args.length > 0 ? args[0] : "server_memory.csv";
        Server server = new Server();
        Thread st = new Thread(server::start, "load-server");
        st.start();

        Runtime rt = Runtime.getRuntime();
        long start = System.currentTimeMillis();
        long peakUsed = 0;
        try (PrintWriter out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8), true)) {
            out.println("초,사용메모리MB,GC후메모리MB,할당메모리MB,스레드수,접속자수,방수");
            int tick = 0;
            while (st.isAlive()) {
                long used = rt.totalMemory() - rt.freeMemory();
                peakUsed = Math.max(peakUsed, used);
                String afterGc = "";
                if (tick % 5 == 0) {
                    System.gc();
                    afterGc = String.format("%.1f", mb(rt.totalMemory() - rt.freeMemory()));
                }
                String rooms = server.getRoomListString();
                int roomCount = rooms.isEmpty() ? 0 : rooms.split(";").length;
                double sec = (System.currentTimeMillis() - start) / 1000.0;
                out.printf("%.1f,%.1f,%s,%.1f,%d,%d,%d%n", sec, mb(used), afterGc, mb(rt.totalMemory()),
                        Thread.activeCount(), server.getOnlineCount(), roomCount);
                // 화면에는 5초마다만 찍는다. 매초 찍으면 서버 로그에 묻혀 읽기 어렵다
                if (tick++ % 5 == 0) {
                    System.out.printf("[측정] %.0f초  메모리 %.1fMB (GC 후 %sMB, 최고 %.1fMB)  스레드 %d  접속자 %d  방 %d%n",
                            sec, mb(used), afterGc, mb(peakUsed), Thread.activeCount(), server.getOnlineCount(), roomCount);
                }
                Thread.sleep(1000);
            }
        } catch (IOException e) {
            System.out.println("기록 파일을 열 수 없습니다: " + e.getMessage());
            server.stop();
        }
    }

    private static double mb(long bytes) {
        return bytes / 1024.0 / 1024.0;
    }
}
