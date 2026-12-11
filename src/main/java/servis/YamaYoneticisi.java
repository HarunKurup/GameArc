package servis;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import dao.YamaDAO;
import model.Oyun;
import model.TurkceYama;

/**
 * Türkçe yamaları uygulamanın kendi kasasında (~/OyunMerkeziYamalari) saklar,
 * oyunun orijinal dosyalarını ezmeden önce otomatik yedekler, tek tıkla kurar
 * ve istenildiğinde oyunu tek tıkla orijinal İngilizce haline geri döndürür.
 */
public class YamaYoneticisi {
    private static final Path KOK = Paths.get(System.getProperty("user.home"), "OyunMerkeziYamalari");
    private static final DateTimeFormatter ZAMAN = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS");

    private final YamaDAO dao;

    public YamaYoneticisi() {
        this(new YamaDAO());
    }

    public YamaYoneticisi(YamaDAO dao) {
        this.dao = dao;
    }

    public Path kok() {
        return KOK;
    }

    public YamaDAO getDao() {
        return dao;
    }

    public synchronized TurkceYama yamaEkleVeKur(Oyun oyun, Path indirilenKaynak,
                                                  Path oyunKlasoru, String ozelYamaAdi)
            throws IOException, SQLException {
        if (oyun == null) throw new IOException("Önce bir oyun seçin.");
        if (indirilenKaynak == null || !Files.exists(indirilenKaynak)) {
            throw new IOException("Seçilen yama dosyası veya klasörü bulunamadı.");
        }
        if (oyunKlasoru == null || !Files.isDirectory(oyunKlasoru)) {
            throw new IOException("Oyunun kurulu olduğu klasör bulunamadı. Lütfen \"Klasörü Seç\" ile oyun klasörünü gösterin.");
        }

        String yamaAdi = (ozelYamaAdi != null && !ozelYamaAdi.isBlank())
                ? ozelYamaAdi.trim()
                : guzelYamaAdi(indirilenKaynak);

        Path oyunKasa = KOK.resolve(YedekYoneticisi.temizle(oyun.getAd()));
        Files.createDirectories(oyunKasa);
        String damga = ZAMAN.format(LocalDateTime.now());
        Path paketZip = oyunKasa.resolve("yama_" + damga + ".zip");

        paketiKasayaAl(indirilenKaynak, paketZip);

        // Paket gerçekten geçerli bir yama mı, kurmadan önce doğrula
        AkilliYamaHizalayici.Plan plan;
        try {
            plan = AkilliYamaHizalayici.hizala(paketZip, oyunKlasoru);
        } catch (IOException ex) {
            Files.deleteIfExists(paketZip);
            throw ex;
        }

        int oyunKimlik = OyunArama.etkinOyunId(oyun);
        // Aynı oyunda başka aktif yama varsa önce temiz şekilde devre dışı bırak (orijinalleri koru)
        List<TurkceYama> mevcutlar = dao.listele(oyunKimlik);
        for (TurkceYama m : mevcutlar) {
            if (m.isAktif()) {
                devreDisiBirak(m);
            }
        }

        Path yedekZip = oyunKasa.resolve("orijinal_" + damga + ".zip");
        List<String> kurulanlar = uygulaVeOrijinalleriYedekle(paketZip, plan, oyunKlasoru, yedekZip);
        long boyut = Files.size(paketZip);

        TurkceYama yama = new TurkceYama(
                0,
                oyunKimlik,
                yamaAdi,
                paketZip.toString(),
                Files.exists(yedekZip) ? yedekZip.toString() : null,
                oyunKlasoru.toAbsolutePath().normalize().toString(),
                plan.kurulumTuru,
                kurulanlar.size(),
                boyut,
                true,
                kurulanlar,
                plan.yamaNotu,
                LocalDateTime.now()
        );
        dao.ekle(yama);
        return yama;
    }

