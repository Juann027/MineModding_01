import com.respectcraft.anomalous.AnomalousPaint;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;

/**
 * Confere o gerador Anomalous em Java (AnomalousPaint) contra os PNGs que o script do dono gerou (pacote local).
 * Uso: java CheckPaint <manifest.json> <client.jar> <programmer_art.zip> <pasta do pacote local>
 * Nada disto vai para o jar: os PNGs de referencia ficam so na maquina de quem confere.
 */
public final class CheckPaint {
    public static void main(String[] args) throws Exception {
        String manifest = Files.readString(Path.of(args[0]));
        try (ZipFile vanilla = new ZipFile(args[1]); ZipFile pa = new ZipFile(args[2])) {
            Pattern obj = Pattern.compile("\\{[^{}]*\\}");
            Matcher m = obj.matcher(manifest);
            int total = 0, exact = 0, worstDiff = 0;
            String worst = "";
            while (m.find()) {
                String o = m.group();
                String texture = field(o, "texture"), source = field(o, "source"), pack = field(o, "source_pack"), op = field(o, "operation");
                ZipFile z = pack.equals("programmer_art") ? pa : vanilla;
                BufferedImage src = read(z, source);
                int w = src.getWidth(), h = src.getHeight();
                int[] overlay = null;
                if (op.equals("grass_side_composite")) {
                    String ov = "assets/minecraft/textures/block/grass_block_side_overlay.png";
                    overlay = pixels(pa.getEntry(ov) != null ? read(pa, ov) : read(vanilla, ov));
                }
                int[] out = AnomalousPaint.build(pixels(src), w, AnomalousPaint.Op.byId(op), overlay);
                BufferedImage ref = ImageIO.read(Path.of(args[3], texture).toFile());
                int[] r = pixels(ref);
                int diff = 0;
                for (int i = 0; i < r.length; i++) {
                    int a = out[i], b = r[i];
                    if ((a >>> 24) == 0 && (b >>> 24) == 0) continue;
                    for (int s = 0; s < 32; s += 8) diff = Math.max(diff, Math.abs(((a >>> s) & 0xFF) - ((b >>> s) & 0xFF)));
                }
                total++;
                if (diff == 0) exact++;
                if (diff > worstDiff) { worstDiff = diff; worst = texture + " (" + op + ")"; }
                if (diff > 1) System.out.println("DIFF " + diff + " " + texture + " " + op);
            }
            System.out.println("textures=" + total + " exact=" + exact + " worst=" + worstDiff + " " + worst);
            if (worstDiff > 1) System.exit(1);
        }
    }

    static String field(String o, String name) {
        Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*\"([^\"]*)\"").matcher(o);
        return m.find() ? m.group(1) : "";
    }

    static BufferedImage read(ZipFile z, String path) throws Exception {
        ZipEntry e = z.getEntry(path);
        if (e == null) throw new IllegalStateException("missing " + path);
        try (InputStream in = z.getInputStream(e)) { return ImageIO.read(in); }
    }

    /** Cinza sem conversao de espaco de cor (o getRGB do ImageIO aplica gama em PNG cinza; o stb do jogo nao). */
    static int[] pixels(BufferedImage img) {
        if (img.getColorModel().getColorSpace().getType() != java.awt.color.ColorSpace.TYPE_GRAY) {
            return img.getRGB(0, 0, img.getWidth(), img.getHeight(), null, 0, img.getWidth());
        }
        java.awt.image.Raster r = img.getRaster();
        int w = img.getWidth(), h = img.getHeight(), bands = r.getNumBands();
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int g = r.getSample(x, y, 0);
            int a = bands > 1 ? r.getSample(x, y, 1) : (img.getColorModel().hasAlpha() ? img.getColorModel().getAlpha(r.getDataElements(x, y, null)) : 255);
            out[y * w + x] = (a << 24) | (g << 16) | (g << 8) | g;
        }
        return out;
    }
}
