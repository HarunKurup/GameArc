package servis;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

import dao.OyunDAO;
import dao.YamaDAO;
import dao.YedekDAO;
import model.Oyun;
import model.SaveYedegi;
import model.TurkceYama;

/**
 * Yüklü oyunların, alınan save yedeklerinin ve Türkçe yama arşivlerinin
 * diskte kapladığı alanı analiz eder; eski/kullanılmayan yedekleri tespit edip
 * tek tıkla güvenli şekilde temizler.
 */
public class DiskAnalizServisi {

    public enum Kategori {
        YUKLU_OYUN("Yüklü Oyun"),
        SAVE_YEDEGI("Save Yedeği"),
        YAMA_YEDEGI("Türkçe Yama Arşivi");

        private final String etiket;
        Kategori(String etiket) { this.etiket = etiket; }
        public String getEtiket() { return etiket; }
    }

    public static final class DepolamaOgesi {
        public final Kategori kategori;
        public final String baslik;
        public final String oyunAdi;
        public final Oyun oyun;
        public final Path yol;
        public final long boyutBayt;
        public final LocalDateTime tarih;
        public final boolean temizlenebilir;
        public final String durumAciklama;
        public final Integer veritabaniId;
        public final Path ekYedekYolu; // Devre dışı yamanın varsa orijinal_*.zip yedeği

        public DepolamaOgesi(Kategori kategori, String baslik, String oyunAdi, Oyun oyun,
                             Path yol, long boyutBayt, LocalDateTime tarih,
                             boolean temizlenebilir, String durumAciklama,
                             Integer veritabaniId, Path ekYedekYolu) {
            this.kategori = kategori;
            this.baslik = baslik;
            this.oyunAdi = oyunAdi;
            this.oyun = oyun;
            this.yol = yol;
            this.boyutBayt = boyutBayt;
            this.tarih = tarih;
            this.temizlenebilir = temizlenebilir;
            this.durumAciklama = durumAciklama;
            this.veritabaniId = veritabaniId;
            this.ekYedekYolu = ekYedekYolu;
        }
    }

    public static final class AnalizRaporu {
        public final List<DepolamaOgesi> ogeler;
        public final long oyunToplamBayt;
        public final long saveToplamBayt;
        public final long yamaToplamBayt;
        public final long temizlenebilirBayt;
        public final int yukluOyunSayisi;
        public final int toplamYedekSayisi;
        public final int temizlenebilirSayisi;
        public final long diskToplamBayt;
        public final long diskBosBayt;
        public final String anaSurucuAdi;

        public AnalizRaporu(List<DepolamaOgesi> ogeler, long oyunToplamBayt,
                            long saveToplamBayt, long yamaToplamBayt, long temizlenebilirBayt,
                            int yukluOyunSayisi, int toplamYedekSayisi, int temizlenebilirSayisi,
                            long diskToplamBayt, long diskBosBayt, String anaSurucuAdi) {
            this.ogeler = ogeler;
            this.oyunToplamBayt = oyunToplamBayt;
            this.saveToplamBayt = saveToplamBayt;
            this.yamaToplamBayt = yamaToplamBayt;
            this.temizlenebilirBayt = temizlenebilirBayt;
            this.yukluOyunSayisi = yukluOyunSayisi;
            this.toplamYedekSayisi = toplamYedekSayisi;
            this.temizlenebilirSayisi = temizlenebilirSayisi;
            this.diskToplamBayt = diskToplamBayt;
            this.diskBosBayt = diskBosBayt;
            this.anaSurucuAdi = anaSurucuAdi;
        }
    }

    public static final class TemizlikSonucu {
        public final int silinenAdet;
        public final long kazanilanBayt;

        public TemizlikSonucu(int silinenAdet, long kazanilanBayt) {
            this.silinenAdet = silinenAdet;
            this.kazanilanBayt = kazanilanBayt;
        }
    }

    private final OyunDAO oyunDao;
    private final YedekDAO yedekDao;
    private final YamaDAO yamaDao;
    private final Path saveKok;
    private final Path yamaKok;

    public DiskAnalizServisi() {
        this(new OyunDAO(), new YedekDAO(), new YamaDAO(),
                YedekYoneticisi.getir().kok(),
                new YamaYoneticisi().kok());
    }

    public DiskAnalizServisi(OyunDAO oyunDao, YedekDAO yedekDao, YamaDAO yamaDao,
                             Path saveKok, Path yamaKok) {
        this.oyunDao = oyunDao;
        this.yedekDao = yedekDao;
        this.yamaDao = yamaDao;
        this.saveKok = saveKok;
        this.yamaKok = yamaKok;
    }

