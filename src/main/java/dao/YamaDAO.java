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
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import model.TurkceYama;

public class YamaDAO {
    private static final Path YEREL_DOSYA = Paths.get(
            System.getProperty("user.home"), "OyunMerkeziYamalari", "yerel_yamalar.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final class YerelKayit {
        int id;
        int oyunId;
        String yamaAdi;
        String paketYolu;
        String yedekYolu;
        String oyunKlasoru;
        String kurulumTuru;
        int dosyaSayisi;
        long boyutBayt;
        boolean aktif;
        List<String> kurulanDosyalar = new ArrayList<>();
        String aciklama;
        String tarihIso;
    }

    private static final class YerelDepo {
        int sonId = 1;
        List<YerelKayit> yamalar = new ArrayList<>();
        Map<Integer, String> ozelKlasorler = new HashMap<>();
    }

    public void ekle(TurkceYama y) throws SQLException {
        if (y.getOyunId() > 0) {
            String sql = "INSERT INTO TurkceYamalar (oyun_id, yama_adi, paket_yolu, yedek_yolu, "
                    + "oyun_klasoru, kurulum_turu, dosya_sayisi, boyut_bayt, aktif, kurulan_dosyalar, aciklama, tarih) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
            try (Connection c = Veritabani.baglan();
                 PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setInt(1, y.getOyunId());
                ps.setString(2, y.getYamaAdi());
                ps.setString(3, y.getPaketYolu());
                ps.setString(4, y.getYedekYolu());
                ps.setString(5, y.getOyunKlasoru());
                ps.setString(6, y.getKurulumTuru());
                ps.setInt(7, y.getDosyaSayisi());
                ps.setLong(8, y.getBoyutBayt());
                ps.setBoolean(9, y.isAktif());
                ps.setString(10, String.join("\n", y.getKurulanDosyalar()));
                ps.setString(11, y.getAciklama());
                ps.setTimestamp(12, Timestamp.valueOf(y.getTarih()));
                ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (rs.next()) y.setId(rs.getInt(1));
                }
                return;
            } catch (SQLException ignored) {
                // MySQL çevrimdışıysa yerel JSON kaydına düş
            }
        }

