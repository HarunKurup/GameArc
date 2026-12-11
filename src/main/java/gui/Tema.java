package gui;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.swing.SwingUtilities;
import javax.swing.Timer;

import model.Oyun;
import servis.BaskinRenkCikarici;
import servis.BaskinRenkCikarici.Palet;
import servis.KapakServisi;

public final class Tema {
    private static final Palet VARSAYILAN = new Palet(
            new Color(0x6D8BFF),
            new Color(0x9D7BFF),
            new Color(0x0E1016),
            new Color(0x151922),
            new Color(0x1E2331),
            new Color(0x28314E)
    );

    public static volatile Color ARKA = VARSAYILAN.arka;
    public static volatile Color YUZEY = VARSAYILAN.yuzey;
    public static volatile Color KART = VARSAYILAN.kart;
    public static volatile Color SECIM = VARSAYILAN.secim;
    public static volatile Color VURGU = VARSAYILAN.vurgu;
    public static volatile Color VURGU_IKINCIL = VARSAYILAN.vurguIkincil;

    public static final Color YAZI = new Color(0xEFF2F8);
    public static final Color SOLUK = new Color(0x96A0B5);
    public static final Color TEHLIKE = new Color(0xF05D67);
    public static final Color BASARI = new Color(0x34D399);

    public static final Font BASLIK = new Font("Segoe UI", Font.BOLD, 26);
    public static final Font KALIN = new Font("Segoe UI", Font.BOLD, 14);
    public static final Font NORMAL = new Font("Segoe UI", Font.PLAIN, 14);
    public static final Font KUCUK = new Font("Segoe UI", Font.PLAIN, 12);

    private static final int GECIS_SURESI_MS = 440;
    private static final int KARE_ARALIGI_MS = 16; // ~60 FPS

    private static final List<Runnable> DINLEYICILER = new CopyOnWriteArrayList<>();

    private static Palet baslangicPalet = VARSAYILAN;
    private static Palet hedefPalet = VARSAYILAN;
    private static long animasyonBaslangicMs = 0L;
    private static Timer animasyonZamanlayici;
    private static volatile String aktifOyunAdi = "";

    private Tema() {}

    public static void dinleyiciEkle(Runnable dinleyici) {
        if (dinleyici != null && !DINLEYICILER.contains(dinleyici)) {
            DINLEYICILER.add(dinleyici);
        }
    }

    public static String getAktifOyunAdi() {
        return aktifOyunAdi;
    }

