package dao;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import model.OyunModuUygulamasi;

/**
 * Oyun Modu hedef uygulamalarını ve tercihlerini hem MySQL veritabanında
 * hem de çevrimdışı yedek olarak yerel JSON ayar dosyasında saklar.
 */
public class OyunModuDAO {
    private static final Path AYAR_KLASORU = Paths.get(System.getProperty("user.home"), "OyunMerkeziAyarlari");
    private static final Path AYAR_DOSYASI = AYAR_KLASORU.resolve("oyun_modu.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static final class YerelAyarlar {
        public boolean otomatikModAktif = true;
        public boolean sadeceAgirOyunlarda = false; // true ise >= 15 GB oyunlarda devreye girer
        public List<OyunModuUygulamasi> uygulamalar = new ArrayList<>();
    }

    public List<OyunModuUygulamasi> listele() {
        try {
            List<OyunModuUygulamasi> dbListe = veritabanindanListele();
            if (dbListe.isEmpty()) {
                List<OyunModuUygulamasi> baslangic = varsayilanListe();
                for (OyunModuUygulamasi u : baslangic) {
                    veritabaninaKaydet(u);
                }
                yerelYedekGuncelle(baslangic);
                return baslangic;
            }
            yerelYedekGuncelle(dbListe);
            return dbListe;
        } catch (SQLException ex) {
            YerelAyarlar yerel = yerelAyarOku();
            if (yerel.uygulamalar == null || yerel.uygulamalar.isEmpty()) {
                yerel.uygulamalar = varsayilanListe();
                yerelAyarYaz(yerel);
            }
            return new ArrayList<>(yerel.uygulamalar);
        }
    }

    public void kaydetVeyaGuncelle(OyunModuUygulamasi u) {
        if (u == null || u.getSurecAdi() == null) return;
        try {
            veritabaninaKaydet(u);
        } catch (SQLException ignored) {
        }
        YerelAyarlar yerel = yerelAyarOku();
        if (yerel.uygulamalar == null || yerel.uygulamalar.isEmpty()) {
            yerel.uygulamalar = varsayilanListe();
        }
        String aranan = norm(u.getSurecAdi());
        boolean bulundu = false;
        for (int i = 0; i < yerel.uygulamalar.size(); i++) {
            if (norm(yerel.uygulamalar.get(i).getSurecAdi()).equals(aranan)) {
                yerel.uygulamalar.set(i, u);
                bulundu = true;
                break;
            }
        }
        if (!bulundu) {
            yerel.uygulamalar.add(u);
        }
        yerelAyarYaz(yerel);
    }

    public void sil(String surecAdi) {
        if (surecAdi == null) return;
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement("DELETE FROM OyunModuUygulamalari WHERE LOWER(surec_adi)=?")) {
            ps.setString(1, norm(surecAdi));
            ps.executeUpdate();
        } catch (SQLException ignored) {
        }
        YerelAyarlar yerel = yerelAyarOku();
        if (yerel.uygulamalar != null) {
            yerel.uygulamalar.removeIf(x -> norm(x.getSurecAdi()).equals(norm(surecAdi)));
            yerelAyarYaz(yerel);
        }
    }

    public boolean isOtomatikModAktif() {
        return yerelAyarOku().otomatikModAktif;
    }

    public void setOtomatikModAktif(boolean aktif) {
        YerelAyarlar a = yerelAyarOku();
        a.otomatikModAktif = aktif;
        yerelAyarYaz(a);
    }

    public boolean isSadeceAgirOyunlarda() {
        return yerelAyarOku().sadeceAgirOyunlarda;
    }

    public void setSadeceAgirOyunlarda(boolean sadeceAgir) {
        YerelAyarlar a = yerelAyarOku();
        a.sadeceAgirOyunlarda = sadeceAgir;
        yerelAyarYaz(a);
    }

    private List<OyunModuUygulamasi> veritabanindanListele() throws SQLException {
        List<OyunModuUygulamasi> liste = new ArrayList<>();
        String sql = "SELECT * FROM OyunModuUygulamalari ORDER BY secili DESC, ad ASC";
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                liste.add(new OyunModuUygulamasi(
                        rs.getInt("id"),
                        rs.getString("ad"),
                        rs.getString("surec_adi"),
                        rs.getString("baslatma_komutu"),
                        rs.getBoolean("secili")
                ));
            }
        }
        return liste;
    }

    private void veritabaninaKaydet(OyunModuUygulamasi u) throws SQLException {
        String sql = "INSERT INTO OyunModuUygulamalari (ad, surec_adi, baslatma_komutu, secili) "
                + "VALUES (?, ?, ?, ?) "
                + "ON DUPLICATE KEY UPDATE ad=VALUES(ad), "
                + "baslatma_komutu=COALESCE(VALUES(baslatma_komutu), baslatma_komutu), "
                + "secili=VALUES(secili)";
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, u.getAd());
            ps.setString(2, u.getSurecAdi());
            ps.setString(3, u.getBaslatmaKomutu());
            ps.setBoolean(4, u.isSecili());
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) u.setId(rs.getInt(1));
            }
        }
    }

    private void yerelYedekGuncelle(List<OyunModuUygulamasi> guncelListe) {
        YerelAyarlar a = yerelAyarOku();
        a.uygulamalar = new ArrayList<>(guncelListe);
        yerelAyarYaz(a);
    }

    private synchronized YerelAyarlar yerelAyarOku() {
        try {
            if (Files.isRegularFile(AYAR_DOSYASI)) {
                String json = Files.readString(AYAR_DOSYASI, StandardCharsets.UTF_8);
                YerelAyarlar okunan = GSON.fromJson(json, YerelAyarlar.class);
                if (okunan != null) return okunan;
            }
        } catch (Exception ignored) {
        }
        YerelAyarlar yeni = new YerelAyarlar();
        yeni.uygulamalar = varsayilanListe();
        return yeni;
    }

    private synchronized void yerelAyarYaz(YerelAyarlar ayarlar) {
        try {
            Files.createDirectories(AYAR_KLASORU);
            Files.writeString(AYAR_DOSYASI, GSON.toJson(ayarlar), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    private static List<OyunModuUygulamasi> varsayilanListe() {
        List<OyunModuUygulamasi> v = new ArrayList<>();
        v.add(new OyunModuUygulamasi(1, "Google Chrome", "chrome.exe", null, true));
        v.add(new OyunModuUygulamasi(2, "Spotify", "Spotify.exe", null, true));
        v.add(new OyunModuUygulamasi(3, "Microsoft Edge", "msedge.exe", null, false));
        v.add(new OyunModuUygulamasi(4, "Discord", "Discord.exe", null, false));
        v.add(new OyunModuUygulamasi(5, "Opera / Opera GX", "opera.exe", null, false));
        v.add(new OyunModuUygulamasi(6, "Brave Tarayıcı", "brave.exe", null, false));
        v.add(new OyunModuUygulamasi(7, "Microsoft Teams", "ms-teams.exe", null, false));
        v.add(new OyunModuUygulamasi(8, "WhatsApp Masaüstü", "WhatsApp.exe", null, false));
        return v;
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ENGLISH);
    }
}
