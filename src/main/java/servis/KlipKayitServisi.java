package servis;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import javax.swing.SwingUtilities;
import javax.swing.Timer;

import dao.KlipDAO;
import dao.KlipDAO.KlipAyarlari;
import dao.OyunDAO;
import model.Oyun;
import model.OyunKlibi;

/**
 * Kullanıcının seçtiği donanımsal kayıt uygulamasına (NVIDIA ShadowPlay, Windows Xbox Game Bar,
 * SteelSeries GG Moments veya AMD Adrenalin ReLive) bağlanarak belirlenen kısayol ve süreyle
 * klip kaydını tetikler; kaydedilen klipleri tarayıp oyunlarla eşleştirir ve yönetir.
 */
public final class KlipKayitServisi {

    public enum KayitSaglayici {
        NVIDIA(
                "NVIDIA",
                "NVIDIA App / ShadowPlay",
                new int[]{0x12, 0x79},       // Alt + F10 (Son anı kaydet)
                new int[]{0x12, 0x78},       // Alt + F9  (Kaydı başlat / durdur)
                "Alt + F10",
                "Alt + F9"
        ),
        XBOX_GAME_BAR(
                "XBOX_GAME_BAR",
                "Windows Xbox Game Bar",
                new int[]{0x5B, 0x12, 0x47}, // Win + Alt + G (Son anı kaydet)
                new int[]{0x5B, 0x12, 0x52}, // Win + Alt + R (Kaydı başlat / durdur)
                "Win + Alt + G",
                "Win + Alt + R"
        ),
        STEELSERIES(
                "STEELSERIES",
                "SteelSeries GG (Moments)",
                new int[]{0x12, 0x53},       // Alt + S (Moments klip al)
                new int[]{0x12, 0x53},
                "Alt + S",
                "Alt + S"
        ),
        AMD_RELIVE(
                "AMD_RELIVE",
                "AMD Software: Adrenalin (ReLive)",
                new int[]{0x11, 0x10, 0x53}, // Ctrl + Shift + S (Anında yeniden oynatma)
                new int[]{0x11, 0x10, 0x52}, // Ctrl + Shift + R (Kaydı başlat / durdur)
                "Ctrl + Shift + S",
                "Ctrl + Shift + R"
        );

        public final String kod;
        public final String ad;
        public final int[] sonAnTuslari;
        public final int[] baslatDurdurTuslari;
        public final String sonAnEtiket;
        public final String baslatDurdurEtiket;

        KayitSaglayici(String kod, String ad, int[] sonAnTuslari, int[] baslatDurdurTuslari,
                       String sonAnEtiket, String baslatDurdurEtiket) {
            this.kod = kod;
            this.ad = ad;
            this.sonAnTuslari = sonAnTuslari;
            this.baslatDurdurTuslari = baslatDurdurTuslari;
            this.sonAnEtiket = sonAnEtiket;
            this.baslatDurdurEtiket = baslatDurdurEtiket;
        }

        public boolean bilgisayardaKuruluMu() {
            switch (this) {
                case NVIDIA:
                    return Files.exists(Paths.get("C:\\Program Files\\NVIDIA Corporation\\NVIDIA App"))
                            || Files.exists(Paths.get("C:\\Program Files\\NVIDIA Corporation\\NVIDIA GeForce Experience"));
                case XBOX_GAME_BAR:
                    return System.getProperty("os.name", "").toLowerCase(Locale.ENGLISH).contains("win");
                case STEELSERIES:
                    return Files.exists(Paths.get("C:\\Program Files\\SteelSeries\\GG\\SteelSeriesGG.exe"));
                case AMD_RELIVE:
                    return Files.exists(Paths.get("C:\\Program Files\\AMD\\CNext\\CNext\\RadeonSoftware.exe"));
                default:
                    return false;
            }
        }

