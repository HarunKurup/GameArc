package servis;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

import javax.swing.SwingUtilities;

import dao.OyunDAO;
import model.Oyun;

public class OyunOturumu extends Thread {

    public interface Dinleyici {
        void basladi(Oyun oyun);

        void bitti(Oyun oyun, int eklenenDk, boolean izlenebildi);

        void basarisiz(Oyun oyun, String mesaj);
    }

    private final Oyun oyun;
    private final Dinleyici dinleyici;
    private final OyunDAO dao = new OyunDAO();

    public OyunOturumu(Oyun oyun, Dinleyici dinleyici) {
        super("oyun-oturumu-" + oyun.getAd());
        this.oyun = oyun;
        this.dinleyici = dinleyici;
    }

    @Override
    public void run() {
        ArkaPlanSureIzleyici.getir().manuelOturumBasladi(oyun.getId());
        // 1) Oyun Modu aktifse oyun başlamadan önce seçili arka plan uygulamalarını kapat ve RAM'i boşalt
        OyunModuServisi.getir().oyunOncesiUygula(oyun, false);

        Instant baslangic = Instant.now();
        Path kurulumKlasoru = OyunKlasorBulucu.otomatikBul(oyun.getExeYolu());

        try {
            ProcessBuilder pb = oyun.baslatici();
            File exe = new File(oyun.getExeYolu());
            if (exe.isFile() && exe.getParentFile() != null) {
                pb.directory(exe.getParentFile());
            }
            Process surec = pb.start();
            SwingUtilities.invokeLater(() -> dinleyici.basladi(oyun));

            surec.waitFor();
            while (surec.toHandle().descendants().anyMatch(ProcessHandle::isAlive)) {
                Thread.sleep(2000);
            }

            // Steam, Epic veya Riot Client üzerinden başlatılan oyunlarda ilk başlatıcı süreci
            // oyunu istemciye devredip kapanabilir; kurulum klasöründeki gerçek oyun sürecini takip et
            boolean istemciBaslatici = oyun.getExeYolu() != null && (oyun.getExeYolu().startsWith("riot://")
                    || oyun.getExeYolu().startsWith("steam://")
                    || oyun.getExeYolu().startsWith("com.epicgames.launcher://"));
            if (kurulumKlasoru != null && Files.isDirectory(kurulumKlasoru)
                    && (istemciBaslatici || Duration.between(baslangic, Instant.now()).getSeconds() < 20)) {
                klasordekiOyunSureciniIzle(kurulumKlasoru);
            }
        } catch (IOException ex) {
            ArkaPlanSureIzleyici.getir().manuelOturumBitti(oyun.getId());
            OyunModuServisi.getir().oyunOturumuBitti(oyun);
            String mesaj = ex.getMessage() == null ? ex.toString() : ex.getMessage();
            SwingUtilities.invokeLater(() -> dinleyici.basarisiz(oyun, mesaj));
            return;
        } catch (InterruptedException ex) {
            ArkaPlanSureIzleyici.getir().manuelOturumBitti(oyun.getId());
            OyunModuServisi.getir().oyunOturumuBitti(oyun);
            Thread.currentThread().interrupt();
            return;
        }

        // 2) Oyun kapandı: Oyun Modu tarafından kapatılan uygulamaları otomatik olarak geri başlat
        ArkaPlanSureIzleyici.getir().manuelOturumBitti(oyun.getId());
        OyunModuServisi.getir().oyunOturumuBitti(oyun);

        long saniye = Duration.between(baslangic, Instant.now()).getSeconds();
        boolean izlenebildi = saniye >= 15;
        int dakika = izlenebildi ? (int) Math.max(1, Math.round(saniye / 60.0)) : 0;

        if (dakika > 0 && oyun.getId() > 0) {
            try {
                dao.sureEkle(oyun.getId(), dakika);
            } catch (SQLException ignored) {
            }
        }
        int eklenen = dakika;
        SwingUtilities.invokeLater(() -> dinleyici.bitti(oyun, eklenen, izlenebildi));
    }

    private void klasordekiOyunSureciniIzle(Path kurulumKlasoru) throws InterruptedException {
        String arananOnEk = kurulumKlasoru.toAbsolutePath().normalize().toString().toLowerCase(Locale.ENGLISH);
        // Riot Client / Steam / Epic istemcisinden oyunun açılması için en fazla 60 saniye bekle
        boolean yakalandi = false;
        for (int deneme = 0; deneme < 30; deneme++) {
            if (klasordeCanliSurecVarMi(arananOnEk)) {
                yakalandi = true;
                break;
            }
            Thread.sleep(2000);
        }
        if (!yakalandi) return;

        while (klasordeCanliSurecVarMi(arananOnEk)) {
            Thread.sleep(2500);
        }
    }

    private boolean klasordeCanliSurecVarMi(String kucukKlasorOnEki) {
        return ProcessHandle.allProcesses().anyMatch(ph -> {
            if (!ph.isAlive()) return false;
            return ph.info().command().map(cmd -> {
                try {
                    String norm = Paths.get(cmd).toAbsolutePath().normalize().toString().toLowerCase(Locale.ENGLISH);
                    return norm.startsWith(kucukKlasorOnEki);
                } catch (Exception ex) {
                    return false;
                }
            }).orElse(false);
        });
    }
}
