package model;

public abstract class Oyun {
    public static final String DURUM_YOK = "YOK";
    public static final String DURUM_OYNUYORUM = "OYNUYORUM";
    public static final String DURUM_BITIRDIM = "BITIRDIM";
    public static final String DURUM_OYNANACAK = "OYNANACAK";

    protected int id;
    protected String ad, exeYolu, saveKlasoru, kapakYolu;
    protected int toplamSureDk;
    protected boolean favori;
    protected String durum = DURUM_YOK;
    protected int puan;
    protected String notlar;

    public Oyun(String ad, String exeYolu, String saveKlasoru) {
        this.ad = ad;
        this.exeYolu = exeYolu;
        this.saveKlasoru = saveKlasoru;
    }

    public abstract String getPlatform();

    public abstract ProcessBuilder baslatici();

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getAd() { return ad; }
    public void setAd(String ad) { this.ad = ad; }
    public String getExeYolu() { return exeYolu; }
    public void setExeYolu(String exeYolu) { this.exeYolu = exeYolu; }
    public String getSaveKlasoru() { return saveKlasoru; }
    public void setSaveKlasoru(String saveKlasoru) { this.saveKlasoru = saveKlasoru; }
    public String getKapakYolu() { return kapakYolu; }
    public void setKapakYolu(String kapakYolu) { this.kapakYolu = kapakYolu; }
    public int getToplamSureDk() { return toplamSureDk; }
    public void setToplamSureDk(int dk) { this.toplamSureDk = dk; }

    public boolean isFavori() { return favori; }
    public void setFavori(boolean favori) { this.favori = favori; }

    public String getDurum() { return durum == null || durum.isBlank() ? DURUM_YOK : durum; }
    public void setDurum(String durum) {
        this.durum = (durum == null || durum.isBlank()) ? DURUM_YOK : durum.trim().toUpperCase();
    }

    public String getDurumEtiket() {
        switch (getDurum()) {
            case DURUM_OYNUYORUM: return "Oynuyorum";
            case DURUM_BITIRDIM:  return "Bitirdim";
            case DURUM_OYNANACAK: return "Oynanacak";
            default:              return "";
        }
    }

    public int getPuan() { return puan; }
    public void setPuan(int puan) { this.puan = Math.max(0, Math.min(10, puan)); }

    public String getNotlar() { return notlar; }
    public void setNotlar(String notlar) { this.notlar = notlar; }
}
