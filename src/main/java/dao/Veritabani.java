package dao;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;

public class Veritabani {
    private static final String VARSAYILAN_URL =
        "jdbc:mysql://localhost:3306/oyun_hub?useUnicode=true&characterEncoding=UTF-8&serverTimezone=UTC";
    private static final String URL;
    private static final String KULLANICI;
    private static final String SIFRE;
    private static volatile boolean tablolarHazir = false;

    static {
        Properties p = new Properties();
        Path[] adaylar = {
            Paths.get("db.properties"),
            Paths.get(System.getProperty("user.home"), "OyunMerkeziAyarlari", "db.properties")
        };
        for (Path yol : adaylar) {
            if (Files.isRegularFile(yol)) {
                try (InputStream in = Files.newInputStream(yol)) {
                    p.load(in);
                    break;
                } catch (Exception ignored) {
                }
            }
        }
        URL = p.getProperty("db.url", System.getenv().getOrDefault("GAMEARC_DB_URL", VARSAYILAN_URL));
        KULLANICI = p.getProperty("db.user", System.getenv().getOrDefault("GAMEARC_DB_USER", "root"));
        SIFRE = p.getProperty("db.password", System.getenv().getOrDefault("GAMEARC_DB_PASSWORD", ""));
    }

    public static Connection baglan() throws SQLException {
        Connection c = DriverManager.getConnection(URL, KULLANICI, SIFRE);
        if (!tablolarHazir) {
            tablolariHazirla(c);
        }
        return c;
    }

    private static synchronized void tablolariHazirla(Connection c) throws SQLException {
        if (tablolarHazir) return;
        try (Statement st = c.createStatement()) {
            st.executeUpdate(
                "CREATE TABLE IF NOT EXISTS Oyunlar ("
                + "id INT AUTO_INCREMENT PRIMARY KEY,"
                + "ad VARCHAR(150) NOT NULL,"
                + "platform VARCHAR(20) NOT NULL DEFAULT 'YEREL',"
                + "exe_yolu VARCHAR(500) NOT NULL,"
                + "save_klasoru VARCHAR(500),"
                + "kapak_yolu VARCHAR(500),"
                + "toplam_sure_dk INT NOT NULL DEFAULT 0,"
                + "favori BOOLEAN NOT NULL DEFAULT FALSE,"
                + "durum VARCHAR(25) NOT NULL DEFAULT 'YOK',"
                + "puan INT NOT NULL DEFAULT 0,"
                + "notlar TEXT"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4"
            );
            // Eski veritabanlarında platform ENUM('STEAM','EPIC','YEREL') ise RIOT için VARCHAR(20)'ye genişlet
            try {
                st.executeUpdate("ALTER TABLE Oyunlar MODIFY COLUMN platform VARCHAR(20) NOT NULL DEFAULT 'YEREL'");
                st.executeUpdate("ALTER TABLE Oyunlar MODIFY COLUMN exe_yolu VARCHAR(500) NOT NULL");
            } catch (SQLException ignored) {
            }
            // Eski veritabanlarında yeni sütunlar yoksa verileri bozmadan ekle
            sutunYoksaEkle(c, st, "Oyunlar", "kapak_yolu", "VARCHAR(500)");
            sutunYoksaEkle(c, st, "Oyunlar", "favori", "BOOLEAN NOT NULL DEFAULT FALSE");
            sutunYoksaEkle(c, st, "Oyunlar", "durum", "VARCHAR(25) NOT NULL DEFAULT 'YOK'");
            sutunYoksaEkle(c, st, "Oyunlar", "puan", "INT NOT NULL DEFAULT 0");
            sutunYoksaEkle(c, st, "Oyunlar", "notlar", "TEXT");
            st.executeUpdate(
                "CREATE TABLE IF NOT EXISTS SaveYedekleri ("
                + "id INT AUTO_INCREMENT PRIMARY KEY,"
                + "oyun_id INT NOT NULL,"
                + "dosya_yolu VARCHAR(500) NOT NULL,"
                + "tarih DATETIME NOT NULL,"
                + "surum_notu VARCHAR(255),"
                + "FOREIGN KEY (oyun_id) REFERENCES Oyunlar(id) ON DELETE CASCADE"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4"
            );
            st.executeUpdate(
                "CREATE TABLE IF NOT EXISTS TurkceYamalar ("
                + "id INT AUTO_INCREMENT PRIMARY KEY,"
                + "oyun_id INT NOT NULL,"
                + "yama_adi VARCHAR(200) NOT NULL,"
                + "paket_yolu VARCHAR(500) NOT NULL,"
                + "yedek_yolu VARCHAR(500),"
                + "oyun_klasoru VARCHAR(500) NOT NULL,"
                + "kurulum_turu VARCHAR(100) NOT NULL,"
                + "dosya_sayisi INT NOT NULL DEFAULT 0,"
                + "boyut_bayt BIGINT NOT NULL DEFAULT 0,"
                + "aktif BOOLEAN NOT NULL DEFAULT TRUE,"
                + "kurulan_dosyalar MEDIUMTEXT,"
                + "aciklama TEXT,"
                + "tarih DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,"
                + "FOREIGN KEY (oyun_id) REFERENCES Oyunlar(id) ON DELETE CASCADE"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4"
            );
            st.executeUpdate(
                "CREATE TABLE IF NOT EXISTS OyunYamaKlasorleri ("
                + "oyun_id INT PRIMARY KEY,"
                + "oyun_klasoru VARCHAR(500) NOT NULL,"
                + "FOREIGN KEY (oyun_id) REFERENCES Oyunlar(id) ON DELETE CASCADE"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4"
            );
            st.executeUpdate(
                "CREATE TABLE IF NOT EXISTS OyunModuUygulamalari ("
                + "id INT AUTO_INCREMENT PRIMARY KEY,"
                + "ad VARCHAR(120) NOT NULL,"
                + "surec_adi VARCHAR(120) NOT NULL UNIQUE,"
                + "baslatma_komutu VARCHAR(500),"
                + "secili BOOLEAN NOT NULL DEFAULT TRUE"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4"
            );
            st.executeUpdate(
                "CREATE TABLE IF NOT EXISTS OyunKlipleri ("
                + "id INT AUTO_INCREMENT PRIMARY KEY,"
                + "dosya_yolu VARCHAR(500) NOT NULL UNIQUE,"
                + "baslik VARCHAR(200) NOT NULL,"
                + "oyun_adi VARCHAR(150),"
                + "kaynak_uygulama VARCHAR(50) NOT NULL DEFAULT 'NVIDIA',"
                + "boyut_bayt BIGINT NOT NULL DEFAULT 0,"
                + "favori BOOLEAN NOT NULL DEFAULT FALSE,"
                + "tarih DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4"
            );
        }
        tablolarHazir = true;
    }

    private static void sutunYoksaEkle(Connection c, Statement st, String tablo, String sutun, String tanim) {
        try (java.sql.ResultSet kolonlar = c.getMetaData().getColumns(null, null, tablo, sutun)) {
            if (!kolonlar.next()) {
                st.executeUpdate("ALTER TABLE " + tablo + " ADD COLUMN " + sutun + " " + tanim);
            }
        } catch (SQLException ignored) {
        }
    }
}
