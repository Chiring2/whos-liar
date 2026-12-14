package client;

import static client.PaperDesk.*;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;

import javax.swing.JComponent;

/*
 * 요원 신분증 (최예린, 6주차)
 * 마이페이지와 로비 오른쪽 위에 똑같이 놓인다. 로비에서는 누르면 마이페이지로 간다.
 * 기울여 그리는 만큼 바깥 여백이 필요해서 컴포넌트 크기는 (SIDE_W + 12) x (ID_H + 30)로 잡는다.
 */
class IdCard extends JComponent {

    private String nickname = "";
    private int avatar = 0;
    private int games = -1;     // 아직 전적을 못 받았으면 -1 ("-"로 보여 준다)
    private int wins;
    private int liarWins;
    private boolean hover;

    void setNickname(String nickname) {
        this.nickname = nickname == null ? "" : nickname;
        repaint();
    }

    void setAvatar(int avatar) {
        this.avatar = avatar;
        repaint();
    }

    void setRecord(int games, int wins, int liarWins) {
        this.games = games;
        this.wins = wins;
        this.liarWins = liarWins;
        repaint();
    }

    void clear() {
        nickname = "";
        avatar = 0;
        games = -1;
        repaint();
    }

    /** 누르면 action을 실행한다. 마우스를 올리면 테두리만 조금 밝아진다. */
    void setOnClick(Runnable action) {
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                action.run();
            }

            @Override
            public void mouseEntered(MouseEvent e) {
                hover = true;
                repaint();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hover = false;
                repaint();
            }
        });
    }

    private int rate() {
        return games <= 0 ? 0 : (int) Math.round(100.0 * wins / games);
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = smooth(g0);
        int x = 4;
        int y = 14;
        int w = SIDE_W;
        int h = ID_H;
        g.rotate(Math.toRadians(1.2), x + w / 2.0, y + h / 2.0);   // 책상에 대충 올려 둔 느낌으로 살짝 기울인다

        g.setColor(new Color(0, 0, 0, 120));
        g.fill(new RoundRectangle2D.Float(x + 4, y + 8, w, h, 16, 16));
        Shape body = new RoundRectangle2D.Float(x, y, w, h, 16, 16);
        g.setColor(new Color(0xEDE3CC));
        g.fill(body);
        Shape old = g.getClip();
        g.clip(body);
        g.setColor(Theme.SURFACE);
        g.fillRect(x, y, w, 34);
        g.setClip(old);
        g.setColor(hover ? new Color(0xE2C07A) : Theme.PRIMARY);
        g.setStroke(new BasicStroke(hover ? 2.5f : 2f));
        g.draw(body);

        g.setFont(Theme.titleFont(Font.BOLD, 14));
        g.setColor(Theme.PRIMARY);
        g.drawString("요원 신분증", x + 14, y + 23);

        // 띠 아래 남은 칸의 한가운데에 사진(112)이 오게 한다
        int px = x + 18;
        int py = y + 34 + (h - 34 - 112) / 2;
        g.setColor(new Color(0xA8956F));
        g.drawRect(px - 1, py - 1, 93, 113);
        if (avatar > 0) {
            Shape before = g.getClip();
            g.clipRect(px, py, 92, 112);
            g.drawImage(AvatarManager.icon(avatar, 112).getImage(), px - 10, py, null);
            g.setClip(before);
        } else {
            g.setColor(new Color(0xCDBB97));
            g.fillRect(px, py, 92, 112);
        }

        int tx = px + 112;
        // 글자 묶음도 사진 높이(112) 안에 맞춰서 사진과 나란히 가운데에 오게 한다
        g.setFont(Theme.font(Font.BOLD, 10));
        g.setColor(INK_FAINT);
        g.drawString("닉네임", tx, py + 10);
        g.drawString("수사 전적", tx, py + 62);
        g.drawString("라이어로 승리", tx, py + 94);
        g.setFont(Theme.titleFont(Font.BOLD, 24));
        g.setColor(INK);
        g.drawString(nickname.isEmpty() ? "-" : nickname, tx, py + 40);
        g.setFont(Theme.font(Font.BOLD, 13));
        g.drawString(games < 0 ? "-" : games + "전 " + wins + "승 · 승률 " + rate() + "%", tx, py + 78);
        g.drawString(games < 0 ? "-" : liarWins + "회", tx, py + 110);

        g.dispose();
    }
}
