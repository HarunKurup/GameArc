package servis;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import gui.Tema;
import model.Oyun;
import servis.DiskAnalizServisi.AnalizRaporu;
import servis.DiskAnalizServisi.DepolamaOgesi;
import servis.DiskAnalizServisi.Kategori;

/**
 * Oyun kütüphanesini, kişisel puan/durum/notları ve disk alanı analizini
 * tek tıkla şık HTML raporu (tarayıcıda açılabilir) veya Excel uyumlu UTF-8 BOM CSV
 * dosyası olarak dışa aktarır.
 */
public final class RaporDisaAktarici {
    private static final DateTimeFormatter TARIH = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private RaporDisaAktarici() {}

    public static Path htmlRaporOlustur(Path hedefDosya, List<Oyun> oyunlar, AnalizRaporu diskRaporu) throws IOException {
        int toplamDk = 0;
        int favoriSayisi = 0;
        int puanliSayisi = 0;
        int puanToplam = 0;
        int steam = 0, epic = 0, riot = 0, yerel = 0;

        for (Oyun o : oyunlar) {
            toplamDk += o.getToplamSureDk();
            if (o.isFavori()) favoriSayisi++;
            if (o.getPuan() > 0) {
                puanliSayisi++;
                puanToplam += o.getPuan();
            }
            switch (o.getPlatform()) {
                case "STEAM": steam++; break;
                case "EPIC":  epic++;  break;
                case "RIOT":  riot++;  break;
                default:      yerel++; break;
            }
        }
        String ortPuan = puanliSayisi > 0
                ? String.format(Locale.US, "%.1f / 10", puanToplam / (double) puanliSayisi)
                : "-";

        StringBuilder html = new StringBuilder(16_384);
        html.append("<!DOCTYPE html><html lang='tr'><head><meta charset='UTF-8'>")
            .append("<title>Akıllı Oyun Merkezi — Kütüphane ve Disk Raporu</title>")
            .append("<style>")
            .append("*{box-sizing:border-box;font-family:'Segoe UI',system-ui,sans-serif;}")
            .append("body{margin:0;padding:34px;background:#0e1016;color:#eff2f8;}")
            .append(".wrap{max-width:1180px;margin:0 auto;}")
            .append("h1{margin:0 0 6px;font-size:28px;} .sub{color:#8e96aa;margin:0 0 24px;font-size:14px;}")
            .append(".grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(210px,1fr));gap:14px;margin-bottom:24px;}")
            .append(".card{background:#181c27;border:1px solid rgba(255,255,255,.08);border-radius:16px;padding:16px 20px;}")
            .append(".card .k{font-size:11px;font-weight:700;color:#8e96aa;letter-spacing:.6px;}")
            .append(".card .v{font-size:24px;font-weight:700;margin-top:6px;color:#fff;}")
            .append(".pill{display:inline-block;padding:3px 10px;border-radius:999px;font-size:11px;font-weight:700;}")
            .append(".STEAM{background:rgba(56,189,248,.16);color:#38bdf8;}")
            .append(".EPIC{background:rgba(192,132,252,.16);color:#c084fc;}")
            .append(".RIOT{background:rgba(255,70,85,.16);color:#ff4655;}")
            .append(".YEREL{background:rgba(52,211,153,.16);color:#34d399;}")
            .append(".fav{color:#fbbf24;font-weight:700;} .sec{margin-top:26px;}")
            .append("h2{font-size:18px;margin:0 0 12px;color:#e2e8f0;}")
            .append("table{width:100%;border-collapse:collapse;background:#151922;border-radius:14px;overflow:hidden;}")
            .append("th,td{padding:11px 14px;text-align:left;border-bottom:1px solid rgba(255,255,255,.06);font-size:13.5px;}")
            .append("th{background:#1e2331;color:#94a3b8;font-size:12px;text-transform:uppercase;}")
            .append("tr:hover td{background:rgba(109,139,255,.07);}")
            .append(".muted{color:#8e96aa;} .right{text-align:right;font-weight:600;}")
            .append("</style></head><body><div class='wrap'>");

        html.append("<h1>Akıllı Oyun Merkezi — Kütüphane &amp; Disk Raporu</h1>")
            .append("<p class='sub'>Oluşturulma tarihi: ").append(LocalDateTime.now().format(TARIH))
            .append(" · Platformlar: ").append(steam).append(" Steam, ").append(epic).append(" Epic, ")
            .append(riot).append(" Riot, ").append(yerel).append(" Yerel</p>");

        html.append("<div class='grid'>");
        kartEkle(html, "TOPLAM OYUN", String.valueOf(oyunlar.size()));
        kartEkle(html, "TOPLAM OYNAMA SÜRESİ", Tema.sureYaz(toplamDk));
        kartEkle(html, "FAVORİ / ORT. PUAN", favoriSayisi + " favori · " + ortPuan);
        if (diskRaporu != null) {
            kartEkle(html, "YÜKLÜ OYUN DİSK ALANI", DiskAnalizServisi.boyutBicimle(diskRaporu.oyunToplamBayt));
            kartEkle(html, "YAMA &amp; SAVE YEDEKLERİ",
                    DiskAnalizServisi.boyutBicimle(diskRaporu.saveToplamBayt + diskRaporu.yamaToplamBayt));
        }
        html.append("</div>");

        if (diskRaporu != null && !diskRaporu.ogeler.isEmpty()) {
            html.append("<div class='sec'><h2>En Çok Disk Alanı Kullanan Yüklü Oyunlar</h2><table>")
                .append("<thead><tr><th>Oyun</th><th>Durum</th><th class='right'>Boyut</th></tr></thead><tbody>");
            int adet = 0;
            for (DepolamaOgesi d : diskRaporu.ogeler) {
                if (d.kategori != Kategori.YUKLU_OYUN) continue;
                html.append("<tr><td>").append(esc(d.baslik)).append("</td><td class='muted'>")
                    .append(esc(d.durumAciklama)).append("</td><td class='right'>")
                    .append(DiskAnalizServisi.boyutBicimle(d.boyutBayt)).append("</td></tr>");
                if (++adet >= 10) break;
            }
            html.append("</tbody></table></div>");
        }

        List<Oyun> sirali = oyunlar.stream()
                .sorted(Comparator.comparing(Oyun::isFavori).reversed()
                        .thenComparingInt(Oyun::getToplamSureDk).reversed()
                        .thenComparing(o -> o.getAd().toLowerCase(Locale.ENGLISH)))
                .toList();

        html.append("<div class='sec'><h2>Tüm Oyun Kütüphanesi (").append(sirali.size()).append(" Oyun)</h2><table>")
            .append("<thead><tr><th>Oyun</th><th>Platform</th><th>Durum</th><th>Puan</th>")
            .append("<th>Notlar</th><th class='right'>Oynama Süresi</th></tr></thead><tbody>");

        for (Oyun o : sirali) {
            String adHucre = (o.isFavori() ? "<span class='fav'>&#9733; </span>" : "") + esc(o.getAd());
            String puanMetin = o.getPuan() > 0 ? (o.getPuan() + " / 10") : "-";
            String durumMetin = o.getDurumEtiket().isEmpty() ? "-" : o.getDurumEtiket();
            String notMetin = (o.getNotlar() == null || o.getNotlar().isBlank()) ? "-" : esc(o.getNotlar());
            html.append("<tr>")
                .append("<td>").append(adHucre).append("</td>")
                .append("<td><span class='pill ").append(esc(o.getPlatform())).append("'>").append(esc(o.getPlatform())).append("</span></td>")
                .append("<td class='muted'>").append(esc(durumMetin)).append("</td>")
                .append("<td>").append(puanMetin).append("</td>")
                .append("<td class='muted'>").append(notMetin).append("</td>")
                .append("<td class='right'>").append(esc(Tema.sureYaz(o.getToplamSureDk()))).append("</td>")
                .append("</tr>");
        }
        html.append("</tbody></table></div></div></body></html>");

        if (hedefDosya.getParent() != null) Files.createDirectories(hedefDosya.getParent());
        Files.writeString(hedefDosya, html.toString(), StandardCharsets.UTF_8);
        return hedefDosya;
    }