    public AnalizRaporu analizEt(int korunacakSonYedekSayisi) {
        int koru = Math.max(1, korunacakSonYedekSayisi);
        List<Oyun> oyunlar;
        try {
            oyunlar = oyunDao.listele();
            if (oyunlar.isEmpty()) {
                oyunlar = OyunTarayici.tumunuTara();
            }
        } catch (SQLException ex) {
            oyunlar = OyunTarayici.tumunuTara();
        }

        Map<Integer, Oyun> idHarita = new HashMap<>();
        Map<String, Oyun> temizAdHarita = new HashMap<>();
        for (Oyun o : oyunlar) {
            if (o.getId() > 0) idHarita.put(o.getId(), o);
            temizAdHarita.put(YedekYoneticisi.temizle(o.getAd()).toLowerCase(Locale.ENGLISH), o);
        }

        List<DepolamaOgesi> ogeler = new ArrayList<>();
        Set<Path> sayilanOyunKlasorleri = new HashSet<>();

        // 1) Yüklü oyunların kurulum klasörlerini tara
        long oyunToplam = 0L;
        int yukluOyunAdet = 0;
        Path ornekSurucuYolu = null;

        for (Oyun o : oyunlar) {
            Path kurulum = OyunKlasorBulucu.bul(o, yamaDao);
            if (kurulum == null || !Files.isDirectory(kurulum)) continue;
            Path norm = kurulum.toAbsolutePath().normalize();
            // Windows kök veya sistem klasörlerini yanlışlıkla taramamak için koruma
            if (norm.getNameCount() < 2) continue;
            if (!sayilanOyunKlasorleri.add(norm)) continue;

            long boyut = klasorBoyutuHesapla(norm);
            if (boyut <= 0) continue;

            if (ornekSurucuYolu == null) ornekSurucuYolu = norm;
            oyunToplam += boyut;
            yukluOyunAdet++;
            ogeler.add(new DepolamaOgesi(
                    Kategori.YUKLU_OYUN,
                    o.getAd(),
                    o.getAd(),
                    o,
                    norm,
                    boyut,
                    sonDegisiklikTarihi(norm),
                    false,
                    "Kurulu Oyun (" + o.getPlatform() + ")",
                    o.getId() > 0 ? o.getId() : null,
                    null
            ));
        }

        // 2) Save yedeklerini (veritabanı + disk klasörü) tara
        List<DepolamaOgesi> saveOgeleri = saveYedekleriniTara(idHarita, temizAdHarita, koru);
        long saveToplam = 0L;
        for (DepolamaOgesi s : saveOgeleri) {
            saveToplam += s.boyutBayt;
            ogeler.add(s);
        }

        // 3) Türkçe yama paketlerini ve orijinal dosya yedeklerini tara
        List<DepolamaOgesi> yamaOgeleri = yamaYedekleriniTara(idHarita, temizAdHarita);
        long yamaToplam = 0L;
        for (DepolamaOgesi y : yamaOgeleri) {
            yamaToplam += y.boyutBayt;
            ogeler.add(y);
        }

        // En çok yer tutanları en üstte listele
        ogeler.sort(Comparator.comparingLong((DepolamaOgesi d) -> d.boyutBayt).reversed());

        long temizlenebilirToplam = 0L;
        int temizlenebilirAdet = 0;
        for (DepolamaOgesi d : ogeler) {
            if (d.temizlenebilir) {
                temizlenebilirToplam += d.boyutBayt;
                temizlenebilirAdet++;
            }
        }

        // Ana sürücü boş/toplam kapasite bilgisi
        Path surucuHedef = ornekSurucuYolu != null ? ornekSurucuYolu : Paths.get(System.getProperty("user.home"));
        Path kokSurucu = surucuHedef.toAbsolutePath().getRoot();
        File surucuDosya = (kokSurucu != null ? kokSurucu : surucuHedef).toFile();
        long diskToplam = Math.max(0L, surucuDosya.getTotalSpace());
        long diskBos = Math.max(0L, surucuDosya.getUsableSpace());
        String surucuAdi = kokSurucu != null ? kokSurucu.toString() : "Disk";

        return new AnalizRaporu(
                ogeler,
                oyunToplam,
                saveToplam,
                yamaToplam,
                temizlenebilirToplam,
                yukluOyunAdet,
                saveOgeleri.size() + yamaOgeleri.size(),
                temizlenebilirAdet,
                diskToplam,
                diskBos,
                surucuAdi
        );
    }

