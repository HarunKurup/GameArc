package gui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Frame;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;

import dao.KlipDAO.KlipAyarlari;
import model.OyunKlibi;
import servis.DiskAnalizServisi;
import servis.KapakServisi;
import servis.KlipKayitServisi;
import servis.KlipKayitServisi.KayitSaglayici;

public class KliplerPaneli extends JPanel {
    private static final DateTimeFormatter TARIH = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final int[] SURE_SECENEKLERI_SN = {15, 30, 60, 120, 180};
    private static final String[] SURE_ETIKETLERI = {"15 sn", "30 sn", "1 dk", "2 dk", "3 dk"};
    private static final String[] KISAYOL_SECENEKLERI = {"F8", "F9", "F7", "F6", "ALT + C", "ALT + V"};

    private final Frame sahip;
    private final KlipKayitServisi servis = KlipKayitServisi.getir();

    private final JLabel lblKlipSayisi = new JLabel("0");
    private final JLabel lblToplamBoyut = new JLabel("0 B");
    private final JLabel lblKopruDurum = new JLabel("Kapalı");
    private final JLabel lblAltDurum = new JLabel(" ");

    private final JButton btnKopru = Dugme.birincil("Kısayol Köprüsünü Başlat");
    private final JButton btnSimdiKlip = Dugme.ikincil("Şimdi Klip Al");
    private final JButton btnYenile = Dugme.ikincil("Yenile");

    private KayitSaglayici seciliSaglayici = KayitSaglayici.NVIDIA;
    private boolean sureliMod = false;
    private int seciliSureIndeks = 2; // 1 dk
    private String seciliKisayol = "F8";

    private JButton btnSaglayiciSecici;
    private JButton btnKisayolSecici;
    private JToggleButton btnModSonAn;
    private JToggleButton btnModSureli;
    private final List<JToggleButton> sureDugmeleri = new ArrayList<>();

    private final JTextField tfAra = new JTextField();

    private final DefaultTableModel tabloModel = new DefaultTableModel(
            new String[]{"", "Klip Başlığı", "Oyun", "Kayıt Uygulaması", "Tarih", "Boyut"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable tablo = new JTable(tabloModel);

    private List<OyunKlibi> tumKlipler = new ArrayList<>();
    private List<OyunKlibi> gosterilenler = new ArrayList<>();
    private String aktifFiltre = "TUMU";
    private long enBuyukKlipBayt = 1L;
    private boolean yukleniyor = false;
    private boolean taraniyor = false;

    public KliplerPaneli(Frame sahip) {
        this.sahip = sahip;
        setOpaque(false);
        setLayout(new BorderLayout(0, 14));
        setBorder(BorderFactory.createEmptyBorder(24, 30, 22, 30));

        add(ustAlan(), BorderLayout.NORTH);
        add(merkezAlan(), BorderLayout.CENTER);
        add(altAlan(), BorderLayout.SOUTH);

        ayarlariArayuzeYukle();

        servis.dinleyiciEkle(() -> {
            durumKartlariniGuncelle();
            if (!servis.isSureliKayitDevamEdiyor()) {
                klipleriYukle();
            }
        });

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                durumKartlariniGuncelle();
                klipleriYukle();
            }
        });

