package model;

/**
 * Oyun Modu sırasında oyun açılmadan önce otomatik kapatılacak ve oyun kapandığında
 * tekrar başlatılacak arka plan uygulamasını temsil eder.
 */
public class OyunModuUygulamasi {
    private int id;
    private String ad;
    private String surecAdi;       // Örn: chrome.exe, Spotify.exe
    private String baslatmaKomutu; // Kapatılmadan önce yakalanan veya kullanıcının seçtiği tam .exe yolu
    private boolean secili;

    public OyunModuUygulamasi(int id, String ad, String surecAdi, String baslatmaKomutu, boolean secili) {
        this.id = id;
        this.ad = ad;
        this.surecAdi = surecAdi;
        this.baslatmaKomutu = baslatmaKomutu;
        this.secili = secili;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getAd() { return ad; }
    public void setAd(String ad) { this.ad = ad; }

    public String getSurecAdi() { return surecAdi; }
    public void setSurecAdi(String surecAdi) { this.surecAdi = surecAdi; }

    public String getBaslatmaKomutu() { return baslatmaKomutu; }
    public void setBaslatmaKomutu(String baslatmaKomutu) { this.baslatmaKomutu = baslatmaKomutu; }

    public boolean isSecili() { return secili; }
    public void setSecili(boolean secili) { this.secili = secili; }

    @Override
    public String toString() {
        return ad + " (" + surecAdi + ")";
    }
}
