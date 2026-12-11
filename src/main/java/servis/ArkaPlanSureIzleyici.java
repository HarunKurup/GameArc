package servis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.swing.SwingUtilities;

import dao.OyunDAO;
import model.Oyun;

/**
 * Uygulama dışından (masaüstü simgesi, Steam, Epic veya Riot Client üzerinden)
 * açılan oyunları arka planda otomatik algılar, oynama süresini her dakika MySQL'e
 * işler ve arayüzü canlı olarak günceller.
 */
public final class ArkaPlanSureIzleyici {
    private static final ArkaPlanSureIzleyici ORNEK = new ArkaPlanSureIzleyici();

    private static final Set<String> HARIC_EXELER = Set.of(
            "crashreportclient.exe", "riotcrashhandler.exe", "riotcrashhandler64.exe",
            "leaguecrashhandler.exe", "leaguecrashhandler64.exe", "unins000.exe",
            "uninstall.exe", "dxsetup.exe", "vcredist_x64.exe", "vcredist_x86.exe",
            "vc_redist.x64.exe", "unrealcefsubprocess.exe", "beservice.exe"
    );

    private static final class IzlenenOyun {
        final Oyun oyun;
        final String klasorOnEki;

        IzlenenOyun(Oyun oyun, String klasorOnEki) {
            this.oyun = oyun;
            this.klasorOnEki = klasorOnEki;
        }
    }

    private static final class AktifOturum {
        final Oyun oyun;
        Instant sonKayitZamani;

        AktifOturum(Oyun oyun, Instant baslangic) {
            this.oyun = oyun;
            this.sonKayitZamani = baslangic;
        }
    }

    private final OyunDAO oyunDao = new OyunDAO();
    private final Set<Integer> manuelOturumIdleri = ConcurrentHashMap.newKeySet();
    private final Map<Integer, AktifOturum> aktifOtomatikler = new ConcurrentHashMap<>();
    private final List<Runnable> dinleyiciler = new CopyOnWriteArrayList<>();

    private volatile List<IzlenenOyun> kuruluOyunlar = new ArrayList<>();
    private volatile boolean calisiyor = false;
    private Thread izleyiciThread;
    private long sonKatalogYenilemeMs = 0L;

    private ArkaPlanSureIzleyici() {}

    public static ArkaPlanSureIzleyici getir() {
        return ORNEK;
    }

    public void dinleyiciEkle(Runnable r) {
        if (r != null && !dinleyiciler.contains(r)) {
            dinleyiciler.add(r);
        }
    }

    /** Uygulama içinden OyunOturumu ile başlatılan oyunları çift saymamak için işaretler. */
    public void manuelOturumBasladi(int oyunId) {
        if (oyunId > 0) {
            manuelOturumIdleri.add(oyunId);
            aktifOtomatikler.remove(oyunId);
        }
    }

    public void manuelOturumBitti(int oyunId) {
        if (oyunId > 0) {
            manuelOturumIdleri.remove(oyunId);
        }
    }

    public boolean otomatikCalisiyorMu(int oyunId) {
        return oyunId > 0 && aktifOtomatikler.containsKey(oyunId);
    }

    public Map<Integer, String> getAktifOtomatikOyunlar() {
        Map<Integer, String> m = new HashMap<>();
        for (Map.Entry<Integer, AktifOturum> e : aktifOtomatikler.entrySet()) {
            m.put(e.getKey(), e.getValue().oyun.getAd());
        }
        return m;
    }

    public synchronized void kataloguYenile() {
        List<Oyun> oyunlar;
        try {
            oyunlar = oyunDao.listele();
        } catch (SQLException ex) {
            return;
        }
        List<IzlenenOyun> yeniListe = new ArrayList<>();
        for (Oyun o : oyunlar) {
            if (o.getId() <= 0) continue;
            Path klasor = OyunKlasorBulucu.otomatikBul(o.getExeYolu());
            if (klasor != null && Files.isDirectory(klasor)) {
                Path norm = klasor.toAbsolutePath().normalize();
                if (norm.getNameCount() >= 2) {
                    String onEk = norm.toString().toLowerCase(Locale.ENGLISH);
                    if (!onEk.endsWith("\\")) onEk = onEk + "\\";
                    yeniListe.add(new IzlenenOyun(o, onEk));
                }
            }
        }
        kuruluOyunlar = yeniListe;
        sonKatalogYenilemeMs = System.currentTimeMillis();
    }

