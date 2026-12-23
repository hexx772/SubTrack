import java.awt.RenderingHints;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayDeque;
import javax.imageio.ImageIO;

/**
 * Removes the white background of the cat JPGs (flood fill from the border over near-white,
 * low-saturation pixels), softens the rim, crops tightly and scales to a target width.
 * Usage: java art/CutoutCats.java <inDir> <outDir> <targetWidth> [prefix=cat_]
 * Reads <prefix><name>.jpg, writes widget_cat_<name>.png (prefix "cat_") or widget_cat_<prefix><name>.png (e.g. loaf_).
 */
public class CutoutCats {
    static boolean bg(int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        int mn = Math.min(r, Math.min(g, b)), mx = Math.max(r, Math.max(g, b));
        return mn >= 226 && mx - mn <= 14;
    }

    public static void main(String[] a) throws Exception {
        File in = new File(a[0]), out = new File(a[1]);
        int target = Integer.parseInt(a[2]);
        String prefix = a.length > 3 ? a[3] : "cat_";
        out.mkdirs();
        for (String name : new String[]{"calico", "black", "ginger", "grey"}) {
            BufferedImage src = ImageIO.read(new File(in, prefix + name + ".jpg"));
            int w = src.getWidth(), h = src.getHeight();
            int[] px = src.getRGB(0, 0, w, h, null, 0, w);
            boolean[] isBg = new boolean[w * h];
            ArrayDeque<Integer> q = new ArrayDeque<>();
            for (int x = 0; x < w; x++) { q.add(x); q.add((h - 1) * w + x); }
            for (int y = 0; y < h; y++) { q.add(y * w); q.add(y * w + w - 1); }
            while (!q.isEmpty()) {
                int p = q.poll();
                if (isBg[p] || !bg(px[p])) continue;
                isBg[p] = true;
                int x = p % w, y = p / w;
                if (x > 0) q.add(p - 1);
                if (x < w - 1) q.add(p + 1);
                if (y > 0) q.add(p - w);
                if (y < h - 1) q.add(p + w);
            }
            // dilate background mask by 2px into light antialiased pixels
            int[] out0 = new int[w * h];
            int minX = w, minY = h, maxX = 0, maxY = 0;
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                int p = y * w + x;
                if (isBg[p]) { out0[p] = 0; continue; }
                boolean near = false;
                for (int dy = -2; dy <= 2 && !near; dy++) for (int dx = -2; dx <= 2; dx++) {
                    int nx = x + dx, ny = y + dy;
                    if (nx >= 0 && ny >= 0 && nx < w && ny < h && isBg[ny * w + nx]) { near = true; break; }
                }
                int r = px[p] >> 16 & 255, g = px[p] >> 8 & 255, b = px[p] & 255;
                int mn = Math.min(r, Math.min(g, b));
                double alpha = 1;
                if (near && mn > 170) {
                    alpha = Math.max(0, Math.min(1, (255.0 - mn) / 85.0));
                    if (alpha < 0.04) { out0[p] = 0; continue; }
                    r = clamp(255 - (255 - r) / alpha);
                    g = clamp(255 - (255 - g) / alpha);
                    b = clamp(255 - (255 - b) / alpha);
                }
                int al = (int) Math.round(alpha * 255);
                out0[p] = al << 24 | r << 16 | g << 8 | b;
                if (al > 10) {
                    minX = Math.min(minX, x); maxX = Math.max(maxX, x);
                    minY = Math.min(minY, y); maxY = Math.max(maxY, y);
                }
            }
            int pad = 6;
            minX = Math.max(0, minX - pad); minY = Math.max(0, minY - pad);
            maxX = Math.min(w - 1, maxX + pad); maxY = Math.min(h - 1, maxY + pad);
            int cw = maxX - minX + 1, ch = maxY - minY + 1;
            BufferedImage crop = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_ARGB_PRE);
            BufferedImage tmp = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            tmp.setRGB(0, 0, w, h, out0, 0, w);
            Graphics2D g0 = crop.createGraphics();
            g0.drawImage(tmp, -minX, -minY, null);
            g0.dispose();
            BufferedImage cur = crop;
            int tw = target, th = Math.round(ch * (float) tw / cw);
            while (cur.getWidth() / 2 >= tw) {
                cur = scale(cur, cur.getWidth() / 2, cur.getHeight() / 2);
            }
            cur = scale(cur, tw, th);
            BufferedImage fin = new BufferedImage(tw, th, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g1 = fin.createGraphics();
            g1.drawImage(cur, 0, 0, null);
            g1.dispose();
            File f = new File(out, "widget_cat_" + (prefix.equals("cat_") ? "" : prefix) + name + ".png");
            ImageIO.write(fin, "png", f);
            System.out.println(f + " " + tw + "x" + th + " " + f.length() / 1024 + "KB");
        }
    }

    static int clamp(double v) { return (int) Math.max(0, Math.min(255, Math.round(v))); }

    static BufferedImage scale(BufferedImage s, int w, int h) {
        BufferedImage d = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = d.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(s, 0, 0, w, h, null);
        g.dispose();
        return d;
    }
}
