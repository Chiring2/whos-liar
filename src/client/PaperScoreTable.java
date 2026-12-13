package client;

import java.awt.Component;
import java.awt.Dimension;
import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableModel;

/** 게임 중 점수판과 최종 순위에서 함께 쓰는 종이색 표. */
final class PaperScoreTable extends JTable {
    PaperScoreTable(TableModel model, int nameColumn, boolean finalRanks) {
        super(model);
        setFont(Theme.BODY_FONT);
        setBackground(PaperFormPanel.PAPER);
        setForeground(PaperFormPanel.INK);
        setShowGrid(false);
        setIntercellSpacing(new Dimension(0, 0));
        setFillsViewportHeight(true);
        setRowHeight(finalRanks ? 40 : 32);
        setRowSelectionAllowed(false);
        setFocusable(false);
        getTableHeader().setReorderingAllowed(false);
        getTableHeader().setPreferredSize(new Dimension(0, 32));
        getTableHeader().setDefaultRenderer(new Cells(nameColumn, true, finalRanks));
        setDefaultRenderer(Object.class, new Cells(nameColumn, false, finalRanks));
    }

    private static final class Cells extends DefaultTableCellRenderer {
        private final int nameColumn;
        private final boolean heading;
        private final boolean finalRanks;

        Cells(int nameColumn, boolean heading, boolean finalRanks) {
            this.nameColumn = nameColumn;
            this.heading = heading;
            this.finalRanks = finalRanks;
            putClientProperty("html.disable", true);
        }

        @Override public Component getTableCellRendererComponent(JTable table, Object value,
                boolean selected, boolean focus, int row, int column) {
            super.getTableCellRendererComponent(table, value, false, false, row, column);
            boolean first = finalRanks && !heading && "1위".equals(table.getValueAt(row, 0));
            boolean score = column == table.getColumnCount() - 1;
            setHorizontalAlignment(score ? RIGHT : column == nameColumn ? LEFT : CENTER);
            setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
            setFont(heading || score || first ? Theme.BUTTON_FONT : Theme.BODY_FONT);
            setBackground(heading ? Theme.SELECTION : PaperFormPanel.PAPER);
            setForeground(heading ? Theme.TEXT : first ? PaperFormPanel.INK_BRASS : PaperFormPanel.INK);
            setToolTipText(heading ? null : getText());
            return this;
        }
    }
}
