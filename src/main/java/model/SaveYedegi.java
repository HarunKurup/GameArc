package model;

import java.time.LocalDateTime;

public class SaveYedegi {
    private int id;
    private final int oyunId;
    private final String dosyaYolu;
    private final LocalDateTime tarih;
    private final String surumNotu;

    public SaveYedegi(int id, int oyunId, String dosyaYolu, LocalDateTime tarih, String surumNotu) {
        this.id = id;
        this.oyunId = oyunId;
        this.dosyaYolu = dosyaYolu;
        this.tarih = tarih;
        this.surumNotu = surumNotu;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public int getOyunId() { return oyunId; }
    public String getDosyaYolu() { return dosyaYolu; }
    public LocalDateTime getTarih() { return tarih; }
    public String getSurumNotu() { return surumNotu; }
}