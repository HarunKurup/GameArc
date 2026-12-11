package gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;

import model.OyunModuUygulamasi;
import servis.DiskAnalizServisi;
import servis.OyunModuServisi;
import servis.OyunModuServisi.CalisanSurecBilgisi;
import servis.OyunModuServisi.SistemRamBilgisi;
import servis.OyunModuServisi.UygulamaSonucu;

public class OyunModuPaneli extends JPanel {
    private final Frame sahip;
    private final OyunModuServisi servis = OyunModuServisi.getir();

    private final JLabel lblSistemRam = new JLabel("-");
    private final JLabel lblSeciliYuk = new JLabel("0 B");
    private final JLabel lblKazanilanRam = new JLabel("Hazır");
    private final RamCubugu ramCubugu = new RamCubugu();

    private final JCheckBox cbOtomatik = new JCheckBox(
            "Oyun başlatılırken seçili uygulamaları otomatik kapat ve oyun kapandığında tekrar aç");
    private final JComboBox<String> cbKapsam = new JComboBox<>(new String[]{
            "Tüm oyunlarda uygula",
            "Sadece ağır oyunlarda uygula (≥ 15 GB)"
    });

    private final JButton btnSimdiTemizle = Dugme.birincil("Şimdi RAM Temizle");
    private final JButton btnGeriAc = Dugme.ikincil("Kapatılanları Geri Aç");

    private final DefaultTableModel tabloModel = new DefaultTableModel(
            new String[]{"Kapat", "Uygulama", "Süreç (.exe)", "Anlık Durum", "RAM Tüketimi"}, 0) {
        @Override
        public Class<?> getColumnClass(int columnIndex) {
            return columnIndex == 0 ? Boolean.class : Object.class;
        }

        @Override
        public boolean isCellEditable(int row, int column) {
            return column == 0;
        }
    };
    private final JTable tablo = new JTable(tabloModel);
    private final JTextArea taGunluk = new JTextArea(4, 20);

    private List<OyunModuUygulamasi> uygulamalar = new ArrayList<>();
    private Map<String, CalisanSurecBilgisi> sonCalisanlar = new HashMap<>();
    private SistemRamBilgisi sonRam = null;
    private long enYuksekSurecRam = 1L;
    private boolean modelGuncelleniyor = false;
    private boolean yenileniyor = false;
    private final Timer canliZamanlayici;

    public OyunModuPaneli(Frame sahip) {
        this.sahip = sahip;
        setOpaque(false);
        setLayout(new BorderLayout(0, 16));
        setBorder(BorderFactory.createEmptyBorder(26, 30, 22, 30));

        cbOtomatik.setSelected(servis.getDao().isOtomatikModAktif());
        cbKapsam.setSelectedIndex(servis.getDao().isSadeceAgirOyunlarda() ? 1 : 0);

        add(ustAlan(), BorderLayout.NORTH);
        add(merkezAlan(), BorderLayout.CENTER);
        add(altAlan(), BorderLayout.SOUTH);

        tabloModel.addTableModelListener(e -> {
            if (modelGuncelleniyor || e.getColumn() != 0) return;
            int r = e.getFirstRow();
            if (r >= 0 && r < uygulamalar.size()) {
                Boolean secili = (Boolean) tabloModel.getValueAt(r, 0);
                OyunModuUygulamasi u = uygulamalar.get(r);
                u.setSecili(Boolean.TRUE.equals(secili));
                servis.getDao().kaydetVeyaGuncelle(u);
                kartlariGuncelle();
            }
        });

        servis.dinleyiciEkle(() -> {
            gunlukGuncelle();
            canliVerileriYenile();
        });

        canliZamanlayici = new Timer(3500, e -> {
            if (isShowing()) {
                canliVerileriYenile();
            }
        });

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                uygulamalariYukleVeYenile();
                canliZamanlayici.start();
            }

