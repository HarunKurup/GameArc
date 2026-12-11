package model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class TurkceYama {
    private int id;
    private final int oyunId;
    private final String yamaAdi;
    private final String paketYolu;
    private String yedekYolu;
    private String oyunKlasoru;
    private String kurulumTuru;
    private int dosyaSayisi;
    private long boyutBayt;
    private boolean aktif;
    private List<String> kurulanDosyalar;
    private final String aciklama;
    private final LocalDateTime tarih;

    public TurkceYama(int id, int oyunId, String yamaAdi, String paketYolu, String yedekYolu,
                      String oyunKlasoru, String kurulumTuru, int dosyaSayisi, long boyutBayt,
                      boolean aktif, List<String> kurulanDosyalar, String aciklama, LocalDateTime tarih) {
        this.id = id;
        this.oyunId = oyunId;
        this.yamaAdi = yamaAdi;
        this.paketYolu = paketYolu;
        this.yedekYolu = yedekYolu;
        this.oyunKlasoru = oyunKlasoru;
        this.kurulumTuru = kurulumTuru;
        this.dosyaSayisi = dosyaSayisi;
        this.boyutBayt = boyutBayt;
        this.aktif = aktif;
        this.kurulanDosyalar = kurulanDosyalar == null ? new ArrayList<>() : new ArrayList<>(kurulanDosyalar);
        this.aciklama = aciklama;
        this.tarih = tarih == null ? LocalDateTime.now() : tarih;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public int getOyunId() { return oyunId; }
    public String getYamaAdi() { return yamaAdi; }
    public String getPaketYolu() { return paketYolu; }
    public String getYedekYolu() { return yedekYolu; }
    public void setYedekYolu(String yedekYolu) { this.yedekYolu = yedekYolu; }
    public String getOyunKlasoru() { return oyunKlasoru; }
    public void setOyunKlasoru(String oyunKlasoru) { this.oyunKlasoru = oyunKlasoru; }
    public String getKurulumTuru() { return kurulumTuru; }
    public void setKurulumTuru(String kurulumTuru) { this.kurulumTuru = kurulumTuru; }
    public int getDosyaSayisi() { return dosyaSayisi; }
    public void setDosyaSayisi(int dosyaSayisi) { this.dosyaSayisi = dosyaSayisi; }
    public long getBoyutBayt() { return boyutBayt; }
    public void setBoyutBayt(long boyutBayt) { this.boyutBayt = boyutBayt; }
    public boolean isAktif() { return aktif; }
    public void setAktif(boolean aktif) { this.aktif = aktif; }
    public List<String> getKurulanDosyalar() { return Collections.unmodifiableList(kurulanDosyalar); }
    public void setKurulanDosyalar(List<String> kurulanDosyalar) {
        this.kurulanDosyalar = kurulanDosyalar == null ? new ArrayList<>() : new ArrayList<>(kurulanDosyalar);
    }
    public String getAciklama() { return aciklama; }
    public LocalDateTime getTarih() { return tarih; }
}
