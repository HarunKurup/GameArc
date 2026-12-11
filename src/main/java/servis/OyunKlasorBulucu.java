package servis;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dao.YamaDAO;
import model.Oyun;

/**
 * Kütüphanedeki oyunun başlatma yolundan (.exe yolu veya steam://rungameid/...)
 * gerçek oyun kurulum kök klasörünü otomatik olarak tespit eder.
 */
public final class OyunKlasorBulucu {
    private static final Pattern STEAM_URI = Pattern.compile("steam://rungameid/(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern VDF_PATH = Pattern.compile("\"path\"\\s+\"([^\"]+)\"");
    private static final Pattern ACF_INSTALLDIR = Pattern.compile("\"installdir\"\\s+\"([^\"]+)\"");

    private OyunKlasorBulucu() {}

    public static Path bul(Oyun oyun, YamaDAO yamaDao) {
        if (oyun == null) return null;
        if (yamaDao != null) {
            try {
                String ozel = yamaDao.ozelOyunKlasoruGetir(OyunArama.etkinOyunId(oyun));
                if (ozel != null && !ozel.isBlank()) {
                    Path p = guvenliYol(ozel);
                    if (p != null && Files.isDirectory(p)) return p;
                }
            } catch (SQLException ignored) {
            }
        }
        return otomatikBul(oyun.getExeYolu());
    }

    public static Path otomatikBul(String exeYolu) {
        if (exeYolu == null || exeYolu.isBlank()) return null;
        String temiz = exeYolu.trim();
        if (temiz.startsWith("\"") && temiz.endsWith("\"") && temiz.length() > 2) {
            temiz = temiz.substring(1, temiz.length() - 1).trim();
        }

        Matcher sm = STEAM_URI.matcher(temiz);
        if (sm.find()) {
            return steamOyunKlasoruBul(sm.group(1));
        }

        if (temiz.startsWith("riot://launch/")) {
            return riotOyunKlasoruBul(temiz);
        }

        Path p = guvenliYol(temiz);
        if (p == null) return null;
        if (Files.isDirectory(p)) return kokKlasoreCik(p);
        if (Files.isRegularFile(p) && p.getParent() != null) {
            return kokKlasoreCik(p.getParent());
        }
        // Dosya henüz taşınmış veya tırnak/parametre içeriyorsa .exe kesimini dene
        int exeIdx = temiz.toLowerCase(Locale.ENGLISH).indexOf(".exe");
        if (exeIdx > 0) {
            Path kesilen = guvenliYol(temiz.substring(0, exeIdx + 4));
            if (kesilen != null && Files.isRegularFile(kesilen) && kesilen.getParent() != null) {
                return kokKlasoreCik(kesilen.getParent());
            }
        }
        return null;
    }

    /**
     * Unreal Engine (...\Oyun\Proje\Binaries\Win64) veya REDengine (...\Oyun\bin\x64)
     * gibi alt klasörlerdeki .exe yollarından gerçek oyun kök klasörüne çıkar.
     */
    public static Path kokKlasoreCik(Path exeKlasoru) {
        if (exeKlasoru == null) return null;
        Path p = exeKlasoru.toAbsolutePath().normalize();
        String ad = klasorAdi(p);
        Path ust = p.getParent();
        if (ust == null) return p;
        String ustAd = klasorAdi(ust);

        // Unreal Engine: <Kök>\<AltProje>\Binaries\Win64 veya <Kök>\Binaries\Win64
        if ((ad.equals("win64") || ad.equals("win32") || ad.equals("wingdk")) && ustAd.equals("binaries")) {
            Path proje = ust.getParent();
            if (proje != null) {
                Path adayKok = proje.getParent();
                if (adayKok != null && Files.isDirectory(adayKok.resolve("Engine"))) {
                    return adayKok;
                }
                return proje;
            }
        }

        // Cyberpunk / Witcher 3 vb.: <Kök>\bin\x64
        if ((ad.equals("x64") || ad.equals("x86") || ad.equals("x64_dx12")) && ustAd.equals("bin")) {
            if (ust.getParent() != null) return ust.getParent();
        }

        return p;
    }

