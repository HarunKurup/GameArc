package gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import dao.OyunDAO;
import model.Oyun;
import servis.KapakServisi;
import servis.OyunArama;
import servis.OyunTarayici;

/**
 * "Oynanacaklar" (Backlog) ekranı: Sonradan oynamak istediğin oyunları ayrı bir listede
 * toplar; istediğin zaman buradan tek tıkla başlatabilir, not ekleyebilir veya oynadıktan
 * sonra "Oynadım / Listeden Kaldır" diyerek listeden silebilirsin.
 */
public class OynanacaklarPaneli extends JPanel {
    private final Frame sahip;
    private final Consumer<Oyun> baslatAksiyonu;
    private final OyunDAO oyunDao = new OyunDAO();

    private final JLabel lblToplam = new JLabel("0");
    private final JLabel lblYukluHazir = new JLabel("0");
    private final JLabel lblBitirilen = new JLabel("0");
    private final JPanel listeAlani = new JPanel();

    private List<Oyun> tumOyunlar = new ArrayList<>();
    private List<Oyun> oynanacaklar = new ArrayList<>();

    public OynanacaklarPaneli(Frame sahip, Consumer<Oyun> baslatAksiyonu) {
        this.sahip = sahip;
        this.baslatAksiyonu = baslatAksiyonu;
        setOpaque(false);
        setLayout(new BorderLayout(0, 18));
        setBorder(BorderFactory.createEmptyBorder(26, 30, 22, 30));

        add(ustAlan(), BorderLayout.NORTH);
        add(merkezAlan(), BorderLayout.CENTER);

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                yenile();
            }
        });

        yenile();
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
        JLabel baslik = new JLabel("Oynanacaklar Listem");
        baslik.setFont(Tema.BASLIK);
        baslik.setForeground(Tema.YAZI);
        JLabel alt = new JLabel("Sonradan oynamak istediğin oyunları buraya ekle; istediğin zaman açıp oyna, bitirdiğinde kaldır");
        alt.setFont(Tema.NORMAL);
        alt.setForeground(Tema.SOLUK);
        baslikBlok.add(baslik);
        baslikBlok.add(Box.createVerticalStrut(3));
        baslikBlok.add(alt);

        JButton btnRastgele = Dugme.ikincil("Rastgele Seç");
        btnRastgele.addActionListener(e -> {
            OyunSeciciDialog d = new OyunSeciciDialog(sahip, oynanacaklar.isEmpty() ? tumOyunlar : oynanacaklar, baslatAksiyonu);
            d.setVisible(true);
        });
        JButton btnEkle = Dugme.birincil("+ Kütüphaneden Oyun Ekle");
        btnEkle.addActionListener(e -> kutuphanedenEkleDialog());

        JPanel sag = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        sag.setOpaque(false);
        sag.add(btnRastgele);
        sag.add(btnEkle);

        JPanel ustBaslik = new JPanel(new BorderLayout());
        ustBaslik.setOpaque(false);
        ustBaslik.add(baslikBlok, BorderLayout.WEST);
        ustBaslik.add(sag, BorderLayout.EAST);

        JPanel kartlar = new JPanel(new GridLayout(1, 3, 16, 0));
        kartlar.setOpaque(false);
        kartlar.add(istatistikKarti("OYNANACAK OYUN", lblToplam, () -> Tema.VURGU));
        kartlar.add(istatistikKarti("YÜKLÜ · OYNAMAYA HAZIR", lblYukluHazir, () -> Tema.BASARI));
        kartlar.add(istatistikKarti("TAMAMLANAN (BİTİRDİM)", lblBitirilen, () -> new Color(0xC084FC)));

        JPanel ust = new JPanel(new BorderLayout(0, 16));
        ust.setOpaque(false);
        ust.add(ustBaslik, BorderLayout.NORTH);
        ust.add(kartlar, BorderLayout.CENTER);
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
        kart.setBorder(BorderFactory.createEmptyBorder(15, 22, 15, 20));
        JLabel b = new JLabel(baslik);
        b.setFont(Tema.KUCUK.deriveFont(Font.BOLD, 11f));
        b.setForeground(Tema.SOLUK);
        deger.setFont(Tema.BASLIK.deriveFont(26f));
        deger.setForeground(Tema.YAZI);
        kart.add(b);
        kart.add(Box.createVerticalStrut(6));
        kart.add(deger);
        return kart;
    }

    private JPanel merkezAlan() {
        listeAlani.setOpaque(false);
        listeAlani.setLayout(new BoxLayout(listeAlani, BoxLayout.Y_AXIS));

        JScrollPane kaydirma = new JScrollPane(listeAlani);
        kaydirma.setBorder(BorderFactory.createEmptyBorder());
        kaydirma.setOpaque(false);
        kaydirma.getViewport().setOpaque(false);
        kaydirma.getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
        kaydirma.getVerticalScrollBar().setUnitIncrement(24);

        JPanel sarmal = new JPanel(new BorderLayout());
        sarmal.setOpaque(false);
        sarmal.add(kaydirma, BorderLayout.CENTER);
        return sarmal;
    }

    public void yenile() {
        try {
            tumOyunlar = oyunDao.listele();
            if (tumOyunlar.isEmpty()) tumOyunlar = OyunTarayici.tumunuTara();
        } catch (SQLException ex) {
            tumOyunlar = OyunTarayici.tumunuTara();
        }

        oynanacaklar = new ArrayList<>();
        int yuklu = 0;
        int bitirilen = 0;
        for (Oyun o : tumOyunlar) {
            if (Oyun.DURUM_OYNANACAK.equals(o.getDurum())) {
                oynanacaklar.add(o);
                if (OyunArama.diskteYukluMu(o)) yuklu++;
            } else if (Oyun.DURUM_BITIRDIM.equals(o.getDurum())) {
                bitirilen++;
            }
        }

        lblToplam.setText(String.valueOf(oynanacaklar.size()));
        lblYukluHazir.setText(String.valueOf(yuklu));
        lblBitirilen.setText(String.valueOf(bitirilen));

        listeAlani.removeAll();
        if (oynanacaklar.isEmpty()) {
            listeAlani.add(bosDurumKarti());
        } else {
            for (Oyun o : oynanacaklar) {
                listeAlani.add(oyunSatirKarti(o));
                listeAlani.add(Box.createVerticalStrut(12));
            }
        }
        listeAlani.add(Box.createVerticalGlue());
        listeAlani.revalidate();
        listeAlani.repaint();
    }

    private JPanel bosDurumKarti() {
        YuvarlakPanel kart = new YuvarlakPanel(() -> Tema.YUZEY, 22);
        kart.setLayout(new BoxLayout(kart, BoxLayout.Y_AXIS));
        kart.setBorder(BorderFactory.createEmptyBorder(48, 32, 48, 32));
        kart.setAlignmentX(LEFT_ALIGNMENT);
        kart.setMaximumSize(new Dimension(Integer.MAX_VALUE, 220));

        JLabel baslik = new JLabel("Oynanacaklar listen şu an boş", SwingConstants.CENTER);
        baslik.setFont(Tema.BASLIK.deriveFont(20f));
        baslik.setForeground(Tema.YAZI);
        baslik.setAlignmentX(CENTER_ALIGNMENT);

        JLabel aciklama = new JLabel(
                "Sonradan oynamak istediğin oyunları yukarıdaki \"+ Kütüphaneden Oyun Ekle\" butonundan veya kütüphanede sağ tıklayarak ekleyebilirsin.",
                SwingConstants.CENTER);
        aciklama.setFont(Tema.NORMAL);
        aciklama.setForeground(Tema.SOLUK);
        aciklama.setAlignmentX(CENTER_ALIGNMENT);

        JButton btnHemenEkle = Dugme.birincil("+ İlk Oyunu Ekle");
        btnHemenEkle.setAlignmentX(CENTER_ALIGNMENT);
        btnHemenEkle.addActionListener(e -> kutuphanedenEkleDialog());

        kart.add(baslik);
        kart.add(Box.createVerticalStrut(8));
        kart.add(aciklama);
        kart.add(Box.createVerticalStrut(18));
        kart.add(btnHemenEkle);
        return kart;
    }

    private JPanel oyunSatirKarti(Oyun oyun) {
        YuvarlakPanel kart = new YuvarlakPanel(() -> Tema.KART, 18);
        kart.setLayout(new BorderLayout(16, 0));
        kart.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 16));
        kart.setAlignmentX(LEFT_ALIGNMENT);
        kart.setMaximumSize(new Dimension(Integer.MAX_VALUE, 108));
        kart.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        kart.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                Tema.oyunaGoreGuncelle(oyun);
            }
        });

        // Sol: Kapak posteri
        BufferedImage poster = KapakServisi.getir().hemenGetir(oyun, 56, 82, 10);
        JLabel lblPoster = new JLabel(poster == null ? null : new ImageIcon(poster));
        lblPoster.setPreferredSize(new Dimension(56, 82));

        // Orta: Oyun bilgileri & kişisel not
        JPanel bilgi = new JPanel();
        bilgi.setOpaque(false);
        bilgi.setLayout(new BoxLayout(bilgi, BoxLayout.Y_AXIS));

        JLabel lblAd = new JLabel(oyun.getAd());
        lblAd.setFont(Tema.BASLIK.deriveFont(17f));
        lblAd.setForeground(Tema.YAZI);

        boolean yuklu = OyunArama.diskteYukluMu(oyun);
        StringBuilder meta = new StringBuilder();
        meta.append(oyun.getPlatform())
                .append("  ·  ").append(yuklu ? "Yüklü · Oynamaya Hazır" : "Kütüphanede")
                .append("  ·  ").append(Tema.sureYaz(oyun.getToplamSureDk()));
        if (oyun.getPuan() > 0) meta.append("  ·  Puan: ").append(oyun.getPuan()).append("/10");

        JLabel lblMeta = new JLabel(meta.toString());
        lblMeta.setFont(Tema.KUCUK.deriveFont(Font.BOLD));
        lblMeta.setForeground(yuklu ? Tema.BASARI : Tema.SOLUK);

        String notMetin = (oyun.getNotlar() != null && !oyun.getNotlar().isBlank())
                ? ("Not: " + oyun.getNotlar().trim())
                : "Not eklenmemiş (sağdan not ekleyebilirsin)";
        JLabel lblNot = new JLabel(notMetin);
        lblNot.setFont(Tema.KUCUK);
        lblNot.setForeground(Tema.SOLUK);

        bilgi.add(Box.createVerticalStrut(4));
        bilgi.add(lblAd);
        bilgi.add(Box.createVerticalStrut(4));
        bilgi.add(lblMeta);
        bilgi.add(Box.createVerticalStrut(5));
        bilgi.add(lblNot);

        // Sağ: Aksiyon butonları (Oyna, Bitirdim, Not, Kaldır)
        JButton btnOyna = Dugme.birincil("Oyna");
        JButton btnBitirdim = Dugme.ikincil("Oynadım / Bitirdim");
        JButton btnNot = Dugme.ikincil("Not");
        JButton btnKaldir = Dugme.tehlike("Listeden Sil");

        btnOyna.addActionListener(e -> {
            Tema.oyunaGoreGuncelle(oyun);
            if (baslatAksiyonu != null) baslatAksiyonu.accept(oyun);
        });
        btnBitirdim.addActionListener(e -> durumKaydet(oyun, Oyun.DURUM_BITIRDIM));
        btnNot.addActionListener(e -> notDuzenle(oyun));
        btnKaldir.addActionListener(e -> durumKaydet(oyun, Oyun.DURUM_YOK));

        JPanel aksiyon = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 22));
        aksiyon.setOpaque(false);
        aksiyon.add(btnOyna);
        aksiyon.add(btnBitirdim);
        aksiyon.add(btnNot);
        aksiyon.add(btnKaldir);

        kart.add(lblPoster, BorderLayout.WEST);
        kart.add(bilgi, BorderLayout.CENTER);
        kart.add(aksiyon, BorderLayout.EAST);
        return kart;
    }

    private void durumKaydet(Oyun oyun, String yeniDurum) {
        oyun.setDurum(yeniDurum);
        if (oyun.getId() > 0) {
            try {
                oyunDao.durumGuncelle(oyun.getId(), yeniDurum);
            } catch (SQLException ex) {
                JOptionPane.showMessageDialog(this, "Durum güncellenemedi:\n" + ex.getMessage(),
                        "Hata", JOptionPane.ERROR_MESSAGE);
                return;
            }
        }
        yenile();
    }

    private void notDuzenle(Oyun oyun) {
        String yeniNot = (String) JOptionPane.showInputDialog(this,
                "\"" + oyun.getAd() + "\" için hatırlatma notu:",
                "Oyun Notu",
                JOptionPane.PLAIN_MESSAGE, null, null,
                oyun.getNotlar() == null ? "" : oyun.getNotlar());
        if (yeniNot == null) return;
        oyun.setNotlar(yeniNot.trim().isEmpty() ? null : yeniNot.trim());
        if (oyun.getId() > 0) {
            try {
                oyunDao.guncelle(oyun);
            } catch (SQLException ignored) {
            }
        }
        yenile();
    }

    private void kutuphanedenEkleDialog() {
        List<Oyun> adaylar = new ArrayList<>();
        for (Oyun o : OyunArama.yukluOlanlariUsteSirala(tumOyunlar)) {
            if (!Oyun.DURUM_OYNANACAK.equals(o.getDurum())) {
                adaylar.add(o);
            }
        }
        if (adaylar.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Kütüphanendeki tüm oyunlar zaten Oynanacaklar listende!",
                    "Bilgi", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        JDialog d = new JDialog(sahip, "Oynanacaklara Oyun Ekle", true);
        JPanel kok = new JPanel(new BorderLayout(0, 12));
        kok.setBackground(Tema.YUZEY);
        kok.setBorder(BorderFactory.createEmptyBorder(18, 20, 16, 20));

        JTextField tfAra = new JTextField();
        tfAra.putClientProperty("JTextField.placeholderText", "Oyun adı yazarak ara... (ör: rdr, witcher, gta)");
        tfAra.setPreferredSize(new Dimension(460, 38));
        tfAra.setFont(Tema.NORMAL);

        DefaultListModel<Oyun> lm = new DefaultListModel<>();
        adaylar.forEach(lm::addElement);

        JList<Oyun> jList = new JList<>(lm);
        jList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        jList.setBackground(Tema.KART);
        jList.setForeground(Tema.YAZI);
        jList.setFixedCellHeight(42);
        jList.setCellRenderer((list, o, idx, sel, foc) -> {
            JLabel lbl = new JLabel();
            lbl.setOpaque(true);
            lbl.setFont(Tema.NORMAL);
            lbl.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
            String ek = OyunArama.diskteYukluMu(o) ? " · Yüklü" : "";
            lbl.setText(o.getAd() + "  (" + o.getPlatform() + ek + ")");
            BufferedImage ik = KapakServisi.getir().hemenGetir(o, 22, 32, 6);
            lbl.setIcon(ik == null ? null : new ImageIcon(ik));
            lbl.setIconTextGap(10);
            lbl.setBackground(sel ? Tema.VURGU : Tema.KART);
            lbl.setForeground(sel ? Color.WHITE : Tema.YAZI);
            return lbl;
        });

        tfAra.getDocument().addDocumentListener(new DocumentListener() {
            private void guncelle() {
                List<Oyun> filtreli = OyunArama.filtrele(adaylar, tfAra.getText());
                lm.clear();
                filtreli.forEach(lm::addElement);
                if (!lm.isEmpty()) jList.setSelectedIndex(0);
            }
            @Override public void insertUpdate(DocumentEvent e) { guncelle(); }
            @Override public void removeUpdate(DocumentEvent e) { guncelle(); }
            @Override public void changedUpdate(DocumentEvent e) { guncelle(); }
        });

        JScrollPane sp = new JScrollPane(jList);
        sp.setPreferredSize(new Dimension(480, 320));
        sp.setBorder(BorderFactory.createEmptyBorder());

        JButton btnKaydet = Dugme.birincil("Oynanacaklara Ekle");
        JButton btnIptal = Dugme.ikincil("İptal");
        btnKaydet.addActionListener(e -> {
            List<Oyun> secilenler = jList.getSelectedValuesList();
            if (secilenler.isEmpty()) {
                JOptionPane.showMessageDialog(d, "Listeden en az bir oyun seçin (Ctrl ile birden fazla seçebilirsin).",
                        "Seçim yok", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            for (Oyun o : secilenler) {
                o.setDurum(Oyun.DURUM_OYNANACAK);
                if (o.getId() > 0) {
                    try { oyunDao.durumGuncelle(o.getId(), Oyun.DURUM_OYNANACAK); } catch (SQLException ignored) {}
                }
            }
            d.dispose();
            yenile();
        });
        btnIptal.addActionListener(e -> d.dispose());

        JPanel alt = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        alt.setOpaque(false);
        alt.add(btnIptal);
        alt.add(btnKaydet);

        JLabel ipucu = new JLabel("Birden fazla oyun seçmek için Ctrl tuşunu basılı tutabilirsin.");
        ipucu.setFont(Tema.KUCUK);
        ipucu.setForeground(Tema.SOLUK);

        JPanel altSatir = new JPanel(new BorderLayout());
        altSatir.setOpaque(false);
        altSatir.add(ipucu, BorderLayout.WEST);
        altSatir.add(alt, BorderLayout.EAST);

        kok.add(tfAra, BorderLayout.NORTH);
        kok.add(sp, BorderLayout.CENTER);
        kok.add(altSatir, BorderLayout.SOUTH);

        d.setContentPane(kok);
        d.pack();
        d.setLocationRelativeTo(sahip);
        d.setVisible(true);
    }
}
