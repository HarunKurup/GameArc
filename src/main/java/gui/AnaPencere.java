package gui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Taskbar;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;

import model.Oyun;
import servis.ArkaPlanSureIzleyici;

public class AnaPencere extends JFrame {
    private final CardLayout kartlar = new CardLayout();
    private final JPanel icerik = new JPanel(kartlar);
    private final JLabel lblMarkaAlt = new JLabel("Kütüphane · Yama · Disk · RAM");
    private final JLabel lblTemaDurum = new JLabel("●  Dinamik Tema Aktif");
    private final JLabel lblTemaOyun = new JLabel("GameArc v2.5");
    private OyunlarPaneli oyunlarPaneli;
    private YamalarPaneli yamalarPaneli;
    private MenuDugmesi btnMenuYamalar;
    private SistemTepsisiYoneticisi sistemTepsisi;
    private BufferedImage uygulamaIkonu;

    public AnaPencere() {
        super("GameArc");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(1280, 790);
        setMinimumSize(new Dimension(1040, 660));
        setLocationRelativeTo(null);
        uygulamaSimgesiniAyarla();
        getContentPane().setBackground(Tema.ARKA);
        setLayout(new BorderLayout());

        oyunlarPaneli = new OyunlarPaneli(this);
        yamalarPaneli = new YamalarPaneli(this);
        icerik.setOpaque(false);
        icerik.add(oyunlarPaneli, "oyunlar");
        icerik.add(new OynanacaklarPaneli(this, oyunlarPaneli::baslatOyunDisardan), "oynanacaklar");
        icerik.add(new KliplerPaneli(this), "klipler");
        icerik.add(new YedeklerPaneli(this), "yedekler");
        icerik.add(yamalarPaneli, "yamalar");
        icerik.add(new DiskAnalizPaneli(this), "disk");
        icerik.add(new OyunModuPaneli(this), "oyunmodu");

        add(menu(), BorderLayout.WEST);
        add(icerik, BorderLayout.CENTER);
        ArkaPlanSureIzleyici.getir().baslat();

        sistemTepsisi = new SistemTepsisiYoneticisi(this, oyunlarPaneli);
        sistemTepsisi.kur(uygulamaIkonu);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (sistemTepsisi != null && sistemTepsisi.isAktif()) {
                    sistemTepsisi.tepsiyeKucult();
                } else {
                    ArkaPlanSureIzleyici.getir().durdur();
                    dispose();
                    System.exit(0);
                }
            }
        });

        Tema.dinleyiciEkle(() -> {
            getContentPane().setBackground(Tema.ARKA);
            lblMarkaAlt.setForeground(Tema.VURGU);
            lblTemaDurum.setForeground(Tema.VURGU);
            String aktifAd = Tema.getAktifOyunAdi();
            if (aktifAd != null && !aktifAd.isBlank()) {
                String kisa = aktifAd.length() > 24 ? aktifAd.substring(0, 23) + "…" : aktifAd;
                lblTemaOyun.setText("Tema: " + kisa);
            } else {
                lblTemaOyun.setText("GameArc v2.5");
            }
            repaint();
        });
    }

    private void uygulamaSimgesiniAyarla() {
        try (InputStream is = getClass().getResourceAsStream("/ikon/uygulama_ikonu.png")) {
            if (is == null) return;
            BufferedImage ana = ImageIO.read(is);
            if (ana == null) return;
            this.uygulamaIkonu = ana;

            int[] boyutlar = {16, 24, 32, 48, 64, 128, 256};
            List<Image> ikonlar = new ArrayList<>(boyutlar.length);
            for (int b : boyutlar) {
                BufferedImage kucuk = new BufferedImage(b, b, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g2 = kucuk.createGraphics();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                g2.drawImage(ana, 0, 0, b, b, null);
                g2.dispose();
                ikonlar.add(kucuk);
            }
            setIconImages(ikonlar);

            if (Taskbar.isTaskbarSupported()) {
                Taskbar tb = Taskbar.getTaskbar();
                if (tb.isSupported(Taskbar.Feature.ICON_IMAGE)) {
                    tb.setIconImage(ana);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private JPanel menu() {
        JPanel m = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth();
                int h = getHeight();

                g2.setColor(Tema.YUZEY);
                g2.fillRect(0, 0, w, h);

                // Yan menü üst ortam ışıltısı (seçilen oyunun baskın renginden beslenir)
                RadialGradientPaint ustIsilti = new RadialGradientPaint(
                        new Point2D.Float(w * 0.25f, 36f),
                        Math.max(220f, w * 1.15f),
                        new float[]{0.0f, 0.65f, 1.0f},
                        new Color[]{Tema.alfa(Tema.VURGU, 44), Tema.alfa(Tema.VURGU, 12), Tema.alfa(Tema.VURGU, 0)}
                );
                g2.setPaint(ustIsilti);
                g2.fillRect(0, 0, w, Math.min(h, 340));

                g2.setColor(Tema.alfa(Tema.karistir(Color.WHITE, Tema.VURGU, 0.5f), 28));
                g2.drawLine(w - 1, 0, w - 1, h);
                g2.dispose();
            }
        };
        m.setOpaque(false);
        m.setLayout(new BoxLayout(m, BoxLayout.Y_AXIS));
        m.setPreferredSize(new Dimension(258, 0));
        m.setBorder(BorderFactory.createEmptyBorder(26, 16, 20, 16));

        JPanel markaBlok = markaBasligi();
        markaBlok.setAlignmentX(LEFT_ALIGNMENT);
        m.add(markaBlok);
        m.add(Box.createVerticalStrut(28));

        JLabel menuEtiket = new JLabel("MENÜ");
        menuEtiket.setFont(Tema.KUCUK.deriveFont(java.awt.Font.BOLD, 11f));
        menuEtiket.setForeground(new Color(0x6C758C));
        menuEtiket.setAlignmentX(LEFT_ALIGNMENT);
        menuEtiket.setBorder(BorderFactory.createEmptyBorder(0, 10, 8, 0));
        m.add(menuEtiket);

        ButtonGroup grup = new ButtonGroup();
        m.add(sayfaDugmesi("Oyun Kütüphanesi", "oyunlar", grup, true));
        m.add(Box.createVerticalStrut(6));
        m.add(sayfaDugmesi("Oynanacaklar", "oynanacaklar", grup, false));
        m.add(Box.createVerticalStrut(6));
        m.add(sayfaDugmesi("Oyun Klipleri", "klipler", grup, false));
        m.add(Box.createVerticalStrut(6));
        m.add(sayfaDugmesi("Save Yedekleri", "yedekler", grup, false));
        m.add(Box.createVerticalStrut(6));
        btnMenuYamalar = sayfaDugmesi("Türkçe Yamalar", "yamalar", grup, false);
        m.add(btnMenuYamalar);
        m.add(Box.createVerticalStrut(6));
        m.add(sayfaDugmesi("Disk Analizörü", "disk", grup, false));
        m.add(Box.createVerticalStrut(6));
        m.add(sayfaDugmesi("Oyun Modu (RAM)", "oyunmodu", grup, false));
        m.add(Box.createVerticalGlue());

        YuvarlakPanel altRozet = new YuvarlakPanel(() -> Tema.KART, 16);
        altRozet.setLayout(new BoxLayout(altRozet, BoxLayout.Y_AXIS));
        altRozet.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        altRozet.setAlignmentX(LEFT_ALIGNMENT);
        altRozet.setMaximumSize(new Dimension(Integer.MAX_VALUE, 66));

        lblTemaDurum.setFont(Tema.KUCUK.deriveFont(java.awt.Font.BOLD));
        lblTemaDurum.setForeground(Tema.VURGU);
        lblTemaOyun.setFont(Tema.KUCUK.deriveFont(11f));
        lblTemaOyun.setForeground(Tema.SOLUK);
        altRozet.add(lblTemaDurum);
        altRozet.add(Box.createVerticalStrut(3));
        altRozet.add(lblTemaOyun);
        m.add(altRozet);
        return m;
    }

    private JPanel markaBasligi() {
        JPanel logo = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                int w = getWidth();
                int h = getHeight();
                if (uygulamaIkonu != null) {
                    g2.drawImage(uygulamaIkonu, 0, 0, w, h, null);
                    g2.setColor(new Color(255, 255, 255, 38));
                    g2.setStroke(new BasicStroke(1.1f));
                    g2.drawRoundRect(0, 0, w - 1, h - 1, 10, 10);
                } else {
                    g2.setPaint(new GradientPaint(0, 0, Tema.VURGU, w, h, Tema.VURGU_IKINCIL));
                    g2.fillRoundRect(0, 0, w, h, 12, 12);
                }
                g2.dispose();
            }
        };
        logo.setOpaque(false);
        logo.setPreferredSize(new Dimension(44, 44));

        JPanel yazilar = new JPanel();
        yazilar.setOpaque(false);
        yazilar.setLayout(new BoxLayout(yazilar, BoxLayout.Y_AXIS));
        JLabel marka = new JLabel("GAMEARC");
        marka.setFont(Tema.BASLIK.deriveFont(18f));
        marka.setForeground(Tema.YAZI);
        lblMarkaAlt.setFont(Tema.KUCUK.deriveFont(11.5f));
        lblMarkaAlt.setForeground(Tema.VURGU);
        yazilar.add(marka);
        yazilar.add(Box.createVerticalStrut(2));
        yazilar.add(lblMarkaAlt);

        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        p.setOpaque(false);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 50));
        p.add(logo);
        p.add(yazilar);
        return p;
    }

    public void turkceYamaSayfasiniAc(Oyun oyun) {
        if (btnMenuYamalar != null) {
            btnMenuYamalar.setSelected(true);
        }
        kartlar.show(icerik, "yamalar");
        if (yamalarPaneli != null && oyun != null) {
            yamalarPaneli.oyunuSec(oyun);
        }
    }

    private MenuDugmesi sayfaDugmesi(String metin, String kart, ButtonGroup grup, boolean secili) {
        MenuDugmesi d = new MenuDugmesi(metin, kart);
        d.addActionListener(e -> kartlar.show(icerik, kart));
        grup.add(d);
        d.setSelected(secili);
        return d;
    }
}
