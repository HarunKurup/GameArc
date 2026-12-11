package servis;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import model.Oyun;

/**
 * Oyun kapak posterlerinden baskın ve canlı tema rengini (dominant & vibrant color)
 * HSB renk uzayı histogramı ve doygunluk ağırlıklandırması ile çıkarır.
 */
public final class BaskinRenkCikarici {
    private static final int TON_DILIM_SAYISI = 24; // 360 / 24 = 15 derecelik renk tonu dilimleri
    private static final Map<String, Palet> ONBELLEK = new ConcurrentHashMap<>();

    public static final class Palet {
        public final Color vurgu;
        public final Color vurguIkincil;
        public final Color arka;
        public final Color yuzey;
        public final Color kart;
        public final Color secim;

        public Palet(Color vurgu, Color vurguIkincil, Color arka, Color yuzey, Color kart, Color secim) {
            this.vurgu = vurgu;
            this.vurguIkincil = vurguIkincil;
            this.arka = arka;
            this.yuzey = yuzey;
            this.kart = kart;
            this.secim = secim;
        }
    }

    private BaskinRenkCikarici() {}

    public static void onbellekTemizle(Oyun oyun) {
        if (oyun == null || oyun.getAd() == null) return;
        String onEk = OyunTarayici.anahtar(oyun.getAd()) + ":";
        ONBELLEK.keySet().removeIf(k -> k.startsWith(onEk));
    }

    /**
     * Seçilen oyunun kapak posterinden tam uyumlu (vurgu + ikincil vurgu + koyu atmosferik arka plan)
     * renk paleti üretir ve önbelleğe alır.
     */
    public static Palet paletCikar(Oyun oyun, BufferedImage poster) {
        if (poster == null) {
            return tonPaletiUret(0.63f, 0.58f);
        }
        String kapakImza = (oyun != null && oyun.getKapakYolu() != null && !oyun.getKapakYolu().isBlank())
                ? oyun.getKapakYolu()
                : "varsayilan";
        String anahtar = (oyun != null ? OyunTarayici.anahtar(oyun.getAd()) : "genel") + ":" + kapakImza;
        Palet hazir = ONBELLEK.get(anahtar);
        if (hazir != null) {
            return hazir;
        }

        Palet hesaplanan = goruntudenCikar(poster);
        ONBELLEK.put(anahtar, hesaplanan);
        return hesaplanan;
    }