        YerelDepo depo = yerelOku();
        y.setId(depo.sonId++);
        depo.yamalar.add(kayitla(y));
        yerelYaz(depo);
    }

    public List<TurkceYama> listele(int oyunId) throws SQLException {
        if (oyunId > 0) {
            String sql = "SELECT * FROM TurkceYamalar WHERE oyun_id = ? ORDER BY aktif DESC, tarih DESC, id DESC";
            try (Connection c = Veritabani.baglan();
                 PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setInt(1, oyunId);
                List<TurkceYama> liste = new ArrayList<>();
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        liste.add(satirOku(rs));
                    }
                }
                return liste;
            } catch (SQLException ignored) {
            }
        }

        YerelDepo depo = yerelOku();
        List<TurkceYama> sonuc = new ArrayList<>();
        for (YerelKayit k : depo.yamalar) {
            if (k.oyunId == oyunId) {
                sonuc.add(modeleCevir(k));
            }
        }
        sonuc.sort((a, b) -> {
            if (a.isAktif() != b.isAktif()) return a.isAktif() ? -1 : 1;
            return b.getTarih().compareTo(a.getTarih());
        });
        return sonuc;
    }

    public List<TurkceYama> tumunuListele() throws SQLException {
        String sql = "SELECT * FROM TurkceYamalar ORDER BY oyun_id ASC, aktif DESC, tarih DESC, id DESC";
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<TurkceYama> liste = new ArrayList<>();
            while (rs.next()) {
                liste.add(satirOku(rs));
            }
            return liste;
        } catch (SQLException ignored) {
        }

        YerelDepo depo = yerelOku();
        List<TurkceYama> sonuc = new ArrayList<>();
        for (YerelKayit k : depo.yamalar) {
            sonuc.add(modeleCevir(k));
        }
        return sonuc;
    }

    public void durumGuncelle(TurkceYama y) throws SQLException {
        if (y.getOyunId() > 0) {
            String sql = "UPDATE TurkceYamalar SET aktif = ?, yedek_yolu = ?, oyun_klasoru = ?, "
                    + "kurulum_turu = ?, dosya_sayisi = ?, kurulan_dosyalar = ? WHERE id = ?";
            try (Connection c = Veritabani.baglan();
                 PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setBoolean(1, y.isAktif());
                ps.setString(2, y.getYedekYolu());
                ps.setString(3, y.getOyunKlasoru());
                ps.setString(4, y.getKurulumTuru());
                ps.setInt(5, y.getDosyaSayisi());
                ps.setString(6, String.join("\n", y.getKurulanDosyalar()));
                ps.setInt(7, y.getId());
                ps.executeUpdate();
                return;
            } catch (SQLException ignored) {
            }
        }

        YerelDepo depo = yerelOku();
        for (int i = 0; i < depo.yamalar.size(); i++) {
            if (depo.yamalar.get(i).id == y.getId()) {
                depo.yamalar.set(i, kayitla(y));
                break;
            }
        }
        yerelYaz(depo);
    }

    public void sil(int id) throws SQLException {
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement("DELETE FROM TurkceYamalar WHERE id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
            return;
        } catch (SQLException ignored) {
        }

        YerelDepo depo = yerelOku();
        depo.yamalar.removeIf(k -> k.id == id);
        yerelYaz(depo);
    }

    public String ozelOyunKlasoruGetir(int oyunId) throws SQLException {
        if (oyunId > 0) {
            String sql = "SELECT oyun_klasoru FROM OyunYamaKlasorleri WHERE oyun_id = ?";
            try (Connection c = Veritabani.baglan();
                 PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setInt(1, oyunId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getString("oyun_klasoru") : null;
                }
            } catch (SQLException ignored) {
            }
        }
        return yerelOku().ozelKlasorler.get(oyunId);
    }

    public void ozelOyunKlasoruKaydet(int oyunId, String klasor) throws SQLException {
        if (oyunId > 0) {
            String sql = "INSERT INTO OyunYamaKlasorleri (oyun_id, oyun_klasoru) VALUES (?, ?) "
                    + "ON DUPLICATE KEY UPDATE oyun_klasoru = VALUES(oyun_klasoru)";
            try (Connection c = Veritabani.baglan();
                 PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setInt(1, oyunId);
                ps.setString(2, klasor);
                ps.executeUpdate();
                return;
            } catch (SQLException ignored) {
            }
        }
        YerelDepo depo = yerelOku();
        depo.ozelKlasorler.put(oyunId, klasor);
        yerelYaz(depo);
    }

    private static synchronized YerelDepo yerelOku() {
        try {
            if (Files.isRegularFile(YEREL_DOSYA)) {
                String json = Files.readString(YEREL_DOSYA, StandardCharsets.UTF_8);
                YerelDepo d = GSON.fromJson(json, YerelDepo.class);
                if (d != null) {
                    if (d.yamalar == null) d.yamalar = new ArrayList<>();
                    if (d.ozelKlasorler == null) d.ozelKlasorler = new HashMap<>();
                    return d;
                }
            }
        } catch (Exception ignored) {
        }
        return new YerelDepo();
    }

    private static synchronized void yerelYaz(YerelDepo depo) {
        try {
            Files.createDirectories(YEREL_DOSYA.getParent());
            Files.writeString(YEREL_DOSYA, GSON.toJson(depo), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    private static YerelKayit kayitla(TurkceYama y) {
        YerelKayit k = new YerelKayit();
        k.id = y.getId();
        k.oyunId = y.getOyunId();
        k.yamaAdi = y.getYamaAdi();
        k.paketYolu = y.getPaketYolu();
        k.yedekYolu = y.getYedekYolu();
        k.oyunKlasoru = y.getOyunKlasoru();
        k.kurulumTuru = y.getKurulumTuru();
        k.dosyaSayisi = y.getDosyaSayisi();
        k.boyutBayt = y.getBoyutBayt();
        k.aktif = y.isAktif();
        k.kurulanDosyalar = new ArrayList<>(y.getKurulanDosyalar());
        k.aciklama = y.getAciklama();
        k.tarihIso = y.getTarih().toString();
        return k;
    }

    private static TurkceYama modeleCevir(YerelKayit k) {
        LocalDateTime tarih;
        try {
            tarih = k.tarihIso != null ? LocalDateTime.parse(k.tarihIso) : LocalDateTime.now();
        } catch (Exception ex) {
            tarih = LocalDateTime.now();
        }
        return new TurkceYama(
                k.id, k.oyunId, k.yamaAdi, k.paketYolu, k.yedekYolu,
                k.oyunKlasoru, k.kurulumTuru, k.dosyaSayisi, k.boyutBayt,
                k.aktif, k.kurulanDosyalar != null ? k.kurulanDosyalar : List.of(),
                k.aciklama, tarih
        );
    }

    private static TurkceYama satirOku(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("tarih");
        LocalDateTime tarih = ts == null ? LocalDateTime.now() : ts.toLocalDateTime();
        String hamDosyalar = rs.getString("kurulan_dosyalar");
        List<String> dosyalar = new ArrayList<>();
        if (hamDosyalar != null && !hamDosyalar.isBlank()) {
            for (String s : hamDosyalar.split("\\r?\\n")) {
                if (!s.isBlank()) dosyalar.add(s.trim());
            }
        }
        return new TurkceYama(
                rs.getInt("id"),
                rs.getInt("oyun_id"),
                rs.getString("yama_adi"),
                rs.getString("paket_yolu"),
                rs.getString("yedek_yolu"),
                rs.getString("oyun_klasoru"),
                rs.getString("kurulum_turu"),
                rs.getInt("dosya_sayisi"),
                rs.getLong("boyut_bayt"),
                rs.getBoolean("aktif"),
                dosyalar,
                rs.getString("aciklama"),
                tarih
        );
    }
}
