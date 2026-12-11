package servis;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;

public class KlasorYedekleme implements YedeklemeStratejisi {

    @Override
    public String ad() { return "Klasör kopyası"; }

    @Override
    public Path yedekle(Path kaynak, Path hedefKlasor, String dosyaAdi) throws IOException {
        Path hedef = hedefKlasor.resolve(dosyaAdi);
        kopyala(kaynak, hedef);
        return hedef;
    }

    @Override
    public void geriYukle(Path yedek, Path hedef) throws IOException {
        kopyala(yedek, hedef);
    }

    private void kopyala(Path kaynak, Path hedef) throws IOException {
        Files.walkFileTree(kaynak, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes a) throws IOException {
                Files.createDirectories(hedef.resolve(kaynak.relativize(dir).toString()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path dosya, BasicFileAttributes a) {
                try {
                    Files.copy(dosya, hedef.resolve(kaynak.relativize(dosya).toString()),
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException ex) {
                    return FileVisitResult.CONTINUE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path dosya, IOException ex) {
                return FileVisitResult.CONTINUE;
            }
        });
    }
}