    private List<DepolamaOgesi> saveYedekleriniTara(Map<Integer, Oyun> idHarita,
                                                    Map<String, Oyun> temizAdHarita,
                                                    int korunacakAdet) {
        Map<Path, SaveKaydiGecici> bulunanlar = new HashMap<>();

        try {
            for (SaveYedegi y : yedekDao.tumunuListele()) {
                Path p = Paths.get(y.getDosyaYolu()).toAbsolutePath().normalize();
                if (!Files.exists(p)) continue;
                Oyun o = idHarita.get(y.getOyunId());
                String grup = o != null ? YedekYoneticisi.temizle(o.getAd()).toLowerCase(Locale.ENGLISH)
                        : (p.getParent() != null && p.getParent().getFileName() != null
                        ? p.getParent().getFileName().toString().toLowerCase(Locale.ENGLISH) : "bilinmeyen");
                bulunanlar.put(p, new SaveKaydiGecici(p, grup, o, y.getId(), y.getTarih(), y.getSurumNotu()));
            }
        } catch (Exception ignored) {
        }

        // Veritabanı kapalıysa veya veritabanında kaydı kalmamış yetim yedek dosyaları varsa diskten de yakala
        if (saveKok != null && Files.isDirectory(saveKok)) {
            try (Stream<Path> oyunKlasorleri = Files.list(saveKok)) {
                oyunKlasorleri.filter(Files::isDirectory).forEach(altKlasor -> {
                    String klasorAdi = altKlasor.getFileName().toString();
                    String grup = klasorAdi.toLowerCase(Locale.ENGLISH);
                    Oyun eslesenOyun = temizAdHarita.get(grup);
                    try (Stream<Path> yedekDosyalari = Files.list(altKlasor)) {
                        yedekDosyalari.forEach(dosya -> {
                            Path norm = dosya.toAbsolutePath().normalize();
                            bulunanlar.computeIfAbsent(norm, k -> new SaveKaydiGecici(
                                    norm, grup, eslesenOyun, null, sonDegisiklikTarihi(norm), null));
                        });
                    } catch (IOException ignored) {
                    }
                });
            } catch (IOException ignored) {
            }
        }

        // Her oyun grubunun yedeklerini en yeniden en eskiye sırala
        Map<String, List<SaveKaydiGecici>> gruplar = new HashMap<>();
        for (SaveKaydiGecici k : bulunanlar.values()) {
            gruplar.computeIfAbsent(k.grupAnahtari, g -> new ArrayList<>()).add(k);
        }

        List<DepolamaOgesi> sonuc = new ArrayList<>();
        for (List<SaveKaydiGecici> liste : gruplar.values()) {
            liste.sort(Comparator.comparing((SaveKaydiGecici k) -> k.tarih).reversed());
            for (int i = 0; i < liste.size(); i++) {
                SaveKaydiGecici k = liste.get(i);
                long boyut = klasorBoyutuHesapla(k.yol);
                if (boyut < 0) boyut = 0;
                String oyunAdi = k.oyun != null ? k.oyun.getAd()
                        : (k.yol.getParent() != null ? k.yol.getParent().getFileName().toString() : "Bilinmeyen Oyun");
                boolean eskiMi = (i >= korunacakAdet) || (k.oyun == null && k.veritabaniId == null && liste.size() > korunacakAdet);
                String surumEtiket = k.not != null && !k.not.isBlank()
                        ? (oyunAdi + " — " + k.not)
                        : (oyunAdi + " (" + k.yol.getFileName().toString() + ")");
                String durum = eskiMi
                        ? "Eski Save Yedeği (Temizlenebilir)"
                        : ("Son Yedek #" + (i + 1) + " (Korunuyor)");

                sonuc.add(new DepolamaOgesi(
                        Kategori.SAVE_YEDEGI,
                        surumEtiket,
                        oyunAdi,
                        k.oyun,
                        k.yol,
                        boyut,
                        k.tarih,
                        eskiMi,
                        durum,
                        k.veritabaniId,
                        null
                ));
            }
        }
        return sonuc;
    }

