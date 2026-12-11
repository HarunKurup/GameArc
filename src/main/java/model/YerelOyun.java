package model;

public class YerelOyun extends Oyun {
    public YerelOyun(String ad, String exeYolu, String saveKlasoru) {
        super(ad, exeYolu, saveKlasoru);
    }

    @Override
    public String getPlatform() { return "YEREL"; }

    @Override
    public ProcessBuilder baslatici() { return new ProcessBuilder(exeYolu); }
}