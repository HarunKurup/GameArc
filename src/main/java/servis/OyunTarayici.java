package servis;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import model.EpicOyunu;
import model.Oyun;
import model.RiotOyunu;
import model.SteamOyunu;

/**
 * Kullanıcının bilgisayarındaki oturum açılmış Steam ve Epic Games hesaplarının
 * TÜM KÜTÜPHANESİNİ (hem yüklü olan hem de kütüphanede sahip olunan oyunları,
 * oynama sürelerini ve kapak posterlerini) otomatik olarak çeker.
 */
public final class OyunTarayici {
    private static final Pattern ACF_ALAN = Pattern.compile("\"([^\"]+)\"\\s+\"([^\"]*)\"");
    private static final Pattern VDF_PATH = Pattern.compile("\"path\"\\s+\"([^\"]+)\"");
    private static final Map<String, String> EPIC_KAPAK_URL = new HashMap<>();

    private OyunTarayici() {}

    public static synchronized String epicKapakUrlGetir(String oyunAdi) {
        return EPIC_KAPAK_URL.get(anahtar(oyunAdi));
    }

    public static List<Oyun> tumunuTara() {
        Map<String, Oyun> bulunanlar = new LinkedHashMap<>();
        for (Oyun o : steamTara()) {
            bulunanlar.putIfAbsent(anahtar(o.getAd()), o);
        }
        for (Oyun o : epicTara()) {
            bulunanlar.putIfAbsent(anahtar(o.getAd()), o);
        }
        for (Oyun o : riotTara()) {
            bulunanlar.putIfAbsent(anahtar(o.getAd()), o);
        }
        return new ArrayList<>(bulunanlar.values());
    }

    /** Kütüphanede henüz kayıtlı olmayan tüm yeni Steam, Epic ve Riot oyunlarını döndürür. */
    public static List<Oyun> yeniOyunlariBul(List<Oyun> mevcutlar) {
        return yeniOyunlariBul(mevcutlar, tumunuTara());
    }

    public static List<Oyun> yeniOyunlariBul(List<Oyun> mevcutlar, List<Oyun> tarananlar) {
        Set<String> mevcutAdlar = new LinkedHashSet<>();
        Set<String> mevcutYollar = new LinkedHashSet<>();
        if (mevcutlar != null) {
            for (Oyun m : mevcutlar) {
                mevcutAdlar.add(anahtar(m.getAd()));
                if (m.getExeYolu() != null) {
                    mevcutYollar.add(m.getExeYolu().trim().toLowerCase(Locale.ENGLISH));
                }
            }
        }
        List<Oyun> yeniler = new ArrayList<>();
        for (Oyun aday : tarananlar) {
            String adK = anahtar(aday.getAd());
            String yolK = aday.getExeYolu() == null ? "" : aday.getExeYolu().trim().toLowerCase(Locale.ENGLISH);
            if (adK.isEmpty() || mevcutAdlar.contains(adK) || (!yolK.isEmpty() && mevcutYollar.contains(yolK))) {
                continue;
            }
            mevcutAdlar.add(adK);
            if (!yolK.isEmpty()) mevcutYollar.add(yolK);
            yeniler.add(aday);
        }
        return yeniler;
    }

    /**
     * Mevcut kütüphanedeki Steam/Epic oyunlarının launcher önbelleğindeki güncel oynama süresi
     * veritabanındakinden büyükse (oyunId -> yeniSureDk) eşleşmesi döndürür.
     */
    public static Map<Integer, Integer> guncelSureleriBul(List<Oyun> mevcutlar, List<Oyun> tarananlar) {
        Map<Integer, Integer> guncellenecekler = new LinkedHashMap<>();
        if (mevcutlar == null || tarananlar == null) return guncellenecekler;

        Map<String, Integer> adSure = new HashMap<>();
        Map<String, Integer> yolSure = new HashMap<>();
        for (Oyun t : tarananlar) {
            int dk = t.getToplamSureDk();
            if (dk <= 0) continue;
            String adK = anahtar(t.getAd());
            if (!adK.isEmpty()) adSure.merge(adK, dk, Math::max);
            if (t.getExeYolu() != null && !t.getExeYolu().isBlank()) {
                yolSure.merge(t.getExeYolu().trim().toLowerCase(Locale.ENGLISH), dk, Math::max);
            }
        }

        for (Oyun m : mevcutlar) {
            if (m.getId() <= 0) continue;
            int gercek = 0;
            if (m.getExeYolu() != null && !m.getExeYolu().isBlank()) {
                gercek = Math.max(gercek, yolSure.getOrDefault(m.getExeYolu().trim().toLowerCase(Locale.ENGLISH), 0));
            }
            String adK = anahtar(m.getAd());
            if (!adK.isEmpty()) {
                gercek = Math.max(gercek, adSure.getOrDefault(adK, 0));
            }
            if (gercek > m.getToplamSureDk()) {
                guncellenecekler.put(m.getId(), gercek);
            }
        }
        return guncellenecekler;
    }

    // ======================== STEAM TAM KÜTÜPHANE TARAYICI ========================