        klipleriYukle();
        durumKartlariniGuncelle();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Tema.ortamIsiltisiCiz(g2, getWidth(), getHeight());
        g2.dispose();
    }

    private JPanel ustAlan() {
        JPanel baslikBlok = new JPanel();
        baslikBlok.setOpaque(false);
        baslikBlok.setLayout(new BoxLayout(baslikBlok, BoxLayout.Y_AXIS));
        JLabel baslik = new JLabel("Oyun Klipleri Merkezi");
        baslik.setFont(Tema.BASLIK);
        baslik.setForeground(Tema.YAZI);
        JLabel alt = new JLabel("Seçtiğin kayıt uygulamasıyla (NVIDIA, Xbox Game Bar, SteelSeries, AMD) klip al, izle ve kötü klipleri temizle");
        alt.setFont(Tema.NORMAL);
        alt.setForeground(Tema.SOLUK);
        baslikBlok.add(baslik);
        baslikBlok.add(Box.createVerticalStrut(3));
        baslikBlok.add(alt);

        btnYenile.addActionListener(e -> klipleriYukle());
        btnSimdiKlip.addActionListener(e -> servis.klipTetikle());
        btnKopru.addActionListener(e -> kopruDegistir());

        JPanel sagAksiyon = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        sagAksiyon.setOpaque(false);
        sagAksiyon.add(btnYenile);
        sagAksiyon.add(btnSimdiKlip);
        sagAksiyon.add(btnKopru);

        JPanel ustSatir = new JPanel(new BorderLayout());
        ustSatir.setOpaque(false);
        ustSatir.add(baslikBlok, BorderLayout.WEST);
        ustSatir.add(sagAksiyon, BorderLayout.EAST);

        JPanel kartlar = new JPanel(new GridLayout(1, 3, 16, 0));
        kartlar.setOpaque(false);
        kartlar.add(istatistikKarti("KAYITLI KLİP SAYISI", lblKlipSayisi, () -> Tema.VURGU));
        kartlar.add(istatistikKarti("TOPLAM KLİP BOYUTU", lblToplamBoyut, () -> new Color(0x38BDF8)));
        kartlar.add(istatistikKarti("KAYIT KÖPRÜSÜ DURUMU", lblKopruDurum, () -> Tema.BASARI));

        JPanel orta = new JPanel(new BorderLayout(0, 12));
        orta.setOpaque(false);
        orta.add(kartlar, BorderLayout.NORTH);
        orta.add(ayarlarKarti(), BorderLayout.CENTER);

        JPanel ust = new JPanel(new BorderLayout(0, 14));
        ust.setOpaque(false);
        ust.add(ustSatir, BorderLayout.NORTH);
        ust.add(orta, BorderLayout.CENTER);
        return ust;
    }

    private YuvarlakPanel ayarlarKarti() {
        YuvarlakPanel kutu = new YuvarlakPanel(() -> Tema.KART, 20);
        kutu.setLayout(new GridBagLayout());
        kutu.setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));

        btnSaglayiciSecici = saglayiciSeciciOlustur();
        JPanel modSecici = modSeciciOlustur();
        btnKisayolSecici = kisayolSeciciOlustur();
        JPanel sureSecici = sureSeciciOlustur();

        JButton btnUygulamaAc = Dugme.ikincil("Seçili Uygulamayı Aç");
        btnUygulamaAc.setPreferredSize(new Dimension(196, 40));
        btnUygulamaAc.addActionListener(e -> seciliKayitUygulamasiniAc());

        JButton btnKlasorEkle = Dugme.ikincil("Ek Klip Klasörü Seç");
        btnKlasorEkle.setPreferredSize(new Dimension(196, 40));
        btnKlasorEkle.addActionListener(e -> ekKlipKlasoruSec());

        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.SOUTH;
        c.fill = GridBagConstraints.HORIZONTAL;

        // 1. Satır: Kayıt Uygulaması | Kayıt Modu | Seçili Uygulamayı Aç
        c.gridy = 0;
        c.gridx = 0; c.weightx = 0.46; c.insets = new Insets(0, 0, 12, 14);
        kutu.add(alanBlogu("KAYIT UYGULAMASI", btnSaglayiciSecici), c);

        c.gridx = 1; c.weightx = 0.54; c.insets = new Insets(0, 0, 12, 14);
        kutu.add(alanBlogu("KAYIT MODU", modSecici), c);

        c.gridx = 2; c.weightx = 0; c.insets = new Insets(18, 0, 12, 0);
        kutu.add(btnUygulamaAc, c);

        // 2. Satır: Oyun İçi Kısayol | Klip Süresi | Ek Klip Klasörü Seç
        c.gridy = 1;
        c.gridx = 0; c.weightx = 0.46; c.insets = new Insets(0, 0, 0, 14);
        kutu.add(alanBlogu("OYUN İÇİ KISAYOL TUŞU", btnKisayolSecici), c);

        c.gridx = 1; c.weightx = 0.54; c.insets = new Insets(0, 0, 0, 14);
        kutu.add(alanBlogu("OTOMATİK KLİP SÜRESİ", sureSecici), c);

        c.gridx = 2; c.weightx = 0; c.insets = new Insets(18, 0, 0, 0);
        kutu.add(btnKlasorEkle, c);

        return kutu;
    }

    private JPanel alanBlogu(String baslik, Component icerik) {
        JPanel p = new JPanel(new BorderLayout(0, 6));
        p.setOpaque(false);
        JLabel l = new JLabel(baslik);
        l.setFont(Tema.KUCUK.deriveFont(Font.BOLD, 10.5f));
        l.setForeground(Tema.SOLUK);
        p.add(l, BorderLayout.NORTH);
        p.add(icerik, BorderLayout.CENTER);
        return p;
    }

    private Color saglayiciRengi(KayitSaglayici ks) {
        if (ks == null) return Tema.VURGU;
        switch (ks) {
            case NVIDIA: return new Color(0x76B900);
            case XBOX_GAME_BAR: return new Color(0x22C55E);
            case STEELSERIES: return new Color(0xFF5500);
            case AMD_RELIVE: return new Color(0xEF4444);
            default: return Tema.VURGU;
        }
    }

    private JButton saglayiciSeciciOlustur() {
        JButton b = new JButton() {
            private boolean uzerinde = false;
            {
                addMouseListener(new MouseAdapter() {
                    @Override public void mouseEntered(MouseEvent e) { uzerinde = true; repaint(); }
                    @Override public void mouseExited(MouseEvent e) { uzerinde = false; repaint(); }
                });
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                int w = getWidth();
                int h = getHeight();

                g2.setColor(uzerinde ? Tema.aydinlat(Tema.YUZEY, 12) : Tema.YUZEY);
                g2.fillRoundRect(0, 0, w, h, 14, 14);
                g2.setColor(uzerinde ? Tema.alfa(Tema.VURGU, 130) : new Color(255, 255, 255, 26));
                g2.setStroke(new BasicStroke(1.2f));
                g2.drawRoundRect(0, 0, w - 1, h - 1, 14, 14);

                Color markaRenk = saglayiciRengi(seciliSaglayici);
                g2.setColor(Tema.alfa(markaRenk, 45));
                g2.fillOval(12, h / 2 - 8, 16, 16);
                g2.setColor(markaRenk);
                g2.fillOval(16, h / 2 - 4, 8, 8);

                boolean kurulu = seciliSaglayici != null && seciliSaglayici.bilgisayardaKuruluMu();
                String rozet = kurulu ? "KURULU" : "KURULU DEĞİL";
                g2.setFont(Tema.KUCUK.deriveFont(Font.BOLD, 10f));
                FontMetrics rfm = g2.getFontMetrics();
                int rw = rfm.stringWidth(rozet) + 14;
                int rx = w - 34 - rw;
                int ry = h / 2 - 10;

                g2.setColor(kurulu ? new Color(16, 185, 129, 38) : new Color(255, 255, 255, 16));
                g2.fillRoundRect(rx, ry, rw, 20, 10, 10);
                g2.setColor(kurulu ? new Color(0x34D399) : Tema.SOLUK);
                g2.drawString(rozet, rx + 7, ry + 14);

                g2.setFont(Tema.KALIN.deriveFont(13f));
                g2.setColor(Tema.YAZI);
                String ad = seciliSaglayici != null ? seciliSaglayici.ad : "Seçin";
                FontMetrics afm = g2.getFontMetrics();
                int maxAdW = Math.max(60, rx - 42);
                while (ad.length() > 4 && afm.stringWidth(ad) > maxAdW) {
                    ad = ad.substring(0, ad.length() - 2) + "…";
                }
                g2.drawString(ad, 36, h / 2 + 5);

                // Sağ açılır ok (chevron)
                int cx = w - 18;
                int cy = h / 2;
                g2.setColor(uzerinde ? Tema.YAZI : Tema.SOLUK);
                g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawLine(cx - 4, cy - 2, cx, cy + 2);
                g2.drawLine(cx, cy + 2, cx + 4, cy - 2);

                g2.dispose();
            }
        };
        b.setPreferredSize(new Dimension(240, 40));
        b.setFocusPainted(false);
        b.setBorderPainted(false);
        b.setContentAreaFilled(false);
        b.setOpaque(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addActionListener(e -> {
            JPopupMenu menu = new JPopupMenu();
            ButtonGroup bg = new ButtonGroup();
            for (KayitSaglayici ks : KayitSaglayici.values()) {
                boolean kurulu = ks.bilgisayardaKuruluMu();
                String etiket = ks.ad + (kurulu ? "   [Kurulu]" : "   [Kurulu Değil]");
                JRadioButtonMenuItem item = new JRadioButtonMenuItem(etiket, ks == seciliSaglayici);
                item.setFont(Tema.NORMAL);
                item.addActionListener(ev -> {
                    seciliSaglayici = ks;
                    b.repaint();
                    ayarlariKaydet();
                });
                bg.add(item);
                menu.add(item);
            }
            menu.show(b, 0, b.getHeight() + 4);
        });
        return b;
    }

    private JPanel modSeciciOlustur() {
        JPanel p = new JPanel(new GridLayout(1, 2, 6, 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(Tema.YUZEY);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
                g2.setColor(new Color(255, 255, 255, 22));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
                g2.dispose();
            }
        };
        p.setOpaque(false);
        p.setBorder(BorderFactory.createEmptyBorder(3, 3, 3, 3));
        p.setPreferredSize(new Dimension(260, 40));

        ButtonGroup bg = new ButtonGroup();
        btnModSonAn = segmentDugmesi("Son Anı Yakala", true, () -> {
            sureliMod = false;
            sureDugmeleriniGuncelle();
            ayarlariKaydet();
        });
        btnModSureli = segmentDugmesi("Süreli Otomatik Klip", false, () -> {
            sureliMod = true;
            sureDugmeleriniGuncelle();
            ayarlariKaydet();
        });
        btnModSonAn.setToolTipText("Geriye dönük anında yeniden oynatma (Instant Replay) klibi kaydeder");
        btnModSureli.setToolTipText("Tuşa basınca kaydı başlatır ve seçtiğin süre sonunda otomatik durdurur");
        bg.add(btnModSonAn);
        bg.add(btnModSureli);
        p.add(btnModSonAn);
        p.add(btnModSureli);
        return p;
    }

    private JToggleButton segmentDugmesi(String metin, boolean secili, Runnable aksiyon) {
        JToggleButton b = new JToggleButton(metin, secili) {
            private boolean uzerinde = false;
            {
                addMouseListener(new MouseAdapter() {
                    @Override public void mouseEntered(MouseEvent e) { uzerinde = true; repaint(); }
                    @Override public void mouseExited(MouseEvent e) { uzerinde = false; repaint(); }
                });
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth();
                int h = getHeight();
                if (isSelected()) {
                    g2.setPaint(new GradientPaint(0, 0, Tema.VURGU, w, h, Tema.VURGU_IKINCIL));
                    g2.fillRoundRect(0, 0, w, h, 11, 11);
                } else if (uzerinde && isEnabled()) {
                    g2.setColor(new Color(255, 255, 255, 16));
                    g2.fillRoundRect(0, 0, w, h, 11, 11);
                }
                g2.dispose();
                super.paintComponent(g);
            }
        };
        b.setFont(Tema.KUCUK.deriveFont(Font.BOLD, 12f));
        b.setFocusPainted(false);
        b.setBorderPainted(false);
        b.setContentAreaFilled(false);
        b.setOpaque(false);
        b.setMargin(new Insets(2, 6, 2, 6));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setForeground(secili ? Color.WHITE : Tema.SOLUK);
        b.addItemListener(e -> b.setForeground(b.isSelected() ? Color.WHITE : Tema.SOLUK));
        b.addActionListener(e -> aksiyon.run());
        return b;
    }

    private JButton kisayolSeciciOlustur() {
        JButton b = new JButton() {
            private boolean uzerinde = false;
            {
                addMouseListener(new MouseAdapter() {
                    @Override public void mouseEntered(MouseEvent e) { uzerinde = true; repaint(); }
                    @Override public void mouseExited(MouseEvent e) { uzerinde = false; repaint(); }
                });
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                int w = getWidth();
                int h = getHeight();

                g2.setColor(uzerinde ? Tema.aydinlat(Tema.YUZEY, 12) : Tema.YUZEY);
                g2.fillRoundRect(0, 0, w, h, 14, 14);
                g2.setColor(uzerinde ? Tema.alfa(Tema.VURGU, 130) : new Color(255, 255, 255, 26));
                g2.setStroke(new BasicStroke(1.2f));
                g2.drawRoundRect(0, 0, w - 1, h - 1, 14, 14);

                // Mekanik tuş (keycap) rozeti
                g2.setFont(Tema.KALIN.deriveFont(12.5f));
                FontMetrics kfm = g2.getFontMetrics();
                int kw = Math.max(44, kfm.stringWidth(seciliKisayol) + 20);
                int ky = h / 2 - 12;
                g2.setPaint(new GradientPaint(10, ky, Tema.alfa(Tema.VURGU, 210), 10 + kw, ky + 24, Tema.alfa(Tema.VURGU_IKINCIL, 210)));
                g2.fillRoundRect(10, ky, kw, 24, 9, 9);
                g2.setColor(new Color(255, 255, 255, 65));
                g2.drawRoundRect(10, ky, kw - 1, 23, 9, 9);
                g2.setColor(Color.WHITE);
                g2.drawString(seciliKisayol, 10 + (kw - kfm.stringWidth(seciliKisayol)) / 2, h / 2 + 5);

                g2.setFont(Tema.KUCUK.deriveFont(12f));
                g2.setColor(Tema.SOLUK);
                g2.drawString("Oyun içinde klip tetikleme tuşu", 20 + kw, h / 2 + 4);

                int cx = w - 18;
                int cy = h / 2;
                g2.setColor(uzerinde ? Tema.YAZI : Tema.SOLUK);
                g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawLine(cx - 4, cy - 2, cx, cy + 2);
                g2.drawLine(cx, cy + 2, cx + 4, cy - 2);

                g2.dispose();
            }
        };
        b.setPreferredSize(new Dimension(240, 40));
        b.setFocusPainted(false);
        b.setBorderPainted(false);
        b.setContentAreaFilled(false);
        b.setOpaque(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addActionListener(e -> {
            JPopupMenu menu = new JPopupMenu();
            ButtonGroup bg = new ButtonGroup();
            for (String tus : KISAYOL_SECENEKLERI) {
                JRadioButtonMenuItem item = new JRadioButtonMenuItem(tus + "  Kısayolu", tus.equalsIgnoreCase(seciliKisayol));
                item.setFont(Tema.NORMAL);
                item.addActionListener(ev -> {
                    seciliKisayol = tus;
                    b.repaint();
                    ayarlariKaydet();
                });
                bg.add(item);
                menu.add(item);
            }
            menu.show(b, 0, b.getHeight() + 4);
        });
        return b;
    }

    private JPanel sureSeciciOlustur() {
        JPanel p = new JPanel(new GridLayout(1, SURE_ETIKETLERI.length, 5, 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(Tema.YUZEY);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
                g2.setColor(new Color(255, 255, 255, sureliMod ? 24 : 12));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
                g2.dispose();
            }
        };
        p.setOpaque(false);
        p.setBorder(BorderFactory.createEmptyBorder(3, 3, 3, 3));
        p.setPreferredSize(new Dimension(260, 40));

        sureDugmeleri.clear();
        ButtonGroup bg = new ButtonGroup();
        for (int i = 0; i < SURE_ETIKETLERI.length; i++) {
            final int idx = i;
            JToggleButton tb = segmentDugmesi(SURE_ETIKETLERI[i], i == seciliSureIndeks, () -> {
                seciliSureIndeks = idx;
                if (!sureliMod) {
                    sureliMod = true;
                    if (btnModSureli != null) btnModSureli.setSelected(true);
                    sureDugmeleriniGuncelle();
                }
                ayarlariKaydet();
            });
            bg.add(tb);
            sureDugmeleri.add(tb);
            p.add(tb);
        }
        return p;
    }

    private void sureDugmeleriniGuncelle() {
        for (int i = 0; i < sureDugmeleri.size(); i++) {
            JToggleButton tb = sureDugmeleri.get(i);
            if (!sureliMod) {
                tb.setForeground(new Color(148, 163, 184, 115));
                tb.setToolTipText("Tıklarsan Süreli Otomatik Klip moduna geçip bu süreyi seçer");
            } else {
                tb.setForeground(tb.isSelected() ? Color.WHITE : Tema.SOLUK);
                tb.setToolTipText("Otomatik klip süresi: " + SURE_ETIKETLERI[i]);
            }
            tb.repaint();
        }
    }

    private YuvarlakPanel istatistikKarti(String baslik, JLabel deger, Supplier<Color> vurgu) {
        YuvarlakPanel kart = new YuvarlakPanel(() -> Tema.KART, 20) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(vurgu.get());
                g2.fillRoundRect(0, 14, 4, getHeight() - 28, 4, 4);
                g2.dispose();
            }
        };
        kart.setLayout(new BoxLayout(kart, BoxLayout.Y_AXIS));
        kart.setBorder(BorderFactory.createEmptyBorder(13, 20, 13, 18));
        JLabel b = new JLabel(baslik);
        b.setFont(Tema.KUCUK.deriveFont(Font.BOLD, 11f));
        b.setForeground(Tema.SOLUK);
        deger.setFont(Tema.BASLIK.deriveFont(20f));
        deger.setForeground(Tema.YAZI);
        kart.add(b);
        kart.add(Box.createVerticalStrut(5));
        kart.add(deger);
        return kart;
    }

    private JPanel merkezAlan() {
        tfAra.putClientProperty("JTextField.placeholderText", "Klip başlığı veya oyun ara...");
        tfAra.setPreferredSize(new Dimension(240, 36));
        tfAra.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { filtreUygula(); }
            @Override public void removeUpdate(DocumentEvent e) { filtreUygula(); }
            @Override public void changedUpdate(DocumentEvent e) { filtreUygula(); }
        });

        JPanel filtreSatiri = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        filtreSatiri.setOpaque(false);
        filtreSatiri.add(tfAra);
        ButtonGroup grup = new ButtonGroup();
        filtreSatiri.add(filtreCipi("Tüm Klipler (En Yeni)", "TUMU", grup, true));
        filtreSatiri.add(filtreCipi("Favori Klipler", "FAVORI", grup, false));
        filtreSatiri.add(filtreCipi("En Büyük Boyutlular", "BOYUT", grup, false));

        tablo.setRowHeight(52);
        tablo.setShowGrid(false);
        tablo.setIntercellSpacing(new Dimension(0, 0));
        tablo.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        tablo.setFillsViewportHeight(true);
        tablo.setBackground(Tema.YUZEY);
        tablo.setForeground(Tema.YAZI);
        tablo.setSelectionBackground(Tema.SECIM);
        tablo.setSelectionForeground(Tema.YAZI);
        tablo.setFont(Tema.NORMAL);

        JTableHeader baslik = tablo.getTableHeader();
        baslik.setReorderingAllowed(false);
        baslik.setBackground(Tema.KART);
        baslik.setForeground(Tema.SOLUK);
        baslik.setFont(Tema.KUCUK.deriveFont(Font.BOLD));
        baslik.setPreferredSize(new Dimension(0, 38));

        tablo.getColumnModel().getColumn(0).setMaxWidth(54);
        tablo.getColumnModel().getColumn(0).setPreferredWidth(54);
        tablo.getColumnModel().getColumn(0).setCellRenderer(new PosterHucre());
        tablo.getColumnModel().getColumn(1).setCellRenderer(new BaslikHucre());
        tablo.getColumnModel().getColumn(2).setCellRenderer(new MetinHucre(Font.BOLD, Tema.YAZI));
        tablo.getColumnModel().getColumn(3).setCellRenderer(new KaynakHucre());
        tablo.getColumnModel().getColumn(4).setCellRenderer(new MetinHucre(Font.PLAIN, Tema.SOLUK));
        tablo.getColumnModel().getColumn(5).setCellRenderer(new BoyutHucre());

        tablo.getColumnModel().getColumn(1).setPreferredWidth(290);
        tablo.getColumnModel().getColumn(2).setPreferredWidth(170);
        tablo.getColumnModel().getColumn(3).setPreferredWidth(140);
        tablo.getColumnModel().getColumn(4).setPreferredWidth(130);
        tablo.getColumnModel().getColumn(5).setPreferredWidth(160);

        tablo.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                OyunKlibi k = ilkSeciliKlip();
                if (k != null && k.getEslesenOyun() != null) {
                    Tema.oyunaGoreGuncelle(k.getEslesenOyun());
                }
            }
        });
        tablo.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) seciliKlibiIzle();
            }
        });

        JScrollPane kaydirma = new JScrollPane(tablo);
        kaydirma.setBorder(BorderFactory.createEmptyBorder());
        kaydirma.getViewport().setBackground(Tema.YUZEY);

        Tema.dinleyiciEkle(() -> {
            tablo.setBackground(Tema.YUZEY);
            tablo.setSelectionBackground(Tema.SECIM);
            baslik.setBackground(Tema.KART);
            kaydirma.getViewport().setBackground(Tema.YUZEY);
        });

        YuvarlakPanel kutu = new YuvarlakPanel(() -> Tema.YUZEY, 20);
        kutu.setLayout(new BorderLayout());
        kutu.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        kutu.add(kaydirma, BorderLayout.CENTER);

        JPanel alan = new JPanel(new BorderLayout(0, 10));
        alan.setOpaque(false);
        alan.add(filtreSatiri, BorderLayout.NORTH);
        alan.add(kutu, BorderLayout.CENTER);
        return alan;
    }

    private JPanel altAlan() {
        JButton btnIzle = Dugme.birincil("Klibi İzle");
        JButton btnFavori = Dugme.ikincil("Favori İşaretle");
        JButton btnAdDegistir = Dugme.ikincil("Başlığı Değiştir");
        JButton btnKlasor = Dugme.ikincil("Klasörde Göster");
        JButton btnSil = Dugme.tehlike("Seçili Kötü Klipleri Sil");

        btnIzle.addActionListener(e -> seciliKlibiIzle());
        btnFavori.addActionListener(e -> seciliFavoriDegistir());
        btnAdDegistir.addActionListener(e -> seciliBaslikDegistir());
        btnKlasor.addActionListener(e -> seciliyiKlasordeGoster());
        btnSil.addActionListener(e -> seciliKlipleriSil());

        JPanel sol = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        sol.setOpaque(false);
        sol.add(btnIzle);
        sol.add(btnFavori);
        sol.add(btnAdDegistir);
        sol.add(btnKlasor);
        sol.add(btnSil);

        lblAltDurum.setFont(Tema.KALIN);
        lblAltDurum.setForeground(Tema.BASARI);
        JPanel sag = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        sag.setOpaque(false);
        sag.add(lblAltDurum);

        JPanel alt = new JPanel(new BorderLayout());
        alt.setOpaque(false);
        alt.add(sol, BorderLayout.WEST);
        alt.add(sag, BorderLayout.EAST);
        return alt;
    }

    private JToggleButton filtreCipi(String metin, String filtreKod, ButtonGroup grup, boolean secili) {
        JToggleButton b = new JToggleButton(metin, secili) {
            private boolean uzerinde = false;
            {
                addMouseListener(new MouseAdapter() {
                    @Override public void mouseEntered(MouseEvent e) { uzerinde = true; repaint(); }
                    @Override public void mouseExited(MouseEvent e) { uzerinde = false; repaint(); }
                });
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth(), h = getHeight();
                if (isSelected()) {
                    g2.setPaint(new GradientPaint(0, 0, Tema.VURGU, w, h, Tema.VURGU_IKINCIL));
                    g2.fillRoundRect(0, 0, w, h, 14, 14);
                } else {
                    g2.setColor(uzerinde ? Tema.aydinlat(Tema.KART, 12) : Tema.KART);
                    g2.fillRoundRect(0, 0, w, h, 14, 14);
                    g2.setColor(uzerinde ? Tema.alfa(Tema.VURGU, 88) : new Color(255, 255, 255, 20));
                    g2.drawRoundRect(0, 0, w - 1, h - 1, 14, 14);
                }
                g2.dispose();
                super.paintComponent(g);
            }
        };
        b.setFont(Tema.KUCUK.deriveFont(Font.BOLD));
        b.setFocusPainted(false);
        b.setBorderPainted(false);
        b.setContentAreaFilled(false);
        b.setOpaque(false);
        b.setMargin(new Insets(6, 13, 6, 13));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setForeground(secili ? Color.WHITE : Tema.SOLUK);
        b.addItemListener(e -> b.setForeground(b.isSelected() ? Color.WHITE : Tema.SOLUK));
        b.addActionListener(e -> {
            aktifFiltre = filtreKod;
            filtreUygula();
        });
        grup.add(b);
        return b;
    }

    private void ayarlariArayuzeYukle() {
        yukleniyor = true;
        try {
            KlipAyarlari a = servis.getAyarlar();
            seciliSaglayici = KayitSaglayici.koddanBul(a.saglayici);
            sureliMod = "SURELI".equalsIgnoreCase(a.kayitModu);
            if (btnModSureli != null && btnModSonAn != null) {
                if (sureliMod) btnModSureli.setSelected(true);
                else btnModSonAn.setSelected(true);
            }

            seciliSureIndeks = 2; // 1 dakika varsayılan
            for (int i = 0; i < SURE_SECENEKLERI_SN.length; i++) {
                if (SURE_SECENEKLERI_SN[i] == a.sureSaniye) {
                    seciliSureIndeks = i;
                    break;
                }
            }
            if (seciliSureIndeks < sureDugmeleri.size()) {
                sureDugmeleri.get(seciliSureIndeks).setSelected(true);
            }

            String k = (a.kisayol != null && !a.kisayol.isBlank()) ? a.kisayol.trim() : "F8";
            boolean listedeVar = false;
            for (String s : KISAYOL_SECENEKLERI) {
                if (s.equalsIgnoreCase(k)) {
                    seciliKisayol = s;
                    listedeVar = true;
                    break;
                }
            }
            if (!listedeVar) {
                seciliKisayol = "F8";
            }

            sureDugmeleriniGuncelle();
            if (btnSaglayiciSecici != null) btnSaglayiciSecici.repaint();
            if (btnKisayolSecici != null) btnKisayolSecici.repaint();
        } finally {
            yukleniyor = false;
        }
    }

    private void ayarlariKaydet() {
        if (yukleniyor) return;
        KlipAyarlari yeni = new KlipAyarlari();
        yeni.saglayici = seciliSaglayici != null ? seciliSaglayici.kod : KayitSaglayici.NVIDIA.kod;
        yeni.kayitModu = sureliMod ? "SURELI" : "SON_AN";
        yeni.sureSaniye = SURE_SECENEKLERI_SN[Math.max(0, Math.min(SURE_SECENEKLERI_SN.length - 1, seciliSureIndeks))];
        yeni.kisayol = seciliKisayol;
        yeni.ekKlipKlasoru = servis.getAyarlar().ekKlipKlasoru;
        servis.ayarlariGuncelle(yeni);
        durumKartlariniGuncelle();
    }

    private void kopruDegistir() {
        if (servis.isDinleyiciAktif()) {
            servis.dinleyiciyiDurdur();
            durumKartlariniGuncelle();
            return;
        }
        ayarlariKaydet();
        btnKopru.setEnabled(false);
        btnKopru.setText("Başlatılıyor...");
        new SwingWorker<Void, Void>() {
            private String hata;
            @Override
            protected Void doInBackground() {
                try {
                    servis.dinleyiciyiBaslat();
                } catch (Exception ex) {
                    hata = ex.getMessage();
                }
                return null;
            }
            @Override
            protected void done() {
                btnKopru.setEnabled(true);
                durumKartlariniGuncelle();
                if (hata != null) {
                    JOptionPane.showMessageDialog(KliplerPaneli.this,
                            "Kısayol köprüsü başlatılamadı:\n" + hata,
                            "Hata", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void durumKartlariniGuncelle() {
        KlipAyarlari a = servis.getAyarlar();
        KayitSaglayici ks = KayitSaglayici.koddanBul(a.saglayici);

        if (servis.isSureliKayitDevamEdiyor()) {
            lblKopruDurum.setText("● Kaydediliyor (" + servis.getKalanKayitSaniye() + " sn)");
            lblKopruDurum.setForeground(new Color(0xFF4655));
            btnSimdiKlip.setText("Kaydı Şimdi Bitir");
        } else {
            btnSimdiKlip.setText("Şimdi Klip Al");
            if (servis.isDinleyiciAktif()) {
                lblKopruDurum.setText("● Aktif [" + a.kisayol + "] · " + ks.kod);
                lblKopruDurum.setForeground(Tema.BASARI);
                btnKopru.setText("Köprüyü Durdur");
            } else {
                lblKopruDurum.setText("Kapalı [" + a.kisayol + "]");
                lblKopruDurum.setForeground(Tema.SOLUK);
                btnKopru.setText("Kısayol Köprüsünü Başlat");
            }
        }
        lblAltDurum.setText(servis.getSonDurumMesaji());
    }

    public void klipleriYukle() {
        if (taraniyor) return;
        taraniyor = true;
        new SwingWorker<List<OyunKlibi>, Void>() {
            @Override
            protected List<OyunKlibi> doInBackground() {
                return servis.klipleriTara();
            }

            @Override
            protected void done() {
                taraniyor = false;
                try {
                    tumKlipler = get();
                    long topBoyut = 0L;
                    for (OyunKlibi k : tumKlipler) topBoyut += k.getBoyutBayt();
                    lblKlipSayisi.setText(tumKlipler.size() + " klip");
                    lblToplamBoyut.setText(DiskAnalizServisi.boyutBicimle(topBoyut));
                    filtreUygula();
                } catch (Exception ignored) {
                }
            }
        }.execute();
    }

    private void filtreUygula() {
        String aranan = tfAra.getText().trim().toLowerCase(Locale.ENGLISH);
        gosterilenler = new ArrayList<>();
        for (OyunKlibi k : tumKlipler) {
            if ("FAVORI".equals(aktifFiltre) && !k.isFavori()) continue;
            if (!aranan.isEmpty()) {
                String b = k.getBaslik() == null ? "" : k.getBaslik().toLowerCase(Locale.ENGLISH);
                String o = k.getOyunAdi() == null ? "" : k.getOyunAdi().toLowerCase(Locale.ENGLISH);
                if (!b.contains(aranan) && !o.contains(aranan)) continue;
            }
            gosterilenler.add(k);
        }

        if ("BOYUT".equals(aktifFiltre)) {
            gosterilenler.sort(Comparator.comparingLong(OyunKlibi::getBoyutBayt).reversed());
        } else {
            gosterilenler.sort(Comparator.comparing(OyunKlibi::getTarih).reversed());
        }

        enBuyukKlipBayt = 1L;
        for (OyunKlibi k : gosterilenler) {
            if (k.getBoyutBayt() > enBuyukKlipBayt) enBuyukKlipBayt = k.getBoyutBayt();
        }

        tabloModel.setRowCount(0);
        for (OyunKlibi k : gosterilenler) {
            ImageIcon ikon = null;
            if (k.getEslesenOyun() != null) {
                BufferedImage img = KapakServisi.getir().hemenGetir(k.getEslesenOyun(), 30, 42, 6);
                if (img != null) ikon = new ImageIcon(img);
            }
            String baslikMetin = (k.isFavori() ? "[Favori]  " : "") + k.getBaslik();
            tabloModel.addRow(new Object[]{
                    ikon,
                    baslikMetin,
                    k.getOyunAdi(),
                    k.getKaynakUygulama(),
                    k.getTarih().format(TARIH),
                    k.getBoyutBayt()
            });
        }
    }

    private OyunKlibi ilkSeciliKlip() {
        int r = tablo.getSelectedRow();
        return (r >= 0 && r < gosterilenler.size()) ? gosterilenler.get(r) : null;
    }

    private List<OyunKlibi> seciliKlipler() {
        int[] satirlar = tablo.getSelectedRows();
        List<OyunKlibi> liste = new ArrayList<>();
        for (int r : satirlar) {
            if (r >= 0 && r < gosterilenler.size()) {
                liste.add(gosterilenler.get(r));
            }
        }
        return liste;
    }

    private void seciliKlibiIzle() {
        OyunKlibi k = ilkSeciliKlip();
        if (k == null) {
            JOptionPane.showMessageDialog(this, "Önce izlemek istediğin klibi seç.",
                    "Seçim yok", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        try {
            File f = new File(k.getDosyaYolu());
            if (!f.isFile()) {
                JOptionPane.showMessageDialog(this, "Video dosyası bulunamadı:\n" + f,
                        "Dosya Yok", JOptionPane.WARNING_MESSAGE);
                return;
            }
            Desktop.getDesktop().open(f);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Video oynatıcı açılamadı:\n" + ex.getMessage(),
                    "Hata", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void seciliFavoriDegistir() {
        List<OyunKlibi> secililer = seciliKlipler();
        if (secililer.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Önce bir klip seç.",
                    "Seçim yok", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        for (OyunKlibi k : secililer) {
            k.setFavori(!k.isFavori());
            servis.getDao().kaydetVeyaGuncelle(k);
        }
        filtreUygula();
    }

    private void seciliBaslikDegistir() {
        OyunKlibi k = ilkSeciliKlip();
        if (k == null) {
            JOptionPane.showMessageDialog(this, "Önce başlığını değiştirmek istediğin klibi seç.",
                    "Seçim yok", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        String yeni = (String) JOptionPane.showInputDialog(this,
                "Klip için yeni başlık (ör: Jett 1v4 Ace):",
                "Klip Başlığını Düzenle",
                JOptionPane.PLAIN_MESSAGE, null, null, k.getBaslik());
        if (yeni == null || yeni.trim().isEmpty()) return;
        k.setBaslik(yeni.trim());
        servis.getDao().kaydetVeyaGuncelle(k);
        filtreUygula();
    }

    private void seciliyiKlasordeGoster() {
        OyunKlibi k = ilkSeciliKlip();
        if (k == null) {
            JOptionPane.showMessageDialog(this, "Önce listeden bir klip seç.",
                    "Seçim yok", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        try {
            File f = new File(k.getDosyaYolu());
            if (f.exists()) {
                new ProcessBuilder("explorer.exe", "/select,", f.getAbsolutePath()).start();
            } else if (f.getParentFile() != null && f.getParentFile().exists()) {
                Desktop.getDesktop().open(f.getParentFile());
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Klasör açılamadı:\n" + ex.getMessage(),
                    "Hata", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void seciliKlipleriSil() {
        List<OyunKlibi> secililer = seciliKlipler();
        if (secililer.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "Silmek istediğin kötü klipleri seç (Ctrl tuşuyla birden fazla seçebilirsin).",
                    "Seçim yok", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        long topBoyut = 0L;
        for (OyunKlibi k : secililer) topBoyut += k.getBoyutBayt();

        int onay = JOptionPane.showConfirmDialog(this,
                secililer.size() + " adet klip diskten kalıcı olarak silinecek ve\n"
                        + DiskAnalizServisi.boyutBicimle(topBoyut) + " boş alan açılacak.\n\nSilinsin mi?",
                "Klip Silme Onayı", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (onay != JOptionPane.YES_OPTION) return;

        long acilan = servis.klipleriSil(secililer);
        lblAltDurum.setText(secililer.size() + " klip silindi · "
                + DiskAnalizServisi.boyutBicimle(acilan) + " yer açıldı!");
        lblAltDurum.setForeground(Tema.BASARI);
        klipleriYukle();
    }

    private void seciliKayitUygulamasiniAc() {
        KayitSaglayici ks = seciliSaglayici;
        if (ks == null) return;
        try {
            ks.uygulamayiAc();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(),
                    "Uygulama Bulunamadı", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void ekKlipKlasoruSec() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Kliplerin Kaydedildiği Ek Klasörü Seçin (OBS, SteelSeries vb.)");
        fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (fc.showOpenDialog(sahip) != JFileChooser.APPROVE_OPTION) return;

        KlipAyarlari a = servis.getAyarlar();
        a.ekKlipKlasoru = fc.getSelectedFile().getAbsolutePath();
        servis.ayarlariGuncelle(a);
        klipleriYukle();
    }

    // ======================== TABLO HÜCRE RENDERER'LARI ========================

    private static class PosterHucre extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
            super.getTableCellRendererComponent(t, "", s, f, r, c);
            setHorizontalAlignment(SwingConstants.CENTER);
            setIcon(v instanceof ImageIcon ? (ImageIcon) v : null);
            return this;
        }
    }

    private static class BaslikHucre extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
            super.getTableCellRendererComponent(t, v, s, f, r, c);
            setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
            setFont(Tema.KALIN);
            String m = String.valueOf(v);
            if (!s) {
                setForeground(m.startsWith("[Favori]") ? new Color(0xFBBF24) : Tema.YAZI);
            }
            return this;
        }
    }

    private static class MetinHucre extends DefaultTableCellRenderer {
        private final int stil;
        private final Color renk;
        MetinHucre(int stil, Color renk) { this.stil = stil; this.renk = renk; }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
            super.getTableCellRendererComponent(t, v, s, f, r, c);
            setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
            setFont(Tema.NORMAL.deriveFont(stil));
            if (!s && renk != null) setForeground(renk);
            return this;
        }
    }

    private static class KaynakHucre extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
            super.getTableCellRendererComponent(t, v, s, f, r, c);
            setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
            setFont(Tema.KUCUK.deriveFont(Font.BOLD));
            String m = String.valueOf(v);
            if (m.contains("NVIDIA")) setForeground(new Color(0x76B900));
            else if (m.contains("Xbox")) setForeground(new Color(0x38BDF8));
            else if (m.contains("SteelSeries")) setForeground(new Color(0xFF6900));
            else if (m.contains("AMD")) setForeground(new Color(0xFF4655));
            else setForeground(Tema.VURGU);
            return this;
        }
    }

    private class BoyutHucre extends DefaultTableCellRenderer {
        private long bayt = 0L;

        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
            bayt = (v instanceof Long) ? (Long) v : 0L;
            super.getTableCellRendererComponent(t, DiskAnalizServisi.boyutBicimle(bayt), s, f, r, c);
            setHorizontalAlignment(SwingConstants.RIGHT);
            setBorder(BorderFactory.createEmptyBorder(0, 12, 9, 16));
            setFont(Tema.KALIN);
            if (!s) setForeground(Tema.YAZI);
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (bayt <= 0) return;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth() - 28;
            int y = getHeight() - 9;
            if (w > 10) {
                g2.setColor(new Color(255, 255, 255, 22));
                g2.fillRoundRect(12, y, w, 4, 4, 4);
                double oran = Math.min(1.0, Math.max(0.05, bayt / (double) Math.max(1L, enBuyukKlipBayt)));
                int dolu = Math.max(4, (int) Math.round(w * oran));
                g2.setColor(Tema.VURGU);
                g2.fillRoundRect(12, y, dolu, 4, 4, 4);
            }
            g2.dispose();
        }
    }
}