        public void uygulamayiAc() throws IOException {
            switch (this) {
                case NVIDIA: {
                    Path nvApp = Paths.get("C:\\Program Files\\NVIDIA Corporation\\NVIDIA App\\CEF\\NVIDIA App.exe");
                    Path gfe = Paths.get("C:\\Program Files\\NVIDIA Corporation\\NVIDIA GeForce Experience\\NVIDIA GeForce Experience.exe");
                    if (Files.isRegularFile(nvApp)) {
                        new ProcessBuilder(nvApp.toString()).start();
                    } else if (Files.isRegularFile(gfe)) {
                        new ProcessBuilder(gfe.toString()).start();
                    } else {
                        throw new IOException("NVIDIA App bilgisayarınızda bulunamadı.");
                    }
                    break;
                }
                case XBOX_GAME_BAR:
                    new ProcessBuilder("cmd", "/c", "start", "", "ms-gamingoverlay:").start();
                    break;
                case STEELSERIES: {
                    Path ss = Paths.get("C:\\Program Files\\SteelSeries\\GG\\SteelSeriesGG.exe");
                    if (Files.isRegularFile(ss)) new ProcessBuilder(ss.toString()).start();
                    else throw new IOException("SteelSeries GG bilgisayarınızda bulunamadı.");
                    break;
                }
                case AMD_RELIVE: {
                    Path amd = Paths.get("C:\\Program Files\\AMD\\CNext\\CNext\\RadeonSoftware.exe");
                    if (Files.isRegularFile(amd)) new ProcessBuilder(amd.toString()).start();
                    else throw new IOException("AMD Adrenalin Software bilgisayarınızda bulunamadı.");
                    break;
                }
            }
        }

        public static KayitSaglayici koddanBul(String kod) {
            if (kod != null) {
                for (KayitSaglayici s : values()) {
                    if (s.kod.equalsIgnoreCase(kod.trim())) return s;
                }
            }
            return NVIDIA.bilgisayardaKuruluMu() ? NVIDIA : XBOX_GAME_BAR;
        }
    }

    private static final Set<String> VIDEO_UZANTILARI = Set.of(".mp4", ".mkv", ".webm", ".avi", ".mov");
    private static final Path BETIK_KLASORU = Paths.get(System.getProperty("user.home"), "OyunMerkeziAyarlari");
    private static final Path BETIK_YOLU = BETIK_KLASORU.resolve("klip_kopru_worker.ps1");
    private static final KlipKayitServisi ORNEK = new KlipKayitServisi();

    private final KlipDAO klipDao = new KlipDAO();
    private final OyunDAO oyunDao = new OyunDAO();
    private final BlockingQueue<String> hazirKuyrugu = new LinkedBlockingQueue<>();
    private final List<Runnable> dinleyiciler = new CopyOnWriteArrayList<>();

    private volatile KlipAyarlari ayarlar;
    private Process isciSurec;
    private BufferedWriter komutYazici;
    private volatile boolean dinleyiciAktif = false;

    // Süreli kayıt geri sayım durumu
    private volatile boolean sureliKayitDevamEdiyor = false;
    private volatile int kalanKayitSaniye = 0;
    private Timer geriSayimTimer;
    private volatile String sonDurumMesaji = "Hazır";

    private KlipKayitServisi() {
        this.ayarlar = klipDao.ayarlariOku();
        if (this.ayarlar.kisayol == null || this.ayarlar.kisayol.isBlank() || "F9".equalsIgnoreCase(this.ayarlar.kisayol)) {
            if (this.ayarlar.kisayol == null || this.ayarlar.kisayol.isBlank()) {
                this.ayarlar.kisayol = "F8";
            }
        }
        // Varsayılan sağlayıcı kurulu değilse otomatik kurulu olana geç
        KayitSaglayici mevcut = KayitSaglayici.koddanBul(this.ayarlar.saglayici);
        if (!mevcut.bilgisayardaKuruluMu()) {
            this.ayarlar.saglayici = (KayitSaglayici.NVIDIA.bilgisayardaKuruluMu()
                    ? KayitSaglayici.NVIDIA : KayitSaglayici.XBOX_GAME_BAR).kod;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(this::dinleyiciyiDurdur, "klip-kopru-kapat"));
    }

    public static KlipKayitServisi getir() {
        return ORNEK;
    }

    public KlipDAO getDao() {
        return klipDao;
    }

    public KlipAyarlari getAyarlar() {
        return ayarlar;
    }

