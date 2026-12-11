package servis;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;
import javax.swing.Icon;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileSystemView;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import model.Oyun;

/**
 * Oyun kapak posterlerini (2:3 dikey poster) yönetir:
 * 1) Oyuna tanımlı yerel kapak dosyasını veya Steam yerel önbelleğini kontrol eder,
 * 2) Bulamazsa arka planda Steam Mağaza / Wikipedia üzerinden resmi kapak görselini indirip
 *    ~/OyunMerkeziKapaklari klasörüne önbelleğe alır,
 * 3) Çevrimdışıysa veya görsel henüz yüklenirken her oyun için özel tasarlanmış
 *    modern neon/cam efektli bir poster üretir.
 */
public final class KapakServisi {
    private static final Path KASA = Paths.get(System.getProperty("user.home"), "OyunMerkeziKapaklari");
    private static final Pattern STEAM_ID = Pattern.compile("steam://rungameid/(\\d+)");
    private static final KapakServisi ORNEK = new KapakServisi();

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final ExecutorService havuz = Executors.newFixedThreadPool(6, r -> {
        Thread t = new Thread(r, "kapak-yukleyici");
        t.setDaemon(true);
        return t;
    });

    private final Map<String, BufferedImage> bellek = new ConcurrentHashMap<>();
    private final Set<String> indiriliyor = ConcurrentHashMap.newKeySet();

    private KapakServisi() {
        try {
            Files.createDirectories(KASA);
        } catch (IOException ignored) {
        }
    }

    public static KapakServisi getir() {
        return ORNEK;
    }

    /** Swing çizimi sırasında bloklamadan anında mevcut posteri veya şık varsayılan posteri döndürür. */
    public BufferedImage hemenGetir(Oyun oyun, int w, int h, int koseYaricap) {
        if (oyun == null) return null;
        String bellekAnahtar = anahtar(oyun, w, h, true);
        BufferedImage hazir = bellek.get(bellekAnahtar);
        if (hazir != null) return hazir;

        Path yerel = yerelKapakDosyasi(oyun);
        if (yerel != null) {
            BufferedImage okunan = dosyadanOkuVeOlcekle(yerel, w, h, koseYaricap);
            if (okunan != null) {
                bellek.put(bellekAnahtar, okunan);
                return okunan;
            }
        }

        String yedekAnahtar = anahtar(oyun, w, h, false);
        return bellek.computeIfAbsent(yedekAnahtar,
                k -> sikVarsayilanPoster(oyun, w, h, koseYaricap));
    }

    /**
     * Gerçek yüksek çözünürlüklü kapak görseli henüz diskte yoksa arka planda indirir,
     * hazır olduğunda Swing arayüz iş parçacığında dinleyiciyi tetikler.
     */
    public void arkaPlandaHazirla(Oyun oyun, int w, int h, int koseYaricap,
                                  BiConsumer<Oyun, String> veritabaniKaydet,
                                   Runnable arayuzYenile) {
        if (oyun == null) return;
        String gercekAnahtar = anahtar(oyun, w, h, true);
        if (bellek.containsKey(gercekAnahtar)) return;

        String tekilIs = OyunTarayici.anahtar(oyun.getAd());
        if (tekilIs.isEmpty() || !indiriliyor.add(tekilIs)) return;

        havuz.submit(() -> {
            try {
                Path yerel = yerelKapakDosyasi(oyun);
                boolean yeniBulundu = false;
                if (yerel == null) {
                    yerel = internettenKapakIndir(oyun);
                    yeniBulundu = (yerel != null);
                }
                if (yerel != null) {
                    String yolStr = yerel.toAbsolutePath().normalize().toString();
                    if (oyun.getKapakYolu() == null || oyun.getKapakYolu().isBlank() || yeniBulundu) {
                        oyun.setKapakYolu(yolStr);
                        if (veritabaniKaydet != null && oyun.getId() > 0) {
                            veritabaniKaydet.accept(oyun, yolStr);
                        }
                    }
                    BufferedImage res = dosyadanOkuVeOlcekle(yerel, w, h, koseYaricap);
                    if (res != null) {
                        bellek.put(gercekAnahtar, res);
                        BaskinRenkCikarici.onbellekTemizle(oyun);
                        if (arayuzYenile != null) {
                            SwingUtilities.invokeLater(arayuzYenile);
                        }
                    }
                }
            } finally {
                indiriliyor.remove(tekilIs);
            }
        });
    }

    public void onbellekTemizle(Oyun oyun) {
        if (oyun == null) return;
        String onEk = OyunTarayici.anahtar(oyun.getAd()) + "_";
        bellek.keySet().removeIf(k -> k.startsWith(onEk));
        BaskinRenkCikarici.onbellekTemizle(oyun);
    }