    public static Path csvRaporOlustur(Path hedefDosya, List<Oyun> oyunlar) throws IOException {
        StringBuilder csv = new StringBuilder(8192);
        // UTF-8 BOM: Microsoft Excel'in Türkçe karakterleri (ğ, ş, ı, İ, ö, ü, ç) bozmadan açması için
        csv.append('\uFEFF');
        csv.append("Oyun Adı;Platform;Favori;Durum;Puan;Oynama Süresi (dk);Oynama Süresi;Kişisel Not;Başlatma Yolu\r\n");

        for (Oyun o : oyunlar) {
            csv.append(csvHucre(o.getAd())).append(';')
               .append(csvHucre(o.getPlatform())).append(';')
               .append(o.isFavori() ? "Evet" : "Hayır").append(';')
               .append(csvHucre(o.getDurumEtiket())).append(';')
               .append(o.getPuan() > 0 ? o.getPuan() : "").append(';')
               .append(o.getToplamSureDk()).append(';')
               .append(csvHucre(Tema.sureYaz(o.getToplamSureDk()))).append(';')
               .append(csvHucre(o.getNotlar())).append(';')
               .append(csvHucre(o.getExeYolu())).append("\r\n");
        }

        if (hedefDosya.getParent() != null) Files.createDirectories(hedefDosya.getParent());
        Files.writeString(hedefDosya, csv.toString(), StandardCharsets.UTF_8);
        return hedefDosya;
    }

    private static void kartEkle(StringBuilder sb, String baslik, String deger) {
        sb.append("<div class='card'><div class='k'>").append(baslik)
          .append("</div><div class='v'>").append(esc(deger)).append("</div></div>");
    }

    private static String csvHucre(String s) {
        if (s == null) return "";
        String temiz = s.replace("\r", " ").replace("\n", " ").replace("\"", "\"\"");
        return "\"" + temiz + "\"";
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
