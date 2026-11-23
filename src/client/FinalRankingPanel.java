
package client;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

public class FinalRankingPanel extends JPanel {

    private final JLabel statusLabel = new JLabel(
        "최종 결과를 기다리는 중", SwingConstants.CENTER
    );

    private final DefaultTableModel rankingModel =
        new DefaultTableModel(
            new String[]{"순위", "참가자", "최종 점수"}, 0
        ) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

    private final JButton returnButton =
        new JButton("대기실로 돌아가기");

    private Runnable onReturn;

    public FinalRankingPanel() {

        setLayout(new BorderLayout(12, 12));
        setBorder(new EmptyBorder(20, 20, 20, 20));

        // 상단 제목
        JLabel titleLabel = new JLabel(
            "WHO'S LIAR? - 최종 순위",
            SwingConstants.CENTER
        );

        titleLabel.setFont(
            new Font("SansSerif", Font.BOLD, 25)
        );

        statusLabel.setFont(
            new Font("SansSerif", Font.PLAIN, 17)
        );

        JPanel heading = new JPanel(
            new BorderLayout(0, 12)
        );

        heading.add(titleLabel, BorderLayout.NORTH);
        heading.add(statusLabel, BorderLayout.SOUTH);

        add(heading, BorderLayout.NORTH);

        // 최종 순위 표
        JTable rankingTable = new JTable(rankingModel);

        rankingTable.setRowHeight(42);
        rankingTable.setFont(
            new Font("SansSerif", Font.PLAIN, 17)
        );

        rankingTable.getTableHeader().setFont(
            new Font("SansSerif", Font.BOLD, 16)
        );

        rankingTable.getTableHeader()
            .setReorderingAllowed(false);

        rankingTable.setRowSelectionAllowed(false);
        rankingTable.setFocusable(false);
        rankingTable.setFillsViewportHeight(true);

        // 순위와 점수를 가운데 정렬
        DefaultTableCellRenderer centered =
            new DefaultTableCellRenderer();

        centered.setHorizontalAlignment(
            SwingConstants.CENTER
        );

        rankingTable.getColumnModel()
            .getColumn(0).setCellRenderer(centered);

        rankingTable.getColumnModel()
            .getColumn(2).setCellRenderer(centered);

        rankingTable.getColumnModel()
            .getColumn(0).setPreferredWidth(80);

        rankingTable.getColumnModel()
            .getColumn(1).setPreferredWidth(220);

        rankingTable.getColumnModel()
            .getColumn(2).setPreferredWidth(120);

        add(
            new JScrollPane(rankingTable),
            BorderLayout.CENTER
        );

        // 대기실 복귀 버튼
        returnButton.setEnabled(false);
        returnButton.setPreferredSize(
            new Dimension(180, 44)
        );

        returnButton.addActionListener(e -> {
            if (onReturn != null) {
                onReturn.run();
            }
        });

        JPanel footer = new JPanel(
            new FlowLayout(FlowLayout.CENTER)
        );

        footer.add(returnButton);
        add(footer, BorderLayout.SOUTH);
    }

    // 대기실 복귀 동작 등록
    public void setReturnAction(Runnable action) {
        onReturn = action;
    }

    // /GAME_OVER|닉네임:점수,닉네임:점수,...
    public void showRankings(String scores) {

        rankingModel.setRowCount(0);

        int position = 0;
        int rank = 0;
        Integer previousScore = null;

        if (scores != null && !scores.trim().isEmpty()) {

            for (String entry : scores.split(",")) {

                int separator = entry.lastIndexOf(':');

                if (separator <= 0) {
                    continue;
                }

                String nickname =
                    entry.substring(0, separator).trim();

                String scoreText =
                    entry.substring(separator + 1).trim();

                try {
                    int score = Integer.parseInt(scoreText);

                    if (nickname.isEmpty()) {
                        continue;
                    }

                    position++;

                    // 같은 점수라면 공동 순위
                    if (previousScore == null
                            || previousScore != score) {
                        rank = position;
                    }

                    previousScore = score;

                    rankingModel.addRow(
                        new Object[]{
                            rank + "위",
                            nickname,
                            score + "점"
                        }
                    );

                } catch (NumberFormatException e) {
                    System.out.println(
                        "잘못된 최종 점수: " + entry
                    );
                }
            }
        }

        statusLabel.setText(
            position > 0
                ? "게임이 종료되었습니다. 최종 점수를 확인하세요."
                : "최종 점수 정보가 없습니다."
        );

        returnButton.setEnabled(true);
    }

    // 다음 게임을 위한 초기화
    public void reset() {

        rankingModel.setRowCount(0);

        statusLabel.setText(
            "최종 결과를 기다리는 중"
        );

        returnButton.setEnabled(false);
    }

    // 서버 없이 화면 미리보기
    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            JFrame frame = new JFrame(
                "Who's Liar - 최종 순위 미리보기"
            );

            FinalRankingPanel panel =
                new FinalRankingPanel();

            panel.setReturnAction(() ->
                JOptionPane.showMessageDialog(
                    panel,
                    "대기실 복귀 버튼 클릭 (미리보기)"
                )
            );

            panel.showRankings(
                "테스트C:6,테스트A:4,테스트B:2"
            );

            frame.setContentPane(panel);
            frame.setSize(850, 550);
            frame.setLocationRelativeTo(null);

            frame.setDefaultCloseOperation(
                JFrame.DISPOSE_ON_CLOSE
            );

            frame.setVisible(true);
        });
    }
}
