package gui;

import java.awt.AWTException;
import java.awt.Image;
import java.awt.Menu;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import model.Oyun;
import servis.ArkaPlanSureIzleyici;
import servis.KlipKayitServisi;
import servis.OyunArama;

/**
 * Uygulama penceresi kapatıldığında Windows sağ alt sistem tepsisine küçülüp
 * arka planda otomatik süre sayımı ve save izlemesini kesintisiz sürdürür.
 */
public final class SistemTepsisiYoneticisi {
    private final JFrame pencere;
    private final OyunlarPaneli oyunlarPaneli;
    private TrayIcon tepsiIkonu;
    private boolean ilkBildirimGosterildi = false;

    public SistemTepsisiYoneticisi(JFrame pencere, OyunlarPaneli oyunlarPaneli) {
        this.pencere = pencere;
        this.oyunlarPaneli = oyunlarPaneli;
    }

    public boolean kur(Image ikonGorsel) {
        if (!SystemTray.isSupported() || ikonGorsel == null) return false;
        try {
            SystemTray tepsi = SystemTray.getSystemTray();
            PopupMenu menu = menuOlustur();
            tepsiIkonu = new TrayIcon(ikonGorsel, "Akıllı Oyun Merkezi", menu);
            tepsiIkonu.setImageAutoSize(true);
            tepsiIkonu.addActionListener(e -> SwingUtilities.invokeLater(this::pencereyiGoster));
            tepsiIkonu.addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    if (e.isPopupTrigger() || SwingUtilities.isRightMouseButton(e)) {
                        tepsiIkonu.setPopupMenu(menuOlustur());
                    }
                }
            });
            tepsi.add(tepsiIkonu);
            return true;
        } catch (AWTException | SecurityException ex) {
            tepsiIkonu = null;
            return false;
        }
    }

    public boolean isAktif() {
        return tepsiIkonu != null;
    }

    public void tepsiyeKucult() {
        pencere.setVisible(false);
        if (!ilkBildirimGosterildi && tepsiIkonu != null) {
            ilkBildirimGosterildi = true;
            tepsiIkonu.displayMessage(
                    "Akıllı Oyun Merkezi arka planda çalışıyor",
                    "Oyun sürelerin ve save yedeklerin otomatik takip ediliyor. Açmak için simgeye çift tıkla.",
                    TrayIcon.MessageType.INFO);
        }
    }

    public void pencereyiGoster() {
        pencere.setVisible(true);
        pencere.setExtendedState(JFrame.NORMAL);
        pencere.toFront();
        pencere.requestFocus();
    }

    public void tamamenCik() {
        if (tepsiIkonu != null && SystemTray.isSupported()) {
            SystemTray.getSystemTray().remove(tepsiIkonu);
            tepsiIkonu = null;
        }
        ArkaPlanSureIzleyici.getir().durdur();
        KlipKayitServisi.getir().dinleyiciyiDurdur();
        pencere.dispose();
        System.exit(0);
    }

    private PopupMenu menuOlustur() {
        PopupMenu menu = new PopupMenu();

        MenuItem miAc = new MenuItem("Akıllı Oyun Merkezi'ni Aç");
        miAc.addActionListener(e -> SwingUtilities.invokeLater(this::pencereyiGoster));
        menu.add(miAc);
        menu.addSeparator();

        // Hızlı Başlat: Favori ve en çok oynanan kurulu oyunlar (en fazla 6)
        Menu hizliMenu = new Menu("Hızlı Başlat");
        List<Oyun> adaylar = oyunlarPaneli.getTumOyunlar().stream()
                .filter(OyunArama::diskteYukluMu)
                .sorted(Comparator.comparing(Oyun::isFavori).reversed()
                        .thenComparingInt(Oyun::getToplamSureDk).reversed()
                        .thenComparing(o -> o.getAd().toLowerCase(Locale.ENGLISH)))
                .limit(6)
                .toList();

        if (adaylar.isEmpty()) {
            MenuItem bos = new MenuItem("(Kurulu oyun bulunamadı)");
            bos.setEnabled(false);
            hizliMenu.add(bos);
        } else {
            for (Oyun o : adaylar) {
                MenuItem mi = new MenuItem(o.getAd() + "  (" + o.getPlatform() + ")");
                mi.addActionListener(e -> SwingUtilities.invokeLater(() -> oyunlarPaneli.baslatOyunDisardan(o)));
                hizliMenu.add(mi);
            }
        }
        menu.add(hizliMenu);

        menu.addSeparator();
        MenuItem miCik = new MenuItem("Tamamen Çıkış Yap");
        miCik.addActionListener(e -> tamamenCik());
        menu.add(miCik);

        return menu;
    }
}