    public static Palet goruntudenCikar(BufferedImage gorsel) {
        int w = gorsel.getWidth();
        int h = gorsel.getHeight();
        if (w <= 4 || h <= 4) {
            return tonPaletiUret(0.63f, 0.58f);
        }

        double[] dilimAgirlik = new double[TON_DILIM_SAYISI];
        double[] dilimR = new double[TON_DILIM_SAYISI];
        double[] dilimG = new double[TON_DILIM_SAYISI];
        double[] dilimB = new double[TON_DILIM_SAYISI];

        // Yedek ağırlıklı ortalama (siyah-beyaz / çok düşük doygunluklu kapaklar için)
        double yedekAgirlik = 0;
        double yedekTonSin = 0;
        double yedekTonCos = 0;
        double yedekDoygunluk = 0;

        int adimX = Math.max(1, w / 44);
        int adimY = Math.max(1, h / 64);
        int kenarX = Math.max(2, w / 14);
        int kenarY = Math.max(2, h / 14);
        float[] hsb = new float[3];

        for (int y = kenarY; y < h - kenarY; y += adimY) {
            // Kapakların orta-üst bölgesi genellikle ana görsel karakteri/logosu taşır
            double dikeyOdak = (y < h * 0.72) ? 1.18 : 0.75;
            for (int x = kenarX; x < w - kenarX; x += adimX) {
                int argb = gorsel.getRGB(x, y);
                int alpha = (argb >>> 24) & 0xFF;
                if (alpha < 180) continue;

                int r = (argb >>> 16) & 0xFF;
                int g = (argb >>> 8) & 0xFF;
                int b = argb & 0xFF;

                Color.RGBtoHSB(r, g, b, hsb);
                float ton = hsb[0];
                float doy = hsb[1];
                float par = hsb[2];

                // Çok karanlık gölgeleri ve aşırı patlamış beyazları ele
                if (par < 0.14f) continue;
                if (par > 0.95f && doy < 0.16f) continue;

                if (doy >= 0.06f) {
                    double a = doy * par * dikeyOdak;
                    yedekAgirlik += a;
                    yedekTonSin += Math.sin(ton * 2.0 * Math.PI) * a;
                    yedekTonCos += Math.cos(ton * 2.0 * Math.PI) * a;
                    yedekDoygunluk += doy * a;
                }

                // Soluk gri pikselleri canlı tema seçiminden hariç tut
                if (doy < 0.16f) continue;

                // Canlı ve orta-yüksek parlaklıktaki renklere daha yüksek ağırlık ver
                double canlilik = Math.pow(doy, 1.35) * (0.35 + 0.65 * par) * dikeyOdak;
                int dilim = Math.min(TON_DILIM_SAYISI - 1, (int) (ton * TON_DILIM_SAYISI));

                dilimAgirlik[dilim] += canlilik;
                dilimR[dilim] += r * canlilik;
                dilimG[dilim] += g * canlilik;
                dilimB[dilim] += b * canlilik;
            }
        }

        // Komşu ton dilimlerini yumuşatarak en baskın renk tepesini bul
        int enIyiDilim = -1;
        double enYuksekSkor = 0;
        for (int i = 0; i < TON_DILIM_SAYISI; i++) {
            int onceki = (i - 1 + TON_DILIM_SAYISI) % TON_DILIM_SAYISI;
            int sonraki = (i + 1) % TON_DILIM_SAYISI;
            double komsuluSkor = dilimAgirlik[i] + 0.35 * (dilimAgirlik[onceki] + dilimAgirlik[sonraki]);
            if (dilimAgirlik[i] > 0 && komsuluSkor > enYuksekSkor) {
                enYuksekSkor = komsuluSkor;
                enIyiDilim = i;
            }
        }

        // Monokrom / siyah-beyaz kapak fotoğrafıysa (ör. Limbo, Inside) soğuk gümüş-mavi ton üret
        if (enIyiDilim < 0 || dilimAgirlik[enIyiDilim] <= 0.001) {
            if (yedekAgirlik > 0.001) {
                double aci = Math.atan2(yedekTonSin, yedekTonCos) / (2.0 * Math.PI);
                if (aci < 0) aci += 1.0;
                float ortDoy = (float) Math.min(0.45, Math.max(0.22, yedekDoygunluk / yedekAgirlik));
                return tonPaletiUret((float) aci, ortDoy);
            }
            return tonPaletiUret(0.61f, 0.32f);
        }

        // Kazanan dilim ve yakın komşularının ağırlıklı RGB ortalamasını al
        int onceki = (enIyiDilim - 1 + TON_DILIM_SAYISI) % TON_DILIM_SAYISI;
        int sonraki = (enIyiDilim + 1) % TON_DILIM_SAYISI;
        double topA = dilimAgirlik[enIyiDilim] + 0.30 * (dilimAgirlik[onceki] + dilimAgirlik[sonraki]);
        int ortR = klamp255((dilimR[enIyiDilim] + 0.30 * (dilimR[onceki] + dilimR[sonraki])) / topA);
        int ortG = klamp255((dilimG[enIyiDilim] + 0.30 * (dilimG[onceki] + dilimG[sonraki])) / topA);
        int ortB = klamp255((dilimB[enIyiDilim] + 0.30 * (dilimB[onceki] + dilimB[sonraki])) / topA);

        Color.RGBtoHSB(ortR, ortG, ortB, hsb);
        float anaTon = hsb[0];
        float anaDoy = klamp(hsb[1], 0.54f, 0.86f);

        // İkinci belirgin renk tonu varsa ikincil vurgu olarak değerlendir
        int ikinciDilim = -1;
        double ikinciAgirlik = 0;
        for (int i = 0; i < TON_DILIM_SAYISI; i++) {
            int fark = Math.abs(i - enIyiDilim);
            int daireselFark = Math.min(fark, TON_DILIM_SAYISI - fark);
            if (daireselFark < 3) continue; // Ana tona en az 45 derece uzak olsun
            if (dilimAgirlik[i] > ikinciAgirlik) {
                ikinciAgirlik = dilimAgirlik[i];
                ikinciDilim = i;
            }
        }

        Float ikinciTon = null;
        if (ikinciDilim >= 0 && ikinciAgirlik >= dilimAgirlik[enIyiDilim] * 0.28) {
            int ir = klamp255(dilimR[ikinciDilim] / dilimAgirlik[ikinciDilim]);
            int ig = klamp255(dilimG[ikinciDilim] / dilimAgirlik[ikinciDilim]);
            int ib = klamp255(dilimB[ikinciDilim] / dilimAgirlik[ikinciDilim]);
            float[] ihsb = Color.RGBtoHSB(ir, ig, ib, null);
            ikinciTon = ihsb[0];
        }

        return tonPaletiUret(anaTon, anaDoy, ikinciTon);
    }

