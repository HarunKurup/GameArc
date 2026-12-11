package dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import model.SaveYedegi;

public class YedekDAO {

    public void ekle(SaveYedegi y) throws SQLException {
        String sql = "INSERT INTO SaveYedekleri (oyun_id, dosya_yolu, tarih, surum_notu) VALUES (?,?,?,?)";
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, y.getOyunId());
            ps.setString(2, y.getDosyaYolu());
            ps.setTimestamp(3, Timestamp.valueOf(y.getTarih()));
            ps.setString(4, y.getSurumNotu());
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) y.setId(rs.getInt(1));
            }
        }
    }

    public List<SaveYedegi> listele(int oyunId) throws SQLException {
        List<SaveYedegi> liste = new ArrayList<>();
        String sql = "SELECT * FROM SaveYedekleri WHERE oyun_id=? ORDER BY tarih DESC, id DESC";
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, oyunId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp t = rs.getTimestamp("tarih");
                    LocalDateTime tarih = t == null ? LocalDateTime.now() : t.toLocalDateTime();
                    liste.add(new SaveYedegi(rs.getInt("id"), rs.getInt("oyun_id"),
                            rs.getString("dosya_yolu"), tarih, rs.getString("surum_notu")));
                }
            }
        }
        return liste;
    }

    public List<SaveYedegi> tumunuListele() throws SQLException {
        List<SaveYedegi> liste = new ArrayList<>();
        String sql = "SELECT * FROM SaveYedekleri ORDER BY oyun_id ASC, tarih DESC, id DESC";
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Timestamp t = rs.getTimestamp("tarih");
                LocalDateTime tarih = t == null ? LocalDateTime.now() : t.toLocalDateTime();
                liste.add(new SaveYedegi(rs.getInt("id"), rs.getInt("oyun_id"),
                        rs.getString("dosya_yolu"), tarih, rs.getString("surum_notu")));
            }
        }
        return liste;
    }

    public void sil(int id) throws SQLException {
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement("DELETE FROM SaveYedekleri WHERE id=?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }
}