package servis;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * İndirilen Türkçe yama paketinin iç yapısını oyunun klasör yapısıyla karşılaştırır:
 * - Gereksiz sarmalayıcı (wrapper) üst klasörleri otomatik soyar,
 * - Tanıtım kısayollarını (.url) ve benioku.txt dosyalarını oyun klasörüne bulaştırmadan ayırır,
 * - Unreal Engine (.pak), Unity (_Data) veya alt klasör eşleşmelerini otomatik hizalar.
 */
public final class AkilliYamaHizalayici {

    public static final class Plan {
        /** Zip içindeki ham girdi adı -> Oyun klasörü altındaki hedef göreli yol (ileri eğik çizgili). */
        public final Map<String, String> dosyaEslesmeleri;
        public final String kurulumTuru;
        public final String yamaNotu;
        public final Charset zipKarakterSeti;

        Plan(Map<String, String> dosyaEslesmeleri, String kurulumTuru, String yamaNotu, Charset zipKarakterSeti) {
            this.dosyaEslesmeleri = dosyaEslesmeleri;
            this.kurulumTuru = kurulumTuru;
            this.yamaNotu = yamaNotu;
            this.zipKarakterSeti = zipKarakterSeti;
        }
    }

    private AkilliYamaHizalayici() {}

    public static ZipFile zipAc(Path zipYolu, Charset[] secilenOut) throws IOException {
        Charset[] adaylar = {
                StandardCharsets.UTF_8,
                Charset.forName("IBM857"),
                Charset.forName("windows-1254"),
                StandardCharsets.ISO_8859_1
        };
        IOException sonHata = null;
        for (Charset cs : adaylar) {
            ZipFile zf = null;
            try {
                zf = new ZipFile(zipYolu.toFile(), cs);
                Enumeration<? extends ZipEntry> en = zf.entries();
                while (en.hasMoreElements()) {
                    en.nextElement().getName();
                }
                if (secilenOut != null && secilenOut.length > 0) secilenOut[0] = cs;
                return zf;
            } catch (IllegalArgumentException | IOException ex) {
                if (zf != null) {
                    try { zf.close(); } catch (IOException ignored) {}
                }
                sonHata = ex instanceof IOException ? (IOException) ex : new IOException(ex.getMessage(), ex);
            }
        }
        throw sonHata != null ? sonHata : new IOException("Yama arşivi okunamadı.");
    }

