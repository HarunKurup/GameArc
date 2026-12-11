package model;

public class EpicOyunu extends Oyun {
    public EpicOyunu(String ad, String exeYolu, String saveKlasoru) {
        super(ad, exeYolu, saveKlasoru);
    }

    @Override
    public String getPlatform() { return "EPIC"; }

    @Override
    public ProcessBuilder baslatici() {
        if (exeYolu.startsWith("com.epicgames.launcher://"))
            return new ProcessBuilder("cmd", "/c", "start", "", exeYolu);
        return new ProcessBuilder(exeYolu);
    }
}