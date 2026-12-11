package servis;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import javax.swing.SwingUtilities;

import dao.OyunModuDAO;
import model.Oyun;
import model.OyunModuUygulamasi;

/**
 * Oyun Modu (Otomatik RAM Temizleyici):
 * Oyun başlatılmadan önce kullanıcının seçtiği arka plan uygulamalarını (Chrome, Spotify, Discord vb.)
 * açık olup olmadıklarını ve tam .exe yollarını kaydederek kapatır; oyun kapandığında yalnızca
 * kendisinin kapattığı uygulamaları otomatik olarak tekrar başlatır.
 */
public final class OyunModuServisi {
    private static final long AGIR_OYUN_ESIGI_BAYT = 15L * 1024L * 1024L * 1024L; // 15 GB
    private static final DateTimeFormatter SAAT = DateTimeFormatter.ofPattern("HH:mm:ss");

    // Sistem, IDE, veritabanı ve oyun başlatıcı süreçleri hiçbir zaman kapatılmaz
    private static final Set<String> KORUMALI_SURECLER = Set.of(
            "system", "idle", "registry", "smss.exe", "csrss.exe", "wininit.exe",
            "services.exe", "lsass.exe", "svchost.exe", "winlogon.exe", "dwm.exe",
            "explorer.exe", "taskmgr.exe", "sihost.exe", "fontdrvhost.exe", "ctfmon.exe",
            "conhost.exe", "cmd.exe", "powershell.exe", "pwsh.exe", "rundll32.exe",
            "dllhost.exe", "RuntimeBroker.exe".toLowerCase(Locale.ENGLISH),
            "searchhost.exe", "startmenuexperiencehost.exe", "shellexperiencehost.exe",
            "java.exe", "javaw.exe", "javac.exe", "mysqld.exe", "mysql.exe",
            "code.exe", "antigravity.exe", "idea64.exe", "netbeans64.exe",
            "steam.exe", "steamwebhelper.exe", "steamservice.exe",
            "epicgameslauncher.exe", "epicwebhelper.exe", "unrealcefsubprocess.exe",
            "riotclientservices.exe", "riotclientux.exe", "riotclientuxrender.exe",
            "vgc.exe", "vgtray.exe"
    );

    private static final OyunModuServisi ORNEK = new OyunModuServisi();

    public static final class SistemRamBilgisi {
        public final long toplamBayt;
        public final long bosBayt;
        public final long kullanilanBayt;
        public final int kullanimYuzdesi;

        public SistemRamBilgisi(long toplamBayt, long bosBayt) {
            this.toplamBayt = Math.max(1L, toplamBayt);
            this.bosBayt = Math.max(0L, Math.min(this.toplamBayt, bosBayt));
            this.kullanilanBayt = Math.max(0L, this.toplamBayt - this.bosBayt);
            this.kullanimYuzdesi = (int) Math.round((this.kullanilanBayt * 100.0) / this.toplamBayt);
        }
    }

    public static final class CalisanSurecBilgisi {
        public final String surecAdi;
        public final String gorunenAd;
        public final String exeYolu;
        public long toplamRamBayt;
        public int altSurecSayisi;

        public CalisanSurecBilgisi(String surecAdi, String gorunenAd, String exeYolu,
                                   long toplamRamBayt, int altSurecSayisi) {
            this.surecAdi = surecAdi;
            this.gorunenAd = gorunenAd;
            this.exeYolu = exeYolu;
            this.toplamRamBayt = toplamRamBayt;
            this.altSurecSayisi = altSurecSayisi;
        }
    }

    public static final class KapatilanUygulama {
        public final String ad;
        public final String surecAdi;
        public final String baslatmaKomutu;
        public final long oncekiRamBayt;

        public KapatilanUygulama(String ad, String surecAdi, String baslatmaKomutu, long oncekiRamBayt) {
            this.ad = ad;
            this.surecAdi = surecAdi;
            this.baslatmaKomutu = baslatmaKomutu;
            this.oncekiRamBayt = oncekiRamBayt;
        }
    }

    public static final class UygulamaSonucu {
        public final List<String> kapatilanAdlar;
        public final long kazanilanRamBayt;
        public final boolean atlandi;
        public final String mesaj;

        public UygulamaSonucu(List<String> kapatilanAdlar, long kazanilanRamBayt, boolean atlandi, String mesaj) {
            this.kapatilanAdlar = kapatilanAdlar;
            this.kazanilanRamBayt = kazanilanRamBayt;
            this.atlandi = atlandi;
            this.mesaj = mesaj;
        }
    }