    public boolean isDinleyiciAktif() {
        return dinleyiciAktif && isciSurec != null && isciSurec.isAlive();
    }

    public boolean isSureliKayitDevamEdiyor() {
        return sureliKayitDevamEdiyor;
    }

    public int getKalanKayitSaniye() {
        return kalanKayitSaniye;
    }

    public String getSonDurumMesaji() {
        return sonDurumMesaji;
    }

    public void dinleyiciEkle(Runnable r) {
        if (r != null && !dinleyiciler.contains(r)) {
            dinleyiciler.add(r);
        }
    }

    private void bildir() {
        for (Runnable r : dinleyiciler) {
            SwingUtilities.invokeLater(r);
        }
    }

    public void ayarlariGuncelle(KlipAyarlari yeni) {
        if (yeni == null) return;
        this.ayarlar = yeni;
        klipDao.ayarlariKaydet(yeni);
        if (isDinleyiciAktif()) {
            kisayolGonder(yeni.kisayol);
        }
        bildir();
    }

    public synchronized void dinleyiciyiBaslat() throws IOException {
        isciyiHazirla();
        dinleyiciAktif = true;
        kisayolGonder(ayarlar.kisayol);
        KayitSaglayici s = KayitSaglayici.koddanBul(ayarlar.saglayici);
        sonDurumMesaji = s.ad + " köprüsü aktif [" + ayarlar.kisayol + "]";
        bildir();
    }

    public synchronized void dinleyiciyiDurdur() {
        dinleyiciAktif = false;
        if (geriSayimTimer != null) {
            geriSayimTimer.stop();
            geriSayimTimer = null;
        }
        sureliKayitDevamEdiyor = false;
        kalanKayitSaniye = 0;

        if (komutYazici != null) {
            try {
                komutYazici.write("EXIT\n");
                komutYazici.flush();
            } catch (IOException ignored) {
            }
        }
        if (isciSurec != null) {
            isciSurec.destroyForcibly();
            isciSurec = null;
        }
        komutYazici = null;
        sonDurumMesaji = "Dinleyici kapalı";
        bildir();
    }

    /** Kısayol tuşuna basıldığında veya arayüzdeki "Şimdi Klip Al" butonuna tıklandığında çalışır. */
    public void klipTetikle() {
        Thread t = new Thread(() -> {
            try {
                isciyiHazirla();
                KlipAyarlari a = this.ayarlar;
                KayitSaglayici saglayici = KayitSaglayici.koddanBul(a.saglayici);

                if ("SURELI".equalsIgnoreCase(a.kayitModu) && saglayici != KayitSaglayici.STEELSERIES) {
                    SwingUtilities.invokeLater(() -> sureliKayitYonet(saglayici, a.sureSaniye));
                } else {
                    tusKombinasyonuGonder(saglayici.sonAnTuslari);
                    sonDurumMesaji = saglayici.ad + " (" + saglayici.sonAnEtiket + ") ile klip kaydedildi!";
                    bildir();
                    // Kaydedilen klibin diske yazılması için 2 sn sonra galeriyi otomatik yenile
                    gecikmeliYenileBildir(2200);
                }
            } catch (Exception ex) {
                sonDurumMesaji = "Klip tetikleme hatası: " + ex.getMessage();
                bildir();
            }
        }, "klip-tetikleyici");
        t.setDaemon(true);
        t.start();
    }

