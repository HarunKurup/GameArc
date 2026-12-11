package servis;

import java.io.IOException;
import java.nio.file.Path;

public interface YedeklemeStratejisi {
    String ad();

    Path yedekle(Path kaynak, Path hedefKlasor, String dosyaAdi) throws IOException;

    void geriYukle(Path yedek, Path hedef) throws IOException;
}