    private final OyunModuDAO dao = new OyunModuDAO();
    private final Map<String, KapatilanUygulama> oturumdaKapatilanlar = new LinkedHashMap<>();
    private final List<String> gunluk = new CopyOnWriteArrayList<>();
    private final List<Runnable> dinleyiciler = new CopyOnWriteArrayList<>();

    private int aktifOyunSayaci = 0;
    private volatile long sonKazanilanRamBayt = 0L;

    private OyunModuServisi() {
        gunlukEkle("Oyun Modu hazır. Seçili uygulamalar oyun açılırken kapatılıp oyun bitince geri açılır.");
    }

    public static OyunModuServisi getir() {
        return ORNEK;
    }

    public OyunModuDAO getDao() {
        return dao;
    }

    public long getSonKazanilanRamBayt() {
        return sonKazanilanRamBayt;
    }

    public List<String> getGunluk() {
        return new ArrayList<>(gunluk);
    }

    public synchronized List<KapatilanUygulama> getKapatilanlar() {
        return new ArrayList<>(oturumdaKapatilanlar.values());
    }

    public synchronized boolean kapatilanUygulamaVarMi() {
        return !oturumdaKapatilanlar.isEmpty();
    }

    public synchronized boolean buOturumdaKapatildiMi(String surecAdi) {
        return surecAdi != null && oturumdaKapatilanlar.containsKey(norm(surecAdi));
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

    private void gunlukEkle(String mesaj) {
        String satir = "[" + LocalTime.now().format(SAAT) + "]  " + mesaj;
        gunluk.add(0, satir);
        while (gunluk.size() > 40) {
            gunluk.remove(gunluk.size() - 1);
        }
    }

    /** Anlık fiziksel sistem RAM bilgisini döndürür. */
    public SistemRamBilgisi sistemRamOku() {
        try {
            java.lang.management.OperatingSystemMXBean mx = ManagementFactory.getOperatingSystemMXBean();
            if (mx instanceof com.sun.management.OperatingSystemMXBean) {
                com.sun.management.OperatingSystemMXBean sunMx = (com.sun.management.OperatingSystemMXBean) mx;
                return new SistemRamBilgisi(sunMx.getTotalMemorySize(), sunMx.getFreeMemorySize());
            }
        } catch (Throwable ignored) {
        }
        Runtime rt = Runtime.getRuntime();
        return new SistemRamBilgisi(rt.maxMemory(), rt.freeMemory());
    }

    /**
     * Şu anda bilgisayarda çalışan kullanıcı süreçlerini, bellek tüketimlerini (Working Set)
     * ve tam çalıştırılabilir (.exe) dosya yollarını tarar.
     */
    public Map<String, CalisanSurecBilgisi> calisanSurecleriTara() {
        Map<String, String> exeYollari = new HashMap<>();
        long kendiPid = ProcessHandle.current().pid();

        ProcessHandle.allProcesses().forEach(ph -> {
            try {
                if (ph.pid() == kendiPid || !ph.isAlive()) return;
                ph.info().command().ifPresent(cmd -> {
                    Path p = Paths.get(cmd);
                    if (p.getFileName() != null) {
                        String ad = p.getFileName().toString();
                        exeYollari.putIfAbsent(norm(ad), cmd);
                    }
                });
            } catch (Exception ignored) {
            }
        });

        Map<String, CalisanSurecBilgisi> sonuc = new LinkedHashMap<>();
        try {
            Process p = new ProcessBuilder("tasklist", "/FO", "CSV", "/NH").start();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String satir;
                while ((satir = br.readLine()) != null) {
                    String[] alanlar = csvParcala(satir);
                    if (alanlar.length < 5) continue;
                    String surecAdi = alanlar[0].trim();
                    if (surecAdi.isEmpty() || !surecAdi.toLowerCase(Locale.ENGLISH).endsWith(".exe")) continue;

                    long ramBayt = bellekMetniCoz(alanlar[4]);
                    String anahtar = norm(surecAdi);
                    CalisanSurecBilgisi mevcut = sonuc.get(anahtar);
                    if (mevcut == null) {
                        String yol = exeYollari.get(anahtar);
                        sonuc.put(anahtar, new CalisanSurecBilgisi(
                                surecAdi, guzelUygulamaAdi(surecAdi), yol, ramBayt, 1));
                    } else {
                        mevcut.toplamRamBayt += ramBayt;
                        mevcut.altSurecSayisi++;
                        if (mevcut.exeYolu == null && exeYollari.containsKey(anahtar)) {
                            sonuc.put(anahtar, new CalisanSurecBilgisi(
                                    mevcut.surecAdi, mevcut.gorunenAd, exeYollari.get(anahtar),
                                    mevcut.toplamRamBayt, mevcut.altSurecSayisi));
                        }
                    }
                }
            }
            p.waitFor(3, TimeUnit.SECONDS);
        } catch (Exception ignored) {
        }

        // Eğer tasklist çıktısı alınamazsa ProcessHandle yedeğini kullan
        if (sonuc.isEmpty()) {
            for (Map.Entry<String, String> e : exeYollari.entrySet()) {
                Path p = Paths.get(e.getValue());
                String ad = p.getFileName().toString();
                sonuc.put(e.getKey(), new CalisanSurecBilgisi(ad, guzelUygulamaAdi(ad), e.getValue(), 0L, 1));
            }
        }
        return sonuc;
    }