    public static Plan hizala(Path paketZip, Path oyunKlasoru) throws IOException {
        if (!Files.isDirectory(oyunKlasoru)) {
            throw new IOException("Oyun klasörü bulunamadı:\n" + oyunKlasoru);
        }
        Charset[] csRef = new Charset[]{StandardCharsets.UTF_8};
        Map<String, String> temizGirdiler = new LinkedHashMap<>();
        StringBuilder notlar = new StringBuilder();

        try (ZipFile zf = zipAc(paketZip, csRef)) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry ze = en.nextElement();
                if (ze.isDirectory()) continue;
                String hamAd = ze.getName();
                String norm = normallestir(hamAd);
                if (norm.isEmpty() || gereksizSistemDosyasiMi(norm)) continue;
                if (tanitimVeyaBeniokuMu(norm)) {
                    if (norm.toLowerCase(Locale.ENGLISH).endsWith(".txt") && notlar.length() < 1600) {
                        try (InputStream is = zf.getInputStream(ze)) {
                            byte[] b = is.readNBytes(2048);
                            String metin = new String(b, StandardCharsets.UTF_8).trim();
                            if (!metin.isEmpty()) {
                                if (notlar.length() > 0) notlar.append("\n---\n");
                                notlar.append(metin);
                            }
                        } catch (IOException ignored) {
                        }
                    }
                    continue;
                }
                temizGirdiler.put(hamAd, norm);
            }
        }

        if (temizGirdiler.isEmpty()) {
            throw new IOException("Yama paketinin içinde kurulabilir oyun dosyası bulunamadı.\n"
                    + "(Arşiv yalnızca kurulum.exe veya metin dosyası içeriyor olabilir.)");
        }

        // Eğer yama sadece tek bir setup.exe kurulum sihirbazından ibaretse kullanıcıyı uyar
        if (temizGirdiler.size() == 1) {
            String tek = temizGirdiler.values().iterator().next().toLowerCase(Locale.ENGLISH);
            String dosyaAdi = sonParca(tek);
            if (dosyaAdi.endsWith(".exe") && (dosyaAdi.contains("setup") || dosyaAdi.contains("kur")
                    || dosyaAdi.contains("install") || dosyaAdi.contains("yama"))) {
                throw new IOException("Bu arşiv doğrudan kopyalanan bir yama değil, çalıştırılabilir bir kurulum "
                        + "sihirbazı (" + sonParca(temizGirdiler.values().iterator().next()) + ") içeriyor.");
            }
        }

        // 1) Oyun klasöründe karşılığı olmayan tekil sarmalayıcı üst klasörleri soy
        List<String> goreliYollar = new ArrayList<>(temizGirdiler.values());
        String oyunKlasorAdi = oyunKlasoru.getFileName() == null
                ? "" : oyunKlasoru.getFileName().toString().toLowerCase(Locale.ENGLISH);

        while (true) {
            String ortakUst = ortakUstKlasor(goreliYollar);
            if (ortakUst == null) break;
            boolean oyundaVar = altKlasorVarMi(oyunKlasoru, ortakUst) != null;
            boolean oyunAdiylaAyni = ortakUst.toLowerCase(Locale.ENGLISH).equals(oyunKlasorAdi);
            if (oyundaVar && !oyunAdiylaAyni) {
                break;
            }
            List<String> soyulmus = new ArrayList<>(goreliYollar.size());
            String onEk = ortakUst + "/";
            for (String y : goreliYollar) {
                soyulmus.add(y.substring(onEk.length()));
            }
            goreliYollar = soyulmus;
        }

        List<String> hamAnahtarlar = new ArrayList<>(temizGirdiler.keySet());

        // 2) Unreal Engine (.pak / .utoc / .ucas / .sig) otomatik yönlendirme
        if (tamamiUnrealPakMi(goreliYollar)) {
            Path paks = unrealPaksKlasoruBul(oyunKlasoru);
            if (paks != null) {
                Path mods = paks.resolve("~mods");
                Path hedefKlasor = Files.isDirectory(mods) ? mods : paks;
                String onEk = oyunKlasoru.relativize(hedefKlasor).toString().replace('\\', '/');
                Map<String, String> sonuc = new LinkedHashMap<>();
                for (int i = 0; i < hamAnahtarlar.size(); i++) {
                    String dosya = sonParca(goreliYollar.get(i));
                    sonuc.put(hamAnahtarlar.get(i), onEk.isEmpty() ? dosya : onEk + "/" + dosya);
                }
                return new Plan(sonuc, "Unreal Engine (.pak)", notlar.toString(), csRef[0]);
            }
        }

        // 3) Oyunun kök klasöründe doğrudan eşleşen klasör veya dosya kontrolü
        Set<String> ustParcalar = ustSeviyeAdlar(goreliYollar);
        if (dogrudanEslesiyorMu(oyunKlasoru, ustParcalar)) {
            Map<String, String> sonuc = gercekHarfBuyukluguneHizala(oyunKlasoru, hamAnahtarlar, goreliYollar, "");
            return new Plan(sonuc, "Klasör Eşleşmesi", notlar.toString(), csRef[0]);
        }

        // 4) Unity (<Oyun>_Data) otomatik yönlendirme
        Path unityData = unityDataKlasoruBul(oyunKlasoru);
        if (unityData != null && unityIcerigiMi(goreliYollar, ustParcalar)) {
            String onEk = oyunKlasoru.relativize(unityData).toString().replace('\\', '/');
            Map<String, String> sonuc = gercekHarfBuyukluguneHizala(oyunKlasoru, hamAnahtarlar, goreliYollar, onEk);
            return new Plan(sonuc, "Unity (_Data)", notlar.toString(), csRef[0]);
        }

        // 5) Derin alt klasör eşleşmesi (ör. <Oyun>\<AltProje>\Content\Localization)
        if (ustParcalar.size() == 1) {
            String tekUst = ustParcalar.iterator().next();
            boolean klasorMu = goreliYollar.get(0).contains("/");
            if (klasorMu) {
                Path bulunan = derinAltKlasorBul(oyunKlasoru, tekUst, 3);
                if (bulunan != null && bulunan.getParent() != null) {
                    String onEk = oyunKlasoru.relativize(bulunan.getParent()).toString().replace('\\', '/');
                    Map<String, String> sonuc = gercekHarfBuyukluguneHizala(oyunKlasoru, hamAnahtarlar, goreliYollar, onEk);
                    return new Plan(sonuc, "Alt Klasör Eşleşmesi", notlar.toString(), csRef[0]);
                }
            }
        }

        // 6) Varsayılan: oyun kök klasörü
        Map<String, String> sonuc = gercekHarfBuyukluguneHizala(oyunKlasoru, hamAnahtarlar, goreliYollar, "");
        return new Plan(sonuc, "Oyun Kök Klasörü", notlar.toString(), csRef[0]);
    }

    private static Map<String, String> gercekHarfBuyukluguneHizala(
            Path oyunKlasoru, List<String> hamAnahtarlar, List<String> goreliYollar, String onEk) {
        Map<String, String> sonuc = new LinkedHashMap<>();
        for (int i = 0; i < hamAnahtarlar.size(); i++) {
            String birlesik = (onEk == null || onEk.isEmpty())
                    ? goreliYollar.get(i)
                    : onEk + "/" + goreliYollar.get(i);
            sonuc.put(hamAnahtarlar.get(i), gercekYoluBul(oyunKlasoru, birlesik));
        }
        return sonuc;
    }

    /** Oyundaki mevcut klasör/dosya adlarıyla büyük-küçük harf uyumunu korur. */
    private static String gercekYoluBul(Path kok, String goreli) {
        String[] parcalar = goreli.split("/");
        Path suan = kok;
        StringBuilder sb = new StringBuilder();
        for (String parca : parcalar) {
            if (parca.isEmpty()) continue;
            String gercekAd = parca;
            if (suan != null && Files.isDirectory(suan)) {
                Path eslesen = altElemanBul(suan, parca);
                if (eslesen != null) {
                    gercekAd = eslesen.getFileName().toString();
                    suan = eslesen;
                } else {
                    suan = null;
                }
            }
            if (sb.length() > 0) sb.append('/');
            sb.append(gercekAd);
        }
        return sb.toString();
    }

    private static boolean tamamiUnrealPakMi(List<String> yollar) {
        boolean pakVar = false;
        for (String y : yollar) {
            String k = sonParca(y).toLowerCase(Locale.ENGLISH);
            if (k.endsWith(".pak")) {
                pakVar = true;
            } else if (!(k.endsWith(".utoc") || k.endsWith(".ucas") || k.endsWith(".sig"))) {
                return false;
            }
        }
        return pakVar;
    }

    private static Path unrealPaksKlasoruBul(Path oyunKlasoru) {
        Path dogrudan = altKlasorYoluBul(oyunKlasoru, "Content", "Paks");
        if (dogrudan != null) return dogrudan;
        try (Stream<Path> s = Files.list(oyunKlasoru)) {
            for (Path alt : (Iterable<Path>) s::iterator) {
                if (!Files.isDirectory(alt)) continue;
                Path p = altKlasorYoluBul(alt, "Content", "Paks");
                if (p != null) return p;
            }
        } catch (IOException ignored) {
        }
        return null;
    }

    private static Path unityDataKlasoruBul(Path oyunKlasoru) {
        try (Stream<Path> s = Files.list(oyunKlasoru)) {
            for (Path alt : (Iterable<Path>) s::iterator) {
                if (!Files.isDirectory(alt)) continue;
                String ad = alt.getFileName().toString();
                if (ad.toLowerCase(Locale.ENGLISH).endsWith("_data")) {
                    return alt;
                }
            }
        } catch (IOException ignored) {
        }
        return null;
    }

    private static boolean unityIcerigiMi(List<String> yollar, Set<String> ustParcalar) {
        for (String ust : ustParcalar) {
            String k = ust.toLowerCase(Locale.ENGLISH);
            if (k.equals("streamingassets") || k.equals("managed") || k.equals("resources")
                    || k.equals("resources.assets") || k.startsWith("sharedassets")
                    || k.startsWith("level0") || k.endsWith(".assets") || k.endsWith(".ress")) {
                return true;
            }
        }
        for (String y : yollar) {
            if (y.toLowerCase(Locale.ENGLISH).endsWith(".assets")) return true;
        }
        return false;
    }

    private static Path derinAltKlasorBul(Path kok, String arananAd, int maxDerinlik) {
        List<Path> bulunanlar = new ArrayList<>();
        try (Stream<Path> akis = Files.walk(kok, maxDerinlik)) {
            akis.filter(Files::isDirectory).forEach(p -> {
                if (!p.equals(kok) && p.getFileName() != null
                        && p.getFileName().toString().equalsIgnoreCase(arananAd)) {
                    bulunanlar.add(p);
                }
            });
        } catch (IOException ignored) {
        }
        return bulunanlar.size() == 1 ? bulunanlar.get(0) : null;
    }

    private static boolean dogrudanEslesiyorMu(Path kok, Set<String> ustParcalar) {
        for (String ad : ustParcalar) {
            if (altElemanBul(kok, ad) != null) return true;
        }
        return false;
    }

    private static Path altKlasorYoluBul(Path kok, String... parcalar) {
        Path suan = kok;
        for (String p : parcalar) {
            suan = altKlasorVarMi(suan, p);
            if (suan == null) return null;
        }
        return suan;
    }

    private static Path altKlasorVarMi(Path kok, String ad) {
        Path p = altElemanBul(kok, ad);
        return (p != null && Files.isDirectory(p)) ? p : null;
    }

    private static Path altElemanBul(Path kok, String ad) {
        try (Stream<Path> s = Files.list(kok)) {
            for (Path p : (Iterable<Path>) s::iterator) {
                if (p.getFileName() != null && p.getFileName().toString().equalsIgnoreCase(ad)) {
                    return p;
                }
            }
        } catch (IOException ignored) {
        }
        return null;
    }

    private static Set<String> ustSeviyeAdlar(List<String> yollar) {
        Set<String> kume = new LinkedHashSet<>();
        for (String y : yollar) {
            int idx = y.indexOf('/');
            kume.add(idx > 0 ? y.substring(0, idx) : y);
        }
        return kume;
    }

    private static String ortakUstKlasor(List<String> yollar) {
        String ortak = null;
        for (String y : yollar) {
            int idx = y.indexOf('/');
            if (idx <= 0) return null;
            String ust = y.substring(0, idx);
            if (ortak == null) ortak = ust;
            else if (!ortak.equalsIgnoreCase(ust)) return null;
        }
        return ortak;
    }

    private static String normallestir(String girdi) {
        String s = girdi.replace('\\', '/').trim();
        while (s.startsWith("/")) s = s.substring(1);
        if (s.contains("../") || s.startsWith("..")) return "";
        return s;
    }

    private static boolean gereksizSistemDosyasiMi(String yol) {
        String k = yol.toLowerCase(Locale.ENGLISH);
        String ad = sonParca(k);
        return k.startsWith("__macosx/") || ad.equals(".ds_store") || ad.equals("thumbs.db") || ad.equals("desktop.ini");
    }

    private static boolean tanitimVeyaBeniokuMu(String yol) {
        String k = yol.toLowerCase(Locale.ENGLISH);
        String ad = sonParca(k);
        if (ad.endsWith(".url") || ad.endsWith(".lnk")) return true;
        // Kök veya tek üst klasördeki benioku / kurulum notlarını oyun klasörüne kopyalama
        int derinlik = yol.length() - yol.replace("/", "").length();
        if (derinlik <= 1 && ad.endsWith(".txt")) {
            return ad.contains("benioku") || ad.contains("beni oku") || ad.contains("kurulum")
                    || ad.contains("readme") || ad.contains("oku") || ad.contains("bilgi") || ad.contains("not");
        }
        return false;
    }

    private static String sonParca(String yol) {
        int idx = yol.lastIndexOf('/');
        return idx >= 0 ? yol.substring(idx + 1) : yol;
    }
}
