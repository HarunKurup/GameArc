package servis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.swing.SwingUtilities;

import dao.YedekDAO;
import model.Oyun;
import model.SaveYedegi;

public class YedekYoneticisi {
    private static final YedekYoneticisi ORNEK = new YedekYoneticisi();
    private static final Path KOK = Paths.get(System.getProperty("user.home"), "OyunMerkeziYedekleri");
    private static final DateTimeFormatter ZAMAN = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS");
    private static final int SINIR = 20;

    private final YedekDAO dao = new YedekDAO();
    private final Map<Integer, SaveIzleyici> izleyiciler = new ConcurrentHashMap<>();
    private final List<Runnable> dinleyiciler = new CopyOnWriteArrayList<>();
    private volatile YedeklemeStratejisi strateji = new ZipYedekleme();

    private YedekYoneticisi() {}

    public static YedekYoneticisi getir() {
        return ORNEK;
    }

    public Path kok() {
        return KOK;
    }

    public void setStrateji(YedeklemeStratejisi s) {
        strateji = s;
    }

    public void dinleyiciEkle(Runnable r) {
        dinleyiciler.add(r);
    }

    private void bildir() {
        for (Runnable r : dinleyiciler) SwingUtilities.invokeLater(r);
    }

    public static String temizle(String ad) {
        return ad.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
    }

    public synchronized SaveYedegi yedekAl(Oyun oyun, String not) throws IOException, SQLException {
        Path kaynak = saveYolu(oyun);
        Path hedefKlasor = KOK.resolve(temizle(oyun.getAd()));
        String dosyaAdi = temizle(oyun.getAd()) + "_" + ZAMAN.format(LocalDateTime.now());
        Path yol = strateji.yedekle(kaynak, hedefKlasor, dosyaAdi);
        SaveYedegi y = new SaveYedegi(0, oyun.getId(), yol.toString(), LocalDateTime.now(), not);
        dao.ekle(y);
        sinirla(oyun.getId());
        return y;
    }

    public void geriYukle(Oyun oyun, SaveYedegi y) throws IOException, SQLException {
        Path hedef = saveYolu(oyun);
        Path yedek = Paths.get(y.getDosyaYolu());
        if (!Files.exists(yedek)) throw new IOException("Yedek dosyası bulunamadı:\n" + yedek);
        SaveIzleyici iz = izleyiciler.get(oyun.getId());
        if (iz != null) iz.sustur(15000);
        yedekAl(oyun, "Geri yüklemeden önce otomatik yedek");
        stratejiSec(yedek).geriYukle(yedek, hedef);
        if (iz != null) iz.sustur(8000);
    }

    public void sil(SaveYedegi y) throws SQLException {
        dao.sil(y.getId());
        dosyaSil(Paths.get(y.getDosyaYolu()));
    }

    public void izlemeBaslat(Oyun oyun) throws IOException {
        if (izleyiciler.containsKey(oyun.getId())) return;
        Path kaynak = saveYolu(oyun);
        SaveIzleyici iz = new SaveIzleyici(kaynak, () -> otomatikYedek(oyun));
        izleyiciler.put(oyun.getId(), iz);
        iz.start();
    }

    public void izlemeDurdur(int oyunId) {
        SaveIzleyici iz = izleyiciler.remove(oyunId);
        if (iz != null) iz.kapat();
    }

    public boolean izleniyor(int oyunId) {
        return izleyiciler.containsKey(oyunId);
    }

    public static long boyut(Path yol) {
        try {
            if (Files.isDirectory(yol)) {
                try (var akis = Files.walk(yol)) {
                    return akis.filter(Files::isRegularFile).mapToLong(p -> {
                        try {
                            return Files.size(p);
                        } catch (IOException ex) {
                            return 0L;
                        }
                    }).sum();
                }
            }
            return Files.size(yol);
        } catch (IOException ex) {
            return -1;
        }
    }

    private void otomatikYedek(Oyun oyun) {
        try {
            yedekAl(oyun, "Otomatik yedek (değişiklik algılandı)");
            bildir();
        } catch (IOException | SQLException ex) {
            return;
        }
    }

    private Path saveYolu(Oyun oyun) throws IOException {
        String yol = oyun.getSaveKlasoru();
        if (yol == null || yol.isBlank()) throw new IOException("Bu oyun için save klasörü tanımlanmamış.");
        Path p = Paths.get(yol);
        if (!Files.isDirectory(p)) throw new IOException("Save klasörü bulunamadı:\n" + p);
        return p;
    }

    private YedeklemeStratejisi stratejiSec(Path yedek) {
        return Files.isDirectory(yedek) ? new KlasorYedekleme() : new ZipYedekleme();
    }

    private void sinirla(int oyunId) throws SQLException {
        List<SaveYedegi> liste = dao.listele(oyunId);
        for (int i = SINIR; i < liste.size(); i++) sil(liste.get(i));
    }

    private void dosyaSil(Path yol) {
        try {
            if (Files.isDirectory(yol)) {
                try (var akis = Files.walk(yol)) {
                    akis.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
                }
            } else {
                Files.deleteIfExists(yol);
            }
        } catch (IOException ex) {
            return;
        }
    }
}