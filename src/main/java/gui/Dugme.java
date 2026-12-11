package gui;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.swing.JButton;

public final class Dugme {
    private enum Tur { BIRINCIL, IKINCIL, TEHLIKE }

    private Dugme() {}

    public static JButton birincil(String metin) {
        return new TemaDugmesi(metin, Tur.BIRINCIL);
    }

    public static JButton ikincil(String metin) {
        return new TemaDugmesi(metin, Tur.IKINCIL);
    }

    public static JButton tehlike(String metin) {
        return new TemaDugmesi(metin, Tur.TEHLIKE);
    }

    private static final class TemaDugmesi extends JButton {
        private final Tur tur;
        private boolean uzerinde = false;

        TemaDugmesi(String metin, Tur tur) {
            super(metin);
            this.tur = tur;
            setFont(Tema.KALIN);
            setForeground(tur == Tur.TEHLIKE ? Tema.TEHLIKE : (tur == Tur.BIRINCIL ? Color.WHITE : Tema.YAZI));
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setMargin(new Insets(9, 22, 9, 22));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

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
            boolean etkin = isEnabled();
            boolean basili = getModel().isArmed() && getModel().isPressed();

            switch (tur) {
                case BIRINCIL: {
                    Color sol = etkin ? Tema.VURGU : Tema.alfa(Tema.VURGU, 95);
                    Color sag = etkin ? Tema.VURGU_IKINCIL : Tema.alfa(Tema.VURGU_IKINCIL, 95);
                    if (etkin && basili) {
                        sol = Tema.aydinlat(sol, -16);
                        sag = Tema.aydinlat(sag, -16);
                    } else if (etkin && uzerinde) {
                        sol = Tema.aydinlat(sol, 16);
                        sag = Tema.aydinlat(sag, 16);
                    }
                    g2.setPaint(new GradientPaint(0, 0, sol, w, h, sag));
                    g2.fillRoundRect(0, 0, w, h, 14, 14);
                    g2.setColor(new Color(255, 255, 255, etkin ? 45 : 18));
                    g2.drawRoundRect(0, 0, w - 1, h - 1, 14, 14);
                    setForeground(etkin ? Color.WHITE : new Color(255, 255, 255, 145));
                    break;
                }
                case IKINCIL: {
                    Color taban = Tema.KART;
                    if (etkin && basili) taban = Tema.aydinlat(taban, -8);
                    else if (etkin && uzerinde) taban = Tema.aydinlat(taban, 14);
                    g2.setColor(etkin ? taban : Tema.alfa(taban, 120));
                    g2.fillRoundRect(0, 0, w, h, 14, 14);
                    g2.setColor(uzerinde && etkin ? Tema.alfa(Tema.VURGU, 95) : new Color(255, 255, 255, 24));
                    g2.drawRoundRect(0, 0, w - 1, h - 1, 14, 14);
                    setForeground(etkin ? Tema.YAZI : Tema.SOLUK);
                    break;
                }
                case TEHLIKE: {
                    Color taban = new Color(0x3A2027);
                    if (etkin && uzerinde) taban = new Color(0x4A2630);
                    g2.setColor(etkin ? taban : Tema.alfa(taban, 120));
                    g2.fillRoundRect(0, 0, w, h, 14, 14);
                    g2.setColor(Tema.alfa(Tema.TEHLIKE, uzerinde && etkin ? 140 : 65));
                    g2.drawRoundRect(0, 0, w - 1, h - 1, 14, 14);
                    setForeground(etkin ? Tema.TEHLIKE : Tema.alfa(Tema.TEHLIKE, 120));
                    break;
                }
            }

            g2.dispose();
            super.paintComponent(g);
        }
    }
}