    private static Palet tonPaletiUret(float anaTon, float anaDoygunluk) {
        return tonPaletiUret(anaTon, anaDoygunluk, null);
    }

    private static Palet tonPaletiUret(float anaTon, float anaDoygunluk, Float ozelIkinciTon) {
        // Sarı/açık yeşil (0.13 - 0.36) tonlarında beyaz yazı okunabilirliği için parlaklığı dengeli tut
        boolean acikTon = (anaTon >= 0.11f && anaTon <= 0.40f);
        float vurguParlaklik = acikTon ? 0.80f : 0.93f;
        float vurguDoygunluk = acikTon ? Math.max(0.68f, anaDoygunluk) : anaDoygunluk;

        Color vurgu = Color.getHSBColor(anaTon, vurguDoygunluk, vurguParlaklik);

        float ikinciTon = (ozelIkinciTon != null)
                ? ozelIkinciTon
                : sar(anaTon + 0.085f); // ~30 derece analog renk geçişi
        Color vurguIkincil = Color.getHSBColor(ikinciTon,
                klamp(vurguDoygunluk * 0.92f, 0.48f, 0.85f),
                acikTon ? 0.84f : 0.95f);

        // Koyu yüzeyler: oyunun renk kimliğini taşıyan derin sinematik tonlar
        float arkaDoy = klamp(anaDoygunluk * 0.56f, 0.22f, 0.46f);
        Color arka = Color.getHSBColor(anaTon, arkaDoy, 0.095f);
        Color yuzey = Color.getHSBColor(anaTon, klamp(arkaDoy * 0.95f, 0.20f, 0.42f), 0.135f);
        Color kart = Color.getHSBColor(anaTon, klamp(arkaDoy * 0.90f, 0.18f, 0.40f), 0.195f);
        Color secim = Color.getHSBColor(anaTon, klamp(anaDoygunluk * 0.65f, 0.30f, 0.55f), 0.31f);

        return new Palet(vurgu, vurguIkincil, arka, yuzey, kart, secim);
    }

    private static float sar(float ton) {
        float t = ton % 1.0f;
        return t < 0 ? t + 1.0f : t;
    }

    private static float klamp(float d, float alt, float ust) {
        return Math.max(alt, Math.min(ust, d));
    }

    private static int klamp255(double d) {
        return (int) Math.max(0, Math.min(255, Math.round(d)));
    }
}