    public synchronized void etkinlestir(TurkceYama yama) throws IOException, SQLException {
        if (yama == null || yama.isAktif()) return;
        Path paketZip = Paths.get(yama.getPaketYolu());
        if (!Files.isRegularFile(paketZip)) {
            throw new IOException("Kaydedilmiş yama paketi bulunamadı:\n" + paketZip);
        }
        Path oyunKlasoru = Paths.get(yama.getOyunKlasoru());
        if (!Files.isDirectory(oyunKlasoru)) {
            throw new IOException("Oyun klasörü bulunamadı:\n" + oyunKlasoru);
        }

        // Aynı oyundaki diğer aktif yamayı kapat
        for (TurkceYama diger : dao.listele(yama.getOyunId())) {
            if (diger.getId() != yama.getId() && diger.isAktif()) {
                devreDisiBirak(diger);
            }
        }

        AkilliYamaHizalayici.Plan plan = AkilliYamaHizalayici.hizala(paketZip, oyunKlasoru);
        String damga = ZAMAN.format(LocalDateTime.now());
        Path yedekZip = paketZip.getParent().resolve("orijinal_" + damga + ".zip");
        List<String> kurulanlar = uygulaVeOrijinalleriYedekle(paketZip, plan, oyunKlasoru, yedekZip);

        if (yama.getYedekYolu() != null) {
            Files.deleteIfExists(Paths.get(yama.getYedekYolu()));
        }
        yama.setYedekYolu(Files.exists(yedekZip) ? yedekZip.toString() : null);
        yama.setKurulumTuru(plan.kurulumTuru);
        yama.setDosyaSayisi(kurulanlar.size());
        yama.setKurulanDosyalar(kurulanlar);
        yama.setAktif(true);
        dao.durumGuncelle(yama);
    }

    public synchronized void devreDisiBirak(TurkceYama yama) throws IOException, SQLException {
        if (yama == null || !yama.isAktif()) return;
        Path oyunKlasoru = Paths.get(yama.getOyunKlasoru()).toAbsolutePath().normalize();

        if (Files.isDirectory(oyunKlasoru)) {
            // 1) Yamanın kurduğu dosyaları temizle
            for (String goreli : yama.getKurulanDosyalar()) {
                Path hedef = oyunKlasoru.resolve(goreli).normalize();
                if (hedef.startsWith(oyunKlasoru)) {
                    Files.deleteIfExists(hedef);
                    bosAltKlasorleriTemizle(oyunKlasoru, hedef.getParent());
                }
            }
            // 2) Ezilen orijinal oyun dosyalarını geri yükle
            if (yama.getYedekYolu() != null && !yama.getYedekYolu().isBlank()) {
                Path yedekZip = Paths.get(yama.getYedekYolu());
                if (Files.isRegularFile(yedekZip)) {
                    yedektenGeriYukle(yedekZip, oyunKlasoru);
                    Files.deleteIfExists(yedekZip);
                }
            }
        }
        yama.setYedekYolu(null);
        yama.setAktif(false);
        dao.durumGuncelle(yama);
    }

    public synchronized void sil(TurkceYama yama) throws IOException, SQLException {
        if (yama == null) return;
        if (yama.isAktif()) {
            devreDisiBirak(yama);
        }
        dao.sil(yama.getId());
        if (yama.getPaketYolu() != null) {
            Files.deleteIfExists(Paths.get(yama.getPaketYolu()));
        }
        if (yama.getYedekYolu() != null) {
            Files.deleteIfExists(Paths.get(yama.getYedekYolu()));
        }
    }

