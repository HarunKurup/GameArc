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

import model.OyunKlibi;

/**
 * Oyun kliplerinin başlık/favori bilgilerini MySQL OyunKlipleri tablosunda saklar;
 * klip alma tercihlerini (seçilen kayıt uygulaması, kısayol tuşu, süre, mod, ek klasör)
 * yerel yapılandırma dosyasında korur.
 */
public class KlipDAO {
    private static final Path AYAR_KLASORU = Paths.get(System.getProperty("user.home"), "OyunMerkeziAyarlari");
    private static final Path AYAR_DOSYASI = AYAR_KLASORU.resolve("klip_ayarlari.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static final class KlipAyarlari {
        public String saglayici = "NVIDIA";        // NVIDIA | XBOX_GAME_BAR | STEELSERIES | AMD_RELIVE
        public String kayitModu = "SON_AN";        // SON_AN | SURELI
        public int sureSaniye = 60;                // 15, 30, 60, 120, 180
        public String kisayol = "F9";              // F9 | F8 | F7 | ALT + C | ALT + V
        public String ekKlipKlasoru = "";
    }

    public Map<String, OyunKlibi> veritabanindakiKlipler() {
        Map<String, OyunKlibi> harita = new HashMap<>();
        String sql = "SELECT * FROM OyunKlipleri";
        try (Connection c = Veritabani.baglan();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                Timestamp ts = rs.getTimestamp("tarih");
                LocalDateTime tarih = ts != null ? ts.toLocalDateTime() : LocalDateTime.now();
                OyunKlibi k = new OyunKlibi(
                        rs.getInt("id"),
                        rs.getString("dosya_yolu"),
                        rs.getString("baslik"),
                        rs.getString("oyun_adi"),
                        rs.getString("kaynak_uygulama"),
                        rs.getLong("boyut_bayt"),
                        rs.getBoolean("favori"),
                        tarih
                );
                harita.put(normYol(k.getDosyaYolu()), k);
            }
        } catch (SQLException ignored) {
        }
        return harita;
    }

    public void kaydetVeyaGuncelle(OyunKlibi k) {
        if (k == null || k.getDosyaYolu() == null) return;
        String sql = "INSERT INTO OyunKlipleri (dosya_yolu, baslik, oyun_adi, kaynak_uygulama, boyut_bayt, favori, tarih) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?) "
                + "ON DUPLICATE KEY UPDATE baslik=VALUES(baslik), oyun_adi=VALUES(oyun_adi), "
                + "boyut_bayt=VALUES(boyut_bayt), favori=VALUES(favori)";
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, k.getDosyaYolu());
            ps.setString(2, k.getBaslik());
            ps.setString(3, k.getOyunAdi());
            ps.setString(4, k.getKaynakUygulama());
            ps.setLong(5, k.getBoyutBayt());
            ps.setBoolean(6, k.isFavori());
            ps.setTimestamp(7, Timestamp.valueOf(k.getTarih()));
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) k.setId(rs.getInt(1));
            }
        } catch (SQLException ignored) {
        }
    }

    public void sil(String dosyaYolu) {
        if (dosyaYolu == null) return;
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement("DELETE FROM OyunKlipleri WHERE dosya_yolu=?")) {
            ps.setString(1, dosyaYolu);
            ps.executeUpdate();
        } catch (SQLException ignored) {
        }
    }

    public synchronized KlipAyarlari ayarlariOku() {
        try {
            if (Files.isRegularFile(AYAR_DOSYASI)) {
                String json = Files.readString(AYAR_DOSYASI, StandardCharsets.UTF_8);
                KlipAyarlari a = GSON.fromJson(json, KlipAyarlari.class);
                if (a != null) return a;
            }
        } catch (Exception ignored) {
        }
        return new KlipAyarlari();
    }

    public synchronized void ayarlariKaydet(KlipAyarlari a) {
        if (a == null) return;
        try {
            Files.createDirectories(AYAR_KLASORU);
            Files.writeString(AYAR_DOSYASI, GSON.toJson(a), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    public static String normYol(String yol) {
        return yol == null ? "" : yol.trim().replace('/', '\\').toLowerCase();
    }
}
