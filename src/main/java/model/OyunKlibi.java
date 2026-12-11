package model;

import java.time.LocalDateTime;

/**
 * NVIDIA ShadowPlay, Windows Xbox Game Bar, SteelSeries Moments veya AMD ReLive
 * aracılığıyla kaydedilen bir oyun video klibini temsil eder.
 */
public class OyunKlibi {
    private int id;
    private String dosyaYolu;
    private String baslik;
    private String oyunAdi;
    private Oyun eslesenOyun;
    private String kaynakUygulama;
    private long boyutBayt;
    private boolean favori;
    private LocalDateTime tarih;

    public OyunKlibi(int id, String dosyaYolu, String baslik, String oyunAdi,
                     String kaynakUygulama, long boyutBayt, boolean favori, LocalDateTime tarih) {
        this.id = id;
        this.dosyaYolu = dosyaYolu;
        this.baslik = baslik;
        this.oyunAdi = oyunAdi;
        this.kaynakUygulama = kaynakUygulama;
        this.boyutBayt = boyutBayt;
        this.favori = favori;
        this.tarih = tarih != null ? tarih : LocalDateTime.now();
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getDosyaYolu() { return dosyaYolu; }
    public void setDosyaYolu(String dosyaYolu) { this.dosyaYolu = dosyaYolu; }

    public String getBaslik() { return baslik; }
    public void setBaslik(String baslik) { this.baslik = baslik; }

    public String getOyunAdi() { return oyunAdi; }
    public void setOyunAdi(String oyunAdi) { this.oyunAdi = oyunAdi; }

    public Oyun getEslesenOyun() { return eslesenOyun; }
    public void setEslesenOyun(Oyun eslesenOyun) { this.eslesenOyun = eslesenOyun; }

    public String getKaynakUygulama() { return kaynakUygulama; }
    public void setKaynakUygulama(String kaynakUygulama) { this.kaynakUygulama = kaynakUygulama; }

    public long getBoyutBayt() { return boyutBayt; }
    public void setBoyutBayt(long boyutBayt) { this.boyutBayt = boyutBayt; }

    public boolean isFavori() { return favori; }
    public void setFavori(boolean favori) { this.favori = favori; }

    public LocalDateTime getTarih() { return tarih; }
    public void setTarih(LocalDateTime tarih) { this.tarih = tarih; }
}
