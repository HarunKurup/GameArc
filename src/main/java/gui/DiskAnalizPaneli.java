package gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JToggleButton;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;

import servis.DiskAnalizServisi;
import servis.DiskAnalizServisi.AnalizRaporu;
import servis.DiskAnalizServisi.DepolamaOgesi;
import servis.DiskAnalizServisi.Kategori;
import servis.DiskAnalizServisi.TemizlikSonucu;
import servis.KapakServisi;

public class DiskAnalizPaneli extends JPanel {
    private static final DateTimeFormatter TARIH = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final DiskAnalizServisi servis = new DiskAnalizServisi();

    private final JLabel lblOyunBoyut = new JLabel("0 B");
    private final JLabel lblYedekBoyut = new JLabel("0 B");
    private final JLabel lblTemizlenebilir = new JLabel("0 B");
    private final JLabel lblSurucuBilgi = new JLabel("Disk taranıyor...");
    private final JLabel lblAltDurum = new JLabel(" ");

    private final JButton btnYenile = Dugme.ikincil("Diski Yeniden Tara");
    private final JButton btnTekTikTemizle = Dugme.birincil("Kullanılmayan Eski Yedekleri Temizle");
    private final JButton btnSeciliSil = Dugme.tehlike("Seçili Yedeği Sil");
    private final JButton btnKlasorAc = Dugme.ikincil("Klasörü Aç");

    private final JComboBox<String> cbKoru = new JComboBox<>(new String[]{
            "Her oyunun son 1 yedeğini koru",
            "Her oyunun son 2 yedeğini koru",
            "Her oyunun son 3 yedeğini koru"
    });

    private final DepolamaCubugu depolamaCubugu = new DepolamaCubugu();

    private final DefaultTableModel tabloModel = new DefaultTableModel(
            new String[]{"", "Ad / Kayıt", "Tür", "Durum", "Tarih", "Kapladığı Alan"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable tablo = new JTable(tabloModel);

    private AnalizRaporu sonRapor;
    private List<DepolamaOgesi> gosterilenler = new ArrayList<>();
    private String aktifFiltre = "TUMU";
    private long enBuyukOgeBayt = 1L;
    private boolean taraniyor = false;

    public DiskAnalizPaneli(Frame sahip) {
        setOpaque(false);
        setLayout(new BorderLayout(0, 16));
        setBorder(BorderFactory.createEmptyBorder(26, 30, 22, 30));

        cbKoru.setSelectedIndex(1); // Varsayılan: son 2 yedek korunsun
        cbKoru.addActionListener(e -> taramayiBaslat());

        add(ustAlan(), BorderLayout.NORTH);
        add(merkezAlan(), BorderLayout.CENTER);
        add(altAlan(), BorderLayout.SOUTH);

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                taramayiBaslat();
            }
        });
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
        JLabel baslik = new JLabel("Disk Alanı Analizörü");
        baslik.setFont(Tema.BASLIK);
        baslik.setForeground(Tema.YAZI);
        JLabel alt = new JLabel("Yüklü oyunların ve alınan save/yama yedeklerinin disk kullanımını analiz et, eski yedekleri temizle");
        alt.setFont(Tema.NORMAL);
        alt.setForeground(Tema.SOLUK);
        baslikBlok.add(baslik);
        baslikBlok.add(Box.createVerticalStrut(3));
        baslikBlok.add(alt);

