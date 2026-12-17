package gui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.CardLayout;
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
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Point;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.JViewport;
import javax.swing.ListSelectionModel;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;

import dao.OyunDAO;
import model.Oyun;
import servis.ArkaPlanSureIzleyici;
import servis.BaskinRenkCikarici;
import servis.DiskAnalizServisi;
import servis.KapakServisi;
import servis.OyunKlasorBulucu;
import servis.OyunModuServisi;
import servis.OyunOturumu;
import servis.OyunTarayici;
import servis.RaporDisaAktarici;

public class OyunlarPaneli extends JPanel {
    private static final int KART_W = 182;
    private static final int KART_H = 272;
    private static final int KART_ARALIK = 16;
    private static final int DIS_PAY = 12;

    private final Frame sahip;
    private final OyunDAO dao = new OyunDAO();
    private final KapakServisi kapakServisi = KapakServisi.getir();

    private final JTextField tfAra = new JTextField();
    private final JLabel lblToplamOyun = new JLabel("0");
    private final JLabel lblToplamSure = new JLabel("0 dk");
    private final JLabel lblPlatform = new JLabel("-");
    private final JLabel lblDurum = new JLabel(" ");
    private final JButton btnTara = Dugme.birincil("Steam · Epic · Riot Çek");

    private final CardLayout gorunumKartlari = new CardLayout();
    private final JPanel gorunumKonteyner = new JPanel(gorunumKartlari);
    private final PosterIzgara posterIzgara = new PosterIzgara();

    private enum SiralamaModu {
        VARSAYILAN("Varsayılan Sıralama"),
        FAVORILER_USTTE("Favoriler En Üstte"),
        PUAN_AZALAN("Puana Göre (10 → 1)"),
        SURE_AZALAN("En Çok Oynanandan En Aza"),
        SURE_ARTAN("En Az Oynanandan En Çoğa"),
        HIC_OYNANMAYANLAR("Hiç Oynanmayanlar En Üstte (0 dk)"),
        AD_ARTAN("Oyun Adı (A → Z)"),
        AD_AZALAN("Oyun Adı (Z → A)");

        final String etiket;

        SiralamaModu(String etiket) {
            this.etiket = etiket;
        }
    }

    private final DefaultTableModel tabloModel = new DefaultTableModel(
            new String[]{"Poster", "Oyun", "Platform", "Durum / Yol", "Oynama Süresi"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable tablo = new JTable(tabloModel);
    private JButton btnSirala;

    private final Map<Integer, String> calisanlar = new HashMap<>();
    private List<Oyun> tumOyunlar = new ArrayList<>();
    private List<Oyun> filtrelenmis = new ArrayList<>();
    private Oyun seciliOyun;
    private String aktifFiltre = "TUMU";
    private SiralamaModu aktifSiralama = SiralamaModu.VARSAYILAN;
    private boolean veritabaniBagli = true;
    private boolean ilkOtomatikTaramaYapildi = false;

    public OyunlarPaneli(Frame sahip) {
        this.sahip = sahip;
        setOpaque(false);
        setLayout(new BorderLayout(0, 18));
        setBorder(BorderFactory.createEmptyBorder(26, 30, 22, 30));

        add(ustAlan(), BorderLayout.NORTH);
        add(merkezAlan(), BorderLayout.CENTER);
        add(altAlan(), BorderLayout.SOUTH);

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                if (seciliOyun != null) {
                    Tema.oyunaGoreGuncelle(seciliOyun);
                }
            }
        });

        ArkaPlanSureIzleyici.getir().dinleyiciEkle(() -> {
            if (veritabaniBagli) {
                yenile(false);
            }
            durumGuncelle();
            posterIzgara.repaint();
        });

        yenile(true);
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
        JLabel baslik = new JLabel("Oyun Kütüphanem");
        baslik.setFont(Tema.BASLIK);
        baslik.setForeground(Tema.YAZI);
        JLabel alt = new JLabel("Steam, Epic Games, Riot Games ve yerel oyunların kapak posterleriyle tek merkezde");
        alt.setFont(Tema.NORMAL);
        alt.setForeground(Tema.SOLUK);
        baslikBlok.add(baslik);
        baslikBlok.add(Box.createVerticalStrut(3));
        baslikBlok.add(alt);

        JButton btnNeOynasam = Dugme.ikincil("Ne Oynasam?");
        btnNeOynasam.addActionListener(e -> neOynasamAc());
        JButton btnRapor = Dugme.ikincil("Rapor Al");
        btnRapor.addActionListener(e -> raporDisaAktar());

        btnTara.addActionListener(e -> kutuphaneyiOtomatikCek(false));
        JPanel sagAksiyon = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        sagAksiyon.setOpaque(false);
        sagAksiyon.add(btnNeOynasam);
        sagAksiyon.add(btnRapor);
        sagAksiyon.add(btnTara);

        JPanel ustBaslik = new JPanel(new BorderLayout());
        ustBaslik.setOpaque(false);
        ustBaslik.add(baslikBlok, BorderLayout.WEST);
        ustBaslik.add(sagAksiyon, BorderLayout.EAST);

        JPanel kartlar = new JPanel(new GridLayout(1, 3, 16, 0));
        kartlar.setOpaque(false);
        kartlar.add(istatistikKarti("TOPLAM OYUN", lblToplamOyun, 26f, () -> Tema.VURGU));
        kartlar.add(istatistikKarti("TOPLAM OYNAMA SÜRESİ", lblToplamSure, 26f, () -> Tema.BASARI));
        kartlar.add(istatistikKarti("PLATFORM DAĞILIMI", lblPlatform, 16f, () -> Tema.platformRengi("STEAM")));

