package servis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import model.Oyun;

/**
 * Oyun listelerinde hızlı isim ve kısaltma araması ("rdr" -> "Red Dead Redemption 2",
 * "gta" -> "Grand Theft Auto V Enhanced" vb.) ile kurulu oyunları üste sıralama yardımcısı.
 */
public final class OyunArama {
    private static final Map<String, Boolean> YUKLU_ONBELLEK = new HashMap<>();

    private OyunArama() {}

    public static boolean diskteYukluMu(Oyun o) {
        if (o == null) return false;
        String yol = o.getExeYolu();
        if (yol == null || yol.isBlank()) return false;
        return YUKLU_ONBELLEK.computeIfAbsent(yol, k -> {
            Path p = OyunKlasorBulucu.otomatikBul(k);
            return p != null && Files.isDirectory(p);
        });
    }

    public static void yukluOnbellekTemizle() {
        YUKLU_ONBELLEK.clear();
    }

    /** Yüklü oyunları listenin en üstüne, ardından alfabetik sıraya göre dizilmiş kopya döndürür. */
    public static List<Oyun> yukluOlanlariUsteSirala(List<Oyun> kaynak) {
        List<Oyun> kopya = new ArrayList<>(kaynak);
        kopya.sort(Comparator
                .comparing((Oyun o) -> !diskteYukluMu(o))
                .thenComparing(o -> norm(o.getAd())));
        return kopya;
    }

    /**
     * Sorgu metnini oyun adıyla eşleştirir; Türkçe karakter duyarsız tam/parça eşleşmesine ek olarak
     * kelime baş harfi kısaltmalarını ("rdr", "rdr2", "gta", "cs2") da puana göre sıralar.
     */
    public static List<Oyun> filtrele(List<Oyun> tumOyunlar, String sorgu) {
        if (tumOyunlar == null || tumOyunlar.isEmpty()) return List.of();
        String aranan = norm(sorgu);
        if (aranan.isEmpty()) {
            return new ArrayList<>(tumOyunlar);
        }
        String arananSikistirilmis = aranan.replace(" ", "");

        List<Eslesme> eslesenler = new ArrayList<>();
        for (Oyun o : tumOyunlar) {
            int puan = eslesmePuani(o, aranan, arananSikistirilmis);
            if (puan > 0) {
                if (diskteYukluMu(o)) puan += 25;
                eslesenler.add(new Eslesme(o, puan));
            }
        }
        eslesenler.sort(Comparator.comparingInt((Eslesme e) -> e.puan).reversed()
                .thenComparing(e -> norm(e.oyun.getAd())));

        List<Oyun> sonuc = new ArrayList<>(eslesenler.size());
        for (Eslesme e : eslesenler) {
            sonuc.add(e.oyun);
        }
        return sonuc;
    }

    private static int eslesmePuani(Oyun o, String aranan, String arananSikisik) {
        if (o == null || o.getAd() == null) return 0;
        String ad = norm(o.getAd());
        String adSikisik = ad.replace(" ", "");
        String kisaltma = basHarfler(ad);

        if (ad.equals(aranan) || adSikisik.equals(arananSikisik)) return 200;
        if (kisaltma.equals(arananSikisik)) return 185;
        if (ad.startsWith(aranan) || adSikisik.startsWith(arananSikisik)) return 165;
        if (kisaltma.startsWith(arananSikisik) && arananSikisik.length() >= 2) return 155;
        if (ad.contains(aranan) || adSikisik.contains(arananSikisik)) return 120;
        return 0;
    }

    private static String basHarfler(String temizAd) {
        StringBuilder sb = new StringBuilder();
        for (String kelime : temizAd.split("\\s+")) {
            if (kelime.isEmpty()) continue;
            char ilk = kelime.charAt(0);
            sb.append(ilk);
            // Kelime tamamen rakamsa ve birden çok haneyse onu da ekle
            if (Character.isDigit(ilk) && kelime.length() > 1) {
                sb.append(kelime.substring(1));
            }
        }
        return sb.toString();
    }

    public static String norm(String s) {
        if (s == null) return "";
        return s.trim()
                .replace('İ', 'i').replace('I', 'i').replace('ı', 'i')
                .replace('Ş', 's').replace('ş', 's')
                .replace('Ğ', 'g').replace('ğ', 'g')
                .replace('Ü', 'u').replace('ü', 'u')
                .replace('Ö', 'o').replace('ö', 'o')
                .replace('Ç', 'c').replace('ç', 'c')
                .toLowerCase(Locale.ENGLISH)
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    /** MySQL çevrimdışıyken (id == 0) yama kayıtlarını oyunla eşleştirmek için kararlı negatif sanal ID üretir. */
    public static int etkinOyunId(Oyun o) {
        if (o == null) return 0;
        if (o.getId() > 0) return o.getId();
        int h = Math.abs(OyunTarayici.anahtar(o.getAd()).hashCode());
        return -((h % 900_000) + 1);
    }

    private static final class Eslesme {
        final Oyun oyun;
        final int puan;
        Eslesme(Oyun oyun, int puan) { this.oyun = oyun; this.puan = puan; }
    }
}
