import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;

/**
 * Offline generator: decodes each wallpaper fixture with ImageIO (which is NOT
 * available inside an Android unit-test module, since android.jar shadows the
 * JDK's java.awt/javax.imageio) and writes a raw ARGB dump the Kotlin test can
 * read with pure java.io. Mirrors EnergyAnalyzer's inSampleSize choice and a
 * box-average downscale so the grid matches the device decode.
 *
 * Output format (big-endian DataOutputStream):
 *   int origW, int origH, int w, int h, then w*h ARGB ints.
 */
public class GenFixtures {
    static final int MAX_DIM = 160;

    public static void main(String[] args) throws Exception {
        String dir = args[0];
        String[][] jobs = {
            {"totoro.jpg", "totoro.bin"},
            {"nausicaa.jpg", "nausicaa.bin"},
            {"alita.png", "alita.bin"},
            {"castle.png", "castle.bin"},
        };
        for (String[] job : jobs) {
            BufferedImage img = ImageIO.read(new File(dir, job[0]));
            int origW = img.getWidth(), origH = img.getHeight();
            int sample = 1;
            while (origW / (sample * 2) >= MAX_DIM || origH / (sample * 2) >= MAX_DIM) sample *= 2;
            int w = origW / sample, h = origH / sample;
            int[] px = areaDownscale(img, w, h);
            try (DataOutputStream out = new DataOutputStream(
                    new BufferedOutputStream(new FileOutputStream(new File(dir, job[1]))))) {
                out.writeInt(origW);
                out.writeInt(origH);
                out.writeInt(w);
                out.writeInt(h);
                for (int p : px) out.writeInt(p);
            }
            System.out.printf("%s -> %s  orig=%dx%d sample=%d grid=%dx%d%n",
                    job[0], job[1], origW, origH, sample, w, h);
        }
    }

    static int[] areaDownscale(BufferedImage img, int w, int h) {
        int srcW = img.getWidth(), srcH = img.getHeight();
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            int sy0 = y * srcH / h;
            int sy1 = Math.max(sy0 + 1, (y + 1) * srcH / h);
            for (int x = 0; x < w; x++) {
                int sx0 = x * srcW / w;
                int sx1 = Math.max(sx0 + 1, (x + 1) * srcW / w);
                int r = 0, g = 0, b = 0, n = 0;
                for (int sy = sy0; sy < sy1; sy++) {
                    for (int sx = sx0; sx < sx1; sx++) {
                        int p = img.getRGB(sx, sy);
                        r += (p >>> 16) & 0xFF;
                        g += (p >>> 8) & 0xFF;
                        b += p & 0xFF;
                        n++;
                    }
                }
                out[y * w + x] = (0xFF << 24) | ((r / n) << 16) | ((g / n) << 8) | (b / n);
            }
        }
        return out;
    }
}
