package gui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.swing.BorderFactory;
import javax.swing.JToggleButton;
import javax.swing.SwingConstants;

public class MenuDugmesi extends JToggleButton {
    private final String ikonTuru;
    private boolean uzerinde;

    public MenuDugmesi(String metin) {
        this(metin, "");
    }

    public MenuDugmesi(String metin, String ikonTuru) {
        super(metin);
        this.ikonTuru = ikonTuru == null ? "" : ikonTuru;
        setFont(Tema.KALIN);
        setForeground(Tema.SOLUK);
        setHorizontalAlignment(SwingConstants.LEFT);
        setBorder(BorderFactory.createEmptyBorder(12, 46, 12, 16));
        setFocusPainted(false);
        setContentAreaFilled(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setMaximumSize(new Dimension(Integer.MAX_VALUE, 48));
        setAlignmentX(LEFT_ALIGNMENT);

        addItemListener(e -> setForeground(isSelected() ? Tema.YAZI : Tema.SOLUK));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) { uzerinde = true; repaint(); }

            @Override
            public void mouseExited(MouseEvent e) { uzerinde = false; repaint(); }
        });
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int w = getWidth();
        int h = getHeight();

        if (isSelected()) {
            g2.setPaint(new GradientPaint(0, 0, Tema.alfa(Tema.VURGU, 62),
                    w, 0, Tema.alfa(Tema.VURGU_IKINCIL, 20)));
            g2.fillRoundRect(0, 0, w, h, 14, 14);
            g2.setColor(Tema.alfa(Tema.VURGU, 92));
            g2.drawRoundRect(0, 0, w - 1, h - 1, 14, 14);
            g2.setPaint(new GradientPaint(0, 10, Tema.VURGU, 0, h - 10, Tema.VURGU_IKINCIL));
            g2.fillRoundRect(0, 10, 4, h - 20, 4, 4);
        } else if (uzerinde) {
            g2.setColor(Tema.alfa(Tema.VURGU, 22));
            g2.fillRoundRect(0, 0, w, h, 14, 14);
        }

        ikonCiz(g2, 18, h / 2, isSelected() ? Tema.VURGU : (uzerinde ? Tema.YAZI : Tema.SOLUK));
        g2.dispose();
        super.paintComponent(g);
    }

    private void ikonCiz(Graphics2D g2, int cx, int cy, Color renk) {
        g2.setColor(renk);
        g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (ikonTuru) {
            case "oyunlar":
                g2.drawRoundRect(cx - 7, cy - 7, 6, 6, 2, 2);
                g2.drawRoundRect(cx + 1, cy - 7, 6, 6, 2, 2);
                g2.drawRoundRect(cx - 7, cy + 1, 6, 6, 2, 2);
                g2.drawRoundRect(cx + 1, cy + 1, 6, 6, 2, 2);
                break;
            case "oynanacaklar":
                // Yer imi / Oynanacaklar ikonu
                int[] bx = {cx - 6, cx + 6, cx + 6, cx, cx - 6};
                int[] by = {cy - 8, cy - 8, cy + 8, cy + 3, cy + 8};
                g2.drawPolygon(bx, by, 5);
                break;
            case "yedekler":
                int[] sx = {cx, cx + 7, cx + 6, cx, cx - 6, cx - 7};
                int[] sy = {cy - 8, cy - 5, cy + 2, cy + 8, cy + 2, cy - 5};
                g2.drawPolygon(sx, sy, 6);
                g2.drawLine(cx - 2, cy, cx, cy + 2);
                g2.drawLine(cx, cy + 2, cx + 3, cy - 2);
                break;
            case "yamalar":
                g2.drawRoundRect(cx - 8, cy - 7, 16, 14, 5, 5);
                g2.drawLine(cx - 4, cy - 2, cx + 4, cy - 2);
                g2.drawLine(cx, cy - 2, cx, cy + 4);
                break;
            case "disk":
                // Veritabanı / Disk depolama silindiri ikonu
                g2.drawOval(cx - 7, cy - 8, 14, 5);
                g2.drawLine(cx - 7, cy - 5, cx - 7, cy + 5);
                g2.drawLine(cx + 7, cy - 5, cx + 7, cy + 5);
                g2.drawArc(cx - 7, cy - 2, 14, 5, 180, 180);
                g2.drawArc(cx - 7, cy + 3, 14, 5, 180, 180);
                break;
            case "oyunmodu":
                // Şimşek / RAM hızlandırma ikonu
                int[] lx = {cx + 1, cx - 6, cx, cx - 2, cx + 6, cx};
                int[] ly = {cy - 8, cy + 1, cy + 1, cy + 8, cy - 1, cy - 1};
                g2.drawPolygon(lx, ly, 6);
                break;
            case "klipler":
                // Video klip / kamera oynat ikonu
                g2.drawRoundRect(cx - 8, cy - 6, 16, 12, 4, 4);
                int[] vx = {cx - 2, cx - 2, cx + 4};
                int[] vy = {cy - 3, cy + 3, cy};
                g2.fillPolygon(vx, vy, 3);
                break;
            default:
                g2.fillOval(cx - 3, cy - 3, 6, 6);
                break;
        }
    }
}