    private List<DepolamaOgesi> yamaYedekleriniTara(Map<Integer, Oyun> idHarita,
                                                    Map<String, Oyun> temizAdHarita) {
        List<DepolamaOgesi> sonuc = new ArrayList<>();
        Set<Path> islenenDosyalar = new HashSet<>();

        try {
            for (TurkceYama y : yamaDao.tumunuListele()) {
                Path paket = y.getPaketYolu() != null ? Paths.get(y.getPaketYolu()).toAbsolutePath().normalize() : null;
                Path orijinalYedek = (y.getYedekYolu() != null && !y.getYedekYolu().isBlank())
                        ? Paths.get(y.getYedekYolu()).toAbsolutePath().normalize() : null;

                long toplamBoyut = 0L;
                if (paket != null && Files.exists(paket)) {
                    toplamBoyut += klasorBoyutuHesapla(paket);
                    islenenDosyalar.add(paket);
                }
                if (orijinalYedek != null && Files.exists(orijinalYedek)) {
                    toplamBoyut += klasorBoyutuHesapla(orijinalYedek);
                    islenenDosyalar.add(orijinalYedek);
                }
                if (toplamBoyut <= 0 && paket == null) continue;

                Oyun o = idHarita.get(y.getOyunId());
                String oyunAdi = o != null ? o.getAd() : "Oyun #" + y.getOyunId();
                boolean temizlenebilir = !y.isAktif();
                String durum = y.isAktif()
                        ? "Aktif Türkçe Yama + Orijinal Yedek (Korunuyor)"
                        : "Devre Dışı Eski Yama (Temizlenebilir)";

                sonuc.add(new DepolamaOgesi(
                        Kategori.YAMA_YEDEGI,
                        oyunAdi + " — " + y.getYamaAdi(),
                        oyunAdi,
                        o,
                        paket != null ? paket : orijinalYedek,
                        toplamBoyut,
                        y.getTarih(),
                        temizlenebilir,
                        durum,
                        y.getId(),
                        orijinalYedek
                ));
            }
        } catch (Exception ignored) {
        }

        // Diskteki ~/OyunMerkeziYamalari altında veritabanına bağlı olmayan dosyaları da tara
        if (yamaKok != null && Files.isDirectory(yamaKok)) {
            try (Stream<Path> oyunKlasorleri = Files.list(yamaKok)) {
                oyunKlasorleri.filter(Files::isDirectory).forEach(altKlasor -> {
                    String klasorAdi = altKlasor.getFileName().toString();
                    Oyun eslesen = temizAdHarita.get(klasorAdi.toLowerCase(Locale.ENGLISH));
                    String oyunAdi = eslesen != null ? eslesen.getAd() : klasorAdi;

                    List<Path> sahipsizDosyalar = new ArrayList<>();
                    try (Stream<Path> dosyalar = Files.list(altKlasor)) {
                        dosyalar.filter(Files::isRegularFile).forEach(d -> {
                            Path norm = d.toAbsolutePath().normalize();
                            if (!islenenDosyalar.contains(norm)) {
                                sahipsizDosyalar.add(norm);
                            }
                        });
                    } catch (IOException ignored) {
                    }

                    // Eğer orijinal_*.zip varsa aktif bir yamanın geri dönüş yedeği olabileceği için en son çifti koru
                    sahipsizDosyalar.sort(Comparator.comparing(DiskAnalizServisi::sonDegisiklikTarihi).reversed());
                    boolean sonYamaKorundu = false;
                    boolean sonOrijinalKorundu = false;
                    for (Path d : sahipsizDosyalar) {
                        String ad = d.getFileName().toString().toLowerCase(Locale.ENGLISH);
                        boolean koru = false;
                        if (ad.startsWith("orijinal_") && !sonOrijinalKorundu) {
                            koru = true;
                            sonOrijinalKorundu = true;
                        } else if (ad.startsWith("yama_") && !sonYamaKorundu) {
                            koru = true;
                            sonYamaKorundu = true;
                        }
                        long boyut = klasorBoyutuHesapla(d);
                        sonuc.add(new DepolamaOgesi(
                                Kategori.YAMA_YEDEGI,
                                oyunAdi + " — " + d.getFileName().toString(),
                                oyunAdi,
                                eslesen,
                                d,
                                Math.max(0L, boyut),
                                sonDegisiklikTarihi(d),
                                !koru,
                                koru ? "Son Yama Arşivi (Korunuyor)" : "Eski Yama Arşivi (Temizlenebilir)",
                                null,
                                null
                        ));
                    }
                });
            } catch (IOException ignored) {
            }
        }

        return sonuc;
    }