    public static List<Oyun> steamTara() {
        Map<String, Oyun> oyunlarById = new LinkedHashMap<>();
        Path anaSteamKok = steamKokBul();
        Set<Path> kutuphaneler = steamKutuphaneleri(anaSteamKok);
        Map<String, Integer> oynamaSureleri = steamOynamaSureleriOku(anaSteamKok);

        // 1) Önce diskte kurulu olan Steam oyunlarını (gerçek .exe yollarıyla) al
        for (Path steamapps : kutuphaneler) {
            if (!Files.isDirectory(steamapps)) continue;
            try (Stream<Path> s = Files.list(steamapps)) {
                for (Path acf : (Iterable<Path>) s::iterator) {
                    String dosya = acf.getFileName().toString();
                    if (!dosya.startsWith("appmanifest_") || !dosya.endsWith(".acf")) continue;
                    String[] idOut = new String[1];
                    Oyun oyun = steamManifestOku(acf, steamapps, anaSteamKok, idOut);
                    if (oyun != null && idOut[0] != null) {
                        Integer dk = oynamaSureleri.get(idOut[0]);
                        if (dk != null && dk > 0) oyun.setToplamSureDk(dk);
                        oyunlarById.put(idOut[0], oyun);
                    }
                }
            } catch (IOException ignored) {
            }
        }

        // 2) Kullanıcının Steam kütüphanesindeki kurulu olmayan sahip olduğu diğer oyunları çek
        if (anaSteamKok != null) {
            Set<String> kutuphaneAppIdler = new LinkedHashSet<>(oynamaSureleri.keySet());
            Path libCache = anaSteamKok.resolve("appcache").resolve("librarycache");
            if (Files.isDirectory(libCache)) {
                try (Stream<Path> s = Files.list(libCache)) {
                    s.filter(Files::isDirectory).forEach(d -> {
                        String fn = d.getFileName().toString();
                        if (fn.chars().allMatch(Character::isDigit)) {
                            kutuphaneAppIdler.add(fn);
                        }
                    });
                } catch (IOException ignored) {
                }
            }

            Map<String, AppBilgi> appInfoMap = steamAppInfoOku(
                    anaSteamKok.resolve("appcache").resolve("appinfo.vdf"), kutuphaneAppIdler);

            for (String appId : kutuphaneAppIdler) {
                if (oyunlarById.containsKey(appId)) continue;
                AppBilgi bilgi = appInfoMap.get(appId);
                if (bilgi == null || !bilgi.oyunMu() || aracVeyaRedistMi(appId, bilgi.ad)) {
                    continue;
                }
                SteamOyunu oyun = new SteamOyunu(
                        temizGorunenAd(bilgi.ad),
                        "steam://rungameid/" + appId,
                        null
                );
                Integer dk = oynamaSureleri.get(appId);
                if (dk != null && dk > 0) oyun.setToplamSureDk(dk);
                Path kapak = steamYerelKapakBul(anaSteamKok, null, appId);
                if (kapak != null) {
                    oyun.setKapakYolu(kapak.toAbsolutePath().normalize().toString());
                }
                oyunlarById.put(appId, oyun);
            }
        }

        return new ArrayList<>(oyunlarById.values());
    }

