import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;

/** LANLink architecture figure: clients, server modules, three message paths. Print style, grey scale. */
public class Arch {
    static Graphics2D g;

    public static void main(String[] a) throws Exception {
        System.setProperty("java.awt.headless", "true");
        int W = 1400, H = 900;
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.WHITE); g.fillRect(0, 0, W, H);

        // server
        box(470, 40, 460, 470, new Color(242, 242, 242), "LANLink server", 30, true);
        box(500, 100, 400, 70, Color.WHITE, "Accept loop (ServerSocket :5050)", 24, false);
        box(500, 190, 400, 70, Color.WHITE, "ClientHandler × N (thread pool)", 24, false);
        box(500, 280, 400, 70, Color.WHITE, "ClientRegistry (nick → handler, photo)", 24, false);
        box(500, 370, 190, 110, Color.WHITE, "Discovery\nResponder\n(UDP :5051)", 22, false);
        box(710, 370, 190, 110, Color.WHITE, "Presence\nMonitor\n(15 s timeout)", 22, false);

        // clients
        box(40, 620, 380, 200, new Color(242, 242, 242), "Client A", 28, true);
        box(60, 680, 340, 55, Color.WHITE, "JavaFX GUI / CLI", 22, false);
        box(60, 745, 340, 55, Color.WHITE, "LanLinkClient + FileSender", 22, false);
        box(980, 620, 380, 200, new Color(242, 242, 242), "Client B", 28, true);
        box(1000, 680, 340, 55, Color.WHITE, "JavaFX GUI / CLI", 22, false);
        box(1000, 745, 340, 55, Color.WHITE, "LanLinkClient + FileReceiver", 22, false);

        Font lab = new Font("Serif", Font.PLAIN, 23);
        // 1: UDP discovery (dashed)
        arrow(230, 620, 560, 480, true, "① UDP 5051 discovery", 40, 540, lab);
        // 2: TCP control sessions
        arrow(330, 620, 500, 225, false, "② TCP 5050 control", 40, 330, lab);
        arrow(1070, 620, 900, 225, false, "", 0, 0, lab);
        g.setFont(lab); g.setColor(Color.BLACK);
        g.drawString("② TCP 5050 control", 1010, 330);
        // 3: direct file transfer
        g.setStroke(new BasicStroke(5f));
        arrowLine(420, 860, 980, 860);
        g.setFont(lab);
        String s = "③ File data: B connects to A's data port, SHA-256 trailer";
        g.drawString(s, 700 - g.getFontMetrics().stringWidth(s) / 2, 890);
        g.dispose();
        ImageIO.write(img, "png", new File(a[0]));
    }

    static void box(int x, int y, int w, int h, Color fill, String text, int size, boolean title) {
        g.setColor(fill); g.fill(new RoundRectangle2D.Double(x, y, w, h, 18, 18));
        g.setColor(Color.BLACK); g.setStroke(new BasicStroke(title ? 3f : 2f));
        g.draw(new RoundRectangle2D.Double(x, y, w, h, 18, 18));
        g.setFont(new Font("Serif", title ? Font.BOLD : Font.PLAIN, size));
        String[] lines = text.split("\n");
        FontMetrics fm = g.getFontMetrics();
        if (title) {
            g.drawString(lines[0], x + w / 2 - fm.stringWidth(lines[0]) / 2, y + 40);
            return;
        }
        int total = lines.length * fm.getHeight();
        for (int i = 0; i < lines.length; i++)
            g.drawString(lines[i], x + w / 2 - fm.stringWidth(lines[i]) / 2, y + (h - total) / 2 + fm.getAscent() + i * fm.getHeight());
    }

    static void arrow(int x1, int y1, int x2, int y2, boolean dashed, String text, int tx, int ty, Font f) {
        g.setColor(Color.BLACK);
        g.setStroke(dashed ? new BasicStroke(3f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, new float[]{14, 10}, 0) : new BasicStroke(3f));
        arrowLine(x1, y1, x2, y2);
        if (!text.isEmpty()) {
            g.setFont(f);
            g.drawString(text, tx, ty);
        }
    }

    /** Line with arrow heads at both ends (request and reply). */
    static void arrowLine(int x1, int y1, int x2, int y2) {
        g.drawLine(x1, y1, x2, y2);
        head(x2, y2, x1, y1);
        head(x1, y1, x2, y2);
    }

    static void head(int x, int y, int fx, int fy) {
        double ang = Math.atan2(y - fy, x - fx), l = 22;
        Path2D p = new Path2D.Double();
        p.moveTo(x, y);
        p.lineTo(x - l * Math.cos(ang - 0.4), y - l * Math.sin(ang - 0.4));
        p.lineTo(x - l * Math.cos(ang + 0.4), y - l * Math.sin(ang + 0.4));
        p.closePath();
        Stroke s = g.getStroke();
        g.setStroke(new BasicStroke(1f));
        g.fill(p);
        g.setStroke(s);
    }
}
