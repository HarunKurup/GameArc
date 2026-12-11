package servis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class ZipYedekleme implements YedeklemeStratejisi {

    @Override
    public String ad() { return "Zip arşivi"; }

    @Override
    public Path yedekle(Path kaynak, Path hedefKlasor, String dosyaAdi) throws IOException {
        Files.createDirectories(hedefKlasor);
        Path zip = hedefKlasor.resolve(dosyaAdi + ".zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zip));
             Stream<Path> akis = Files.walk(kaynak)) {
            for (Path p : (Iterable<Path>) akis::iterator) {
                if (!Files.isRegularFile(p)) continue;
                byte[] veri;
                try {
                    veri = Files.readAllBytes(p);
                } catch (IOException ex) {
                    continue;
                }
                ZipEntry girdi = new ZipEntry(kaynak.relativize(p).toString().replace('\\', '/'));
                zos.putNextEntry(girdi);
                zos.write(veri);
                zos.closeEntry();
            }
        }
        return zip;
    }

    @Override
    public void geriYukle(Path yedek, Path hedef) throws IOException {
        Path temel = hedef.toAbsolutePath().normalize();
        Files.createDirectories(temel);
        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(yedek))) {
            ZipEntry girdi;
            while ((girdi = zis.getNextEntry()) != null) {
                Path cikis = temel.resolve(girdi.getName()).normalize();
                if (!cikis.startsWith(temel)) throw new IOException("Yedek dosyası geçersiz girdi içeriyor.");
                if (girdi.isDirectory()) {
                    Files.createDirectories(cikis);
                    continue;
                }
                Files.createDirectories(cikis.getParent());
                Files.copy(zis, cikis, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }
}