    /** Raporlanan tüm temizlenebilir eski save ve yama yedeklerini tek tıkla siler. */
    public TemizlikSonucu eskiYedekleriTemizle(AnalizRaporu rapor) {
        if (rapor == null) return new TemizlikSonucu(0, 0L);
        int silinen = 0;
        long kazanilan = 0L;
        for (DepolamaOgesi oge : rapor.ogeler) {
            if (!oge.temizlenebilir) continue;
            long acilan = tekOgeSil(oge);
            if (acilan >= 0) {
                silinen++;
                kazanilan += acilan;
            }
        }
        bosAltKlasorleriTemizle(saveKok);
        bosAltKlasorleriTemizle(yamaKok);
        return new TemizlikSonucu(silinen, kazanilan);
    }

    /** Seçili yedek öğesini (save yedeği veya devre dışı yama arşivi) siler; kurulu oyun klasörlerine dokunmaz. */
    public long tekOgeSil(DepolamaOgesi oge) {
        if (oge == null || oge.kategori == Kategori.YUKLU_OYUN) return -1L;
        // Aktif Türkçe yamanın dosyalarını doğrudan silmeye izin verme (önce devre dışı bırakılmalı)
        if (oge.kategori == Kategori.YAMA_YEDEGI && !oge.temizlenebilir) return -1L;

        long boyut = oge.boyutBayt;
        if (oge.kategori == Kategori.SAVE_YEDEGI && oge.veritabaniId != null) {
            try {
                yedekDao.sil(oge.veritabaniId);
            } catch (SQLException ignored) {
            }
        } else if (oge.kategori == Kategori.YAMA_YEDEGI && oge.veritabaniId != null) {
            try {
                yamaDao.sil(oge.veritabaniId);
            } catch (SQLException ignored) {
            }
        }

        boolean silindi = yolSil(oge.yol);
        if (oge.ekYedekYolu != null) {
            yolSil(oge.ekYedekYolu);
        }
        return silindi ? boyut : -1L;
    }

    public static long klasorBoyutuHesapla(Path kok) {
        if (kok == null || !Files.exists(kok)) return 0L;
        try {
            if (Files.isRegularFile(kok)) {
                return Files.size(kok);
            }
            AtomicLong toplam = new AtomicLong(0L);
            Files.walkFileTree(kok, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (attrs != null && attrs.isRegularFile()) {
                        toplam.addAndGet(attrs.size());
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) {
                    return FileVisitResult.CONTINUE;
                }
            });
            return toplam.get();
        } catch (IOException ex) {
            return 0L;
        }
    }

    private static boolean yolSil(Path yol) {
        if (yol == null || !Files.exists(yol)) return true;
        try {
            if (Files.isDirectory(yol)) {
                Files.walkFileTree(yol, new SimpleFileVisitor<Path>() {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                        Files.deleteIfExists(file);
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                        Files.deleteIfExists(dir);
                        return FileVisitResult.CONTINUE;
                    }
                });
            } else {
                Files.deleteIfExists(yol);
            }
            return true;
        } catch (IOException ex) {
            return false;
        }
    }

    private static void bosAltKlasorleriTemizle(Path kok) {
        if (kok == null || !Files.isDirectory(kok)) return;
        try (Stream<Path> altlar = Files.list(kok)) {
            altlar.filter(Files::isDirectory).forEach(d -> {
                try (Stream<Path> ic = Files.list(d)) {
                    if (ic.findAny().isEmpty()) {
                        Files.deleteIfExists(d);
                    }
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    private static LocalDateTime sonDegisiklikTarihi(Path p) {
        try {
            Instant an = Files.getLastModifiedTime(p).toInstant();
            return LocalDateTime.ofInstant(an, ZoneId.systemDefault());
        } catch (IOException ex) {
            return LocalDateTime.now();
        }
    }

    public static String boyutBicimle(long bayt) {
        if (bayt <= 0) return "0 B";
        if (bayt < 1024L) return bayt + " B";
        double kb = bayt / 1024.0;
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb);
        double gb = mb / 1024.0;
        return String.format(Locale.US, "%.2f GB", gb);
    }

    private static final class SaveKaydiGecici {
        final Path yol;
        final String grupAnahtari;
        final Oyun oyun;
        final Integer veritabaniId;
        final LocalDateTime tarih;
        final String not;

        SaveKaydiGecici(Path yol, String grupAnahtari, Oyun oyun,
                        Integer veritabaniId, LocalDateTime tarih, String not) {
            this.yol = yol;
            this.grupAnahtari = grupAnahtari;
            this.oyun = oyun;
            this.veritabaniId = veritabaniId;
            this.tarih = tarih != null ? tarih : LocalDateTime.now();
            this.not = not;
        }
    }
}