    private void sureliKayitYonet(KayitSaglayici saglayici, int hedefSaniye) {
        // Zaten süreli kayıt devam ediyorsa kullanıcı erken durdurmak istemiştir
        if (sureliKayitDevamEdiyor) {
            if (geriSayimTimer != null) {
                geriSayimTimer.stop();
                geriSayimTimer = null;
            }
            sureliKayitDevamEdiyor = false;
            kalanKayitSaniye = 0;
            tusKombinasyonuArkaPlandaGonder(saglayici.baslatDurdurTuslari);
            sonDurumMesaji = saglayici.ad + " kaydı tamamlandı ve kaydedildi!";
            bildir();
            gecikmeliYenileBildir(2200);
            return;
        }

        sureliKayitDevamEdiyor = true;
        kalanKayitSaniye = Math.max(5, hedefSaniye);
        tusKombinasyonuArkaPlandaGonder(saglayici.baslatDurdurTuslari);
        sonDurumMesaji = "● Kaydediliyor (" + saglayici.ad + ") · Kalan: " + kalanKayitSaniye + " sn";
        bildir();

        geriSayimTimer = new Timer(1000, null);
        geriSayimTimer.addActionListener(e -> {
            kalanKayitSaniye--;
            if (kalanKayitSaniye <= 0) {
                geriSayimTimer.stop();
                geriSayimTimer = null;
                sureliKayitDevamEdiyor = false;
                tusKombinasyonuArkaPlandaGonder(saglayici.baslatDurdurTuslari);
                sonDurumMesaji = "✔ " + hedefSaniye + " sn'lik klip kaydedildi (" + saglayici.ad + ")!";
                bildir();
                gecikmeliYenileBildir(2200);
            } else {
                sonDurumMesaji = "● Kaydediliyor (" + saglayici.ad + ") · Kalan: " + kalanKayitSaniye + " sn";
                bildir();
            }
        });
        geriSayimTimer.start();
    }

    private void gecikmeliYenileBildir(int gecikmeMs) {
        Timer t = new Timer(gecikmeMs, e -> bildir());
        t.setRepeats(false);
        t.start();
    }

    private void tusKombinasyonuArkaPlandaGonder(int[] tuslar) {
        Thread t = new Thread(() -> tusKombinasyonuGonder(tuslar), "klip-tus-gonder");
        t.setDaemon(true);
        t.start();
    }

    private synchronized void tusKombinasyonuGonder(int[] tuslar) {
        if (tuslar == null || tuslar.length == 0 || komutYazici == null) return;
        StringBuilder sb = new StringBuilder("SEND|");
        for (int i = 0; i < tuslar.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(tuslar[i]);
        }
        komutYaz(sb.toString());
    }

    private synchronized void kisayolGonder(String kisayol) {
        int[] kodlar = kisayolSanalTusKodlari(kisayol);
        komutYaz("SETKEY|" + kodlar[0] + "|" + kodlar[1]);
    }

    private synchronized void isciyiHazirla() throws IOException {
        if (isciSurec != null && isciSurec.isAlive() && komutYazici != null) {
            return;
        }
        Files.createDirectories(BETIK_KLASORU);
        Files.writeString(BETIK_YOLU, betikIcerigi(), StandardCharsets.UTF_8);

        hazirKuyrugu.clear();
        ProcessBuilder pb = new ProcessBuilder(
                "powershell.exe",
                "-NoProfile",
                "-NoLogo",
                "-ExecutionPolicy", "Bypass",
                "-File", BETIK_YOLU.toAbsolutePath().toString()
        );
        pb.redirectErrorStream(true);
        isciSurec = pb.start();
        komutYazici = new BufferedWriter(new OutputStreamWriter(isciSurec.getOutputStream(), StandardCharsets.UTF_8));

        Process yerel = isciSurec;
        Thread okuyucu = new Thread(() -> ciktiOku(yerel), "klip-kopru-okuyucu");
        okuyucu.setDaemon(true);
        okuyucu.start();

        try {
            String ilk = hazirKuyrugu.poll(8, TimeUnit.SECONDS);
            if (ilk == null || !ilk.startsWith("READY")) {
                dinleyiciyiDurdur();
                throw new IOException("Kısayol köprüsü başlatılamadı.");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IOException("Kısayol köprüsü başlatma kesildi.");
        }
    }

    private void ciktiOku(Process p) {
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String satir;
            while ((satir = br.readLine()) != null) {
                String t = satir.trim();
                if ("READY".equals(t)) {
                    hazirKuyrugu.offer(t);
                } else if ("HOTKEY".equals(t) && dinleyiciAktif) {
                    klipTetikle();
                }
            }
        } catch (IOException ignored) {
        }
    }

    private void komutYaz(String satir) {
        if (komutYazici == null) return;
        try {
            komutYazici.write(satir);
            komutYazici.write('\n');
            komutYazici.flush();
        } catch (IOException ignored) {
        }
    }