    private Path yerelKapakDosyasi(Oyun oyun) {
        if (oyun.getKapakYolu() != null && !oyun.getKapakYolu().isBlank()) {
            try {
                Path p = Paths.get(oyun.getKapakYolu());
                if (Files.isRegularFile(p)) return p;
            } catch (Exception ignored) {
            }
        }
        String temiz = YedekYoneticisi.temizle(oyun.getAd());
        if (!temiz.isEmpty()) {
            Path kasada = KASA.resolve(temiz + ".jpg");
            if (Files.isRegularFile(kasada)) return kasada;
        }
        if (oyun.getExeYolu() != null) {
            Matcher m = STEAM_ID.matcher(oyun.getExeYolu());
            if (m.find()) {
                Path sp = OyunTarayici.steamYerelKapakBul(
                        Paths.get("C:\\Program Files (x86)\\Steam"), null, m.group(1));
                if (sp != null) return sp;
            }
        }
        return null;
    }

    private Path internettenKapakIndir(Oyun oyun) {
        String temizDosya = YedekYoneticisi.temizle(oyun.getAd());
        if (temizDosya.isEmpty()) return null;
        Path hedef = KASA.resolve(temizDosya + ".jpg");

        // 0) Epic Games kataloğundan doğrudan resmi kapak görseli adresi biliniyorsa (DieselGameBoxTall)
        String epicUrl = OyunTarayici.epicKapakUrlGetir(oyun.getAd());
        if (epicUrl != null && !epicUrl.isBlank()) {
            // Yüksek hız ve makul boyut için Epic CDN yeniden boyutlandırma parametresi
            String hizliEpicUrl = epicUrl.contains("?") ? epicUrl : (epicUrl + "?h=600&resize=1");
            if (gorselIndirVeKaydet(hizliEpicUrl, hedef) || gorselIndirVeKaydet(epicUrl, hedef)) {
                return hedef;
            }
        }

        // 1) Doğrudan Steam AppID biliniyorsa
        if (oyun.getExeYolu() != null) {
            Matcher m = STEAM_ID.matcher(oyun.getExeYolu());
            if (m.find()) {
                if (steamCdnIndir(m.group(1), hedef)) return hedef;
            }
        }

        // 2) Steam Store Search üzerinden başlıkla eşleştir (GTA V, Rocket League, Witcher 3 vb.)
        String appId = steamMagazadaAra(oyun.getAd());
        if (appId != null && steamCdnIndir(appId, hedef)) {
            return hedef;
        }

        // 3) Steam'de olmayan oyunlar için (Fortnite, Valorant, LoL vb.) Wikipedia resmi kapak görseli
        if (wikipediaKapakIndir(oyun.getAd(), hedef)) {
            return hedef;
        }
        return null;
    }

    private boolean steamCdnIndir(String appId, Path hedef) {
        String[] adresler = {
                "https://cdn.cloudflare.steamstatic.com/steam/apps/" + appId + "/library_600x900.jpg",
                "https://cdn.cloudflare.steamstatic.com/steam/apps/" + appId + "/header.jpg"
        };
        for (String url : adresler) {
            if (gorselIndirVeKaydet(url, hedef)) return true;
        }
        return false;
    }