    private static Path riotOyunKlasoruBul(String riotUri) {
        String govde = riotUri.substring("riot://launch/".length());
        int ayirac = govde.indexOf('|');
        String urunHat = ayirac >= 0 ? govde.substring(0, ayirac) : govde;
        String[] p = urunHat.split("/");
        if (p.length == 0 || p[0].isEmpty()) return null;
        String urun = p[0];
        String hat = p.length > 1 ? p[1] : "live";

        Path yaml = Paths.get("C:\\ProgramData\\Riot Games\\Metadata",
                urun + "." + hat, urun + "." + hat + ".product_settings.yaml");
        if (Files.isRegularFile(yaml)) {
            try {
                for (String satir : Files.readAllLines(yaml, StandardCharsets.UTF_8)) {
                    String t = satir.trim();
                    if (t.startsWith("product_install_full_path:")) {
                        String val = t.substring("product_install_full_path:".length()).trim()
                                .replace("\"", "").replace('/', '\\');
                        Path yol = guvenliYol(val);
                        if (yol != null && Files.isDirectory(yol)) return yol.toAbsolutePath().normalize();
                    }
                }
            } catch (IOException ignored) {
            }
        }
        // Yedek varsayılan klasör kontrolü
        if ("league_of_legends".equalsIgnoreCase(urun)) {
            Path lol = Paths.get("C:\\Riot Games\\League of Legends");
            if (Files.isDirectory(lol)) return lol;
        } else if ("valorant".equalsIgnoreCase(urun)) {
            Path val = Paths.get("C:\\Riot Games\\VALORANT\\live");
            if (Files.isDirectory(val)) return val;
        }
        return null;
    }

    private static Path steamOyunKlasoruBul(String appId) {
        for (Path steamapps : steamKutuphaneleri()) {
            Path acf = steamapps.resolve("appmanifest_" + appId + ".acf");
            if (!Files.isRegularFile(acf)) continue;
            try {
                String icerik = Files.readString(acf, StandardCharsets.UTF_8);
                Matcher m = ACF_INSTALLDIR.matcher(icerik);
                if (m.find()) {
                    Path kurulum = steamapps.resolve("common").resolve(m.group(1));
                    if (Files.isDirectory(kurulum)) return kurulum.toAbsolutePath().normalize();
                }
            } catch (IOException ignored) {
            }
        }
        return null;
    }

    private static List<Path> steamKutuphaneleri() {
        Set<Path> sonuc = new LinkedHashSet<>();
        String[] adayKokler = {
                "C:\\Program Files (x86)\\Steam\\steamapps",
                "C:\\Program Files\\Steam\\steamapps",
                "D:\\Steam\\steamapps",
                "D:\\SteamLibrary\\steamapps",
                "E:\\SteamLibrary\\steamapps"
        };
        for (String s : adayKokler) {
            Path p = guvenliYol(s);
            if (p != null && Files.isDirectory(p)) {
                sonuc.add(p);
                vdfOku(p.resolve("libraryfolders.vdf"), sonuc);
            }
        }
        return new ArrayList<>(sonuc);
    }

    private static void vdfOku(Path vdf, Set<Path> hedef) {
        if (!Files.isRegularFile(vdf)) return;
        try {
            String icerik = Files.readString(vdf, StandardCharsets.UTF_8);
            Matcher m = VDF_PATH.matcher(icerik);
            while (m.find()) {
                String yol = m.group(1).replace("\\\\", "\\");
                Path sa = guvenliYol(yol);
                if (sa != null) {
                    Path apps = sa.resolve("steamapps");
                    if (Files.isDirectory(apps)) hedef.add(apps);
                }
            }
        } catch (IOException ignored) {
        }
    }

    private static String klasorAdi(Path p) {
        Path fn = p.getFileName();
        return fn == null ? "" : fn.toString().toLowerCase(Locale.ENGLISH);
    }

    private static Path guvenliYol(String s) {
        try {
            return Paths.get(s);
        } catch (InvalidPathException ex) {
            return null;
        }
    }
}
