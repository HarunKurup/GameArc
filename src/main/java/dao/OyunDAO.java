package dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import model.EpicOyunu;
import model.Oyun;
import model.RiotOyunu;
import model.SteamOyunu;
import model.YerelOyun;

public class OyunDAO {

    public static Oyun olustur(String platform, String ad, String exe, String save) {
        switch (platform) {
            case "STEAM": return new SteamOyunu(ad, exe, save);
            case "EPIC":  return new EpicOyunu(ad, exe, save);
            case "RIOT":  return new RiotOyunu(ad, exe, save);
            default:      return new YerelOyun(ad, exe, save);
        }
    }

    public void ekle(Oyun o) throws SQLException {
        String sql = "INSERT INTO Oyunlar (ad, platform, exe_yolu, save_klasoru, kapak_yolu, toplam_sure_dk, favori, durum, puan, notlar) "
                + "VALUES (?,?,?,?,?,?,?,?,?,?)";
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, o.getAd());
            ps.setString(2, o.getPlatform());
            ps.setString(3, o.getExeYolu());
            ps.setString(4, o.getSaveKlasoru());
            ps.setString(5, o.getKapakYolu());
            ps.setInt(6, Math.max(0, o.getToplamSureDk()));
            ps.setBoolean(7, o.isFavori());
            ps.setString(8, o.getDurum());
            ps.setInt(9, o.getPuan());
            ps.setString(10, o.getNotlar());
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) o.setId(rs.getInt(1));
            }
        }
    }

    public List<Oyun> listele() throws SQLException {
        List<Oyun> liste = new ArrayList<>();
        try (Connection c = Veritabani.baglan();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM Oyunlar ORDER BY ad")) {
            while (rs.next()) {
                Oyun o = olustur(rs.getString("platform"), rs.getString("ad"),
                                 rs.getString("exe_yolu"), rs.getString("save_klasoru"));
                o.setId(rs.getInt("id"));
                o.setToplamSureDk(rs.getInt("toplam_sure_dk"));
                try { o.setKapakYolu(rs.getString("kapak_yolu")); } catch (SQLException ignored) {}
                try { o.setFavori(rs.getBoolean("favori")); } catch (SQLException ignored) {}
                try { o.setDurum(rs.getString("durum")); } catch (SQLException ignored) {}
                try { o.setPuan(rs.getInt("puan")); } catch (SQLException ignored) {}
                try { o.setNotlar(rs.getString("notlar")); } catch (SQLException ignored) {}
                liste.add(o);
            }
        }
        return liste;
    }

    public void guncelle(Oyun o) throws SQLException {
        String sql = "UPDATE Oyunlar SET ad=?, platform=?, exe_yolu=?, save_klasoru=?, kapak_yolu=?, "
                + "toplam_sure_dk=?, favori=?, durum=?, puan=?, notlar=? WHERE id=?";
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, o.getAd());
            ps.setString(2, o.getPlatform());
            ps.setString(3, o.getExeYolu());
            ps.setString(4, o.getSaveKlasoru());
            ps.setString(5, o.getKapakYolu());
            ps.setInt(6, Math.max(0, o.getToplamSureDk()));
            ps.setBoolean(7, o.isFavori());
            ps.setString(8, o.getDurum());
            ps.setInt(9, o.getPuan());
            ps.setString(10, o.getNotlar());
            ps.setInt(11, o.getId());
            ps.executeUpdate();
        }
    }

    public void favoriGuncelle(int id, boolean favori) throws SQLException {
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement("UPDATE Oyunlar SET favori=? WHERE id=?")) {
            ps.setBoolean(1, favori);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    public void durumGuncelle(int id, String durum) throws SQLException {
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement("UPDATE Oyunlar SET durum=? WHERE id=?")) {
            ps.setString(1, durum == null ? Oyun.DURUM_YOK : durum);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    public void kapakGuncelle(int id, String kapakYolu) throws SQLException {
        String sql = "UPDATE Oyunlar SET kapak_yolu=? WHERE id=?";
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, kapakYolu);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    public void sureGuncelle(int id, int yeniSureDk) throws SQLException {
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement("UPDATE Oyunlar SET toplam_sure_dk=? WHERE id=?")) {
            ps.setInt(1, Math.max(0, yeniSureDk));
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    public void sil(int id) throws SQLException {
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement("DELETE FROM Oyunlar WHERE id=?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    public void sureEkle(int id, int dakika) throws SQLException {
        String sql = "UPDATE Oyunlar SET toplam_sure_dk = toplam_sure_dk + ? WHERE id=?";
        try (Connection c = Veritabani.baglan();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, dakika);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }
}