    private static List<String> uygulaVeOrijinalleriYedekle(
            Path paketZip, AkilliYamaHizalayici.Plan plan, Path oyunKlasoru, Path yedekZip)
            throws IOException {
        Path kok = oyunKlasoru.toAbsolutePath().normalize();
        List<String> yedeklenecekler = new ArrayList<>();
        for (String hedefGoreli : plan.dosyaEslesmeleri.values()) {
            Path hedef = kok.resolve(hedefGoreli).normalize();
            if (!hedef.startsWith(kok)) {
                throw new IOException("Güvensiz dosya yolu engellendi: " + hedefGoreli);
            }
            if (Files.isRegularFile(hedef)) {
                yedeklenecekler.add(hedefGoreli);
            }
        }

        if (!yedeklenecekler.isEmpty()) {
            try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(yedekZip), StandardCharsets.UTF_8)) {
                for (String goreli : yedeklenecekler) {
                    Path mevcut = kok.resolve(goreli).normalize();
                    ZipEntry ze = new ZipEntry(goreli.replace('\\', '/'));
                    zos.putNextEntry(ze);
                    Files.copy(mevcut, zos);
                    zos.closeEntry();
                }
            }
        }

        List<String> kurulanlar = new ArrayList<>();
        Charset cs = plan.zipKarakterSeti == null ? StandardCharsets.UTF_8 : plan.zipKarakterSeti;
        try (ZipFile zf = new ZipFile(paketZip.toFile(), cs)) {
            for (Map.Entry<String, String> e : plan.dosyaEslesmeleri.entrySet()) {
                ZipEntry girdi = zf.getEntry(e.getKey());
                if (girdi == null) continue;
                String hedefGoreli = e.getValue().replace('\\', '/');
                Path hedef = kok.resolve(hedefGoreli).normalize();
                if (!hedef.startsWith(kok)) continue;
                Files.createDirectories(hedef.getParent());
                try (InputStream is = zf.getInputStream(girdi)) {
                    Files.copy(is, hedef, StandardCopyOption.REPLACE_EXISTING);
                }
                kurulanlar.add(hedefGoreli);
            }
        }
        return kurulanlar;
    }

    private static void yedektenGeriYukle(Path yedekZip, Path oyunKlasoru) throws IOException {
        Path kok = oyunKlasoru.toAbsolutePath().normalize();
        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(yedekZip), StandardCharsets.UTF_8)) {
            ZipEntry ze;
            while ((ze = zis.getNextEntry()) != null) {
                if (ze.isDirectory()) continue;
                Path hedef = kok.resolve(ze.getName()).normalize();
                if (!hedef.startsWith(kok)) continue;
                Files.createDirectories(hedef.getParent());
                Files.copy(zis, hedef, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private static void paketiKasayaAl(Path kaynak, Path hedefZip) throws IOException {
        if (Files.isRegularFile(kaynak)) {
            String kucukAd = kaynak.getFileName().toString().toLowerCase(Locale.ENGLISH);
            if (kucukAd.endsWith(".zip")) {
                Files.copy(kaynak, hedefZip, StandardCopyOption.REPLACE_EXISTING);
                return;
            }
            if (kucukAd.endsWith(".rar") || kucukAd.endsWith(".7z")) {
                rarVeya7zKasayaAl(kaynak, hedefZip);
                return;
            }
        }
        klasorVeyaDosyayiZiple(kaynak, hedefZip);
    }

    private static void rarVeya7zKasayaAl(Path arsivDosyasi, Path hedefZip) throws IOException {
        Path geciciKlasor = Files.createTempDirectory("oyun_merkezi_arsiv_");
        try {
            Process p = new ProcessBuilder(
                    "tar.exe", "-xf",
                    arsivDosyasi.toAbsolutePath().toString(),
                    "-C", geciciKlasor.toAbsolutePath().toString()
            ).redirectErrorStream(true).start();

            boolean bitti = p.waitFor(60, TimeUnit.SECONDS);
            if (!bitti || p.exitValue() != 0) {
                if (!bitti) p.destroyForcibly();
                throw new IOException("Arşiv dosyası (.rar / .7z) açılamadı. Arşiv şifreli veya bozuk olabilir.");
            }
            klasorVeyaDosyayiZiple(geciciKlasor, hedefZip);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IOException("Arşiv çıkarma işlemi kesildi.");
        } finally {
            try (Stream<Path> s = Files.walk(geciciKlasor)) {
                s.sorted(Comparator.reverseOrder()).forEach(yol -> {
                    try { Files.deleteIfExists(yol); } catch (IOException ignored) {}
                });
            } catch (IOException ignored) {
            }
        }
    }

    private static void klasorVeyaDosyayiZiple(Path kaynak, Path hedefZip) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(hedefZip), StandardCharsets.UTF_8)) {
            if (Files.isDirectory(kaynak)) {
                try (Stream<Path> akis = Files.walk(kaynak)) {
                    for (Path p : (Iterable<Path>) akis::iterator) {
                        if (!Files.isRegularFile(p)) continue;
                        String goreli = kaynak.relativize(p).toString().replace('\\', '/');
                        zos.putNextEntry(new ZipEntry(goreli));
                        Files.copy(p, zos);
                        zos.closeEntry();
                    }
                }
            } else {
                String ad = kaynak.getFileName().toString();
                zos.putNextEntry(new ZipEntry(ad));
                Files.copy(kaynak, zos);
                zos.closeEntry();
            }
        }
    }

    private static void bosAltKlasorleriTemizle(Path oyunKoku, Path klasor) {
        Path cur = klasor;
        while (cur != null && !cur.equals(oyunKoku) && cur.startsWith(oyunKoku)) {
            try (Stream<Path> s = Files.list(cur)) {
                if (s.findAny().isPresent()) break;
            } catch (IOException ex) {
                break;
            }
            try {
                Files.deleteIfExists(cur);
            } catch (IOException ex) {
                break;
            }
            cur = cur.getParent();
        }
    }

    private static String guzelYamaAdi(Path kaynak) {
        String ad = kaynak.getFileName() == null ? "Türkçe Yama" : kaynak.getFileName().toString();
        int nokta = ad.lastIndexOf('.');
        if (nokta > 0 && Files.isRegularFile(kaynak)) {
            ad = ad.substring(0, nokta);
        }
        return ad.replace('_', ' ').trim();
    }
}