    public synchronized void baslat() {
        if (calisiyor) return;
        calisiyor = true;
        izleyiciThread = new Thread(this::dongu, "arka-plan-sure-izleyici");
        izleyiciThread.setDaemon(true);
        izleyiciThread.start();
    }

    public synchronized void durdur() {
        calisiyor = false;
        if (izleyiciThread != null) {
            izleyiciThread.interrupt();
        }
    }

    private void dongu() {
        while (calisiyor) {
            try {
                if (kuruluOyunlar.isEmpty() || System.currentTimeMillis() - sonKatalogYenilemeMs > 60_000L) {
                    kataloguYenile();
                }
                taramaAdimi();
                Thread.sleep(5000);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception ignored) {
            }
        }
    }

    private void taramaAdimi() {
        List<IzlenenOyun> izlenenler = this.kuruluOyunlar;
        if (izlenenler.isEmpty()) return;

        List<String> calisanExeYollari = new ArrayList<>();
        ProcessHandle.allProcesses().forEach(ph -> {
            if (!ph.isAlive()) return;
            ph.info().command().ifPresent(cmd -> {
                try {
                    Path p = Paths.get(cmd).toAbsolutePath().normalize();
                    Path fn = p.getFileName();
                    if (fn == null) return;
                    String ad = fn.toString().toLowerCase(Locale.ENGLISH);
                    if (HARIC_EXELER.contains(ad)) return;
                    calisanExeYollari.add(p.toString().toLowerCase(Locale.ENGLISH));
                } catch (Exception ignored) {
                }
            });
        });

        Instant simdi = Instant.now();
        Set<Integer> buTurdaAcik = new HashSet<>();
        boolean arayuzDegisti = false;

        for (IzlenenOyun iz : izlenenler) {
            int id = iz.oyun.getId();
            if (manuelOturumIdleri.contains(id)) continue;

            boolean acikMi = false;
            for (String exe : calisanExeYollari) {
                if (exe.startsWith(iz.klasorOnEki)) {
                    acikMi = true;
                    break;
                }
            }
            if (!acikMi) continue;

            buTurdaAcik.add(id);
            AktifOturum oturum = aktifOtomatikler.get(id);
            if (oturum == null) {
                aktifOtomatikler.put(id, new AktifOturum(iz.oyun, simdi));
                arayuzDegisti = true;
            } else {
                long gecenSn = Duration.between(oturum.sonKayitZamani, simdi).getSeconds();
                if (gecenSn >= 60) {
                    int eklenecekDk = (int) (gecenSn / 60);
                    oturum.sonKayitZamani = oturum.sonKayitZamani.plusSeconds(eklenecekDk * 60L);
                    sureKaydet(id, eklenecekDk);
                    arayuzDegisti = true;
                }
            }
        }

        // Kapanan otomatik oturumları sonlandır (30 sn üzeri kalan küsuratı 1 dk olarak ekle)
        for (Integer id : new ArrayList<>(aktifOtomatikler.keySet())) {
            if (!buTurdaAcik.contains(id)) {
                AktifOturum biten = aktifOtomatikler.remove(id);
                if (biten != null) {
                    long kalanSn = Duration.between(biten.sonKayitZamani, simdi).getSeconds();
                    if (kalanSn >= 30) {
                        sureKaydet(id, 1);
                    }
                    arayuzDegisti = true;
                }
            }
        }

        if (arayuzDegisti) {
            bildir();
        }
    }

    private void sureKaydet(int oyunId, int dakika) {
        if (oyunId <= 0 || dakika <= 0) return;
        try {
            oyunDao.sureEkle(oyunId, dakika);
        } catch (SQLException ignored) {
        }
    }

    private void bildir() {
        for (Runnable r : dinleyiciler) {
            SwingUtilities.invokeLater(r);
        }
    }
}