    private String steamMagazadaAra(String hamAd) {
        String[] sorgular = sadelestirilmisSorgular(hamAd);
        for (String sorgu : sorgular) {
            try {
                String url = "https://store.steampowered.com/api/storesearch/?term="
                        + URLEncoder.encode(sorgu, StandardCharsets.UTF_8) + "&l=english&cc=US";
                HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(6))
                        .header("User-Agent", "OyunMerkezi/2.0")
                        .GET().build();
                HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (resp.statusCode() != 200) continue;
                JsonObject kok = JsonParser.parseString(resp.body()).getAsJsonObject();
                JsonArray items = kok.getAsJsonArray("items");
                if (items == null || items.isEmpty()) continue;

                String arananKey = OyunTarayici.anahtar(sorgu);
                for (JsonElement el : items) {
                    JsonObject item = el.getAsJsonObject();
                    String bulunanAd = item.has("name") ? item.get("name").getAsString() : "";
                    String bulunanKey = OyunTarayici.anahtar(bulunanAd);
                    if (bulunanKey.equals(arananKey) || bulunanKey.contains(arananKey) || arananKey.contains(bulunanKey)) {
                        return String.valueOf(item.get("id").getAsInt());
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private boolean wikipediaKapakIndir(String hamAd, Path hedef) {
        String baz = hamAd.replace("®", "").replace("™", "")
                .replaceAll("(?i)\\s+(enhanced|definitive edition|goty|remastered)$", "").trim();
        String slug = baz.replace(' ', '_');
        String[] adaylar = {slug + "_(video_game)", slug};
        for (String s : adaylar) {
            try {
                String url = "https://en.wikipedia.org/api/rest_v1/page/summary/"
                        + URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
                HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(6))
                        .header("User-Agent", "OyunMerkezi/2.0")
                        .GET().build();
                HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (resp.statusCode() != 200) continue;
                JsonObject kok = JsonParser.parseString(resp.body()).getAsJsonObject();
                String imgUrl = null;
                if (kok.has("thumbnail") && kok.get("thumbnail").isJsonObject()) {
                    JsonObject th = kok.getAsJsonObject("thumbnail");
                    if (th.has("source")) imgUrl = th.get("source").getAsString();
                }
                if (imgUrl != null && gorselIndirVeKaydet(imgUrl, hedef)) {
                    return true;
                }
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    private boolean gorselIndirVeKaydet(String url, Path hedef) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .header("User-Agent", "OyunMerkezi/2.0")
                    .GET().build();
            HttpResponse<byte[]> resp = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
            if (resp.statusCode() != 200 || resp.body() == null || resp.body().length < 1500) {
                return false;
            }
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(resp.body()));
            if (img == null || img.getWidth() < 80 || img.getHeight() < 80) return false;

            // Alfa kanalı varsa RGB'ye çevirip JPEG kaydet
            BufferedImage rgb = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = rgb.createGraphics();
            g.setColor(new Color(0x141720));
            g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
            g.drawImage(img, 0, 0, null);
            g.dispose();
            Files.createDirectories(hedef.getParent());
            ImageIO.write(rgb, "jpg", hedef.toFile());
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private static String[] sadelestirilmisSorgular(String ad) {
        String temiz = ad.replace("®", "").replace("™", "").trim();
        String sade = temiz.replaceAll("(?i)\\s+(enhanced|edition|definitive|remastered|complete|goty).*$", "").trim();
        if (!sade.isEmpty() && !sade.equalsIgnoreCase(temiz)) {
            return new String[]{temiz, sade};
        }
        return new String[]{temiz};
    }

    private static BufferedImage dosyadanOkuVeOlcekle(Path yol, int hedefW, int hedefH, int yaricap) {
        try {
            BufferedImage ham = ImageIO.read(yol.toFile());
            if (ham == null) return null;
            return kapakKesVeYuvarla(ham, hedefW, hedefH, yaricap);
        } catch (IOException ex) {
            return null;
        }
    }

    /** Görseli sündürmeden (center-crop / cover) hedef poster oranına oturtur ve köşelerini yuvarlar. */
    public static BufferedImage kapakKesVeYuvarla(BufferedImage kaynak, int w, int h, int yaricap) {
        BufferedImage sonuc = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = sonuc.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

        if (yaricap > 0) {
            g2.setClip(new RoundRectangle2D.Float(0, 0, w, h, yaricap, yaricap));
        }

        double oran = Math.max(w / (double) kaynak.getWidth(), h / (double) kaynak.getHeight());
        int cizW = (int) Math.ceil(kaynak.getWidth() * oran);
        int cizH = (int) Math.ceil(kaynak.getHeight() * oran);
        int x = (w - cizW) / 2;
        int y = (h - cizH) / 2;

        // Yatay banner (header.jpg) dikey postere giriyorsa arka plana bulanık koyu ton + ortaya tam banner koy
        double kaynakOran = kaynak.getWidth() / (double) kaynak.getHeight();
        double hedefOran = w / (double) h;
        if (kaynakOran > 1.35 && hedefOran < 0.85) {
            g2.drawImage(kaynak, x, y, cizW, cizH, null);
            g2.setColor(new Color(12, 15, 22, 185));
            g2.fillRect(0, 0, w, h);
            int icW = w;
            int icH = Math.max(1, (int) (w / kaynakOran));
            g2.drawImage(kaynak, 0, (h - icH) / 2 - h / 12, icW, icH, null);
        } else {
            g2.drawImage(kaynak, x, y, cizW, cizH, null);
        }
        g2.dispose();
        return sonuc;
    }

    /** Görseli olmayan oyunlar için modern gradyanlı, ikonlu ve tipografili şık poster üretir. */
    private static BufferedImage sikVarsayilanPoster(Oyun oyun, int w, int h, int yaricap) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = img.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        if (yaricap > 0) {
            g2.setClip(new RoundRectangle2D.Float(0, 0, w, h, yaricap, yaricap));
        }

        Color[] palet = posterPaleti(oyun.getPlatform(), oyun.getAd());
        g2.setPaint(new GradientPaint(0, 0, palet[0], w, h, palet[1]));
        g2.fillRect(0, 0, w, h);

        // Parlak neon ışık halkası
        g2.setPaint(new RadialGradientPaint(
                new Point2D.Float(w * 0.78f, h * 0.20f),
                Math.max(w, h) * 0.75f,
                new float[]{0f, 1f},
                new Color[]{new Color(palet[2].getRed(), palet[2].getGreen(), palet[2].getBlue(), 115),
                        new Color(0, 0, 0, 0)}));
        g2.fillRect(0, 0, w, h);

        // Dekoratif ince geometrik çizgiler
        g2.setColor(new Color(255, 255, 255, 16));
        g2.setStroke(new BasicStroke(1.2f));
        g2.drawOval(w / 2 - 44, h / 3 - 44, 88, 88);

        // .exe sistem ikonu veya baş harf amblemi
        Icon exeIkon = sistemIkonu(oyun.getExeYolu());
        int merkezY = h / 3;
        if (exeIkon != null && w >= 100) {
            int ix = (w - exeIkon.getIconWidth()) / 2;
            int iy = merkezY - exeIkon.getIconHeight() / 2;
            exeIkon.paintIcon(null, g2, ix, iy);
        } else if (w >= 90) {
            String harfler = basHarfler(oyun.getAd());
            g2.setFont(new Font("Segoe UI", Font.BOLD, Math.max(20, w / 5)));
            FontMetrics fm = g2.getFontMetrics();
            g2.setColor(new Color(255, 255, 255, 220));
            g2.drawString(harfler, (w - fm.stringWidth(harfler)) / 2, merkezY + fm.getAscent() / 3);
        }

        if (w >= 120) {
            g2.setFont(new Font("Segoe UI", Font.BOLD, 14));
            FontMetrics fm = g2.getFontMetrics();
            List<String> satirlar = baslikSar(oyun.getAd(), fm, w - 28);
            int sy = h / 2 + 22;
            g2.setColor(new Color(240, 243, 250, 235));
            for (int i = 0; i < Math.min(2, satirlar.size()); i++) {
                String s = satirlar.get(i);
                g2.drawString(s, (w - fm.stringWidth(s)) / 2, sy + i * 19);
            }
        }

        g2.dispose();
        return img;
    }

    private static Icon sistemIkonu(String exeYolu) {
        if (exeYolu == null || exeYolu.startsWith("steam://") || exeYolu.startsWith("com.epicgames")) {
            return null;
        }
        try {
            File f = new File(exeYolu);
            if (f.isFile()) {
                return FileSystemView.getFileSystemView().getSystemIcon(f);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Color[] posterPaleti(String platform, String ad) {
        int h = Math.abs((ad == null ? "" : ad).hashCode());
        if ("STEAM".equals(platform)) {
            return new Color[]{new Color(0x132238), new Color(0x0D1522), new Color(0x38BDF8)};
        }
        if ("EPIC".equals(platform)) {
            return (h % 2 == 0)
                    ? new Color[]{new Color(0x231B38), new Color(0x11131C), new Color(0xA78BFA)}
                    : new Color[]{new Color(0x1E2436), new Color(0x10131B), new Color(0x818CF8)};
        }
        return new Color[]{new Color(0x132C28), new Color(0x0E171B), new Color(0x34D399)};
    }

    private static String basHarfler(String ad) {
        if (ad == null || ad.isBlank()) return "OY";
        String[] p = ad.trim().split("\\s+");
        if (p.length == 1) return p[0].substring(0, Math.min(2, p[0].length())).toUpperCase();
        return ("" + p[0].charAt(0) + p[1].charAt(0)).toUpperCase();
    }

    private static List<String> baslikSar(String ad, FontMetrics fm, int maxW) {
        List<String> s = new ArrayList<>();
        if (ad == null || ad.isBlank()) return s;
        String[] kelimeler = ad.split("\\s+");
        StringBuilder aktif = new StringBuilder();
        for (String k : kelimeler) {
            if (aktif.length() == 0) aktif.append(k);
            else if (fm.stringWidth(aktif + " " + k) <= maxW) aktif.append(' ').append(k);
            else {
                s.add(aktif.toString());
                aktif.setLength(0);
                aktif.append(k);
            }
        }
        if (aktif.length() > 0) s.add(aktif.toString());
        return s;
    }

    private static String anahtar(Oyun o, int w, int h, boolean gercek) {
        return OyunTarayici.anahtar(o.getAd()) + "_" + w + "x" + h + (gercek ? "_r" : "_d");
    }
}