    private static Oyun steamManifestOku(Path acf, Path steamapps, Path anaSteamKok, String[] idOut) {
        String icerik;
        try {
            icerik = Files.readString(acf, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            return null;
        }
        String appId = null, ad = null, installDir = null;
        Matcher m = ACF_ALAN.matcher(icerik);
        while (m.find()) {
            String k = m.group(1).toLowerCase(Locale.ENGLISH);
            String v = m.group(2).trim();
            if (k.equals("appid")) appId = v;
            else if (k.equals("name")) ad = v;
            else if (k.equals("installdir")) installDir = v;
        }
        if (appId == null || ad == null || ad.isBlank() || aracVeyaRedistMi(appId, ad)) {
            return null;
        }
        if (idOut != null && idOut.length > 0) idOut[0] = appId;

        Path oyunKlasoru = (installDir != null && !installDir.isBlank())
                ? steamapps.resolve("common").resolve(installDir)
                : null;
        Path bulunanExe = (oyunKlasoru != null && Files.isDirectory(oyunKlasoru))
                ? enUygunExeBul(oyunKlasoru, ad) : null;
        String baslatmaYolu = bulunanExe != null
                ? bulunanExe.toAbsolutePath().normalize().toString()
                : "steam://rungameid/" + appId;

        SteamOyunu oyun = new SteamOyunu(temizGorunenAd(ad), baslatmaYolu, null);
        Path kapak = steamYerelKapakBul(anaSteamKok, steamapps.getParent(), appId);
        if (kapak != null) {
            oyun.setKapakYolu(kapak.toAbsolutePath().normalize().toString());
        }
        return oyun;
    }

    /**
     * Steam userdata/<hesapId>/config/localconfig.vdf dosyasından kullanıcının kütüphanesindeki
     * tüm oyunların AppID listesini ve toplam oynama sürelerini (dakika) okur.
     */
    private static Map<String, Integer> steamOynamaSureleriOku(Path anaSteamKok) {
        Map<String, Integer> sonuc = new LinkedHashMap<>();
        if (anaSteamKok == null) return sonuc;
        Path userdata = anaSteamKok.resolve("userdata");
        if (!Files.isDirectory(userdata)) return sonuc;

        try (Stream<Path> hesaplar = Files.list(userdata)) {
            for (Path hesap : (Iterable<Path>) hesaplar::iterator) {
                Path vdf = hesap.resolve("config").resolve("localconfig.vdf");
                if (!Files.isRegularFile(vdf)) continue;
                localConfigCozumle(vdf, sonuc);
            }
        } catch (IOException ignored) {
        }
        return sonuc;
    }

    private static void localConfigCozumle(Path vdf, Map<String, Integer> hedef) {
        List<String> satirlar;
        try {
            satirlar = Files.readAllLines(vdf, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            return;
        }
        boolean appsIcinde = false;
        int appsDerinlik = -1;
        int derinlik = 0;
        String sonAnahtar = "";
        String aktifAppId = null;
        int aktifAppDerinlik = -1;

        for (String hamSatir : satirlar) {
            String s = hamSatir.trim();
            if (s.isEmpty()) continue;
            if (s.equals("{")) {
                derinlik++;
                if (!appsIcinde && "apps".equalsIgnoreCase(sonAnahtar)) {
                    appsIcinde = true;
                    appsDerinlik = derinlik;
                } else if (appsIcinde && derinlik == appsDerinlik + 1 && tumuRakamMi(sonAnahtar)) {
                    aktifAppId = sonAnahtar;
                    aktifAppDerinlik = derinlik;
                    hedef.putIfAbsent(aktifAppId, 0);
                }
                continue;
            }
            if (s.equals("}")) {
                if (appsIcinde && derinlik == aktifAppDerinlik) {
                    aktifAppId = null;
                    aktifAppDerinlik = -1;
                } else if (appsIcinde && derinlik == appsDerinlik) {
                    appsIcinde = false;
                    appsDerinlik = -1;
                }
                derinlik = Math.max(0, derinlik - 1);
                continue;
            }
            Matcher m = ACF_ALAN.matcher(s);
            if (m.find()) {
                String k = m.group(1);
                String v = m.group(2);
                if (aktifAppId != null && derinlik == aktifAppDerinlik && "Playtime".equalsIgnoreCase(k)) {
                    try {
                        int dk = Integer.parseInt(v.trim());
                        hedef.merge(aktifAppId, Math.max(0, dk), Math::max);
                    } catch (NumberFormatException ignored) {
                    }
                }
                sonAnahtar = k;
            } else if (s.startsWith("\"") && s.endsWith("\"") && s.length() > 2) {
                sonAnahtar = s.substring(1, s.length() - 1);
            }
        }
    }

    /**
     * Steam appcache/appinfo.vdf ikili (binary VDF v28/v29) dosyasından oyun başlıklarını
     * ve türlerini ("Game" vs "Tool"/"DLC") birkaç milisaniyede çevrimdışı olarak okur.
     */
    private static Map<String, AppBilgi> steamAppInfoOku(Path vdfYolu, Set<String> arananIdler) {
        Map<String, AppBilgi> sonuc = new HashMap<>();
        if (!Files.isRegularFile(vdfYolu) || arananIdler.isEmpty()) return sonuc;

        Set<Integer> hedefSayilar = new HashSet<>();
        for (String s : arananIdler) {
            try {
                hedefSayilar.add(Integer.parseUnsignedInt(s));
            } catch (NumberFormatException ignored) {
            }
        }

        try {
            byte[] veri = Files.readAllBytes(vdfYolu);
            ByteBuffer buf = ByteBuffer.wrap(veri).order(ByteOrder.LITTLE_ENDIAN);
            if (buf.remaining() < 16) return sonuc;
            int magic = buf.getInt();
            int surum = magic & 0xFF;
            if ((magic & 0xFFFFFF00) != 0x07564400 || (surum != 0x27 && surum != 0x28 && surum != 0x29)) {
                return sonuc;
            }
            buf.getInt(); // universe

            String[] tablo = null;
            if (surum >= 0x29) {
                long tabloOfset = buf.getLong();
                if (tabloOfset > 0 && tabloOfset < veri.length - 4) {
                    tablo = stringTablosuOku(veri, (int) tabloOfset);
                }
            }

            while (buf.remaining() >= 8) {
                int appId = buf.getInt();
                if (appId == 0) break;
                int boyut = buf.getInt();
                if (boyut <= 60 || boyut > buf.remaining()) break;
                int kayitSonu = buf.position() + boyut;

                if (hedefSayilar.contains(appId)) {
                    buf.position(buf.position() + 60); // 60 bayt kayıt başlığını atla
                    AppBilgi bilgi = new AppBilgi();
                    ikiliAgacOku(buf, kayitSonu, tablo, "", bilgi, 0);
                    if (bilgi.ad != null && !bilgi.ad.isBlank()) {
                        sonuc.put(Integer.toUnsignedString(appId), bilgi);
                    }
                }
                buf.position(kayitSonu);
            }
        } catch (Exception ignored) {
        }
        return sonuc;
    }

    private static String[] stringTablosuOku(byte[] veri, int ofset) {
        ByteBuffer b = ByteBuffer.wrap(veri, ofset, veri.length - ofset).order(ByteOrder.LITTLE_ENDIAN);
        int adet = b.getInt();
        if (adet < 0 || adet > 500_000) return null;
        String[] tablo = new String[adet];
        int pos = ofset + 4;
        for (int i = 0; i < adet && pos < veri.length; i++) {
            int bas = pos;
            while (pos < veri.length && veri[pos] != 0) pos++;
            tablo[i] = new String(veri, bas, pos - bas, StandardCharsets.UTF_8);
            pos++;
        }
        return tablo;
    }

    private static void ikiliAgacOku(ByteBuffer buf, int sinir, String[] tablo,
                                     String ustYol, AppBilgi cikti, int derinlik) {
        if (derinlik > 8) return;
        while (buf.position() < sinir) {
            byte tip = buf.get();
            if (tip == 0x08 || tip == 0x0B) return; // harita sonu
            String anahtar;
            if (tablo != null) {
                if (buf.position() + 4 > sinir) return;
                int idx = buf.getInt();
                anahtar = (idx >= 0 && idx < tablo.length && tablo[idx] != null) ? tablo[idx] : "";
            } else {
                anahtar = cStringOku(buf, sinir);
            }
            String yol = ustYol.isEmpty() ? anahtar.toLowerCase(Locale.ENGLISH)
                    : ustYol + "." + anahtar.toLowerCase(Locale.ENGLISH);

            switch (tip) {
                case 0x00: // alt nesne
                    ikiliAgacOku(buf, sinir, tablo, yol, cikti, derinlik + 1);
                    break;
                case 0x01: // UTF-8 string
                    String deger = cStringOku(buf, sinir);
                    if (yol.endsWith("common.name") && cikti.ad == null) cikti.ad = deger;
                    else if (yol.endsWith("common.type") && cikti.tip == null) cikti.tip = deger;
                    break;
                case 0x02: // int32
                case 0x03: // float32
                case 0x04: // ptr
                case 0x06: // color
                    if (buf.position() + 4 > sinir) return;
                    buf.position(buf.position() + 4);
                    break;
                case 0x05: // widestring
                    cWideStringAtla(buf, sinir);
                    break;
                case 0x07: // uint64
                case 0x0A: // int64
                    if (buf.position() + 8 > sinir) return;
                    buf.position(buf.position() + 8);
                    break;
                default:
                    return;
            }
        }
    }

    private static String cStringOku(ByteBuffer buf, int sinir) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(32);
        while (buf.position() < sinir) {
            byte b = buf.get();
            if (b == 0) break;
            bos.write(b);
        }
        return bos.toString(StandardCharsets.UTF_8);
    }

    private static void cWideStringAtla(ByteBuffer buf, int sinir) {
        while (buf.position() + 1 < sinir) {
            if (buf.getShort() == 0) break;
        }
    }

    private static final class AppBilgi {
        String ad;
        String tip;

        boolean oyunMu() {
            return ad != null && !ad.isBlank() && tip != null && tip.equalsIgnoreCase("game");
        }
    }

    public static Path steamYerelKapakBul(Path anaSteamKok, Path kutuphaneKok, String appId) {
        List<Path> cacheKokleri = new ArrayList<>();
        if (anaSteamKok != null) cacheKokleri.add(anaSteamKok.resolve("appcache").resolve("librarycache"));
        if (kutuphaneKok != null) cacheKokleri.add(kutuphaneKok.resolve("appcache").resolve("librarycache"));

        for (Path cache : cacheKokleri) {
            if (!Files.isDirectory(cache)) continue;
            Path altKlasor = cache.resolve(appId);
            if (Files.isDirectory(altKlasor)) {
                Path p1 = dosyaAra(altKlasor, "library_600x900.jpg", "library_capsule.jpg", "header.jpg");
                if (p1 != null) return p1;
            }
            for (String sonek : new String[]{"_library_600x900.jpg", "_header.jpg", "_icon.jpg"}) {
                Path aday = cache.resolve(appId + sonek);
                if (Files.isRegularFile(aday)) return aday;
            }
        }
        return null;
    }

    private static Path dosyaAra(Path klasor, String... oncelikliAdlar) {
        for (String ad : oncelikliAdlar) {
            Path dogrudan = klasor.resolve(ad);
            if (Files.isRegularFile(dogrudan)) return dogrudan;
        }
        for (String ad : oncelikliAdlar) {
            try (Stream<Path> s = Files.walk(klasor, 3)) {
                for (Path p : (Iterable<Path>) s::iterator) {
                    if (Files.isRegularFile(p) && p.getFileName().toString().equalsIgnoreCase(ad)) {
                        return p;
                    }
                }
            } catch (IOException ignored) {
            }
        }
        return null;
    }

    // ======================== EPIC GAMES TAM KÜTÜPHANE TARAYICI ========================

    public static List<Oyun> epicTara() {
        Map<String, Oyun> bulunanlar = new LinkedHashMap<>();
        String progData = System.getenv("ProgramData");
        String kokStr = (progData == null ? "C:\\ProgramData" : progData) + "\\Epic\\EpicGamesLauncher\\Data";

        // 1) Önce diskte kurulu olan Epic oyunlarını (.exe yoluyla) oku
        Path manifestKlasor = guvenliYol(kokStr + "\\Manifests");
        if (manifestKlasor != null && Files.isDirectory(manifestKlasor)) {
            try (Stream<Path> s = Files.list(manifestKlasor)) {
                for (Path item : (Iterable<Path>) s::iterator) {
                    if (!item.getFileName().toString().toLowerCase(Locale.ENGLISH).endsWith(".item")) continue;
                    Oyun o = epicKuruluManifestOku(item);
                    if (o != null) bulunanlar.put(anahtar(o.getAd()), o);
                }
            } catch (IOException ignored) {
            }
        }

        // 2) Epic Games Katalog önbelleğinden (v1 catcache.bin) hesaptaki TÜM oyunları ve kapak adreslerini oku
        Path catCache = guvenliYol(kokStr + "\\Catalog\\catcache.bin");
        if (catCache != null && Files.isRegularFile(catCache)) {
            epicKatalogOku(catCache, bulunanlar);
        }

        // 3) Yeni Epic Games Launcher v2 (com.epicgames.eglv2) kütüphane, oynama süresi ve kapak önbelleğini oku
        epicV2KutuphaneOku(bulunanlar);

        return new ArrayList<>(bulunanlar.values());
    }

    private static synchronized void epicV2KutuphaneOku(Map<String, Oyun> hedef) {
        String localAppData = System.getenv("LOCALAPPDATA");
        if (localAppData == null || localAppData.isBlank()) {
            localAppData = System.getProperty("user.home") + "\\AppData\\Local";
        }
        Path eglV2Kok = guvenliYol(localAppData + "\\com.epicgames.eglv2");
        if (eglV2Kok == null || !Files.isDirectory(eglV2Kok)) return;

        Path hesaplarKok = eglV2Kok.resolve("cache").resolve("prod").resolve("account");
        if (!Files.isDirectory(hesaplarKok)) return;
        Path gorselKok = eglV2Kok.resolve("images");

        try (Stream<Path> hesaplar = Files.list(hesaplarKok)) {
            for (Path hesap : (Iterable<Path>) hesaplar::iterator) {
                if (!Files.isDirectory(hesap)) continue;

                // Önce oynama sürelerini (saniye -> dakika) oku
                Map<String, Integer> surelerDk = new HashMap<>();
                Path playtimeDosya = hesap.resolve("playtime-cache.json");
                if (Files.isRegularFile(playtimeDosya)) {
                    try {
                        JsonObject ptKok = JsonParser.parseString(
                                Files.readString(playtimeDosya, StandardCharsets.UTF_8)).getAsJsonObject();
                        if (ptKok.has("items") && ptKok.get("items").isJsonArray()) {
                            for (JsonElement el : ptKok.getAsJsonArray("items")) {
                                if (!el.isJsonObject()) continue;
                                JsonObject o = el.getAsJsonObject();
                                String artId = jsonMetin(o, "artifactId");
                                if (!artId.isEmpty() && o.has("totalTime") && !o.get("totalTime").isJsonNull()) {
                                    int dk = (int) Math.round(o.get("totalTime").getAsLong() / 60.0);
                                    surelerDk.merge(artId, Math.max(0, dk), Math::max);
                                }
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }

                // Sonra library-cache.json dosyasındaki tüm sahip olunan oyunları oku
                Path libDosya = hesap.resolve("library-cache.json");
                if (!Files.isRegularFile(libDosya)) continue;
                try {
                    JsonObject libKok = JsonParser.parseString(
                            Files.readString(libDosya, StandardCharsets.UTF_8)).getAsJsonObject();
                    if (!libKok.has("items") || !libKok.get("items").isJsonArray()) continue;

                    for (JsonElement el : libKok.getAsJsonArray("items")) {
                        if (!el.isJsonObject()) continue;
                        JsonObject item = el.getAsJsonObject();
                        if (item.has("owned") && !item.get("owned").isJsonNull() && !item.get("owned").getAsBoolean()) {
                            continue;
                        }
                        String tip = jsonMetin(item, "recordType");
                        if (!tip.isEmpty() && !"APPLICATION".equalsIgnoreCase(tip)) {
                            continue;
                        }

                        String hamAd = jsonMetin(item, "title");
                        if (hamAd.isBlank() || epicTestVeyaAracMi(hamAd)) continue;
                        String temizAd = temizGorunenAd(hamAd);
                        String adKey = anahtar(temizAd);
                        if (adKey.isEmpty()) continue;

                        String ns = "", itemId = "", appName = "";
                        if (item.has("appId") && item.get("appId").isJsonObject()) {
                            JsonObject appIdObj = item.getAsJsonObject("appId");
                            ns = jsonMetin(appIdObj, "namespaceId");
                            itemId = jsonMetin(appIdObj, "itemId");
                            appName = jsonMetin(appIdObj, "appName");
                        }

                        String yerelKapak = null;
                        if (!itemId.isEmpty() && Files.isDirectory(gorselKok)) {
                            for (String uzanti : new String[]{".jpg", ".png", ".jpeg"}) {
                                Path aday = gorselKok.resolve(itemId + uzanti);
                                if (Files.isRegularFile(aday)) {
                                    yerelKapak = aday.toAbsolutePath().toString();
                                    break;
                                }
                            }
                        }

                        int dk = appName.isEmpty() ? 0 : surelerDk.getOrDefault(appName, 0);

                        Oyun mevcut = hedef.get(adKey);
                        if (mevcut != null) {
                            if ((mevcut.getKapakYolu() == null || mevcut.getKapakYolu().isBlank()) && yerelKapak != null) {
                                mevcut.setKapakYolu(yerelKapak);
                            }
                            if (mevcut.getToplamSureDk() <= 0 && dk > 0) {
                                mevcut.setToplamSureDk(dk);
                            }
                            continue;
                        }

                        String baslatUri = (!ns.isEmpty() && !itemId.isEmpty() && !appName.isEmpty())
                                ? "com.epicgames.launcher://apps/" + ns + "%3A" + itemId + "%3A" + appName + "?action=launch&silent=true"
                                : "com.epicgames.launcher://";

                        Oyun yeniOyun = new EpicOyunu(temizAd, baslatUri, null);
                        if (yerelKapak != null) {
                            yeniOyun.setKapakYolu(yerelKapak);
                        }
                        if (dk > 0) {
                            yeniOyun.setToplamSureDk(dk);
                        }
                        hedef.put(adKey, yeniOyun);
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (IOException ignored) {
        }
    }

    private static Oyun epicKuruluManifestOku(Path itemDosyasi) {
        try {
            String ham = Files.readString(itemDosyasi, StandardCharsets.UTF_8);
            JsonObject kok = JsonParser.parseString(ham).getAsJsonObject();
            if (kok.has("bIsIncompleteInstall") && kok.get("bIsIncompleteInstall").getAsBoolean()) {
                return null;
            }
            String ad = jsonMetin(kok, "DisplayName");
            String kurulum = jsonMetin(kok, "InstallLocation");
            String exeGoreli = jsonMetin(kok, "LaunchExecutable");
            String appName = jsonMetin(kok, "AppName");
            String mainApp = jsonMetin(kok, "MainGameAppName");

            if (ad.isBlank() || kurulum.isBlank() || exeGoreli.isBlank()) return null;
            if (!mainApp.isBlank() && !mainApp.equalsIgnoreCase(appName)) return null;

            Path kurulumYolu = guvenliYol(kurulum);
            if (kurulumYolu == null || !Files.isDirectory(kurulumYolu)) return null;

            Path tamExe = kurulumYolu.resolve(exeGoreli).normalize();
            if (!Files.isRegularFile(tamExe)) {
                Path yedekExe = enUygunExeBul(kurulumYolu, ad);
                if (yedekExe == null) return null;
                tamExe = yedekExe;
            }
            return new EpicOyunu(temizGorunenAd(ad), tamExe.toAbsolutePath().toString(), null);
        } catch (Exception ex) {
            return null;
        }
    }

    private static synchronized void epicKatalogOku(Path catCache, Map<String, Oyun> hedef) {
        try {
            String b64 = Files.readString(catCache, StandardCharsets.US_ASCII).trim();
            byte[] cozulmus = Base64.getMimeDecoder().decode(b64);
            String json = new String(cozulmus, StandardCharsets.UTF_8);
            JsonArray dizi = JsonParser.parseString(json).getAsJsonArray();

            for (JsonElement el : dizi) {
                if (!el.isJsonObject()) continue;
                JsonObject item = el.getAsJsonObject();
                if (!epicGercekOyunMu(item)) continue;

                String hamAd = jsonMetin(item, "title");
                if (hamAd.isBlank() || epicTestVeyaAracMi(hamAd)) continue;
                String temizAd = temizGorunenAd(hamAd);
                String adKey = anahtar(temizAd);
                if (adKey.isEmpty()) continue;

                // Kapak görsel URL'sini (öncelikle dikey 2:3 DieselGameBoxTall) kaydet
                String kapakUrl = epicKapakSec(item);
                if (kapakUrl != null) {
                    EPIC_KAPAK_URL.put(adKey, kapakUrl);
                }

                if (hedef.containsKey(adKey)) continue;

                String ns = jsonMetin(item, "namespace");
                String itemId = jsonMetin(item, "id");
                String appId = epicReleaseAppId(item);
                String baslatUri = (!ns.isEmpty() && !itemId.isEmpty() && !appId.isEmpty())
                        ? "com.epicgames.launcher://apps/" + ns + "%3A" + itemId + "%3A" + appId + "?action=launch&silent=true"
                        : "com.epicgames.launcher://";

                hedef.put(adKey, new EpicOyunu(temizAd, baslatUri, null));
            }
        } catch (Exception ignored) {
        }
    }

    private static boolean epicGercekOyunMu(JsonObject item) {
        // DLC / eklentilerde mainGameItem.id dolu gelir
        if (item.has("mainGameItem") && item.get("mainGameItem").isJsonObject()) {
            JsonObject main = item.getAsJsonObject("mainGameItem");
            if (!jsonMetin(main, "id").isEmpty()) return false;
        }
        if (!item.has("categories") || !item.get("categories").isJsonArray()) return false;
        boolean games = false, apps = false;
        for (JsonElement c : item.getAsJsonArray("categories")) {
            if (!c.isJsonObject()) continue;
            String yol = jsonMetin(c.getAsJsonObject(), "path").toLowerCase(Locale.ENGLISH);
            if (yol.equals("games")) games = true;
            else if (yol.equals("applications")) apps = true;
            else if (yol.contains("dlc") || yol.contains("addons") || yol.contains("engines")
                    || yol.contains("plugins") || yol.contains("digitalextras")) {
                return false;
            }
        }
        return games && apps;
    }

    private static boolean epicTestVeyaAracMi(String ad) {
        String k = ad.toLowerCase(Locale.ENGLISH);
        return k.contains("audience") || k.startsWith("twinmotion") || k.contains("devtest")
                || k.contains("staging") || k.contains("dedicated server") || k.contains("mod kit")
                || k.contains("editor");
    }

    private static String epicKapakSec(JsonObject item) {
        if (!item.has("keyImages") || !item.get("keyImages").isJsonArray()) return null;
        String tall = null, box = null, diger = null;
        for (JsonElement el : item.getAsJsonArray("keyImages")) {
            if (!el.isJsonObject()) continue;
            JsonObject ki = el.getAsJsonObject();
            String tip = jsonMetin(ki, "type");
            String url = jsonMetin(ki, "url");
            if (url.isEmpty()) continue;
            if ("DieselGameBoxTall".equalsIgnoreCase(tip) || "OfferImageTall".equalsIgnoreCase(tip)) {
                tall = url;
            } else if ("DieselGameBox".equalsIgnoreCase(tip) || "OfferImageWide".equalsIgnoreCase(tip)) {
                box = url;
            } else if (diger == null && !"DieselGameBoxLogo".equalsIgnoreCase(tip)) {
                diger = url;
            }
        }
        return tall != null ? tall : (box != null ? box : diger);
    }

    private static String epicReleaseAppId(JsonObject item) {
        if (!item.has("releaseInfo") || !item.get("releaseInfo").isJsonArray()) return "";
        JsonArray arr = item.getAsJsonArray("releaseInfo");
        if (arr.isEmpty() || !arr.get(0).isJsonObject()) return "";
        return jsonMetin(arr.get(0).getAsJsonObject(), "appId");
    }

    // ======================== ORTAK YARDIMCILAR ========================

    private static Path enUygunExeBul(Path oyunKlasoru, String oyunAdi) {
        List<Path> adaylar = new ArrayList<>();
        try (Stream<Path> akis = Files.walk(oyunKlasoru, 4)) {
            akis.filter(Files::isRegularFile).forEach(p -> {
                String fn = p.getFileName().toString().toLowerCase(Locale.ENGLISH);
                if (fn.endsWith(".exe") && !yardimciExeMi(fn)) {
                    adaylar.add(p);
                }
            });
        } catch (IOException ignored) {
        }
        if (adaylar.isEmpty()) return null;

        String aranan = anahtar(oyunAdi);
        return adaylar.stream().max(Comparator.comparingLong(p -> {
            String fn = anahtar(p.getFileName().toString().replace(".exe", ""));
            long puan = 0;
            if (!aranan.isEmpty() && (fn.contains(aranan) || aranan.contains(fn))) puan += 500_000_000L;
            if (fn.contains("shipping")) puan += 200_000_000L;
            int derinlik = oyunKlasoru.relativize(p).getNameCount();
            if (derinlik == 1) puan += 100_000_000L;
            try {
                puan += Math.min(90_000_000L, Files.size(p));
            } catch (IOException ignored) {
            }
            return puan;
        })).orElse(null);
    }

    private static boolean yardimciExeMi(String fn) {
        return fn.startsWith("unins") || fn.contains("crash") || fn.contains("prereq")
                || fn.contains("redist") || fn.contains("dxsetup") || fn.contains("vcredist")
                || fn.contains("easyanticheat") || fn.contains("battleye") || fn.equals("beservice.exe")
                || fn.contains("unitycrashhandler") || fn.contains("cefprocess")
                || fn.contains("benchmark") || fn.contains("updater") || fn.contains("cleanup");
    }

    private static boolean aracVeyaRedistMi(String appId, String ad) {
        if ("228980".equals(appId) || "250820".equals(appId)) return true;
        String k = ad.toLowerCase(Locale.ENGLISH);
        return k.contains("steamworks common redistributables")
                || k.startsWith("proton ")
                || k.startsWith("steam linux runtime")
                || k.contains("dedicated server")
                || k.contains("wallpaper engine")
                || k.contains("soundtrack");
    }

    private static Path steamKokBul() {
        try {
            Process p = new ProcessBuilder("reg", "query", "HKCU\\Software\\Valve\\Steam", "/v", "SteamPath")
                    .redirectErrorStream(true).start();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String satir;
                while ((satir = br.readLine()) != null) {
                    int idx = satir.indexOf("REG_SZ");
                    if (idx >= 0) {
                        String ham = satir.substring(idx + 6).trim().replace('/', '\\');
                        Path yol = guvenliYol(ham);
                        if (yol != null && Files.isDirectory(yol)) return yol;
                    }
                }
            }
        } catch (IOException ignored) {
        }
        for (String aday : new String[]{
                "C:\\Program Files (x86)\\Steam",
                "C:\\Program Files\\Steam",
                "D:\\Steam"}) {
            Path p = guvenliYol(aday);
            if (p != null && Files.isDirectory(p)) return p;
        }
        return null;
    }

    private static Set<Path> steamKutuphaneleri(Path anaSteamKok) {
        Set<Path> sonuc = new LinkedHashSet<>();
        if (anaSteamKok != null) {
            Path sa = anaSteamKok.resolve("steamapps");
            if (Files.isDirectory(sa)) {
                sonuc.add(sa);
                vdfOku(sa.resolve("libraryfolders.vdf"), sonuc);
            }
        }
        for (String s : new String[]{
                "C:\\Program Files (x86)\\Steam\\steamapps",
                "D:\\SteamLibrary\\steamapps",
                "E:\\SteamLibrary\\steamapps",
                "F:\\SteamLibrary\\steamapps"}) {
            Path p = guvenliYol(s);
            if (p != null && Files.isDirectory(p)) {
                sonuc.add(p);
                vdfOku(p.resolve("libraryfolders.vdf"), sonuc);
            }
        }
        return sonuc;
    }

    private static void vdfOku(Path vdf, Set<Path> hedef) {
        if (!Files.isRegularFile(vdf)) return;
        try {
            String icerik = Files.readString(vdf, StandardCharsets.UTF_8);
            Matcher m = VDF_PATH.matcher(icerik);
            while (m.find()) {
                Path kok = guvenliYol(m.group(1).replace("\\\\", "\\"));
                if (kok != null && Files.isDirectory(kok.resolve("steamapps"))) {
                    hedef.add(kok.resolve("steamapps"));
                }
            }
        } catch (IOException ignored) {
        }
    }

    // ======================== RIOT GAMES KÜTÜPHANE TARAYICI ========================

    public static List<Oyun> riotTara() {
        Map<String, Oyun> bulunanlar = new LinkedHashMap<>();
        Path riotData = Paths.get("C:\\ProgramData\\Riot Games");
        String rcExe = riotIstemciYoluBul(riotData);

        // 1) Metadata/*.product_settings.yaml dosyalarından kurulu ve kayıtlı Riot oyunlarını oku
        Path metaKok = riotData.resolve("Metadata");
        if (Files.isDirectory(metaKok)) {
            try (Stream<Path> klasorler = Files.list(metaKok)) {
                for (Path alt : (Iterable<Path>) klasorler::iterator) {
                    if (!Files.isDirectory(alt)) continue;
                    String klasorAdi = alt.getFileName().toString().toLowerCase(Locale.ENGLISH);
                    if (klasorAdi.contains("riot client") || klasorAdi.contains("riotgamesapi")
                            || klasorAdi.contains("game_patch") || klasorAdi.endsWith(".pbe")) {
                        continue;
                    }
                    Path ayarYaml = alt.resolve(alt.getFileName().toString() + ".product_settings.yaml");
                    if (!Files.isRegularFile(ayarYaml)) continue;

                    String[] parca = klasorAdi.split("\\.");
                    String urun = parca.length > 0 ? parca[0] : klasorAdi;
                    String hat = parca.length > 1 ? parca[1] : "live";

                    String gorunenAd = riotUrunAdi(urun);
                    if (gorunenAd == null) continue;

                    Path kurulumYolu = riotYamlKurulumYoluOku(ayarYaml);
                    boolean kuruluMu = (kurulumYolu != null && Files.isDirectory(kurulumYolu))
                            || Files.isRegularFile(alt.resolve(alt.getFileName().toString() + ".ok"));
                    if (!kuruluMu) continue;

                    String baslatma = "riot://launch/" + urun + "/" + hat + "|" + rcExe;
                    bulunanlar.putIfAbsent(anahtar(gorunenAd), new RiotOyunu(gorunenAd, baslatma, null));
                }
            } catch (IOException ignored) {
            }
        }

        // 2) RiotClientInstalls.json içindeki associated_client kurulumlarını da kontrol et
        Path installsJson = riotData.resolve("RiotClientInstalls.json");
        if (Files.isRegularFile(installsJson)) {
            try {
                JsonObject kok = JsonParser.parseString(Files.readString(installsJson, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                if (kok.has("associated_client") && kok.get("associated_client").isJsonObject()) {
                    JsonObject baglilar = kok.getAsJsonObject("associated_client");
                    for (String yolStr : baglilar.keySet()) {
                        Path kurulum = guvenliYol(yolStr.replace('/', '\\'));
                        if (kurulum == null || !Files.isDirectory(kurulum)) continue;
                        String kucuk = yolStr.toLowerCase(Locale.ENGLISH);
                        String urun = null;
                        if (kucuk.contains("league of legends")) urun = "league_of_legends";
                        else if (kucuk.contains("valorant")) urun = "valorant";
                        else if (kucuk.contains("lor") || kucuk.contains("runeterra")) urun = "bacon";
                        else if (kucuk.contains("2xko") || kucuk.contains("lion")) urun = "lion";
                        if (urun == null) continue;

                        String ad = riotUrunAdi(urun);
                        String istemci = baglilar.get(yolStr).getAsString().replace('/', '\\');
                        String baslatma = "riot://launch/" + urun + "/live|" + istemci;
                        bulunanlar.putIfAbsent(anahtar(ad), new RiotOyunu(ad, baslatma, null));
                    }
                }
            } catch (Exception ignored) {
            }
        }

        return new ArrayList<>(bulunanlar.values());
    }

    private static String riotIstemciYoluBul(Path riotData) {
        Path installsJson = riotData.resolve("RiotClientInstalls.json");
        if (Files.isRegularFile(installsJson)) {
            try {
                JsonObject kok = JsonParser.parseString(Files.readString(installsJson, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                String rc = jsonMetin(kok, "rc_live");
                if (rc.isEmpty()) rc = jsonMetin(kok, "rc_default");
                if (!rc.isEmpty()) return rc.replace('/', '\\');
            } catch (Exception ignored) {
            }
        }
        return "C:\\Riot Games\\Riot Client\\RiotClientServices.exe";
    }

    private static Path riotYamlKurulumYoluOku(Path yaml) {
        try {
            for (String satir : Files.readAllLines(yaml, StandardCharsets.UTF_8)) {
                String t = satir.trim();
                if (t.startsWith("product_install_full_path:")) {
                    String val = t.substring("product_install_full_path:".length()).trim()
                            .replace("\"", "").replace('/', '\\');
                    return guvenliYol(val);
                }
            }
        } catch (IOException ignored) {
        }
        return null;
    }

    private static String riotUrunAdi(String urunKodu) {
        if (urunKodu == null) return null;
        switch (urunKodu.toLowerCase(Locale.ENGLISH)) {
            case "league_of_legends": return "League of Legends";
            case "valorant":          return "VALORANT";
            case "bacon":             return "Legends of Runeterra";
            case "lion":              return "2XKO";
            case "teamfighttactics":  return "Teamfight Tactics";
            default:                  return null;
        }
    }

    private static boolean tumuRakamMi(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) return false;
        }
        return true;
    }

    private static String temizGorunenAd(String ad) {
        return ad.replace("®", "").replace("™", "").replaceAll("\\s+", " ").trim();
    }

    public static String anahtar(String ad) {
        if (ad == null) return "";
        return ad.toLowerCase(Locale.ENGLISH)
                .replace("®", "")
                .replace("™", "")
                .replaceAll("[^a-z0-9çğıöşü]", "");
    }

    private static String jsonMetin(JsonObject o, String alan) {
        return (o.has(alan) && !o.get(alan).isJsonNull()) ? o.get(alan).getAsString().trim() : "";
    }

    private static Path guvenliYol(String s) {
        try {
            return Paths.get(s);
        } catch (InvalidPathException ex) {
            return null;
        }
    }
}