    // ======================== KLİP GALERİSİ TARAMA VE TEMİZLEME ========================

    public List<OyunKlibi> klipleriTara() {
        List<Oyun> kutuphane;
        try {
            kutuphane = oyunDao.listele();
            if (kutuphane.isEmpty()) kutuphane = OyunTarayici.tumunuTara();
        } catch (SQLException ex) {
            kutuphane = OyunTarayici.tumunuTara();
        }

        Map<String, OyunKlibi> kayitliHarita = klipDao.veritabanindakiKlipler();
        Map<String, Path> taranacakKokler = klipKlasorleri();
        List<OyunKlibi> bulunanlar = new ArrayList<>();
        Set<String> gorulenYollar = new LinkedHashSet<>();

        for (Map.Entry<String, Path> giris : taranacakKokler.entrySet()) {
            String kaynakAd = giris.getKey();
            Path kok = giris.getValue();
            if (kok == null || !Files.isDirectory(kok)) continue;

            List<Oyun> finalKutuphane = kutuphane;
            try {
                Files.walkFileTree(kok, new SimpleFileVisitor<Path>() {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                        if (attrs == null || !attrs.isRegularFile()) return FileVisitResult.CONTINUE;
                        String dosyaAdi = file.getFileName().toString();
                        int nokta = dosyaAdi.lastIndexOf('.');
                        if (nokta <= 0) return FileVisitResult.CONTINUE;
                        String uzanti = dosyaAdi.substring(nokta).toLowerCase(Locale.ENGLISH);
                        if (!VIDEO_UZANTILARI.contains(uzanti)) return FileVisitResult.CONTINUE;

                        String tamYol = file.toAbsolutePath().normalize().toString();
                        String normAnahtar = KlipDAO.normYol(tamYol);
                        if (!gorulenYollar.add(normAnahtar)) return FileVisitResult.CONTINUE;

                        long boyut = attrs.size();
                        LocalDateTime tarih = LocalDateTime.ofInstant(
                                attrs.lastModifiedTime().toInstant(), ZoneId.systemDefault());

                        String hamBaslik = dosyaAdi.substring(0, nokta);
                        String altKlasorAdi = (file.getParent() != null && !file.getParent().equals(kok)
                                && file.getParent().getFileName() != null)
                                ? file.getParent().getFileName().toString() : "";

                        Oyun eslesen = oyunuEslestir(finalKutuphane, altKlasorAdi, hamBaslik);
                        String oyunAdi = eslesen != null ? eslesen.getAd()
                                : (!altKlasorAdi.isEmpty() ? altKlasorAdi : "Genel Kayıt");

                        OyunKlibi dbKayit = kayitliHarita.get(normAnahtar);
                        OyunKlibi klip;
                        if (dbKayit != null) {
                            dbKayit.setBoyutBayt(boyut);
                            if (dbKayit.getOyunAdi() == null || dbKayit.getOyunAdi().isBlank()) {
                                dbKayit.setOyunAdi(oyunAdi);
                            }
                            klip = dbKayit;
                        } else {
                            klip = new OyunKlibi(0, tamYol, hamBaslik, oyunAdi, kaynakAd, boyut, false, tarih);
                            klipDao.kaydetVeyaGuncelle(klip);
                        }
                        klip.setEslesenOyun(eslesen);
                        bulunanlar.add(klip);
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFileFailed(Path file, IOException exc) {
                        return FileVisitResult.CONTINUE;
                    }
                });
            } catch (IOException ignored) {
            }
        }

        bulunanlar.sort(Comparator.comparing(OyunKlibi::getTarih).reversed());
        return bulunanlar;
    }

    /** Kötü veya istenmeyen klipleri diskten ve MySQL'den siler, açılan bayt miktarını döndürür. */
    public long klipleriSil(List<OyunKlibi> silinecekler) {
        if (silinecekler == null || silinecekler.isEmpty()) return 0L;
        long acilanToplam = 0L;
        for (OyunKlibi k : silinecekler) {
            try {
                Path p = Paths.get(k.getDosyaYolu());
                long b = Files.exists(p) ? Files.size(p) : k.getBoyutBayt();
                if (Files.deleteIfExists(p)) {
                    acilanToplam += Math.max(0L, b);
                }
                klipDao.sil(k.getDosyaYolu());
            } catch (Exception ignored) {
            }
        }
        return acilanToplam;
    }

