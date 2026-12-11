package client;
import java.awt.*;
import java.awt.image.BufferedImage;
import javax.swing.ImageIcon;

// 임시 프로필: 외부 이미지 없이 번호별 색상과 얼굴을 그린다.
public final class AvatarManager {
    private static final Color[] COLORS={
        new Color(241,184,109),new Color(124,183,232),new Color(176,145,218),
        new Color(143,202,157),new Color(239,151,161),new Color(112,196,192),
        new Color(232,205,110),new Color(159,168,185)};
    private AvatarManager(){}
    public static ImageIcon icon(int number,int size) {
        int i=Math.max(0,Math.min(COLORS.length-1,number-1));
        BufferedImage img=new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(size/100.0,size/100.0);
        g.setColor(COLORS[i]);g.fillOval(2,2,96,96);
        g.setColor(new Color(40,48,60));g.fillOval(29,33,10,13);g.fillOval(61,33,10,13);
        g.setStroke(new BasicStroke(3));g.drawArc(35,43,30,24,190,160);
        g.setFont(new Font("SansSerif",Font.BOLD,14));g.drawString(""+(i+1),46,83);
        g.dispose();return new ImageIcon(img);
    }
}
