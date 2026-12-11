package servis;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.concurrent.TimeUnit;

import static java.nio.file.StandardWatchEventKinds.*;

public class SaveIzleyici extends Thread {
    private static final long BEKLEME_MS = 4000;

    private final Path klasor;
    private final Runnable degisti;
    private volatile boolean calisiyor = true;
    private volatile long susturBitis;

    public SaveIzleyici(Path klasor, Runnable degisti) {
        super("save-izleyici-" + klasor.getFileName());
        this.klasor = klasor;
        this.degisti = degisti;
        setDaemon(true);
    }

    public void sustur(long ms) {
        susturBitis = Math.max(susturBitis, System.currentTimeMillis() + ms);
    }

    public void kapat() {
        calisiyor = false;
    }

    @Override
    public void run() {
        try (WatchService ws = FileSystems.getDefault().newWatchService()) {
            kaydet(klasor, ws);
            long sonOlay = 0;
            boolean bekliyor = false;
            while (calisiyor) {
                WatchKey anahtar = ws.poll(500, TimeUnit.MILLISECONDS);
                if (anahtar != null) {
                    Path dizin = (Path) anahtar.watchable();
                    for (WatchEvent<?> olay : anahtar.pollEvents()) {
                        if (olay.kind() != OVERFLOW) {
                            Path yol = dizin.resolve((Path) olay.context());
                            if (olay.kind() == ENTRY_CREATE && Files.isDirectory(yol)) kaydet(yol, ws);
                        }
                        if (System.currentTimeMillis() >= susturBitis) {
                            bekliyor = true;
                            sonOlay = System.currentTimeMillis();
                        }
                    }
                    anahtar.reset();
                }
                if (bekliyor && System.currentTimeMillis() - sonOlay >= BEKLEME_MS) {
                    bekliyor = false;
                    try {
                        degisti.run();
                    } catch (RuntimeException ex) {
                        continue;
                    }
                }
            }
        } catch (IOException | InterruptedException ex) {
            return;
        }
    }

    private void kaydet(Path kok, WatchService ws) throws IOException {
        Files.walkFileTree(kok, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes a) throws IOException {
                dir.register(ws, ENTRY_CREATE, ENTRY_MODIFY, ENTRY_DELETE);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}