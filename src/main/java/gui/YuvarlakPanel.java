package gui;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.function.Supplier;

import javax.swing.JPanel;

public class YuvarlakPanel extends JPanel {
    private final Supplier<Color> renkSaglayici;
    private final int yaricap;
    private Color ozelKenarlikRengi = null;

    public YuvarlakPanel(Color renk, int yaricap) {
        this(dinamikSaglayiciSec(renk), yaricap);
    }

    public YuvarlakPanel(Supplier<Color> renkSaglayici, int yaricap) {
        this.renkSaglayici = renkSaglayici;
        this.yaricap = yaricap;
        setOpaque(false);
    }

    private static Supplier<Color> dinamikSaglayiciSec(Color c) {
        if (c == null) return () -> Tema.KART;
        // Tema sabitleriyle oluşturulan paneller dinamik tema geçişlerine otomatik uyum sağlar
        if (c.equals(Tema.KART)) return () -> Tema.KART;
        if (c.equals(Tema.YUZEY)) return () -> Tema.YUZEY;
        if (c.equals(Tema.ARKA)) return () -> Tema.ARKA;
        if (c.equals(Tema.SECIM)) return () -> Tema.SECIM;
        return () -> c;
    }

    public void setKenarlikRengi(Color kenarlikRengi) {
        this.ozelKenarlikRengi = kenarlikRengi;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int w = getWidth();
        int h = getHeight();

        Color taban = renkSaglayici.get();
        Color ust = Tema.aydinlat(taban, 9);
        g2.setPaint(new GradientPaint(0, 0, ust, 0, h, taban));
        g2.fillRoundRect(0, 0, w, h, yaricap, yaricap);

        Color kenar = ozelKenarlikRengi != null
                ? ozelKenarlikRengi
                : Tema.alfa(Tema.karistir(Color.WHITE, Tema.VURGU, 0.45f), 28);
        g2.setColor(kenar);
        g2.drawRoundRect(0, 0, w - 1, h - 1, yaricap, yaricap);

        g2.dispose();
        super.paintComponent(g);
    }
}