        JPanel ust = new JPanel(new BorderLayout(0, 16));
        ust.setOpaque(false);
        ust.add(ustBaslik, BorderLayout.NORTH);
        ust.add(kartlar, BorderLayout.CENTER);
        return ust;
    }

    private YuvarlakPanel istatistikKarti(String baslik, JLabel deger, float punto, Supplier<Color> vurguSaglayici) {
        YuvarlakPanel kart = new YuvarlakPanel(() -> Tema.KART, 20) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(vurguSaglayici.get());
                g2.fillRoundRect(0, 14, 4, getHeight() - 28, 4, 4);
                g2.dispose();
            }
        };
        kart.setLayout(new BoxLayout(kart, BoxLayout.Y_AXIS));
        kart.setBorder(BorderFactory.createEmptyBorder(15, 22, 15, 20));
        JLabel b = new JLabel(baslik);
        b.setFont(Tema.KUCUK.deriveFont(Font.BOLD, 11f));
        b.setForeground(Tema.SOLUK);
        deger.setFont(Tema.BASLIK.deriveFont(punto));
        deger.setForeground(Tema.YAZI);
        kart.add(b);
        kart.add(Box.createVerticalStrut(6));
        kart.add(deger);
        return kart;
    }

    private JPanel merkezAlan() {
        JPanel filtreCubugu = filtreCubuguOlustur();

        JScrollPane posterKaydirma = new JScrollPane(posterIzgara);
        posterKaydirma.setBorder(BorderFactory.createEmptyBorder());
        posterKaydirma.setOpaque(false);
        posterKaydirma.getViewport().setOpaque(false);
        posterKaydirma.getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
        posterKaydirma.getVerticalScrollBar().setUnitIncrement(26);
        posterKaydirma.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        posterKaydirma.getViewport().addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                posterIzgara.revalidate();
            }
        });

        gorunumKonteyner.setOpaque(false);
        gorunumKonteyner.add(posterKaydirma, "poster");
        gorunumKonteyner.add(tabloOlustur(), "tablo");

        JPanel alan = new JPanel(new BorderLayout(0, 14));
        alan.setOpaque(false);
        alan.add(filtreCubugu, BorderLayout.NORTH);
        alan.add(gorunumKonteyner, BorderLayout.CENTER);
        return alan;
    }

    private JPanel filtreCubuguOlustur() {
        tfAra.putClientProperty("JTextField.placeholderText", "Oyun ara...");
        tfAra.setPreferredSize(new Dimension(180, 38));
        tfAra.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { filtreUygula(); }
            @Override public void removeUpdate(DocumentEvent e) { filtreUygula(); }
            @Override public void changedUpdate(DocumentEvent e) { filtreUygula(); }
        });

        JPanel sol = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        sol.setOpaque(false);
        sol.add(tfAra);

        ButtonGroup filtreGrup = new ButtonGroup();
        sol.add(filtreCipi("Tümü", "TUMU", filtreGrup, true));
        sol.add(filtreCipi("Yüklü", "YUKLU", filtreGrup, false));
        sol.add(filtreCipi("Favoriler", "FAVORI", filtreGrup, false));
        sol.add(filtreCipi("Oynanacak", "OYNANACAK", filtreGrup, false));
        sol.add(filtreCipi("Steam", "STEAM", filtreGrup, false));
        sol.add(filtreCipi("Epic", "EPIC", filtreGrup, false));
        sol.add(filtreCipi("Riot", "RIOT", filtreGrup, false));

        btnSirala = kucukSiralamaDugmesi();

        ButtonGroup gorunumGrup = new ButtonGroup();
        JToggleButton btnPoster = filtreCipi("Posterler", null, gorunumGrup, true);
        JToggleButton btnListe = filtreCipi("Liste", null, gorunumGrup, false);
        btnPoster.addActionListener(e -> gorunumKartlari.show(gorunumKonteyner, "poster"));
        btnListe.addActionListener(e -> gorunumKartlari.show(gorunumKonteyner, "tablo"));

        JPanel sag = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        sag.setOpaque(false);
        sag.add(btnSirala);
        sag.add(btnPoster);
        sag.add(btnListe);

        JPanel cubuk = new JPanel(new BorderLayout());
        cubuk.setOpaque(false);
        cubuk.add(sol, BorderLayout.WEST);
        cubuk.add(sag, BorderLayout.EAST);
        return cubuk;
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
                int w = getWidth();
                int h = getHeight();
                if (isSelected()) {
                    g2.setPaint(new GradientPaint(0, 0, Tema.VURGU, w, h, Tema.VURGU_IKINCIL));
                    g2.fillRoundRect(0, 0, w, h, 14, 14);
                    g2.setColor(new Color(255, 255, 255, 48));
                    g2.drawRoundRect(0, 0, w - 1, h - 1, 14, 14);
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
        b.setMargin(new Insets(7, 14, 7, 14));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setForeground(secili ? Color.WHITE : Tema.SOLUK);
        b.addItemListener(e -> b.setForeground(b.isSelected() ? Color.WHITE : Tema.SOLUK));
        if (filtreKod != null) {
            b.addActionListener(e -> {
                aktifFiltre = filtreKod;
                filtreUygula();
            });
        }
        grup.add(b);
        return b;
    }

    private YuvarlakPanel tabloOlustur() {
        tablo.setRowHeight(60);
        tablo.setShowGrid(false);
        tablo.setIntercellSpacing(new Dimension(0, 0));
        tablo.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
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

        tablo.getColumnModel().getColumn(0).setMaxWidth(64);
        tablo.getColumnModel().getColumn(0).setPreferredWidth(64);
        tablo.getColumnModel().getColumn(0).setCellRenderer(new PosterTabloHucre());
        tablo.getColumnModel().getColumn(1).setCellRenderer(new MetinHucre(Font.BOLD, null));
        tablo.getColumnModel().getColumn(2).setCellRenderer(new PlatformHucre());
        tablo.getColumnModel().getColumn(3).setCellRenderer(new MetinHucre(Font.PLAIN, Tema.SOLUK));
        tablo.getColumnModel().getColumn(4).setCellRenderer(new MetinHucre(Font.BOLD, Tema.YAZI));

        tablo.getColumnModel().getColumn(1).setPreferredWidth(250);
        tablo.getColumnModel().getColumn(2).setPreferredWidth(100);
        tablo.getColumnModel().getColumn(3).setPreferredWidth(320);
        tablo.getColumnModel().getColumn(4).setPreferredWidth(155);

        tablo.getSelectionModel().addListSelectionListener(e -> {
            int r = tablo.getSelectedRow();
            if (!e.getValueIsAdjusting() && r >= 0 && r < filtrelenmis.size()) {
                oyunSec(filtrelenmis.get(r));
            }
        });
        tablo.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && tablo.getSelectedRow() >= 0) baslat();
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
        return kutu;
    }

    private JButton kucukSiralamaDugmesi() {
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
                int w = getWidth();
                int h = getHeight();
                boolean ozelSirali = (aktifSiralama != SiralamaModu.VARSAYILAN);

                if (ozelSirali) {
                    g2.setPaint(new GradientPaint(0, 0, Tema.VURGU, w, h, Tema.VURGU_IKINCIL));
                    g2.fillRoundRect(0, 0, w, h, 14, 14);
                    g2.setColor(new Color(255, 255, 255, 55));
                    g2.drawRoundRect(0, 0, w - 1, h - 1, 14, 14);
                } else {
                    g2.setColor(uzerinde ? Tema.aydinlat(Tema.KART, 12) : Tema.KART);
                    g2.fillRoundRect(0, 0, w, h, 14, 14);
                    g2.setColor(uzerinde ? Tema.alfa(Tema.VURGU, 95) : new Color(255, 255, 255, 22));
                    g2.drawRoundRect(0, 0, w - 1, h - 1, 14, 14);
                }

                // Küçük sıralama ok ikonu (⇅ / ↓ / ↑)
                g2.setColor(ozelSirali ? Color.WHITE : (uzerinde ? Tema.YAZI : Tema.SOLUK));
                g2.setStroke(new BasicStroke(1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                int cx = w / 2;
                int cy = h / 2;

                if (aktifSiralama == SiralamaModu.SURE_AZALAN
                        || aktifSiralama == SiralamaModu.AD_AZALAN
                        || aktifSiralama == SiralamaModu.PUAN_AZALAN
                        || aktifSiralama == SiralamaModu.FAVORILER_USTTE) {
                    g2.drawLine(cx, cy - 6, cx, cy + 6);
                    g2.drawLine(cx - 4, cy + 2, cx, cy + 6);
                    g2.drawLine(cx + 4, cy + 2, cx, cy + 6);
                } else if (aktifSiralama == SiralamaModu.SURE_ARTAN
                        || aktifSiralama == SiralamaModu.HIC_OYNANMAYANLAR
                        || aktifSiralama == SiralamaModu.AD_ARTAN) {
                    g2.drawLine(cx, cy - 6, cx, cy + 6);
                    g2.drawLine(cx - 4, cy - 2, cx, cy - 6);
                    g2.drawLine(cx + 4, cy - 2, cx, cy - 6);
                } else {
                    // Çift yönlü küçük ok (⇅)
                    g2.drawLine(cx - 4, cy - 5, cx - 4, cy + 5);
                    g2.drawLine(cx - 7, cy - 2, cx - 4, cy - 5);
                    g2.drawLine(cx - 1, cy - 2, cx - 4, cy - 5);

                    g2.drawLine(cx + 4, cy - 5, cx + 4, cy + 5);
                    g2.drawLine(cx + 1, cy + 2, cx + 4, cy + 5);
                    g2.drawLine(cx + 7, cy + 2, cx + 4, cy + 5);
                }
                g2.dispose();
            }
        };
        b.setPreferredSize(new Dimension(38, 34));
        b.setFocusPainted(false);
        b.setBorderPainted(false);
        b.setContentAreaFilled(false);
        b.setOpaque(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setToolTipText("Sırala: " + aktifSiralama.etiket);
        b.addActionListener(e -> siralamaMenusuGoster(b));
        return b;
    }

    private void siralamaMenusuGoster(Component kaynak) {
        JPopupMenu menu = new JPopupMenu();
        ButtonGroup grup = new ButtonGroup();
        SiralamaModu[] secenekler = {
                SiralamaModu.FAVORILER_USTTE,
                SiralamaModu.PUAN_AZALAN,
                SiralamaModu.SURE_AZALAN,
                SiralamaModu.SURE_ARTAN,
                SiralamaModu.HIC_OYNANMAYANLAR,
                SiralamaModu.AD_ARTAN,
                SiralamaModu.AD_AZALAN,
                SiralamaModu.VARSAYILAN
        };
        for (int i = 0; i < secenekler.length; i++) {
            SiralamaModu mod = secenekler[i];
            if (i == 2 || i == 5 || i == 7) menu.addSeparator();
            JRadioButtonMenuItem oge = new JRadioButtonMenuItem(mod.etiket, aktifSiralama == mod);
            oge.setFont(Tema.NORMAL);
            oge.addActionListener(e -> {
                aktifSiralama = mod;
                if (btnSirala != null) {
                    btnSirala.setToolTipText("Sırala: " + mod.etiket);
                    btnSirala.repaint();
                }
                filtreUygula();
            });
            grup.add(oge);
            menu.add(oge);
        }
        menu.show(kaynak, 0, kaynak.getHeight() + 4);
    }

    private JPanel altAlan() {
        JButton btnEkle = Dugme.ikincil("Elle Oyun Ekle");
        JButton btnDuzenle = Dugme.ikincil("Düzenle");
        JButton btnSil = Dugme.tehlike("Sil");
        JButton btnBaslat = Dugme.birincil("Oyunu Başlat");
        btnEkle.addActionListener(e -> ekle());
        btnDuzenle.addActionListener(e -> duzenle());
        btnSil.addActionListener(e -> sil());
        btnBaslat.addActionListener(e -> baslat());

        JPanel sol = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        sol.setOpaque(false);
        sol.add(btnEkle);
        sol.add(btnDuzenle);
        sol.add(btnSil);

        lblDurum.setFont(Tema.KALIN);
        lblDurum.setForeground(Tema.BASARI);
        JPanel sag = new JPanel(new FlowLayout(FlowLayout.RIGHT, 14, 0));
        sag.setOpaque(false);
        sag.add(lblDurum);
        sag.add(btnBaslat);

        JPanel alt = new JPanel(new BorderLayout());
        alt.setOpaque(false);
        alt.add(sol, BorderLayout.WEST);
        alt.add(sag, BorderLayout.EAST);
        return alt;
    }

    private void yenile(boolean ilkAcilis) {
        try {
            tumOyunlar = dao.listele();
            veritabaniBagli = true;
        } catch (SQLException ex) {
            veritabaniBagli = false;
            tumOyunlar = OyunTarayici.tumunuTara();
            lblDurum.setText("Yerel Kütüphane Modu (MySQL bağlantısı yok)");
            lblDurum.setForeground(new Color(0xF5B951));
        }

        if (ilkAcilis && veritabaniBagli && tumOyunlar.isEmpty() && !ilkOtomatikTaramaYapildi) {
            ilkOtomatikTaramaYapildi = true;
            kutuphaneyiOtomatikCek(true);
            return;
        }

        istatistikleriGuncelle();
        filtreUygula();
        arkaPlanKapaklariBaslat();
    }

    private void istatistikleriGuncelle() {
        int toplamDk = 0;
        int steam = 0, epic = 0, riot = 0, yerel = 0;
        for (Oyun o : tumOyunlar) {
            toplamDk += o.getToplamSureDk();
            switch (o.getPlatform()) {
                case "STEAM": steam++; break;
                case "EPIC":  epic++;  break;
                case "RIOT":  riot++;  break;
                default:      yerel++; break;
            }
        }
        lblToplamOyun.setText(String.valueOf(tumOyunlar.size()));
        lblToplamSure.setText(Tema.sureYaz(toplamDk));
        lblPlatform.setText(steam + " Steam · " + epic + " Epic · " + riot + " Riot · " + yerel + " Yerel");
    }

    private void filtreUygula() {
        String aranan = tfAra.getText().trim().toLowerCase(Locale.ENGLISH);
        filtrelenmis = new ArrayList<>();
        for (Oyun o : tumOyunlar) {
            if ("YUKLU".equals(aktifFiltre) && !diskteYukluMu(o)) continue;
            if ("FAVORI".equals(aktifFiltre) && !o.isFavori()) continue;
            if ("OYNANACAK".equals(aktifFiltre) && !Oyun.DURUM_OYNANACAK.equals(o.getDurum())) continue;
            if (("STEAM".equals(aktifFiltre) || "EPIC".equals(aktifFiltre)
                    || "RIOT".equals(aktifFiltre) || "YEREL".equals(aktifFiltre))
                    && !aktifFiltre.equals(o.getPlatform())) {
                continue;
            }
            if (!aranan.isEmpty()) {
                String ad = o.getAd().toLowerCase(Locale.ENGLISH);
                String pl = o.getPlatform().toLowerCase(Locale.ENGLISH);
                String not = o.getNotlar() == null ? "" : o.getNotlar().toLowerCase(Locale.ENGLISH);
                if (!ad.contains(aranan) && !pl.contains(aranan) && !not.contains(aranan)) continue;
            }
            filtrelenmis.add(o);
        }

        siralaFiltrelenmis();

        Oyun eskiSecili = seciliOyun;
        if (seciliOyun != null && !filtrelenmis.contains(seciliOyun)) {
            seciliOyun = filtrelenmis.isEmpty() ? null : filtrelenmis.get(0);
        } else if (seciliOyun == null && !filtrelenmis.isEmpty()) {
            seciliOyun = filtrelenmis.get(0);
        }
        if (seciliOyun != eskiSecili) {
            Tema.oyunaGoreGuncelle(seciliOyun);
        }

        // Poster ızgarasını güncelle
        posterIzgara.kartlariKur(filtrelenmis);

        // Tabloyu güncelle
        tabloModel.setRowCount(0);
        for (Oyun o : filtrelenmis) {
            BufferedImage kucuk = kapakServisi.hemenGetir(o, 36, 50, 8);
            StringBuilder bilgi = new StringBuilder();
            if (o.isFavori()) bilgi.append("[Favori]  ");
            if (!o.getDurumEtiket().isEmpty()) bilgi.append(o.getDurumEtiket()).append("  ·  ");
            if (o.getPuan() > 0) bilgi.append(o.getPuan()).append("/10  ·  ");
            bilgi.append(diskteYukluMu(o) ? "Yüklü" : "Kütüphanede");
            if (o.getNotlar() != null && !o.getNotlar().isBlank()) {
                bilgi.append("  ·  ").append(o.getNotlar().trim());
            }
            tabloModel.addRow(new Object[]{
                    kucuk == null ? null : new ImageIcon(kucuk),
                    o.getAd(),
                    o.getPlatform(),
                    bilgi.toString(),
                    Tema.sureYaz(o.getToplamSureDk())
            });
        }
    }

    private void siralaFiltrelenmis() {
        switch (aktifSiralama) {
            case FAVORILER_USTTE:
                filtrelenmis.sort(Comparator.comparing(Oyun::isFavori).reversed()
                        .thenComparingInt(Oyun::getToplamSureDk).reversed()
                        .thenComparing(o -> o.getAd().toLowerCase(Locale.ENGLISH)));
                break;
            case PUAN_AZALAN:
                filtrelenmis.sort(Comparator.comparingInt(Oyun::getPuan).reversed()
                        .thenComparing(Oyun::isFavori).reversed()
                        .thenComparing(o -> o.getAd().toLowerCase(Locale.ENGLISH)));
                break;
            case SURE_AZALAN:
                filtrelenmis.sort(Comparator.comparingInt(Oyun::getToplamSureDk).reversed()
                        .thenComparing(o -> o.getAd().toLowerCase(Locale.ENGLISH)));
                break;
            case SURE_ARTAN:
                filtrelenmis.sort(Comparator.comparingInt(Oyun::getToplamSureDk)
                        .thenComparing(o -> o.getAd().toLowerCase(Locale.ENGLISH)));
                break;
            case HIC_OYNANMAYANLAR:
                filtrelenmis.sort(Comparator.comparing((Oyun o) -> o.getToplamSureDk() > 0)
                        .thenComparingInt(Oyun::getToplamSureDk)
                        .thenComparing(o -> o.getAd().toLowerCase(Locale.ENGLISH)));
                break;
            case AD_ARTAN:
                filtrelenmis.sort(Comparator.comparing(o -> o.getAd().toLowerCase(Locale.ENGLISH)));
                break;
            case AD_AZALAN:
                filtrelenmis.sort(Comparator.comparing((Oyun o) -> o.getAd().toLowerCase(Locale.ENGLISH)).reversed());
                break;
            case VARSAYILAN:
            default:
                break;
        }
    }

    private void arkaPlanKapaklariBaslat() {
        for (Oyun o : tumOyunlar) {
            kapakServisi.arkaPlandaHazirla(o, KART_W, KART_H, 18,
                    (oyun, kapakYolu) -> {
                        if (veritabaniBagli && oyun.getId() > 0) {
                            try {
                                dao.kapakGuncelle(oyun.getId(), kapakYolu);
                            } catch (SQLException ignored) {
                            }
                        }
                    },
                    () -> {
                        if (o == seciliOyun) {
                            Tema.oyunaGoreGuncelle(seciliOyun);
                        }
                        posterIzgara.repaint();
                        tablo.repaint();
                    });
        }
    }

    private void kutuphaneyiOtomatikCek(boolean sessiz) {
        btnTara.setEnabled(false);
        btnTara.setText("Taranıyor...");
        lblDurum.setText("Steam, Epic ve Riot kütüphaneleri taranıyor...");
        lblDurum.setForeground(Tema.VURGU);

        List<Oyun> mevcutKopya = new ArrayList<>(tumOyunlar);
        new SwingWorker<int[], Void>() {
            private List<Oyun> yeniBulunanlar = new ArrayList<>();

            @Override
            protected int[] doInBackground() throws Exception {
                List<Oyun> tarananlar = OyunTarayici.tumunuTara();
                yeniBulunanlar = OyunTarayici.yeniOyunlariBul(mevcutKopya, tarananlar);
                Map<Integer, Integer> sureFarklari = OyunTarayici.guncelSureleriBul(mevcutKopya, tarananlar);
                int eklenen = 0;
                int sureGuncellenen = 0;
                if (veritabaniBagli) {
                    for (Oyun y : yeniBulunanlar) {
                        dao.ekle(y);
                        eklenen++;
                    }
                    for (Map.Entry<Integer, Integer> g : sureFarklari.entrySet()) {
                        dao.sureGuncelle(g.getKey(), g.getValue());
                        sureGuncellenen++;
                    }
                } else {
                    eklenen = yeniBulunanlar.size();
                }
                return new int[]{eklenen, sureGuncellenen};
            }

            @Override
            protected void done() {
                btnTara.setEnabled(true);
                btnTara.setText("Steam · Epic · Riot Çek");
                try {
                    int[] sonuc = get();
                    int eklenen = sonuc[0];
                    int sureGuncellenen = sonuc[1];
                    if (veritabaniBagli) {
                        yenile(false);
                    } else {
                        tumOyunlar.addAll(yeniBulunanlar);
                        istatistikleriGuncelle();
                        filtreUygula();
                        arkaPlanKapaklariBaslat();
                    }
                    if (eklenen > 0 && sureGuncellenen > 0) {
                        lblDurum.setText("✔ " + eklenen + " yeni oyun eklendi, " + sureGuncellenen + " oyunun süresi güncellendi!");
                        lblDurum.setForeground(Tema.BASARI);
                    } else if (eklenen > 0) {
                        lblDurum.setText("✔ " + eklenen + " oyun Steam, Epic ve Riot kütüphanenden eklendi!");
                        lblDurum.setForeground(Tema.BASARI);
                    } else if (sureGuncellenen > 0) {
                        lblDurum.setText("✔ " + sureGuncellenen + " oyunun oynama süresi güncellendi!");
                        lblDurum.setForeground(Tema.BASARI);
                    } else if (!sessiz) {
                        lblDurum.setText("Kütüphanen zaten güncel (" + tumOyunlar.size() + " oyun).");
                        lblDurum.setForeground(Tema.SOLUK);
                    }
                } catch (Exception ex) {
                    lblDurum.setText("Tarama hatası: " + ex.getMessage());
                    lblDurum.setForeground(Tema.TEHLIKE);
                }
            }
        }.execute();
    }

    private static boolean diskteYukluMu(Oyun o) {
        String yol = o.getExeYolu();
        if (yol == null || yol.isBlank()) return false;
        if (yol.startsWith("riot://launch/")) {
            return OyunKlasorBulucu.otomatikBul(yol) != null;
        }
        if (yol.startsWith("steam://") || yol.startsWith("com.epicgames.launcher://")) return false;
        return new File(yol).exists();
    }

    private void oyunSec(Oyun oyun) {
        seciliOyun = oyun;
        Tema.oyunaGoreGuncelle(oyun);
        posterIzgara.repaint();
    }

    private Oyun seciliGetirUyarili() {
        if (seciliOyun == null) {
            JOptionPane.showMessageDialog(this, "Önce bir oyun posteri seçin.",
                    "Seçim yok", JOptionPane.INFORMATION_MESSAGE);
            return null;
        }
        return seciliOyun;
    }

    private void ekle() {
        OyunDialog d = new OyunDialog(sahip, null);
        d.setVisible(true);
        Oyun yeni = d.getSonuc();
        if (yeni == null) return;
        if (veritabaniBagli) {
            try {
                dao.ekle(yeni);
                yenile(false);
            } catch (SQLException ex) {
                hata("Oyun eklenemedi:\n" + ex.getMessage());
            }
        } else {
            tumOyunlar.add(0, yeni);
            seciliOyun = yeni;
            Tema.oyunaGoreGuncelle(yeni);
            istatistikleriGuncelle();
            filtreUygula();
            arkaPlanKapaklariBaslat();
        }
    }

    private void duzenle() {
        Oyun secili = seciliGetirUyarili();
        if (secili == null) return;
        OyunDialog d = new OyunDialog(sahip, secili);
        d.setVisible(true);
        Oyun guncel = d.getSonuc();
        if (guncel == null) return;
        kapakServisi.onbellekTemizle(guncel);
        if (veritabaniBagli && guncel.getId() > 0) {
            try {
                dao.guncelle(guncel);
                yenile(false);
                Tema.oyunaGoreGuncelle(seciliOyun);
            } catch (SQLException ex) {
                hata("Oyun güncellenemedi:\n" + ex.getMessage());
            }
        } else {
            int idx = tumOyunlar.indexOf(secili);
            if (idx >= 0) tumOyunlar.set(idx, guncel);
            seciliOyun = guncel;
            Tema.oyunaGoreGuncelle(guncel);
            filtreUygula();
            arkaPlanKapaklariBaslat();
        }
    }

    private void sil() {
        Oyun secili = seciliGetirUyarili();
        if (secili == null) return;
        int cevap = JOptionPane.showConfirmDialog(this,
                "\"" + secili.getAd() + "\" kütüphaneden kaldırılsın mı?\nBu oyunun save yedekleri ve Türkçe yama kayıtları da silinir.",
                "Silme onayı", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (cevap != JOptionPane.YES_OPTION) return;
        if (veritabaniBagli && secili.getId() > 0) {
            try {
                dao.sil(secili.getId());
                seciliOyun = null;
                yenile(false);
            } catch (SQLException ex) {
                hata("Oyun silinemedi:\n" + ex.getMessage());
            }
        } else {
            tumOyunlar.remove(secili);
            seciliOyun = null;
            istatistikleriGuncelle();
            filtreUygula();
        }
    }

    public List<Oyun> getTumOyunlar() {
        return new ArrayList<>(tumOyunlar);
    }

    public void baslatOyunDisardan(Oyun oyun) {
        if (oyun != null) baslatOyun(oyun);
    }

    private void neOynasamAc() {
        OyunSeciciDialog d = new OyunSeciciDialog(sahip, tumOyunlar, this::baslatOyun);
        d.setVisible(true);
    }

    private void raporDisaAktar() {
        Object[] secenekler = {"HTML Raporu (Tarayıcıda Aç)", "CSV Tablosu (Excel)", "İptal"};
        int secim = JOptionPane.showOptionDialog(this,
                "Kütüphane, oynama süreleri, puanlar ve disk analizini hangi biçimde dışa aktarmak istersin?",
                "Rapor Dışa Aktar",
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE,
                null, secenekler, secenekler[0]);
        if (secim != 0 && secim != 1) return;

        boolean htmlMi = (secim == 0);
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle(htmlMi ? "HTML Raporunu Kaydet" : "CSV Dosyasını Kaydet");
        fc.setSelectedFile(new File(System.getProperty("user.home") + "\\Desktop",
                htmlMi ? "Oyun_Merkezi_Raporu.html" : "Oyun_Merkezi_Kutuphane.csv"));
        fc.setFileFilter(new FileNameExtensionFilter(
                htmlMi ? "HTML Raporu (*.html)" : "CSV Dosyası (*.csv)",
                htmlMi ? "html" : "csv"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;

        File secilen = fc.getSelectedFile();
        String ad = secilen.getAbsolutePath();
        if (htmlMi && !ad.toLowerCase(Locale.ENGLISH).endsWith(".html")) secilen = new File(ad + ".html");
        if (!htmlMi && !ad.toLowerCase(Locale.ENGLISH).endsWith(".csv")) secilen = new File(ad + ".csv");
        Path hedef = secilen.toPath();

        lblDurum.setText("Rapor oluşturuluyor...");
        lblDurum.setForeground(Tema.VURGU);
        List<Oyun> kopya = new ArrayList<>(tumOyunlar);

        new SwingWorker<Path, Void>() {
            @Override
            protected Path doInBackground() throws Exception {
                if (htmlMi) {
                    DiskAnalizServisi.AnalizRaporu disk = new DiskAnalizServisi().analizEt(2);
                    return RaporDisaAktarici.htmlRaporOlustur(hedef, kopya, disk);
                }
                return RaporDisaAktarici.csvRaporOlustur(hedef, kopya);
            }

            @Override
            protected void done() {
                try {
                    Path kayit = get();
                    lblDurum.setText("Rapor kaydedildi: " + kayit.getFileName());
                    lblDurum.setForeground(Tema.BASARI);
                    if (htmlMi && Desktop.isDesktopSupported()) {
                        Desktop.getDesktop().browse(kayit.toUri());
                    } else {
                        JOptionPane.showMessageDialog(OyunlarPaneli.this,
                                "Rapor başarıyla kaydedildi:\n" + kayit,
                                "Dışa Aktarma Tamamlandı", JOptionPane.INFORMATION_MESSAGE);
                    }
                } catch (Exception ex) {
                    lblDurum.setText(" ");
                    hata("Rapor oluşturulamadı:\n" + ex.getMessage());
                }
            }
        }.execute();
    }

    private void favoriDegistir(Oyun oyun) {
        if (oyun == null) return;
        boolean yeni = !oyun.isFavori();
        oyun.setFavori(yeni);
        if (veritabaniBagli && oyun.getId() > 0) {
            try {
                dao.favoriGuncelle(oyun.getId(), yeni);
            } catch (SQLException ignored) {
            }
        }
        if ("FAVORI".equals(aktifFiltre) || aktifSiralama == SiralamaModu.FAVORILER_USTTE) {
            filtreUygula();
        } else {
            posterIzgara.repaint();
            tablo.repaint();
        }
    }

    private void durumDegistir(Oyun oyun, String yeniDurum) {
        if (oyun == null) return;
        oyun.setDurum(yeniDurum);
        if (veritabaniBagli && oyun.getId() > 0) {
            try {
                dao.durumGuncelle(oyun.getId(), yeniDurum);
            } catch (SQLException ignored) {
            }
        }
        filtreUygula();
    }

    private void baslat() {
        Oyun secili = seciliGetirUyarili();
        if (secili == null) return;
        baslatOyun(secili);
    }

    private void baslatOyun(Oyun oyun) {
        int anahtar = oyun.getId() > 0 ? oyun.getId() : oyun.getAd().hashCode();
        if (calisanlar.containsKey(anahtar)) {
            JOptionPane.showMessageDialog(this, "\"" + oyun.getAd() + "\" zaten çalışıyor.",
                    "Bilgi", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        calisanlar.put(anahtar, oyun.getAd());
        durumGuncelle();
        posterIzgara.repaint();
        new OyunOturumu(oyun, new OyunOturumu.Dinleyici() {
            @Override
            public void basladi(Oyun o) {
                durumGuncelle();
                posterIzgara.repaint();
            }

            @Override
            public void bitti(Oyun o, int eklenenDk, boolean izlenebildi) {
                calisanlar.remove(anahtar);
                durumGuncelle();
                if (veritabaniBagli) yenile(false);
                else posterIzgara.repaint();
            }

            @Override
            public void basarisiz(Oyun o, String mesaj) {
                calisanlar.remove(anahtar);
                durumGuncelle();
                posterIzgara.repaint();
                hata("\"" + o.getAd() + "\" başlatılamadı:\n" + mesaj);
            }
        }).start();
    }

    private void durumGuncelle() {
        Map<Integer, String> tumAciklar = new HashMap<>(calisanlar);
        tumAciklar.putAll(ArkaPlanSureIzleyici.getir().getAktifOtomatikOyunlar());
        if (tumAciklar.isEmpty()) {
            lblDurum.setText(" ");
        } else {
            String ek = OyunModuServisi.getir().kapatilanUygulamaVarMi() ? "  ·  Oyun Modu Aktif" : "";
            lblDurum.setText("●  " + String.join(", ", tumAciklar.values()) + " çalışıyor" + ek);
            lblDurum.setForeground(Tema.BASARI);
        }
    }

    private void hata(String mesaj) {
        JOptionPane.showMessageDialog(this, mesaj, "Hata", JOptionPane.ERROR_MESSAGE);
    }

    // ======================== RESPONSIVE POSTER KART IZGARASI ========================

    private class PosterIzgara extends JPanel implements Scrollable {
        private final List<PosterKarti> siraliKartlar = new ArrayList<>();

        PosterIzgara() {
            setOpaque(false);
            setLayout(null);
        }

        @Override
        public boolean isOptimizedDrawingEnabled() {
            return false;
        }

        void kartlariKur(List<Oyun> oyunlar) {
            for (PosterKarti eski : siraliKartlar) {
                eski.animasyonuDurdur();
            }
            siraliKartlar.clear();
            removeAll();
            for (Oyun o : oyunlar) {
                PosterKarti k = new PosterKarti(o);
                siraliKartlar.add(k);
                add(k);
            }
            revalidate();
            repaint();
        }

        @Override
        public void doLayout() {
            int n = siraliKartlar.size();
            if (n == 0) return;
            int mevcutW = Math.max(KART_W, getWidth() - DIS_PAY * 2);
            int sutun = Math.max(1, (mevcutW + KART_ARALIK) / (KART_W + KART_ARALIK));
            for (int i = 0; i < n; i++) {
                int r = i / sutun;
                int c = i % sutun;
                int x = DIS_PAY + c * (KART_W + KART_ARALIK);
                int y = DIS_PAY + r * (KART_H + KART_ARALIK);
                siraliKartlar.get(i).setBounds(
                        x - DIS_PAY, y - DIS_PAY,
                        KART_W + DIS_PAY * 2, KART_H + DIS_PAY * 2);
            }
        }

        @Override
        public Dimension getPreferredSize() {
            int n = siraliKartlar.size();
            int ebeveynW = getParent() != null ? getParent().getWidth() : 900;
            if (ebeveynW <= 0) ebeveynW = 900;
            int mevcutW = Math.max(KART_W, ebeveynW - DIS_PAY * 2);
            int sutun = Math.max(1, (mevcutW + KART_ARALIK) / (KART_W + KART_ARALIK));
            int satir = (n + sutun - 1) / sutun;
            int yuk = Math.max(200, satir * (KART_H + KART_ARALIK) + DIS_PAY * 2);
            return new Dimension(ebeveynW, yuk);
        }

        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 28; }
        @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return KART_H + KART_ARALIK; }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }

    private class PosterKarti extends JPanel {
        private final Oyun oyun;
        private boolean uzerinde = false;
        private boolean oynaUzerinde = false;
        private boolean yildizUzerinde = false;

        // 60 FPS 3D kalkma, eğim ve parallax durumu
        private float hoverOrani = 0f;
        private float egimX = 0f, egimY = 0f;
        private float hedefEgimX = 0f, hedefEgimY = 0f;
        private final Timer animasyonTimer;

        private final Rectangle oynaDugmeAlani = new Rectangle(KART_W / 2 - 48, KART_H / 2 - 17, 96, 34);
        private final Rectangle yildizAlani = new Rectangle(KART_W - 34, 8, 26, 26);

        PosterKarti(Oyun oyun) {
            this.oyun = oyun;
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText(ipucuOlustur(oyun));

            animasyonTimer = new Timer(16, e -> animasyonAdimi());

            MouseAdapter fare = new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    uzerinde = true;
                    if (getParent() != null) {
                        getParent().setComponentZOrder(PosterKarti.this, 0);
                    }
                    fareKonumuGuncelle(e.getPoint());
                    if (!animasyonTimer.isRunning()) animasyonTimer.start();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    uzerinde = false;
                    oynaUzerinde = false;
                    yildizUzerinde = false;
                    hedefEgimX = 0f;
                    hedefEgimY = 0f;
                    if (!animasyonTimer.isRunning()) animasyonTimer.start();
                }

                @Override
                public void mouseMoved(MouseEvent e) {
                    fareKonumuGuncelle(e.getPoint());
                    if (!animasyonTimer.isRunning()) animasyonTimer.start();
                }

                @Override
                public void mousePressed(MouseEvent e) {
                    oyunSec(oyun);
                    if (SwingUtilities.isRightMouseButton(e)) {
                        sagTikMenusu().show(PosterKarti.this, e.getX(), e.getY());
                    }
                }

                @Override
                public void mouseClicked(MouseEvent e) {
                    if (SwingUtilities.isLeftMouseButton(e)) {
                        Point p = kartNoktasi(e.getPoint());
                        if (yildizAlani.contains(p)) {
                            favoriDegistir(oyun);
                            return;
                        }
                        if (oynaDugmeAlani.contains(p) || e.getClickCount() == 2) {
                            baslatOyun(oyun);
                        }
                    }
                }
            };
            addMouseListener(fare);
            addMouseMotionListener(fare);
        }

        void animasyonuDurdur() {
            if (animasyonTimer.isRunning()) animasyonTimer.stop();
        }

        private Point kartNoktasi(Point bilesenNoktasi) {
            int px = Math.round(egimX * 5.5f * hoverOrani);
            int py = Math.round(egimY * 4.5f * hoverOrani - 5.5f * hoverOrani);
            return new Point(bilesenNoktasi.x - DIS_PAY - px, bilesenNoktasi.y - DIS_PAY - py);
        }

        private void fareKonumuGuncelle(Point bilesenNoktasi) {
            float kx = (bilesenNoktasi.x - DIS_PAY) / (float) KART_W;
            float ky = (bilesenNoktasi.y - DIS_PAY) / (float) KART_H;
            hedefEgimX = Math.max(-1f, Math.min(1f, (kx - 0.5f) * 2f));
            hedefEgimY = Math.max(-1f, Math.min(1f, (ky - 0.5f) * 2f));

            Point kp = kartNoktasi(bilesenNoktasi);
            oynaUzerinde = oynaDugmeAlani.contains(kp);
            yildizUzerinde = yildizAlani.contains(kp);
        }

        private void animasyonAdimi() {
            float hedefHover = uzerinde ? 1.0f : 0.0f;
            hoverOrani += (hedefHover - hoverOrani) * 0.24f;
            egimX += (hedefEgimX - egimX) * 0.24f;
            egimY += (hedefEgimY - egimY) * 0.24f;

            if (!uzerinde && hoverOrani < 0.008f && Math.abs(egimX) < 0.01f && Math.abs(egimY) < 0.01f) {
                hoverOrani = 0f;
                egimX = 0f;
                egimY = 0f;
                animasyonTimer.stop();
            }
            repaint();
        }

        private String ipucuOlustur(Oyun o) {
            StringBuilder sb = new StringBuilder("<html><b>").append(o.getAd())
                    .append("</b> (").append(o.getPlatform()).append(")");
            if (o.getPuan() > 0) sb.append("<br>Puan: ").append(o.getPuan()).append(" / 10");
            if (!o.getDurumEtiket().isEmpty()) sb.append("<br>Durum: ").append(o.getDurumEtiket());
            if (o.getNotlar() != null && !o.getNotlar().isBlank()) {
                sb.append("<br><i>Not: ").append(o.getNotlar().trim()).append("</i>");
            }
            return sb.append("</html>").toString();
        }

        private JPopupMenu sagTikMenusu() {
            JPopupMenu m = new JPopupMenu();
            JMenuItem miOyna = new JMenuItem("Oyunu Başlat");
            boolean oynanacakta = Oyun.DURUM_OYNANACAK.equals(oyun.getDurum());
            JMenuItem miOynanacakHizli = new JMenuItem(
                    oynanacakta ? "Oynanacaklardan Çıkar" : "Oynanacaklara Kaydet");
            JMenuItem miFavori = new JMenuItem(oyun.isFavori() ? "Favorilerden Çıkar" : "Favorilere Ekle");
            JMenu mDurum = new JMenu("Durum Belirle");
            JMenuItem miOynuyorum = new JMenuItem("Oynuyorum");
            JMenuItem miBitirdim = new JMenuItem("Bitirdim");
            JMenuItem miOynanacak = new JMenuItem("Oynanacak (Backlog)");
            JMenuItem miDurumTemizle = new JMenuItem("Durumu Temizle");
            JMenuItem miYama = new JMenuItem("Türkçe Yama Kur / Yönet");
            JMenuItem miDuzenle = new JMenuItem("Düzenle / Puan & Not Ekle");
            JMenuItem miSil = new JMenuItem("Kütüphaneden Kaldır");

            miOyna.addActionListener(e -> baslatOyun(oyun));
            miOynanacakHizli.addActionListener(e ->
                    durumDegistir(oyun, oynanacakta ? Oyun.DURUM_YOK : Oyun.DURUM_OYNANACAK));
            miFavori.addActionListener(e -> favoriDegistir(oyun));
            miOynuyorum.addActionListener(e -> durumDegistir(oyun, Oyun.DURUM_OYNUYORUM));
            miBitirdim.addActionListener(e -> durumDegistir(oyun, Oyun.DURUM_BITIRDIM));
            miOynanacak.addActionListener(e -> durumDegistir(oyun, Oyun.DURUM_OYNANACAK));
            miDurumTemizle.addActionListener(e -> durumDegistir(oyun, Oyun.DURUM_YOK));
            miYama.addActionListener(e -> {
                oyunSec(oyun);
                if (sahip instanceof AnaPencere) {
                    ((AnaPencere) sahip).turkceYamaSayfasiniAc(oyun);
                }
            });
            miDuzenle.addActionListener(e -> { oyunSec(oyun); duzenle(); });
            miSil.addActionListener(e -> { oyunSec(oyun); sil(); });

            mDurum.add(miOynuyorum);
            mDurum.add(miBitirdim);
            mDurum.add(miOynanacak);
            mDurum.addSeparator();
            mDurum.add(miDurumTemizle);

            m.add(miOyna);
            m.add(miOynanacakHizli);
            m.add(miFavori);
            m.add(mDurum);
            m.add(miYama);
            m.add(miDuzenle);
            m.addSeparator();
            m.add(miSil);
            return m;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

            int w = KART_W;
            int h = KART_H;
            boolean secili = (seciliOyun == oyun);
            int anahtar = oyun.getId() > 0 ? oyun.getId() : oyun.getAd().hashCode();
            boolean calisiyor = calisanlar.containsKey(anahtar)
                    || ArkaPlanSureIzleyici.getir().otomatikCalisiyorMu(oyun.getId());

            BufferedImage poster = kapakServisi.hemenGetir(oyun, w, h, 18);

            g2.translate(DIS_PAY, DIS_PAY);

            // 0) 3D kalkma gölgesi (oyunun kendi baskın kapak renginde yumuşak ortam gölgesi)
            if (hoverOrani > 0.01f) {
                Color kartVurgu = BaskinRenkCikarici.paletCikar(oyun, poster).vurgu;
                int gx = Math.round(-egimX * 6f * hoverOrani);
                int gy = Math.round(4f + 5f * hoverOrani - egimY * 3f * hoverOrani);
                g2.setColor(Tema.alfa(Color.BLACK, Math.round(115 * hoverOrani)));
                g2.fillRoundRect(gx - 2, gy, w + 4, h + 2, 22, 22);
                g2.setColor(Tema.alfa(kartVurgu, Math.round(72 * hoverOrani)));
                g2.fillRoundRect(gx - 4, gy - 1, w + 8, h + 4, 24, 24);

                // 3D öne kalkma + ölçek + perspektif eğim dönüşümü
                double olcek = 1.0 + 0.048 * hoverOrani;
                double yukariKalkma = -5.5 * hoverOrani;
                AffineTransform at = g2.getTransform();
                at.translate(w / 2.0, h / 2.0 + yukariKalkma);
                at.scale(olcek, olcek);
                at.shear(-egimX * 0.030 * hoverOrani, -egimY * 0.022 * hoverOrani);
                at.translate(-w / 2.0, -h / 2.0);
                g2.setTransform(at);
            }

            // 1) Kapak posteri (mevcut görsel birebir korunur, 3D modda hafif karşı-parallax derinliği alır)
            Shape eskiClip = g2.getClip();
            g2.clip(new RoundRectangle2D.Float(0, 0, w, h, 18, 18));
            if (poster != null) {
                int arkaKaymaX = Math.round(-egimX * 2.5f * hoverOrani);
                int arkaKaymaY = Math.round(-egimY * 2.5f * hoverOrani);
                g2.drawImage(poster, arkaKaymaX, arkaKaymaY, null);
            } else {
                g2.setColor(Tema.KART);
                g2.fillRoundRect(0, 0, w, h, 18, 18);
            }

            // 2) Alt sinematik karartma gradyanı (başlık ve süre her posterde net okunur)
            g2.setPaint(new GradientPaint(0, h * 0.50f, new Color(10, 12, 18, 0),
                    0, h, new Color(8, 10, 15, 244)));
            g2.fillRect(0, (int) (h * 0.48f), w, (int) (h * 0.52f) + 2);

            // 2.5) Fareyi takip eden 3D holografik cam ışık yansıması (Specular Glare)
            if (hoverOrani > 0.01f) {
                float isikX = w * (0.5f + egimX * 0.42f);
                float isikY = h * (0.45f + egimY * 0.42f);
                RadialGradientPaint parlama = new RadialGradientPaint(
                        new Point2D.Float(isikX, isikY),
                        Math.max(120f, w * 0.92f),
                        new float[]{0f, 0.42f, 1f},
                        new Color[]{
                                new Color(255, 255, 255, Math.round(64 * hoverOrani)),
                                new Color(255, 255, 255, Math.round(16 * hoverOrani)),
                                new Color(255, 255, 255, 0)
                        });
                g2.setPaint(parlama);
                g2.fillRect(0, 0, w, h);
            }

            // Ön plan katmanı parallax kayması (rozetler ve yazılar posterin önünde süzülür)
            int onX = Math.round(egimX * 3.8f * hoverOrani);
            int onY = Math.round(egimY * 3.2f * hoverOrani);
            g2.translate(onX, onY);

            // 3) Sol üst platform rozeti
            Color plRenk = Tema.platformRengi(oyun.getPlatform());
            g2.setFont(Tema.KUCUK.deriveFont(Font.BOLD, 10.5f));
            FontMetrics pfm = g2.getFontMetrics();
            String plMetin = oyun.getPlatform();
            int rozetW = pfm.stringWidth(plMetin) + 22;
            g2.setColor(new Color(12, 14, 20, 208));
            g2.fillRoundRect(10, 10, rozetW, 22, 11, 11);
            g2.setColor(plRenk);
            g2.fillOval(16, 17, 7, 7);
            g2.setColor(Color.WHITE);
            g2.drawString(plMetin, 27, 25);

            // 4) Sağ üst: Favori yıldızı + Çalışıyor/Yüklü göstergesi
            if (calisiyor) {
                g2.setColor(new Color(16, 185, 129, 230));
                g2.fillRoundRect(w - 68, 10, 58, 22, 11, 11);
                g2.setColor(Color.WHITE);
                g2.drawString("● AÇIK", w - 60, 25);
            } else {
                if (oyun.isFavori() || uzerinde) {
                    g2.setColor(new Color(12, 14, 20, yildizUzerinde ? 235 : 195));
                    g2.fillOval(yildizAlani.x, yildizAlani.y, yildizAlani.width, yildizAlani.height);
                    yildizCiz(g2, yildizAlani.x + yildizAlani.width / 2.0,
                            yildizAlani.y + yildizAlani.height / 2.0, 7.2, 3.3, oyun.isFavori());
                }
                if (diskteYukluMu(oyun)) {
                    int noktaX = (oyun.isFavori() || uzerinde) ? (w - 58) : (w - 30);
                    g2.setColor(new Color(12, 14, 20, 195));
                    g2.fillRoundRect(noktaX, 11, 20, 20, 10, 10);
                    g2.setColor(Tema.BASARI);
                    g2.fillOval(noktaX + 6, 17, 8, 8);
                }
            }

            // 4.5) Durum & Puan mini rozetleri (başlığın hemen üstünde)
            int rozetX = 12;
            int rozetY = h - 66;
            if (oyun.getPuan() > 0) {
                String pTxt = oyun.getPuan() + "/10";
                g2.setFont(Tema.KUCUK.deriveFont(Font.BOLD, 10f));
                int pw = g2.getFontMetrics().stringWidth(pTxt) + 12;
                g2.setColor(new Color(251, 191, 36, 225));
                g2.fillRoundRect(rozetX, rozetY, pw, 18, 9, 9);
                g2.setColor(new Color(20, 20, 24));
                g2.drawString(pTxt, rozetX + 6, rozetY + 13);
                rozetX += pw + 5;
            }
            String dEtiket = oyun.getDurumEtiket();
            if (!dEtiket.isEmpty()) {
                g2.setFont(Tema.KUCUK.deriveFont(Font.BOLD, 10f));
                int dw = g2.getFontMetrics().stringWidth(dEtiket) + 12;
                Color dRenk = Oyun.DURUM_BITIRDIM.equals(oyun.getDurum()) ? new Color(16, 185, 129, 220)
                        : (Oyun.DURUM_OYNUYORUM.equals(oyun.getDurum()) ? new Color(56, 189, 248, 220)
                        : new Color(168, 85, 247, 220));
                g2.setColor(dRenk);
                g2.fillRoundRect(rozetX, rozetY, dw, 18, 9, 9);
                g2.setColor(Color.WHITE);
                g2.drawString(dEtiket, rozetX + 6, rozetY + 13);
            }

            // 5) Alt başlık ve oynama süresi
            g2.setFont(Tema.KALIN.deriveFont(13.5f));
            FontMetrics bfm = g2.getFontMetrics();
            String baslik = kisaltPiksel(oyun.getAd(), bfm, w - 24);
            g2.setColor(Color.WHITE);
            g2.drawString(baslik, 12, h - 30);

            g2.setFont(Tema.KUCUK.deriveFont(11.5f));
            String altBilgi = oyun.getToplamSureDk() > 0
                    ? Tema.sureYaz(oyun.getToplamSureDk())
                    : (diskteYukluMu(oyun) ? "Yüklü · Hazır" : "Kütüphanede");
            g2.setColor(new Color(185, 194, 214));
            g2.drawString(altBilgi, 12, h - 12);

            g2.translate(-onX, -onY);

            // 6) Fare üstündeyken (Hover) en üst 3D katmanda "OYNA" butonu
            if (hoverOrani > 0.05f) {
                g2.setColor(new Color(14, 17, 26, Math.round(78 * hoverOrani)));
                g2.fillRect(0, 0, w, h);

                int btnKaymaX = Math.round(egimX * 6.0f * hoverOrani);
                int btnKaymaY = Math.round(egimY * 5.0f * hoverOrani);
                int bx = oynaDugmeAlani.x + btnKaymaX;
                int by = oynaDugmeAlani.y + btnKaymaY;
                int alfa = Math.min(255, Math.round(255 * hoverOrani));

                // OYNA butonu alt derinlik gölgesi
                g2.setColor(new Color(0, 0, 0, Math.round(110 * hoverOrani)));
                g2.fillRoundRect(bx, by + 4, oynaDugmeAlani.width, oynaDugmeAlani.height, 17, 17);

                g2.setPaint(new GradientPaint(
                        bx, by,
                        Tema.alfa(oynaUzerinde ? Tema.VURGU_IKINCIL : Tema.VURGU, alfa),
                        bx + oynaDugmeAlani.width,
                        by + oynaDugmeAlani.height,
                        Tema.alfa(Tema.VURGU_IKINCIL, alfa)));
                g2.fillRoundRect(bx, by, oynaDugmeAlani.width, oynaDugmeAlani.height, 17, 17);
                g2.setFont(Tema.KALIN.deriveFont(12.5f));
                FontMetrics ofm = g2.getFontMetrics();
                String oynaYazi = diskteYukluMu(oyun) ? "OYNA" : "AÇ";
                int toplamW = 12 + ofm.stringWidth(oynaYazi);
                int basX = bx + (oynaDugmeAlani.width - toplamW) / 2;
                int ortY = by + oynaDugmeAlani.height / 2;
                g2.setColor(new Color(255, 255, 255, alfa));
                int[] px = {basX, basX, basX + 8};
                int[] py = {ortY - 5, ortY + 5, ortY};
                g2.fillPolygon(px, py, 3);
                g2.drawString(oynaYazi, basX + 13, by + 22);
            }

            g2.setClip(eskiClip);

            // 7) Kart kenarlığı (Seçiliyse baskın renkte çift katmanlı neon halka)
            if (secili) {
                g2.setColor(Tema.alfa(Tema.VURGU, 92));
                g2.setStroke(new BasicStroke(4.4f));
                g2.drawRoundRect(1, 1, w - 3, h - 3, 18, 18);
                g2.setColor(Tema.VURGU);
                g2.setStroke(new BasicStroke(2.3f));
                g2.drawRoundRect(1, 1, w - 3, h - 3, 18, 18);
            } else if (hoverOrani > 0.05f) {
                Color kartVurgu = BaskinRenkCikarici.paletCikar(oyun, poster).vurgu;
                g2.setColor(Tema.alfa(kartVurgu, Math.min(230, Math.round(215 * hoverOrani))));
                g2.setStroke(new BasicStroke(1.9f));
                g2.drawRoundRect(1, 1, w - 3, h - 3, 18, 18);
            } else {
                g2.setColor(new Color(255, 255, 255, 22));
                g2.drawRoundRect(0, 0, w - 1, h - 1, 18, 18);
            }

            g2.dispose();
        }

        private void yildizCiz(Graphics2D g2, double cx, double cy, double disR, double icR, boolean dolu) {
            Path2D yildiz = new Path2D.Double();
            for (int i = 0; i < 10; i++) {
                double r = (i % 2 == 0) ? disR : icR;
                double aci = Math.toRadians(-90 + i * 36);
                double x = cx + Math.cos(aci) * r;
                double y = cy + Math.sin(aci) * r;
                if (i == 0) yildiz.moveTo(x, y);
                else yildiz.lineTo(x, y);
            }
            yildiz.closePath();
            if (dolu) {
                g2.setColor(new Color(0xFBBF24));
                g2.fill(yildiz);
            } else {
                g2.setColor(new Color(255, 255, 255, 185));
                g2.setStroke(new BasicStroke(1.3f));
                g2.draw(yildiz);
            }
        }
    }

    private static String kisaltPiksel(String metin, FontMetrics fm, int maxW) {
        if (metin == null) return "";
        if (fm.stringWidth(metin) <= maxW) return metin;
        String s = metin;
        while (s.length() > 1 && fm.stringWidth(s + "…") > maxW) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "…";
    }

    private static class PosterTabloHucre extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
            super.getTableCellRendererComponent(t, "", s, f, r, c);
            setHorizontalAlignment(SwingConstants.CENTER);
            setIcon(v instanceof ImageIcon ? (ImageIcon) v : null);
            return this;
        }
    }

    private static class MetinHucre extends DefaultTableCellRenderer {
        private final int stil;
        private final Color renk;

        MetinHucre(int stil, Color renk) {
            this.stil = stil;
            this.renk = renk;
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
            super.getTableCellRendererComponent(t, v, s, f, r, c);
            setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 14));
            setFont(Tema.NORMAL.deriveFont(stil));
            if (!s && renk != null) setForeground(renk);
            return this;
        }
    }

    private static class PlatformHucre extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
            super.getTableCellRendererComponent(t, v, s, f, r, c);
            setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 14));
            setForeground(Tema.platformRengi(String.valueOf(v)));
            setFont(Tema.KUCUK.deriveFont(Font.BOLD));
            return this;
        }
    }
}
