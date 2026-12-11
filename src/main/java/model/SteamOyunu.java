package model;

public class SteamOyunu extends Oyun {
    public SteamOyunu(String ad, String exeYolu, String saveKlasoru) {
        super(ad, exeYolu, saveKlasoru);
    }

    @Override
    public String getPlatform() { return "STEAM"; }

    @Override
    public ProcessBuilder baslatici() {
        if (exeYolu.startsWith("steam://"))
            return new ProcessBuilder("cmd", "/c", "start", "", exeYolu);
        return new ProcessBuilder(exeYolu);
    }
}