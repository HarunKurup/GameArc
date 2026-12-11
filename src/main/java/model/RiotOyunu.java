package model;

import java.io.File;

public class RiotOyunu extends Oyun {
    public RiotOyunu(String ad, String exeYolu, String saveKlasoru) {
        super(ad, exeYolu, saveKlasoru);
    }

    @Override
    public String getPlatform() {
        return "RIOT";
    }

    @Override
    public ProcessBuilder baslatici() {
        // Biçim: riot://launch/<urun>/<patchline>|<RiotClientServices.exe yolu>
        if (exeYolu != null && exeYolu.startsWith("riot://launch/")) {
            String govde = exeYolu.substring("riot://launch/".length());
            int ayirac = govde.indexOf('|');
            String urunKismi = ayirac >= 0 ? govde.substring(0, ayirac) : govde;
            String rcYol = ayirac >= 0 ? govde.substring(ayirac + 1).trim()
                    : "C:\\Riot Games\\Riot Client\\RiotClientServices.exe";
            String[] parcalar = urunKismi.split("/");
            String urun = parcalar.length > 0 ? parcalar[0] : "";
            String hat = parcalar.length > 1 ? parcalar[1] : "live";

            if (!urun.isEmpty() && new File(rcYol).isFile()) {
                return new ProcessBuilder(
                        rcYol,
                        "--launch-product=" + urun,
                        "--launch-patchline=" + hat
                );
            }
        }
        return new ProcessBuilder(exeYolu);
    }
}
