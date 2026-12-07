import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.List;

/**
 * Tiny chart renderer for the report (print style: white background, black axes, Times-like font).
 * Spec file lines:
 *   type bar|line        title <t>      xlabel <t>      ylabel <t>      ymax <v>   (optional)
 *   bar <label>|<value>|<err>          (bar chart, err may be 0)
 *   series <name>                      (line chart: starts a series)
 *   xy <x>|<y>
 *   hline <value>|<label>              (dashed reference line)
 * Usage: java Chart.java spec.txt out.png
 */
public class Chart {
    record Bar(String label, double v, double err) {}
    record Series(String name, List<double[]> pts) {}

    public static void main(String[] a) throws Exception {
        System.setProperty("java.awt.headless", "true");
        String type = "bar", title = "", xl = "", yl = "";
        Double ymax = null;
        List<Bar> bars = new ArrayList<>();
        List<Series> series = new ArrayList<>();
        List<String[]> hlines = new ArrayList<>();
        for (String ln : Files.readAllLines(Path.of(a[0]))) {
            if (ln.isBlank()) continue;
            String k = ln.split(" ", 2)[0], v = ln.contains(" ") ? ln.split(" ", 2)[1] : "";
            switch (k) {
                case "type" -> type = v;
                case "title" -> title = v;
                case "xlabel" -> xl = v;
                case "ylabel" -> yl = v;
                case "ymax" -> ymax = Double.parseDouble(v);
                case "bar" -> { String[] f = v.split("\\|"); bars.add(new Bar(f[0], Double.parseDouble(f[1]), Double.parseDouble(f[2]))); }
                case "series" -> series.add(new Series(v, new ArrayList<>()));
                case "xy" -> { String[] f = v.split("\\|"); series.get(series.size() - 1).pts().add(new double[]{Double.parseDouble(f[0]), Double.parseDouble(f[1])}); }
                case "hline" -> hlines.add(v.split("\\|"));
            }
        }
        int W = 1000, H = 620, L = 110, R = 30, T = 30, B = 110;
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.WHITE); g.fillRect(0, 0, W, H);
        Font f = new Font("Serif", Font.PLAIN, 26), fs = new Font("Serif", Font.PLAIN, 22);
        int pw = W - L - R, ph = H - T - B;

        double top = 0, xmin = Double.MAX_VALUE, xmax = -Double.MAX_VALUE;
        if (type.equals("bar")) for (Bar b : bars) top = Math.max(top, b.v + b.err);
        else for (Series s : series) for (double[] p : s.pts) { top = Math.max(top, p[1]); xmin = Math.min(xmin, p[0]); xmax = Math.max(xmax, p[0]); }
        for (String[] h : hlines) top = Math.max(top, Double.parseDouble(h[0]));
        top = ymax != null ? ymax : nice(top * 1.1);
        double step = nice(top / 5);

        g.setFont(fs);
        g.setStroke(new BasicStroke(1f));
        for (double y = 0; y <= top + 1e-9; y += step) {
            int py = T + ph - (int) (y / top * ph);
            g.setColor(new Color(225, 225, 225)); g.drawLine(L, py, L + pw, py);
            g.setColor(Color.BLACK);
            String s = fmt(y);
            g.drawString(s, L - 12 - g.getFontMetrics().stringWidth(s), py + 8);
        }
        g.setColor(Color.BLACK);
        g.setStroke(new BasicStroke(2f));
        g.drawLine(L, T, L, T + ph); g.drawLine(L, T + ph, L + pw, T + ph);