    /**
     * Seçilen oyunun kapak görselindeki baskın rengi çıkarır ve tüm arayüzü
     * yumuşak (cubic ease-out) animasyonla bu palete geçirir.
     */
    public static void oyunaGoreGuncelle(Oyun oyun) {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> oyunaGoreGuncelle(oyun));
            return;
        }
        if (oyun == null) {
            aktifOyunAdi = "";
            paleteGec(VARSAYILAN);
            return;
        }
        aktifOyunAdi = oyun.getAd() != null ? oyun.getAd() : "";
        BufferedImage poster = KapakServisi.getir().hemenGetir(oyun, 182, 272, 18);
        Palet yeniPalet = BaskinRenkCikarici.paletCikar(oyun, poster);
        paleteGec(yeniPalet);
    }

    public static void varsayilanaDon() {
        oyunaGoreGuncelle(null);
    }

    public static synchronized void paleteGec(Palet yeniHedef) {
        if (yeniHedef == null) return;
        if (paletEsitMi(hedefPalet, yeniHedef)) return;

        baslangicPalet = new Palet(VURGU, VURGU_IKINCIL, ARKA, YUZEY, KART, SECIM);
        hedefPalet = yeniHedef;
        animasyonBaslangicMs = System.currentTimeMillis();

        if (animasyonZamanlayici == null) {
            animasyonZamanlayici = new Timer(KARE_ARALIGI_MS, e -> animasyonAdimi());
            animasyonZamanlayici.setCoalesce(true);
        }
        if (!animasyonZamanlayici.isRunning()) {
            animasyonZamanlayici.start();
        }
    }

    private static void animasyonAdimi() {
        long gecen = System.currentTimeMillis() - animasyonBaslangicMs;
        float hamT = Math.min(1.0f, Math.max(0.0f, gecen / (float) GECIS_SURESI_MS));
        // Cubic ease-out: hızlı başlayıp kadifemsi şekilde hedefe oturur
        float t = 1.0f - (float) Math.pow(1.0 - hamT, 3.0);

        VURGU = karistir(baslangicPalet.vurgu, hedefPalet.vurgu, t);
        VURGU_IKINCIL = karistir(baslangicPalet.vurguIkincil, hedefPalet.vurguIkincil, t);
        ARKA = karistir(baslangicPalet.arka, hedefPalet.arka, t);
        YUZEY = karistir(baslangicPalet.yuzey, hedefPalet.yuzey, t);
        KART = karistir(baslangicPalet.kart, hedefPalet.kart, t);
        SECIM = karistir(baslangicPalet.secim, hedefPalet.secim, t);

        if (hamT >= 1.0f && animasyonZamanlayici != null) {
            animasyonZamanlayici.stop();
        }

        for (Runnable r : DINLEYICILER) {
            try {
                r.run();
            } catch (Exception ignored) {
            }
        }
    }

    /** Ana içerik panellerinin arka planına sinematik ortam ışıltısı (Ambilight) çizer. */
    public static void ortamIsiltisiCiz(Graphics2D g2, int w, int h) {
        if (w <= 0 || h <= 0) return;
        g2.setColor(ARKA);
        g2.fillRect(0, 0, w, h);

        float yaricap1 = Math.max(320f, Math.max(w, h) * 0.68f);
        RadialGradientPaint solUstIsilti = new RadialGradientPaint(
                new Point2D.Float(w * 0.18f, -h * 0.06f),
                yaricap1,
                new float[]{0.0f, 0.55f, 1.0f},
                new Color[]{alfa(VURGU, 56), alfa(VURGU, 18), alfa(VURGU, 0)}
        );
        g2.setPaint(solUstIsilti);
        g2.fillRect(0, 0, w, h);

        float yaricap2 = Math.max(260f, Math.max(w, h) * 0.55f);
        RadialGradientPaint sagAltIsilti = new RadialGradientPaint(
                new Point2D.Float(w * 0.88f, h * 0.14f),
                yaricap2,
                new float[]{0.0f, 0.60f, 1.0f},
                new Color[]{alfa(VURGU_IKINCIL, 36), alfa(VURGU_IKINCIL, 10), alfa(VURGU_IKINCIL, 0)}
        );
        g2.setPaint(sagAltIsilti);
        g2.fillRect(0, 0, w, h);
    }

    public static Color alfa(Color c, int alpha) {
        if (c == null) return new Color(0, 0, 0, 0);
        int a = Math.max(0, Math.min(255, alpha));
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), a);
    }

    public static Color aydinlat(Color c, int miktar) {
        if (c == null) return Color.WHITE;
        return new Color(
                Math.max(0, Math.min(255, c.getRed() + miktar)),
                Math.max(0, Math.min(255, c.getGreen() + miktar)),
                Math.max(0, Math.min(255, c.getBlue() + miktar)),
                c.getAlpha());
    }

    public static Color karistir(Color a, Color b, float t) {
        float k = Math.max(0f, Math.min(1f, t));
        int r = Math.round(a.getRed() + (b.getRed() - a.getRed()) * k);
        int g = Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * k);
        int bl = Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * k);
        int al = Math.round(a.getAlpha() + (b.getAlpha() - a.getAlpha()) * k);
        return new Color(
                Math.max(0, Math.min(255, r)),
                Math.max(0, Math.min(255, g)),
                Math.max(0, Math.min(255, bl)),
                Math.max(0, Math.min(255, al)));
    }

    private static boolean paletEsitMi(Palet a, Palet b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        return a.vurgu.equals(b.vurgu)
                && a.vurguIkincil.equals(b.vurguIkincil)
                && a.arka.equals(b.arka);
    }

    public static Color platformRengi(String platform) {
        if (platform == null) return BASARI;
        switch (platform) {
            case "STEAM": return new Color(0x38BDF8);
            case "EPIC":  return new Color(0xC084FC);
            case "RIOT":  return new Color(0xFF4655);
            default:      return BASARI;
        }
    }

    public static String sureYaz(int dakika) {
        if (dakika <= 0) return "0 dk";
        if (dakika < 60) return dakika + " dk";
        int saat = dakika / 60;
        int kalan = dakika % 60;
        return kalan == 0 ? saat + " sa" : saat + " sa " + kalan + " dk";
    }
}