        btnYenile.addActionListener(e -> taramayiBaslat());
        JPanel sag = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 6));
        sag.setOpaque(false);
        sag.add(btnYenile);

        JPanel ustSatir = new JPanel(new BorderLayout());
        ustSatir.setOpaque(false);
        ustSatir.add(baslikBlok, BorderLayout.WEST);
        ustSatir.add(sag, BorderLayout.EAST);

        JPanel kartlar = new JPanel(new GridLayout(1, 3, 16, 0));
        kartlar.setOpaque(false);
        kartlar.add(istatistikKarti("YÜKLÜ OYUNLAR TOPLAMI", lblOyunBoyut, () -> Tema.VURGU));
        kartlar.add(istatistikKarti("YAMA & SAVE YEDEKLERİ", lblYedekBoyut, () -> new Color(0x38BDF8)));
        kartlar.add(istatistikKarti("TEK TIKLA AÇILABİLECEK ALAN", lblTemizlenebilir, () -> Tema.BASARI));

        YuvarlakPanel cubukKutu = new YuvarlakPanel(() -> Tema.KART, 18);
        cubukKutu.setLayout(new BorderLayout(0, 8));
        cubukKutu.setBorder(BorderFactory.createEmptyBorder(12, 18, 12, 18));

        lblSurucuBilgi.setFont(Tema.KUCUK.deriveFont(Font.BOLD));
        lblSurucuBilgi.setForeground(Tema.SOLUK);
        cubukKutu.add(lblSurucuBilgi, BorderLayout.NORTH);
        cubukKutu.add(depolamaCubugu, BorderLayout.CENTER);

        JPanel orta = new JPanel(new BorderLayout(0, 12));
        orta.setOpaque(false);
        orta.add(kartlar, BorderLayout.NORTH);
        orta.add(cubukKutu, BorderLayout.CENTER);

        JPanel ust = new JPanel(new BorderLayout(0, 14));
        ust.setOpaque(false);
        ust.add(ustSatir, BorderLayout.NORTH);
        ust.add(orta, BorderLayout.CENTER);
        return ust;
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
        kart.setBorder(BorderFactory.createEmptyBorder(14, 20, 14, 18));
        JLabel b = new JLabel(baslik);
        b.setFont(Tema.KUCUK.deriveFont(Font.BOLD, 11f));
        b.setForeground(Tema.SOLUK);
        deger.setFont(Tema.BASLIK.deriveFont(22f));
        deger.setForeground(Tema.YAZI);
        kart.add(b);
        kart.add(Box.createVerticalStrut(5));
        kart.add(deger);
        return kart;
    }

    private JPanel merkezAlan() {
        JPanel filtreSatiri = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        filtreSatiri.setOpaque(false);
        ButtonGroup grup = new ButtonGroup();
        filtreSatiri.add(filtreCipi("En Çok Yer Tutanlar (Tümü)", "TUMU", grup, true));
        filtreSatiri.add(filtreCipi("Yüklü Oyunlar", "OYUN", grup, false));
        filtreSatiri.add(filtreCipi("Save & Yama Yedekleri", "YEDEK", grup, false));
        filtreSatiri.add(filtreCipi("Temizlenebilir Eski Yedekler", "TEMIZ", grup, false));

        tablo.setRowHeight(52);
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

        tablo.getColumnModel().getColumn(0).setMaxWidth(54);
        tablo.getColumnModel().getColumn(0).setPreferredWidth(54);
        tablo.getColumnModel().getColumn(0).setCellRenderer(new IkonHucre());
        tablo.getColumnModel().getColumn(1).setCellRenderer(new StandartHucre(Font.BOLD));
        tablo.getColumnModel().getColumn(2).setCellRenderer(new KategoriHucre());
        tablo.getColumnModel().getColumn(3).setCellRenderer(new DurumHucre());
        tablo.getColumnModel().getColumn(4).setCellRenderer(new StandartHucre(Font.PLAIN));
        tablo.getColumnModel().getColumn(5).setCellRenderer(new BoyutCubuguHucre());

        tablo.getColumnModel().getColumn(1).setPreferredWidth(270);
        tablo.getColumnModel().getColumn(2).setPreferredWidth(135);
        tablo.getColumnModel().getColumn(3).setPreferredWidth(230);
        tablo.getColumnModel().getColumn(4).setPreferredWidth(125);
        tablo.getColumnModel().getColumn(5).setPreferredWidth(185);

        tablo.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                secimGuncelle();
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

        YuvarlakPanel tabloKutu = new YuvarlakPanel(() -> Tema.YUZEY, 20);
        tabloKutu.setLayout(new BorderLayout());
        tabloKutu.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        tabloKutu.add(kaydirma, BorderLayout.CENTER);

        JPanel alan = new JPanel(new BorderLayout(0, 12));
        alan.setOpaque(false);
        alan.add(filtreSatiri, BorderLayout.NORTH);
        alan.add(tabloKutu, BorderLayout.CENTER);
        return alan;
    }

    private JPanel altAlan() {
        cbKoru.setPreferredSize(new Dimension(240, 38));
        btnKlasorAc.addActionListener(e -> seciliKlasorAc());
        btnSeciliSil.addActionListener(e -> seciliYedegiSil());
        btnTekTikTemizle.addActionListener(e -> eskiYedekleriTekTiklaTemizle());
        btnSeciliSil.setEnabled(false);

        JPanel sol = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        sol.setOpaque(false);
        sol.add(cbKoru);
        sol.add(btnKlasorAc);
        sol.add(btnSeciliSil);

        lblAltDurum.setFont(Tema.KALIN);
        lblAltDurum.setForeground(Tema.BASARI);
        JPanel sag = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        sag.setOpaque(false);
        sag.add(lblAltDurum);
        sag.add(btnTekTikTemizle);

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
                int w = getWidth();
                int h = getHeight();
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
        b.setMargin(new Insets(7, 14, 7, 14));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setForeground(secili ? Color.WHITE : Tema.SOLUK);
        b.addItemListener(e -> b.setForeground(b.isSelected() ? Color.WHITE : Tema.SOLUK));
        b.addActionListener(e -> {
            aktifFiltre = filtreKod;
            tabloyuDoldur();
        });
        grup.add(b);
        return b;
    }

    public void taramayiBaslat() {
        if (taraniyor) return;
        taraniyor = true;
        btnYenile.setEnabled(false);
        btnYenile.setText("Taranıyor...");
        lblAltDurum.setText("Disk kullanımı hesaplanıyor...");
        lblAltDurum.setForeground(Tema.VURGU);

        int korunacak = cbKoru.getSelectedIndex() + 1;

        new SwingWorker<AnalizRaporu, Void>() {
            @Override
            protected AnalizRaporu doInBackground() {
                return servis.analizEt(korunacak);
            }

            @Override
            protected void done() {
                taraniyor = false;
                btnYenile.setEnabled(true);
                btnYenile.setText("Diski Yeniden Tara");
                try {
                    sonRapor = get();
                    ozetGuncelle();
                    tabloyuDoldur();
                    lblAltDurum.setText(" ");
                } catch (Exception ex) {
                    lblAltDurum.setText("Analiz hatası: " + ex.getMessage());
                    lblAltDurum.setForeground(Tema.TEHLIKE);
                }
            }
        }.execute();
    }

    private void ozetGuncelle() {
        if (sonRapor == null) return;
        lblOyunBoyut.setText(DiskAnalizServisi.boyutBicimle(sonRapor.oyunToplamBayt)
                + "  (" + sonRapor.yukluOyunSayisi + " oyun)");
        long yedekToplam = sonRapor.saveToplamBayt + sonRapor.yamaToplamBayt;
        lblYedekBoyut.setText(DiskAnalizServisi.boyutBicimle(yedekToplam)
                + "  (" + sonRapor.toplamYedekSayisi + " kayıt)");
        lblTemizlenebilir.setText(DiskAnalizServisi.boyutBicimle(sonRapor.temizlenebilirBayt)
                + "  (" + sonRapor.temizlenebilirSayisi + " eski)");

        if (sonRapor.diskToplamBayt > 0) {
            long dolu = Math.max(0L, sonRapor.diskToplamBayt - sonRapor.diskBosBayt);
            lblSurucuBilgi.setText(String.format(
                    "Sürücü (%s)  ·  Toplam: %s  ·  Dolu: %s  ·  Boş Alan: %s",
                    sonRapor.anaSurucuAdi,
                    DiskAnalizServisi.boyutBicimle(sonRapor.diskToplamBayt),
                    DiskAnalizServisi.boyutBicimle(dolu),
                    DiskAnalizServisi.boyutBicimle(sonRapor.diskBosBayt)));
        } else {
            lblSurucuBilgi.setText("Depolama Dağılımı");
        }

        btnTekTikTemizle.setEnabled(sonRapor.temizlenebilirSayisi > 0);
        depolamaCubugu.repaint();
    }

    private void tabloyuDoldur() {
        gosterilenler = new ArrayList<>();
        tabloModel.setRowCount(0);
        if (sonRapor == null) return;

        for (DepolamaOgesi o : sonRapor.ogeler) {
            if ("OYUN".equals(aktifFiltre) && o.kategori != Kategori.YUKLU_OYUN) continue;
            if ("YEDEK".equals(aktifFiltre) && o.kategori == Kategori.YUKLU_OYUN) continue;
            if ("TEMIZ".equals(aktifFiltre) && !o.temizlenebilir) continue;
            gosterilenler.add(o);
        }

        enBuyukOgeBayt = 1L;
        for (DepolamaOgesi o : gosterilenler) {
            if (o.boyutBayt > enBuyukOgeBayt) enBuyukOgeBayt = o.boyutBayt;
        }

        for (DepolamaOgesi o : gosterilenler) {
            ImageIcon ikon = null;
            if (o.oyun != null) {
                BufferedImage img = KapakServisi.getir().hemenGetir(o.oyun, 30, 42, 6);
                if (img != null) ikon = new ImageIcon(img);
            }
            tabloModel.addRow(new Object[]{
                    ikon,
                    o.baslik,
                    o.kategori.getEtiket(),
                    o.durumAciklama,
                    o.tarih != null ? o.tarih.format(TARIH) : "-",
                    o.boyutBayt
            });
        }
        secimGuncelle();
    }

    private DepolamaOgesi seciliOge() {
        int r = tablo.getSelectedRow();
        return (r >= 0 && r < gosterilenler.size()) ? gosterilenler.get(r) : null;
    }

    private void secimGuncelle() {
        DepolamaOgesi s = seciliOge();
        if (s != null && s.oyun != null) {
            Tema.oyunaGoreGuncelle(s.oyun);
        }
        boolean silinebilir = s != null
                && s.kategori != Kategori.YUKLU_OYUN
                && !(s.kategori == Kategori.YAMA_YEDEGI && !s.temizlenebilir);
        btnSeciliSil.setEnabled(silinebilir);
    }

    private void eskiYedekleriTekTiklaTemizle() {
        if (sonRapor == null || sonRapor.temizlenebilirSayisi <= 0) {
            JOptionPane.showMessageDialog(this, "Temizlenecek eski yedek bulunmuyor.",
                    "Disk Temiz", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int onay = JOptionPane.showConfirmDialog(this,
                sonRapor.temizlenebilirSayisi + " adet kullanılmayan eski save/yama yedeği silinecek ve\n"
                        + DiskAnalizServisi.boyutBicimle(sonRapor.temizlenebilirBayt)
                        + " disk alanı açılacak.\n(Oyunların son yedekleri ve aktif Türkçe yamalar korunur.)\n\nDevam edilsin mi?",
                "Tek Tıkla Yedek Temizliği", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (onay != JOptionPane.YES_OPTION) return;

        TemizlikSonucu sonuc = servis.eskiYedekleriTemizle(sonRapor);
        lblAltDurum.setText("✔ " + sonuc.silinenAdet + " eski yedek temizlendi · "
                + DiskAnalizServisi.boyutBicimle(sonuc.kazanilanBayt) + " alan açıldı!");
        lblAltDurum.setForeground(Tema.BASARI);
        taramayiBaslat();
    }

    private void seciliYedegiSil() {
        DepolamaOgesi s = seciliOge();
        if (s == null) return;
        if (s.kategori == Kategori.YUKLU_OYUN) {
            JOptionPane.showMessageDialog(this,
                    "Kurulu oyun dosyaları buradan silinmez; yalnızca save ve yama yedekleri temizlenebilir.",
                    "Bilgi", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int onay = JOptionPane.showConfirmDialog(this,
                "\"" + s.baslik + "\" (" + DiskAnalizServisi.boyutBicimle(s.boyutBayt) + ") kalıcı olarak silinsin mi?",
                "Yedek Silme Onayı", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (onay != JOptionPane.YES_OPTION) return;

        long acilan = servis.tekOgeSil(s);
        if (acilan >= 0) {
            lblAltDurum.setText("✔ Yedek silindi (" + DiskAnalizServisi.boyutBicimle(acilan) + " açıldı)");
            lblAltDurum.setForeground(Tema.BASARI);
            taramayiBaslat();
        }
    }

    private void seciliKlasorAc() {
        DepolamaOgesi s = seciliOge();
        if (s == null || s.yol == null) {
            JOptionPane.showMessageDialog(this, "Önce listeden bir satır seçin.",
                    "Seçim yok", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        try {
            Path hedef = Files.isDirectory(s.yol) ? s.yol : s.yol.getParent();
            if (hedef != null && Files.exists(hedef)) {
                Desktop.getDesktop().open(hedef.toFile());
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Klasör açılamadı:\n" + ex.getMessage(),
                    "Hata", JOptionPane.ERROR_MESSAGE);
        }
    }

    // ======================== GÖRSEL DEPOLAMA DAĞILIM ÇUBUĞU ========================

    private class DepolamaCubugu extends JPanel {
        DepolamaCubugu() {
            setOpaque(false);
            setPreferredSize(new Dimension(0, 40));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int barH = 14;

            g2.setColor(Tema.ARKA);
            g2.fillRoundRect(0, 2, w, barH, 10, 10);

            if (sonRapor != null) {
                long oyun = sonRapor.oyunToplamBayt;
                long korunanYedek = Math.max(0L, (sonRapor.saveToplamBayt + sonRapor.yamaToplamBayt) - sonRapor.temizlenebilirBayt);
                long temizlenebilir = sonRapor.temizlenebilirBayt;
                long digerDolu = sonRapor.diskToplamBayt > 0
                        ? Math.max(0L, (sonRapor.diskToplamBayt - sonRapor.diskBosBayt) - oyun - korunanYedek - temizlenebilir)
                        : 0L;
                long payda = sonRapor.diskToplamBayt > 0
                        ? sonRapor.diskToplamBayt
                        : Math.max(1L, oyun + korunanYedek + temizlenebilir);

                Shape eskiClip = g2.getClip();
                g2.clip(new RoundRectangle2D.Float(0, 2, w, barH, 10, 10));
                int x = 0;
                int wOyun = parcaGenislik(oyun, payda, w);
                g2.setColor(Tema.VURGU);
                g2.fillRect(x, 2, wOyun, barH);
                x += wOyun;

                int wYedek = parcaGenislik(korunanYedek, payda, w);
                g2.setColor(new Color(0x38BDF8));
                g2.fillRect(x, 2, wYedek, barH);
                x += wYedek;

                int wTemiz = parcaGenislik(temizlenebilir, payda, w);
                g2.setColor(new Color(0xF59E0B));
                g2.fillRect(x, 2, wTemiz, barH);
                x += wTemiz;

                if (digerDolu > 0) {
                    int wDiger = parcaGenislik(digerDolu, payda, w);
                    g2.setColor(new Color(255, 255, 255, 34));
                    g2.fillRect(x, 2, wDiger, barH);
                }
                g2.setClip(eskiClip);
            }

            // Alt renk açıklamaları (Legend)
            int ly = 33;
            int lx = 2;
            g2.setFont(Tema.KUCUK.deriveFont(11.5f));
            lx = lejantCiz(g2, lx, ly, Tema.VURGU, "Yüklü Oyunlar");
            lx = lejantCiz(g2, lx, ly, new Color(0x38BDF8), "Korunan Yedekler");
            lx = lejantCiz(g2, lx, ly, new Color(0xF59E0B), "Temizlenebilir Eski Yedekler");
            lejantCiz(g2, lx, ly, new Color(255, 255, 255, 55), "Diğer Disk Kullanımı");

            g2.dispose();
        }

        private int parcaGenislik(long deger, long toplam, int tamGenislik) {
            if (deger <= 0 || toplam <= 0) return 0;
            return Math.max(3, (int) Math.round((deger / (double) toplam) * tamGenislik));
        }

        private int lejantCiz(Graphics2D g2, int x, int y, Color renk, String etiket) {
            g2.setColor(renk);
            g2.fillOval(x, y - 8, 8, 8);
            g2.setColor(Tema.SOLUK);
            g2.drawString(etiket, x + 13, y);
            return x + 13 + g2.getFontMetrics().stringWidth(etiket) + 22;
        }
    }

    // ======================== TABLO HÜCRE RENDERER'LARI ========================

    private static class IkonHucre extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
            super.getTableCellRendererComponent(t, "", s, f, r, c);
            setHorizontalAlignment(SwingConstants.CENTER);
            setIcon(v instanceof ImageIcon ? (ImageIcon) v : null);
            return this;
        }
    }

    private static class StandartHucre extends DefaultTableCellRenderer {
        private final int stil;
        StandartHucre(int stil) { this.stil = stil; }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
            super.getTableCellRendererComponent(t, v, s, f, r, c);
            setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
            setFont(Tema.NORMAL.deriveFont(stil));
            if (!s) setForeground(stil == Font.BOLD ? Tema.YAZI : Tema.SOLUK);
            return this;
        }
    }

    private static class KategoriHucre extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
            super.getTableCellRendererComponent(t, v, s, f, r, c);
            setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
            setFont(Tema.KUCUK.deriveFont(Font.BOLD));
            String metin = String.valueOf(v);
            if (metin.contains("Oyun")) setForeground(Tema.VURGU);
            else if (metin.contains("Save")) setForeground(new Color(0x38BDF8));
            else setForeground(new Color(0xC084FC));
            return this;
        }
    }

    private class DurumHucre extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
            super.getTableCellRendererComponent(t, v, s, f, r, c);
            setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
            setFont(Tema.KUCUK.deriveFont(Font.BOLD));
            if (r >= 0 && r < gosterilenler.size()) {
                DepolamaOgesi o = gosterilenler.get(r);
                setForeground(o.temizlenebilir ? new Color(0xF59E0B) : Tema.BASARI);
            }
            return this;
        }
    }

    private class BoyutCubuguHucre extends DefaultTableCellRenderer {
        private long hucreBayt = 0L;
        private boolean temizlenebilir = false;

        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
            hucreBayt = (v instanceof Long) ? (Long) v : 0L;
            temizlenebilir = (r >= 0 && r < gosterilenler.size()) && gosterilenler.get(r).temizlenebilir;
            super.getTableCellRendererComponent(t, DiskAnalizServisi.boyutBicimle(hucreBayt), s, f, r, c);
            setHorizontalAlignment(SwingConstants.RIGHT);
            setBorder(BorderFactory.createEmptyBorder(0, 12, 10, 16));
            setFont(Tema.KALIN);
            if (!s) setForeground(Tema.YAZI);
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth() - 28;
            int y = getHeight() - 10;
            if (w > 10) {
                g2.setColor(new Color(255, 255, 255, 22));
                g2.fillRoundRect(12, y, w, 4, 4, 4);
                double oran = Math.min(1.0, Math.max(0.04, hucreBayt / (double) Math.max(1L, enBuyukOgeBayt)));
                int dolu = Math.max(4, (int) Math.round(w * oran));
                g2.setColor(temizlenebilir ? new Color(0xF59E0B) : Tema.VURGU);
                g2.fillRoundRect(12, y, dolu, 4, 4, 4);
            }
            g2.dispose();
        }
    }
}