            @Override
            public void componentHidden(ComponentEvent e) {
                canliZamanlayici.stop();
            }
        });

        uygulamalariYukleVeYenile();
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
        JLabel baslik = new JLabel("Oyun Modu · Otomatik RAM Temizleyici");
        baslik.setFont(Tema.BASLIK);
        baslik.setForeground(Tema.YAZI);
        JLabel alt = new JLabel("Oyun açılmadan önce seçtiğin arka plan uygulamalarını kapatır, oyun kapandığında otomatik geri açar");
        alt.setFont(Tema.NORMAL);
        alt.setForeground(Tema.SOLUK);
        baslikBlok.add(baslik);
        baslikBlok.add(Box.createVerticalStrut(3));
        baslikBlok.add(alt);

        btnSimdiTemizle.addActionListener(e -> simdiTemizle());
        btnGeriAc.addActionListener(e -> simdiGeriAc());
        btnGeriAc.setEnabled(false);

        JPanel sagAksiyon = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        sagAksiyon.setOpaque(false);
        sagAksiyon.add(btnGeriAc);
        sagAksiyon.add(btnSimdiTemizle);

        JPanel ustBaslik = new JPanel(new BorderLayout());
        ustBaslik.setOpaque(false);
        ustBaslik.add(baslikBlok, BorderLayout.WEST);
        ustBaslik.add(sagAksiyon, BorderLayout.EAST);

        JPanel kartlar = new JPanel(new GridLayout(1, 3, 16, 0));
        kartlar.setOpaque(false);
        kartlar.add(istatistikKarti("FİZİKSEL RAM KULLANIMI", lblSistemRam, () -> Tema.VURGU));
        kartlar.add(istatistikKarti("SEÇİLİ UYGULAMA BELLEK YÜKÜ", lblSeciliYuk, () -> new Color(0xF59E0B)));
        kartlar.add(istatistikKarti("SON BOŞALTILAN RAM", lblKazanilanRam, () -> Tema.BASARI));

        // Otomasyon ayarları + Canlı RAM çubuğu
        YuvarlakPanel ayarKutu = new YuvarlakPanel(() -> Tema.KART, 18);
        ayarKutu.setLayout(new BorderLayout(0, 10));
        ayarKutu.setBorder(BorderFactory.createEmptyBorder(12, 18, 12, 18));

        cbOtomatik.setOpaque(false);
        cbOtomatik.setFont(Tema.KALIN);
        cbOtomatik.setForeground(Tema.YAZI);
        cbOtomatik.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        cbOtomatik.addActionListener(e -> servis.getDao().setOtomatikModAktif(cbOtomatik.isSelected()));

        cbKapsam.setPreferredSize(new Dimension(265, 36));
        cbKapsam.addActionListener(e -> servis.getDao().setSadeceAgirOyunlarda(cbKapsam.getSelectedIndex() == 1));

        JPanel ayarSatiri = new JPanel(new BorderLayout(12, 0));
        ayarSatiri.setOpaque(false);
        ayarSatiri.add(cbOtomatik, BorderLayout.WEST);
        ayarSatiri.add(cbKapsam, BorderLayout.EAST);

        ayarKutu.add(ramCubugu, BorderLayout.NORTH);
        ayarKutu.add(ayarSatiri, BorderLayout.CENTER);

        JPanel orta = new JPanel(new BorderLayout(0, 12));
        orta.setOpaque(false);
        orta.add(kartlar, BorderLayout.NORTH);
        orta.add(ayarKutu, BorderLayout.CENTER);

        JPanel ust = new JPanel(new BorderLayout(0, 14));
        ust.setOpaque(false);
        ust.add(ustBaslik, BorderLayout.NORTH);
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
        deger.setFont(Tema.BASLIK.deriveFont(21f));
        deger.setForeground(Tema.YAZI);
        kart.add(b);
        kart.add(Box.createVerticalStrut(5));
        kart.add(deger);
        return kart;
    }

    private JPanel merkezAlan() {
        tablo.setRowHeight(48);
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

        tablo.getColumnModel().getColumn(0).setMaxWidth(68);
        tablo.getColumnModel().getColumn(0).setPreferredWidth(68);
        tablo.getColumnModel().getColumn(1).setCellRenderer(new MetinHucre(Font.BOLD));
        tablo.getColumnModel().getColumn(2).setCellRenderer(new MetinHucre(Font.PLAIN));
        tablo.getColumnModel().getColumn(3).setCellRenderer(new DurumHucre());
        tablo.getColumnModel().getColumn(4).setCellRenderer(new RamMiktarHucre());

        tablo.getColumnModel().getColumn(1).setPreferredWidth(220);
        tablo.getColumnModel().getColumn(2).setPreferredWidth(150);
        tablo.getColumnModel().getColumn(3).setPreferredWidth(250);
        tablo.getColumnModel().getColumn(4).setPreferredWidth(185);

        JScrollPane kaydirma = new JScrollPane(tablo);
        kaydirma.setBorder(BorderFactory.createEmptyBorder());
        kaydirma.getViewport().setBackground(Tema.YUZEY);

        YuvarlakPanel tabloKutu = new YuvarlakPanel(() -> Tema.YUZEY, 20);
        tabloKutu.setLayout(new BorderLayout());
        tabloKutu.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        tabloKutu.add(kaydirma, BorderLayout.CENTER);

        // Otomasyon günlüğü
        taGunluk.setEditable(false);
        taGunluk.setFont(Tema.KUCUK);
        taGunluk.setBackground(Tema.YUZEY);
        taGunluk.setForeground(Tema.SOLUK);
        taGunluk.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));

        JScrollPane gunlukKaydirma = new JScrollPane(taGunluk);
        gunlukKaydirma.setBorder(BorderFactory.createEmptyBorder());
        gunlukKaydirma.getViewport().setBackground(Tema.YUZEY);
        gunlukKaydirma.setPreferredSize(new Dimension(0, 88));

        YuvarlakPanel gunlukKutu = new YuvarlakPanel(() -> Tema.YUZEY, 16);
        gunlukKutu.setLayout(new BorderLayout());
        JLabel lblGunlukBaslik = new JLabel("OTOMASYON GÜNLÜĞÜ");
        lblGunlukBaslik.setFont(Tema.KUCUK.deriveFont(Font.BOLD, 10.5f));
        lblGunlukBaslik.setForeground(Tema.SOLUK);
        lblGunlukBaslik.setBorder(BorderFactory.createEmptyBorder(8, 14, 0, 14));
        gunlukKutu.add(lblGunlukBaslik, BorderLayout.NORTH);
        gunlukKutu.add(gunlukKaydirma, BorderLayout.CENTER);

        Tema.dinleyiciEkle(() -> {
            tablo.setBackground(Tema.YUZEY);
            tablo.setSelectionBackground(Tema.SECIM);
            baslik.setBackground(Tema.KART);
            kaydirma.getViewport().setBackground(Tema.YUZEY);
            taGunluk.setBackground(Tema.YUZEY);
            gunlukKaydirma.getViewport().setBackground(Tema.YUZEY);
        });

        JPanel alan = new JPanel(new BorderLayout(0, 12));
        alan.setOpaque(false);
        alan.add(tabloKutu, BorderLayout.CENTER);
        alan.add(gunlukKutu, BorderLayout.SOUTH);
        return alan;
    }

    private JPanel altAlan() {
        JButton btnAciktanEkle = Dugme.ikincil("+ Açık Uygulamalardan Ekle");
        JButton btnExeSec = Dugme.ikincil("+ Dosyadan .exe Ekle");
        JButton btnKaldir = Dugme.tehlike("Listeden Kaldır");
        JButton btnYenile = Dugme.ikincil("Bellek Durumunu Yenile");

        btnAciktanEkle.addActionListener(e -> acikUygulamalardanEkle());
        btnExeSec.addActionListener(e -> dosyadanUygulamaEkle());
        btnKaldir.addActionListener(e -> seciliyiListedenKaldir());
        btnYenile.addActionListener(e -> canliVerileriYenile());

        JPanel sol = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        sol.setOpaque(false);
        sol.add(btnAciktanEkle);
        sol.add(btnExeSec);
        sol.add(btnKaldir);

        JPanel sag = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        sag.setOpaque(false);
        sag.add(btnYenile);

        JPanel alt = new JPanel(new BorderLayout());
        alt.setOpaque(false);
        alt.add(sol, BorderLayout.WEST);
        alt.add(sag, BorderLayout.EAST);
        return alt;
    }

    private void uygulamalariYukleVeYenile() {
        uygulamalar = servis.getDao().listele();
        gunlukGuncelle();
        canliVerileriYenile();
    }

    private void gunlukGuncelle() {
        List<String> satirlar = servis.getGunluk();
        taGunluk.setText(String.join("\n", satirlar));
        taGunluk.setCaretPosition(0);
    }

    private void canliVerileriYenile() {
        if (yenileniyor) return;
        yenileniyor = true;

        new SwingWorker<Map<String, CalisanSurecBilgisi>, Void>() {
            private SistemRamBilgisi ram;

            @Override
            protected Map<String, CalisanSurecBilgisi> doInBackground() {
                ram = servis.sistemRamOku();
                return servis.calisanSurecleriTara();
            }

            @Override
            protected void done() {
                yenileniyor = false;
                try {
                    sonRam = ram;
                    sonCalisanlar = get();
                    tabloyuGuncelle();
                    kartlariGuncelle();
                } catch (Exception ignored) {
                }
            }
        }.execute();
    }

    private void tabloyuGuncelle() {
        int seciliSatir = tablo.getSelectedRow();
        modelGuncelleniyor = true;
        try {
            tabloModel.setRowCount(0);
            enYuksekSurecRam = 1L;
            for (OyunModuUygulamasi u : uygulamalar) {
                CalisanSurecBilgisi b = sonCalisanlar.get(norm(u.getSurecAdi()));
                if (b != null && b.toplamRamBayt > enYuksekSurecRam) {
                    enYuksekSurecRam = b.toplamRamBayt;
                }
            }

            for (OyunModuUygulamasi u : uygulamalar) {
                String anahtar = norm(u.getSurecAdi());
                CalisanSurecBilgisi canli = sonCalisanlar.get(anahtar);
                boolean oyunModuKapatti = servis.buOturumdaKapatildiMi(anahtar);

                String durum;
                long ram = 0L;
                if (canli != null) {
                    ram = canli.toplamRamBayt;
                    durum = "● Açık (" + canli.altSurecSayisi + " süreç)";
                    // Açıkken tam .exe yolunu otomatik öğren
                    if (canli.exeYolu != null && (u.getBaslatmaKomutu() == null || u.getBaslatmaKomutu().isBlank())) {
                        u.setBaslatmaKomutu(canli.exeYolu);
                        servis.getDao().kaydetVeyaGuncelle(u);
                    }
                } else if (oyunModuKapatti) {
                    durum = "• Oyun Modu Kapattı (Geri Açılacak)";
                } else {
                    durum = "Kapalı";
                }

                tabloModel.addRow(new Object[]{
                        u.isSecili(),
                        u.getAd(),
                        u.getSurecAdi(),
                        durum,
                        ram
                });
            }
        } finally {
            modelGuncelleniyor = false;
        }
        if (seciliSatir >= 0 && seciliSatir < tablo.getRowCount()) {
            tablo.setRowSelectionInterval(seciliSatir, seciliSatir);
        }
    }

    private void kartlariGuncelle() {
        if (sonRam != null) {
            lblSistemRam.setText(DiskAnalizServisi.boyutBicimle(sonRam.kullanilanBayt)
                    + " / " + DiskAnalizServisi.boyutBicimle(sonRam.toplamBayt)
                    + "  (%" + sonRam.kullanimYuzdesi + ")");
        }

        long seciliRam = 0L;
        int acikSeciliSayisi = 0;
        for (OyunModuUygulamasi u : uygulamalar) {
            if (!u.isSecili()) continue;
            CalisanSurecBilgisi c = sonCalisanlar.get(norm(u.getSurecAdi()));
            if (c != null) {
                seciliRam += c.toplamRamBayt;
                acikSeciliSayisi++;
            }
        }
        lblSeciliYuk.setText(DiskAnalizServisi.boyutBicimle(seciliRam)
                + "  (" + acikSeciliSayisi + " açık)");

        long kazanilan = servis.getSonKazanilanRamBayt();
        lblKazanilanRam.setText(kazanilan > 0
                ? (DiskAnalizServisi.boyutBicimle(kazanilan) + " Boşaltıldı")
                : "Hazır");

        btnGeriAc.setEnabled(servis.kapatilanUygulamaVarMi());
        ramCubugu.repaint();
    }

    private void simdiTemizle() {
        btnSimdiTemizle.setEnabled(false);
        btnSimdiTemizle.setText("Temizleniyor...");
        new SwingWorker<UygulamaSonucu, Void>() {
            @Override
            protected UygulamaSonucu doInBackground() {
                return servis.oyunOncesiUygula(null, true);
            }

            @Override
            protected void done() {
                btnSimdiTemizle.setEnabled(true);
                btnSimdiTemizle.setText("Şimdi RAM Temizle");
                try {
                    UygulamaSonucu s = get();
                    canliVerileriYenile();
                    if (s.kapatilanAdlar.isEmpty()) {
                        JOptionPane.showMessageDialog(OyunModuPaneli.this,
                                "Seçili arka plan uygulamalarından şu anda açık olan bulunamadı.",
                                "Oyun Modu", JOptionPane.INFORMATION_MESSAGE);
                    }
                } catch (Exception ignored) {
                }
            }
        }.execute();
    }

    private void simdiGeriAc() {
        btnGeriAc.setEnabled(false);
        new SwingWorker<List<String>, Void>() {
            @Override
            protected List<String> doInBackground() {
                return servis.kapatilanlariGeriAc("Manuel geri açma");
            }

            @Override
            protected void done() {
                canliVerileriYenile();
            }
        }.execute();
    }

    private void acikUygulamalardanEkle() {
        List<CalisanSurecBilgisi> adaylar = servis.eklenebilirAcikUygulamalar();
        if (adaylar.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Eklenebilecek açık kullanıcı uygulaması bulunamadı.",
                    "Bilgi", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        DefaultListModel<CalisanSurecBilgisi> lm = new DefaultListModel<>();
        for (CalisanSurecBilgisi b : adaylar) {
            boolean zatenVar = uygulamalar.stream()
                    .anyMatch(u -> norm(u.getSurecAdi()).equals(norm(b.surecAdi)));
            if (!zatenVar) lm.addElement(b);
        }

        if (lm.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Şu anda çalışan uygun uygulamaların tümü zaten listede.",
                    "Bilgi", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        JList<CalisanSurecBilgisi> liste = new JList<>(lm);
        liste.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        liste.setBackground(Tema.KART);
        liste.setForeground(Tema.YAZI);
        liste.setFont(Tema.NORMAL);
        liste.setFixedCellHeight(34);
        liste.setCellRenderer((l, val, idx, sel, foc) -> {
            JLabel lbl = new JLabel(String.format("  %s  (%s)   —   %s RAM",
                    val.gorunenAd, val.surecAdi, DiskAnalizServisi.boyutBicimle(val.toplamRamBayt)));
            lbl.setOpaque(true);
            lbl.setFont(Tema.NORMAL);
            lbl.setBackground(sel ? Tema.VURGU : Tema.KART);
            lbl.setForeground(sel ? Color.WHITE : Tema.YAZI);
            return lbl;
        });

        JDialog d = new JDialog(sahip, "Açık Uygulamalardan Seç", true);
        JPanel kok = new JPanel(new BorderLayout(12, 14));
        kok.setBackground(Tema.YUZEY);
        kok.setBorder(BorderFactory.createEmptyBorder(18, 20, 16, 20));

        JLabel aciklama = new JLabel("Oyun açılırken otomatik kapatılmasını istediğin uygulamaları seç:");
        aciklama.setFont(Tema.KALIN);
        aciklama.setForeground(Tema.YAZI);
        kok.add(aciklama, BorderLayout.NORTH);

        JScrollPane sp = new JScrollPane(liste);
        sp.setPreferredSize(new Dimension(470, 280));
        sp.setBorder(BorderFactory.createEmptyBorder());
        kok.add(sp, BorderLayout.CENTER);

        JButton btnEkle = Dugme.birincil("Seçilenleri Ekle");
        JButton btnIptal = Dugme.ikincil("İptal");
        btnEkle.addActionListener(e -> {
            for (CalisanSurecBilgisi secilen : liste.getSelectedValuesList()) {
                OyunModuUygulamasi yeni = new OyunModuUygulamasi(
                        0, secilen.gorunenAd, secilen.surecAdi, secilen.exeYolu, true);
                servis.getDao().kaydetVeyaGuncelle(yeni);
            }
            d.dispose();
            uygulamalariYukleVeYenile();
        });
        btnIptal.addActionListener(e -> d.dispose());

        JPanel alt = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        alt.setOpaque(false);
        alt.add(btnIptal);
        alt.add(btnEkle);
        kok.add(alt, BorderLayout.SOUTH);

        d.setContentPane(kok);
        d.pack();
        d.setLocationRelativeTo(sahip);
        d.setVisible(true);
    }

    private void dosyadanUygulamaEkle() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Kapatılıp Geri Açılacak Uygulamayı (.exe) Seçin");
        fc.setFileFilter(new FileNameExtensionFilter("Uygulama (.exe)", "exe"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;

        File f = fc.getSelectedFile();
        String surecAdi = f.getName();
        if (OyunModuServisi.korumaliSurecMi(surecAdi)) {
            JOptionPane.showMessageDialog(this,
                    "\"" + surecAdi + "\" korumalı bir sistem veya oyun başlatıcı sürecidir; listeye eklenemez.",
                    "Korumalı Süreç", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String ad = OyunModuServisi.guzelUygulamaAdi(surecAdi);
        OyunModuUygulamasi yeni = new OyunModuUygulamasi(0, ad, surecAdi, f.getAbsolutePath(), true);
        servis.getDao().kaydetVeyaGuncelle(yeni);
        uygulamalariYukleVeYenile();
    }

    private void seciliyiListedenKaldir() {
        int r = tablo.getSelectedRow();
        if (r < 0 || r >= uygulamalar.size()) {
            JOptionPane.showMessageDialog(this, "Önce listeden bir uygulama seçin.",
                    "Seçim yok", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        OyunModuUygulamasi u = uygulamalar.get(r);
        servis.getDao().sil(u.getSurecAdi());
        uygulamalariYukleVeYenile();
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ENGLISH);
    }

    // ======================== CANLI SİSTEM RAM ÇUBUĞU ========================

    private class RamCubugu extends JPanel {
        RamCubugu() {
            setOpaque(false);
            setPreferredSize(new Dimension(0, 16));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = 12;

            g2.setColor(Tema.ARKA);
            g2.fillRoundRect(0, 2, w, h, 10, 10);

            if (sonRam != null) {
                int doluW = Math.max(8, (int) Math.round(w * (sonRam.kullanimYuzdesi / 100.0)));
                g2.setPaint(new GradientPaint(0, 0, Tema.VURGU, doluW, 0, Tema.VURGU_IKINCIL));
                g2.fillRoundRect(0, 2, Math.min(w, doluW), h, 10, 10);
            }
            g2.dispose();
        }
    }

    // ======================== TABLO HÜCRE RENDERER'LARI ========================

    private static class MetinHucre extends DefaultTableCellRenderer {
        private final int stil;
        MetinHucre(int stil) { this.stil = stil; }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
            super.getTableCellRendererComponent(t, v, s, f, r, c);
            setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 14));
            setFont(Tema.NORMAL.deriveFont(stil));
            if (!s) setForeground(stil == Font.BOLD ? Tema.YAZI : Tema.SOLUK);
            return this;
        }
    }

    private static class DurumHucre extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
            super.getTableCellRendererComponent(t, v, s, f, r, c);
            setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 14));
            setFont(Tema.KUCUK.deriveFont(Font.BOLD));
            String m = String.valueOf(v);
            if (m.startsWith("●")) setForeground(Tema.BASARI);
            else if (m.startsWith("•")) setForeground(new Color(0xF59E0B));
            else if (!s) setForeground(Tema.SOLUK);
            return this;
        }
    }

    private class RamMiktarHucre extends DefaultTableCellRenderer {
        private long bayt = 0L;

        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
            bayt = (v instanceof Long) ? (Long) v : 0L;
            String yazi = bayt > 0 ? DiskAnalizServisi.boyutBicimle(bayt) : "-";
            super.getTableCellRendererComponent(t, yazi, s, f, r, c);
            setHorizontalAlignment(SwingConstants.RIGHT);
            setBorder(BorderFactory.createEmptyBorder(0, 12, 8, 16));
            setFont(Tema.KALIN);
            if (!s) setForeground(bayt > 0 ? Tema.YAZI : Tema.SOLUK);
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
                double oran = Math.min(1.0, Math.max(0.06, bayt / (double) Math.max(1L, enYuksekSurecRam)));
                int dolu = Math.max(4, (int) Math.round(w * oran));
                g2.setColor(Tema.VURGU);
                g2.fillRoundRect(12, y, dolu, 4, 4, 4);
            }
            g2.dispose();
        }
    }
}