    public Map<String, Path> klipKlasorleri() {
        Path videolar = Paths.get(System.getProperty("user.home"), "Videos");
        Map<String, Path> m = new LinkedHashMap<>();
        m.put("NVIDIA", videolar.resolve("NVIDIA"));
        m.put("Xbox Game Bar", videolar.resolve("Captures"));
        m.put("SteelSeries", videolar.resolve("SteelSeries"));
        m.put("SteelSeries Moments", videolar.resolve("Moments"));
        m.put("AMD ReLive", videolar.resolve("Radeon ReLive"));
        m.put("Oyun Kaydı", videolar.resolve("MarvelRivals"));

        String ek = ayarlar != null ? ayarlar.ekKlipKlasoru : null;
        if (ek != null && !ek.isBlank()) {
            File f = new File(ek.trim());
            if (f.isDirectory()) {
                m.put("Özel Klasör", f.toPath());
            }
        }
        return m;
    }

    private static Oyun oyunuEslestir(List<Oyun> kutuphane, String klasorAdi, String dosyaAdi) {
        if (kutuphane == null || kutuphane.isEmpty()) return null;
        String kAnahtar = OyunTarayici.anahtar(klasorAdi);
        String dAnahtar = OyunTarayici.anahtar(dosyaAdi);

        // 1) Klasör adıyla tam veya parça eşleşmesi (ör. Videos\NVIDIA\Valorant -> VALORANT)
        if (!kAnahtar.isEmpty() && !"desktop".equals(kAnahtar) && !"baseprofile".equals(kAnahtar)) {
            for (Oyun o : kutuphane) {
                String oAnahtar = OyunTarayici.anahtar(o.getAd());
                if (!oAnahtar.isEmpty() && (oAnahtar.equals(kAnahtar)
                        || oAnahtar.contains(kAnahtar) || kAnahtar.contains(oAnahtar))) {
                    return o;
                }
            }
        }
        // 2) Dosya adının başındaki oyun adıyla eşleştirme
        if (!dAnahtar.isEmpty()) {
            Oyun enUzun = null;
            int enUzunBoy = 0;
            for (Oyun o : kutuphane) {
                String oAnahtar = OyunTarayici.anahtar(o.getAd());
                if (oAnahtar.length() >= 4 && dAnahtar.contains(oAnahtar) && oAnahtar.length() > enUzunBoy) {
                    enUzun = o;
                    enUzunBoy = oAnahtar.length();
                }
            }
            return enUzun;
        }
        return null;
    }

    private static int[] kisayolSanalTusKodlari(String kisayol) {
        if (kisayol == null) return new int[]{0, 0x77}; // F8
        switch (kisayol.toUpperCase(Locale.ENGLISH)) {
            case "F9":      return new int[]{0, 0x78};
            case "F7":      return new int[]{0, 0x76};
            case "F6":      return new int[]{0, 0x75};
            case "ALT + C": return new int[]{0x12, 0x43};
            case "ALT + V": return new int[]{0x12, 0x56};
            case "F8":
            default:        return new int[]{0, 0x77};
        }
    }