    /** Kullanıcının "+ Açık Uygulamalardan Ekle" penceresi için korumalı sistem süreçleri hariç liste döndürür. */
    public List<CalisanSurecBilgisi> eklenebilirAcikUygulamalar() {
        Map<String, CalisanSurecBilgisi> tum = calisanSurecleriTara();
        List<CalisanSurecBilgisi> liste = new ArrayList<>();
        for (CalisanSurecBilgisi b : tum.values()) {
            if (korumaliSurecMi(b.surecAdi)) continue;
            if (b.exeYolu != null && b.exeYolu.toLowerCase(Locale.ENGLISH).startsWith("c:\\windows\\")) continue;
            liste.add(b);
        }
        liste.sort(Comparator.comparingLong((CalisanSurecBilgisi b) -> b.toplamRamBayt).reversed());
        return liste;
    }

    public static boolean korumaliSurecMi(String surecAdi) {
        if (surecAdi == null || surecAdi.isBlank()) return true;
        return KORUMALI_SURECLER.contains(norm(surecAdi));
    }

    /**
     * Oyun başlatılmadan hemen önce çağrılır (veya kullanıcı ekran üzerinden manuel test ettiğinde).
     */
    public synchronized UygulamaSonucu oyunOncesiUygula(Oyun oyun, boolean manuelTetikleme) {
        if (!manuelTetikleme) {
            aktifOyunSayaci++;
            if (!dao.isOtomatikModAktif()) {
                return new UygulamaSonucu(List.of(), 0L, true, "Otomatik Oyun Modu kapalı.");
            }
            if (dao.isSadeceAgirOyunlarda() && oyun != null && !agirOyunMu(oyun)) {
                gunlukEkle("\"" + oyun.getAd() + "\" 15 GB altında olduğu için arka plan uygulamaları açık bırakıldı.");
                bildir();
                return new UygulamaSonucu(List.of(), 0L, true, "Ağır oyun eşiği altında.");
            }
        }

        List<OyunModuUygulamasi> hedefler = dao.listele();
        Map<String, CalisanSurecBilgisi> calisanlar = calisanSurecleriTara();
        SistemRamBilgisi oncekiRam = sistemRamOku();

        List<String> kapatilanAdlar = new ArrayList<>();
        long kapatilanSurecRamToplami = 0L;

        for (OyunModuUygulamasi hedef : hedefler) {
            if (!hedef.isSecili()) continue;
            String anahtar = norm(hedef.getSurecAdi());
            if (korumaliSurecMi(anahtar)) continue;

            CalisanSurecBilgisi aktif = calisanlar.get(anahtar);
            if (aktif == null) continue; // Zaten kapalıysa dokunma ve oyun bitince boşuna açma

            String baslatKomut = aktif.exeYolu != null ? aktif.exeYolu : hedef.getBaslatmaKomutu();
            if (baslatKomut == null || baslatKomut.isBlank()) {
                baslatKomut = bilinenUygulamaYoluBul(hedef.getSurecAdi());
            }
            if (baslatKomut != null && !baslatKomut.equals(hedef.getBaslatmaKomutu())) {
                hedef.setBaslatmaKomutu(baslatKomut);
                dao.kaydetVeyaGuncelle(hedef);
            }

            if (sureciKapat(aktif.surecAdi)) {
                oturumdaKapatilanlar.putIfAbsent(anahtar,
                        new KapatilanUygulama(hedef.getAd(), aktif.surecAdi, baslatKomut, aktif.toplamRamBayt));
                kapatilanAdlar.add(hedef.getAd());
                kapatilanSurecRamToplami += aktif.toplamRamBayt;
            }
        }

        System.gc();
        try {
            Thread.sleep(320);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        SistemRamBilgisi sonrakiRam = sistemRamOku();
        long sistemFarki = Math.max(0L, sonrakiRam.bosBayt - oncekiRam.bosBayt);
        long kazanilan = kapatilanAdlar.isEmpty() ? 0L : Math.max(kapatilanSurecRamToplami, sistemFarki);
        if (kazanilan > 0) {
            sonKazanilanRamBayt = kazanilan;
        }

        String etiket = oyun != null ? ("\"" + oyun.getAd() + "\" için ") : "Manuel RAM temizliği: ";
        String mesaj;
        if (kapatilanAdlar.isEmpty()) {
            mesaj = etiket + "seçili arka plan uygulamaları zaten kapalı.";
        } else {
            mesaj = etiket + String.join(", ", kapatilanAdlar) + " kapatıldı ("
                    + DiskAnalizServisi.boyutBicimle(kazanilan) + " RAM boşaltıldı).";
        }
        gunlukEkle("⚡ " + mesaj);
        bildir();
        return new UygulamaSonucu(kapatilanAdlar, kazanilan, false, mesaj);
    }

    /** Oyun oturumu kapandığında çağrılır; başka açık oyun kalmadıysa kapatılan uygulamaları tekrar başlatır. */
    public synchronized List<String> oyunOturumuBitti(Oyun oyun) {
        if (aktifOyunSayaci > 0) {
            aktifOyunSayaci--;
        }
        if (aktifOyunSayaci > 0) {
            return List.of();
        }
        String neden = oyun != null ? ("\"" + oyun.getAd() + "\" kapandı") : "Oyun oturumu sona erdi";
        return kapatilanlariGeriAc(neden);
    }

    /** Oyun kapandığında veya kullanıcı "Kapatılanları Geri Aç" düğmesine bastığında uygulamaları başlatır. */
    public synchronized List<String> kapatilanlariGeriAc(String neden) {
        if (oturumdaKapatilanlar.isEmpty()) {
            return List.of();
        }

        Map<String, CalisanSurecBilgisi> suAnCalisanlar = calisanSurecleriTara();
        List<String> acilanlar = new ArrayList<>();

        for (KapatilanUygulama k : new ArrayList<>(oturumdaKapatilanlar.values())) {
            String anahtar = norm(k.surecAdi);
            if (suAnCalisanlar.containsKey(anahtar)) {
                // Kullanıcı zaten kendisi açmış
                oturumdaKapatilanlar.remove(anahtar);
                continue;
            }
            String komut = k.baslatmaKomutu;
            if (komut == null || komut.isBlank()) {
                komut = bilinenUygulamaYoluBul(k.surecAdi);
            }
            if (komut != null && uygulamayiBaslat(komut)) {
                acilanlar.add(k.ad);
                oturumdaKapatilanlar.remove(anahtar);
            } else {
                // Yol bulunamadıysa kuyruğu kilitlememek için temizle ve günlüğe yaz
                oturumdaKapatilanlar.remove(anahtar);
                gunlukEkle("! " + k.ad + " geri başlatılamadı (.exe yolu bulunamadı).");
            }
        }

        if (!acilanlar.isEmpty()) {
            gunlukEkle("↩ " + neden + ": " + String.join(", ", acilanlar) + " otomatik olarak tekrar açıldı.");
        }
        bildir();
        return acilanlar;
    }

    private boolean agirOyunMu(Oyun oyun) {
        Path klasor = OyunKlasorBulucu.otomatikBul(oyun.getExeYolu());
        if (klasor == null || !Files.isDirectory(klasor)) {
            // Boyutu bilinmeyen bulut/başlatıcı oyunlarında güvenli varsayılan olarak uygula
            return true;
        }
        return DiskAnalizServisi.klasorBoyutuHesapla(klasor) >= AGIR_OYUN_ESIGI_BAYT;
    }

    private static boolean sureciKapat(String surecAdi) {
        try {
            // Önce nazik kapatma sinyali gönder (uygulama ayarlarını kaydetmesine fırsat verir)
            Process nazik = new ProcessBuilder("taskkill", "/IM", surecAdi).start();
            nazik.waitFor(900, TimeUnit.MILLISECONDS);

            // Hâlâ arka plan alt süreçleri (örn. Chrome renderer / Spotify helper) açıksa zorla sonlandır
            Process zorla = new ProcessBuilder("taskkill", "/F", "/IM", surecAdi, "/T").start();
            zorla.waitFor(3, TimeUnit.SECONDS);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private static boolean uygulamayiBaslat(String exeYolu) {
        try {
            File f = new File(exeYolu);
            if (f.isFile()) {
                ProcessBuilder pb = new ProcessBuilder(f.getAbsolutePath());
                if (f.getParentFile() != null) {
                    pb.directory(f.getParentFile());
                }
                pb.start();
                return true;
            }
            new ProcessBuilder("cmd", "/c", "start", "\"\"", exeYolu).start();
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    public static String bilinenUygulamaYoluBul(String surecAdi) {
        if (surecAdi == null) return null;
        String s = norm(surecAdi);
        String local = System.getenv("LOCALAPPDATA");
        String appdata = System.getenv("APPDATA");
        String pf = System.getenv("ProgramFiles");
        String pf86 = System.getenv("ProgramFiles(x86)");

        List<String> adaylar = new ArrayList<>();
        if ("chrome.exe".equals(s)) {
            if (pf != null) adaylar.add(pf + "\\Google\\Chrome\\Application\\chrome.exe");
            if (pf86 != null) adaylar.add(pf86 + "\\Google\\Chrome\\Application\\chrome.exe");
            if (local != null) adaylar.add(local + "\\Google\\Chrome\\Application\\chrome.exe");
        } else if ("spotify.exe".equals(s)) {
            if (appdata != null) adaylar.add(appdata + "\\Spotify\\Spotify.exe");
            if (local != null) adaylar.add(local + "\\Microsoft\\WindowsApps\\Spotify.exe");
        } else if ("msedge.exe".equals(s)) {
            if (pf86 != null) adaylar.add(pf86 + "\\Microsoft\\Edge\\Application\\msedge.exe");
            if (pf != null) adaylar.add(pf + "\\Microsoft\\Edge\\Application\\msedge.exe");
        } else if ("discord.exe".equals(s) && local != null) {
            Path discordKok = Paths.get(local, "Discord");
            if (Files.isDirectory(discordKok)) {
                try (var st = Files.list(discordKok)) {
                    st.filter(d -> d.getFileName().toString().startsWith("app-"))
                            .sorted(Comparator.reverseOrder())
                            .forEach(d -> adaylar.add(d.resolve("Discord.exe").toString()));
                } catch (Exception ignored) {
                }
            }
        } else if ("brave.exe".equals(s)) {
            if (pf != null) adaylar.add(pf + "\\BraveSoftware\\Brave-Browser\\Application\\brave.exe");
            if (local != null) adaylar.add(local + "\\BraveSoftware\\Brave-Browser\\Application\\brave.exe");
        } else if ("opera.exe".equals(s) && local != null) {
            adaylar.add(local + "\\Programs\\Opera\\opera.exe");
            adaylar.add(local + "\\Programs\\Opera GX\\opera.exe");
        }

        for (String a : adaylar) {
            if (a != null && Files.isRegularFile(Paths.get(a))) {
                return a;
            }
        }
        return null;
    }

    public static String guzelUygulamaAdi(String surecAdi) {
        if (surecAdi == null) return "Uygulama";
        String k = norm(surecAdi);
        switch (k) {
            case "chrome.exe":   return "Google Chrome";
            case "spotify.exe":  return "Spotify";
            case "discord.exe":  return "Discord";
            case "msedge.exe":   return "Microsoft Edge";
            case "opera.exe":    return "Opera Tarayıcı";
            case "brave.exe":    return "Brave Tarayıcı";
            case "firefox.exe":  return "Mozilla Firefox";
            case "ms-teams.exe":
            case "teams.exe":    return "Microsoft Teams";
            case "whatsapp.exe": return "WhatsApp";
            case "telegram.exe": return "Telegram";
            default:
                String govde = surecAdi.endsWith(".exe") || surecAdi.endsWith(".EXE")
                        ? surecAdi.substring(0, surecAdi.length() - 4)
                        : surecAdi;
                if (govde.isEmpty()) return surecAdi;
                return Character.toUpperCase(govde.charAt(0)) + govde.substring(1);
        }
    }

    private static String[] csvParcala(String satir) {
        List<String> parcalar = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean tirnakIcinde = false;
        for (int i = 0; i < satir.length(); i++) {
            char c = satir.charAt(i);
            if (c == '"') {
                tirnakIcinde = !tirnakIcinde;
            } else if (c == ',' && !tirnakIcinde) {
                parcalar.add(sb.toString());
                sb.setLength(0);
            } else {
                sb.append(c);
            }
        }
        parcalar.add(sb.toString());
        return parcalar.toArray(new String[0]);
    }

    private static long bellekMetniCoz(String ham) {
        if (ham == null) return 0L;
        String rakamlar = ham.replaceAll("[^0-9]", "");
        if (rakamlar.isEmpty()) return 0L;
        try {
            // tasklist bellek değerini KB cinsinden döndürür
            return Long.parseLong(rakamlar) * 1024L;
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ENGLISH);
    }
}