        Color[] pal = {new Color(40, 40, 40), new Color(110, 110, 110), new Color(170, 170, 170), new Color(70, 70, 70)};
        if (type.equals("bar")) {
            int n = bars.size(), slot = pw / n, bw = (int) (slot * 0.55);
            for (int i = 0; i < n; i++) {
                Bar b = bars.get(i);
                int x = L + i * slot + (slot - bw) / 2, y = T + ph - (int) (b.v / top * ph);
                g.setColor(new Color(90, 90, 90)); g.fillRect(x, y, bw, T + ph - y);
                g.setColor(Color.BLACK); g.drawRect(x, y, bw, T + ph - y);
                if (b.err > 0) {
                    int cx = x + bw / 2, y1 = T + ph - (int) ((b.v + b.err) / top * ph), y2 = T + ph - (int) (Math.max(0, b.v - b.err) / top * ph);
                    g.drawLine(cx, y1, cx, y2); g.drawLine(cx - 10, y1, cx + 10, y1); g.drawLine(cx - 10, y2, cx + 10, y2);
                }
                g.setFont(fs);
                String val = fmt(b.v);
                g.drawString(val, x + bw / 2 - g.getFontMetrics().stringWidth(val) / 2, y - 8 - (b.err > 0 ? (int) (b.err / top * ph) : 0));
                drawCentered(g, b.label, x + bw / 2, T + ph + 30);
            }
        } else {
            double span = xmax - xmin == 0 ? 1 : xmax - xmin;
            double xs = nice(span / 6);
            g.setFont(fs);
            for (double xv = Math.ceil(xmin / xs) * xs; xv <= xmax + 1e-9; xv += xs) {
                int px = L + (int) ((xv - xmin) / span * pw);
                g.drawLine(px, T + ph, px, T + ph + 8);
                drawCentered(g, fmt(xv), px, T + ph + 32);
            }
            Stroke[] st = {new BasicStroke(2.5f), new BasicStroke(2.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, new float[]{12, 8}, 0),
                    new BasicStroke(2.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, new float[]{3, 6}, 0)};
            int si = 0;
            for (Series s : series) {
                g.setColor(pal[si % pal.length]); g.setStroke(st[si % st.length]);
                Path2D path = new Path2D.Double();
                boolean first = true;
                for (double[] p : s.pts) {
                    double px = L + (p[0] - xmin) / span * pw, py = T + ph - p[1] / top * ph;
                    if (first) path.moveTo(px, py); else path.lineTo(px, py);
                    first = false;
                }
                g.draw(path);
                g.setStroke(new BasicStroke(2f));
                for (double[] p : s.pts) {
                    double px = L + (p[0] - xmin) / span * pw, py = T + ph - p[1] / top * ph;
                    g.fill(new Ellipse2D.Double(px - 5, py - 5, 10, 10));
                }
                int ly = T + 20 + si * 30;
                g.setStroke(st[si % st.length]); g.drawLine(L + pw - 260, ly, L + pw - 210, ly);
                g.setColor(Color.BLACK); g.setFont(fs); g.drawString(s.name, L + pw - 200, ly + 8);
                si++;
            }
        }
        for (String[] h : hlines) {
            double v = Double.parseDouble(h[0]);
            int py = T + ph - (int) (v / top * ph);
            g.setColor(Color.BLACK);
            g.setStroke(new BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, new float[]{10, 8}, 0));
            g.drawLine(L, py, L + pw, py);
            g.setFont(fs); g.drawString(h.length > 1 ? h[1] : "", L + 10, py - 8);
        }
        g.setColor(Color.BLACK); g.setFont(f);
        drawCentered(g, xl, L + pw / 2, H - 25);
        AffineTransform old = g.getTransform();
        g.rotate(-Math.PI / 2); drawCentered(g, yl, -(T + ph / 2), 32); g.setTransform(old);
        g.dispose();
        ImageIO.write(img, "png", new File(a[1]));
    }

    static void drawCentered(Graphics2D g, String s, int x, int y) {
        g.drawString(s, x - g.getFontMetrics().stringWidth(s) / 2, y);
    }

    static double nice(double v) {
        if (v <= 0) return 1;
        double e = Math.pow(10, Math.floor(Math.log10(v))), m = v / e;
        return (m <= 1 ? 1 : m <= 2 ? 2 : m <= 2.5 ? 2.5 : m <= 5 ? 5 : 10) * e;
    }

    static String fmt(double v) {
        return Math.abs(v - Math.round(v)) < 1e-9 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v);
    }
}