    private static String betikIcerigi() {
        return "[Console]::InputEncoding = [System.Text.Encoding]::UTF8\n"
             + "[Console]::OutputEncoding = [System.Text.Encoding]::UTF8\n"
             + "$cs = @'\n"
             + "using System;\n"
             + "using System.Runtime.InteropServices;\n"
             + "using System.Threading;\n"
             + "public static class KlipKopru {\n"
             + "    [DllImport(\"user32.dll\")] public static extern short GetAsyncKeyState(int vKey);\n"
             + "    [DllImport(\"user32.dll\")] public static extern uint MapVirtualKey(uint uCode, uint uMapType);\n"
             + "    [DllImport(\"user32.dll\")] public static extern void keybd_event(byte bVk, byte bScan, uint dwFlags, UIntPtr dwExtraInfo);\n"
             + "    private const uint KEYEVENTF_KEYUP = 0x0002;\n"
             + "    public static volatile int ModVk = 0;\n"
             + "    public static volatile int MainVk = 0x77;\n"
             + "    public static volatile bool Running = true;\n"
             + "    private static Thread watcher;\n"
             + "    public static void StartWatcher() {\n"
             + "        if (watcher != null) return;\n"
             + "        watcher = new Thread(() => {\n"
             + "            bool prevDown = false;\n"
             + "            long lastFireTicks = 0;\n"
             + "            while (Running) {\n"
             + "                int main = MainVk;\n"
             + "                int mod = ModVk;\n"
             + "                if (main > 0) {\n"
             + "                    bool modOk = (mod == 0) || ((GetAsyncKeyState(mod) & 0x8000) != 0);\n"
             + "                    bool mainDown = (GetAsyncKeyState(main) & 0x8000) != 0;\n"
             + "                    bool nowDown = modOk && mainDown;\n"
             + "                    if (nowDown && !prevDown) {\n"
             + "                        long now = DateTime.UtcNow.Ticks;\n"
             + "                        if (now - lastFireTicks > 8000000L) {\n"
             + "                            lastFireTicks = now;\n"
             + "                            Console.WriteLine(\"HOTKEY\");\n"
             + "                            Console.Out.Flush();\n"
             + "                        }\n"
             + "                    }\n"
             + "                    prevDown = nowDown;\n"
             + "                }\n"
             + "                Thread.Sleep(30);\n"
             + "            }\n"
             + "        });\n"
             + "        watcher.IsBackground = true;\n"
             + "        watcher.Start();\n"
             + "    }\n"
             + "    public static void SendCombo(int[] vks) {\n"
             + "        // Kullanıcının bastığı kısayol tuşunu bırakması için kısa bekleme\n"
             + "        for (int w = 0; w < 12; w++) {\n"
             + "            if (MainVk > 0 && (GetAsyncKeyState(MainVk) & 0x8000) != 0) Thread.Sleep(25);\n"
             + "            else break;\n"
             + "        }\n"
             + "        for (int i = 0; i < vks.Length; i++) {\n"
             + "            byte vk = (byte)vks[i];\n"
             + "            byte sc = (byte)MapVirtualKey(vk, 0);\n"
             + "            keybd_event(vk, sc, 0, UIntPtr.Zero);\n"
             + "            Thread.Sleep(18);\n"
             + "        }\n"
             + "        Thread.Sleep(55);\n"
             + "        for (int i = vks.Length - 1; i >= 0; i--) {\n"
             + "            byte vk = (byte)vks[i];\n"
             + "            byte sc = (byte)MapVirtualKey(vk, 0);\n"
             + "            keybd_event(vk, sc, KEYEVENTF_KEYUP, UIntPtr.Zero);\n"
             + "            Thread.Sleep(15);\n"
             + "        }\n"
             + "    }\n"
             + "}\n"
             + "'@\n"
             + "Add-Type -TypeDefinition $cs\n"
             + "[KlipKopru]::StartWatcher()\n"
             + "[Console]::Out.WriteLine('READY')\n"
             + "[Console]::Out.Flush()\n"
             + "while (($line = [Console]::In.ReadLine()) -ne $null) {\n"
             + "    if ($line -eq 'EXIT') { [KlipKopru]::Running = $false; break }\n"
             + "    $parts = $line.Split('|')\n"
             + "    if ($parts[0] -eq 'SETKEY' -and $parts.Length -ge 3) {\n"
             + "        [KlipKopru]::ModVk = [int]$parts[1]\n"
             + "        [KlipKopru]::MainVk = [int]$parts[2]\n"
             + "    } elseif ($parts[0] -eq 'SEND' -and $parts.Length -ge 2) {\n"
             + "        $nums = $parts[1].Split(',') | ForEach-Object { [int]$_ }\n"
             + "        [KlipKopru]::SendCombo([int[]]$nums)\n"
             + "    }\n"
             + "}\n";
    }
}
