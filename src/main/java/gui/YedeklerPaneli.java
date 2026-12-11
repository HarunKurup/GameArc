package gui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Desktop;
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
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;

import dao.OyunDAO;
import dao.YedekDAO;
import model.Oyun;
import model.SaveYedegi;
import servis.KapakServisi;
import servis.KlasorYedekleme;
import servis.OyunArama;
import servis.OyunTarayici;
import servis.YedekYoneticisi;
import servis.ZipYedekleme;

public class YedeklerPaneli extends JPanel {
    private static final DateTimeFormatter TARIH = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");

    private final Frame sahip;
    private final OyunDAO oyunDao = new OyunDAO();
    private final YedekDAO yedekDao = new YedekDAO();
    private final YedekYoneticisi yonetici = YedekYoneticisi.getir();
    private final JTextField tfOyunAra = new JTextField();
    private final JComboBox<Oyun> cbOyun = new JComboBox<>();
    private final JLabel lblOyunPoster = new JLabel();
    private final JComboBox<String> cbStrateji = new JComboBox<>(new String[]{"Zip arşivi", "Klasör kopyası"});
    private final JCheckBox cbIzle = new JCheckBox("Değişiklik olunca otomatik yedekle");
    private final JLabel lblKlasor = new JLabel(" ");
    private final JLabel lblToplam = new JLabel("0");
    private final JLabel lblSon = new JLabel("-");
    private final JLabel lblDurum = new JLabel("Kapalı");
    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"Sürüm", "Tarih", "Not", "Tür", "Boyut"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable tablo = new JTable(model);
    private List<Oyun> tumOyunlar = new ArrayList<>();
    private List<SaveYedegi> yedekler = new ArrayList<>();
    private boolean yukleniyor;

    public YedeklerPaneli(Frame sahip) {
        this.sahip = sahip;
        setOpaque(false);
        setLayout(new BorderLayout(0, 20));
        setBorder(BorderFactory.createEmptyBorder(28, 32, 26, 32));

        add(ustAlan(), BorderLayout.NORTH);
        add(tabloAlani(), BorderLayout.CENTER);
        add(altAlan(), BorderLayout.SOUTH);

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) { oyunlariYukle(); }
        });
        yonetici.dinleyiciEkle(this::yedekleriYenile);
        oyunlariYukle();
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
        JLabel baslik = new JLabel("Save Yedekleri");
        baslik.setFont(Tema.BASLIK);
        baslik.setForeground(Tema.YAZI);
        JLabel alt = new JLabel("Save dosyalarını güvene al, istediğin sürüme geri dön");
        alt.setFont(Tema.NORMAL);
        alt.setForeground(Tema.SOLUK);
        baslikBlok.add(baslik);
        baslikBlok.add(Box.createVerticalStrut(4));
        baslikBlok.add(alt);

        tfOyunAra.putClientProperty("JTextField.placeholderText", "Oyun adı yazarak bul... (ör: rdr, gta)");
        tfOyunAra.setPreferredSize(new Dimension(235, 42));
        tfOyunAra.setFont(Tema.NORMAL);
        tfOyunAra.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { oyunAramaUygula(); }
            @Override public void removeUpdate(DocumentEvent e) { oyunAramaUygula(); }
            @Override public void changedUpdate(DocumentEvent e) { oyunAramaUygula(); }
        });
        tfOyunAra.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE) tfOyunAra.setText("");
            }
        });

        cbOyun.setPreferredSize(new Dimension(300, 42));
        cbOyun.setMaximumRowCount(14);
        cbOyun.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
                super.getListCellRendererComponent(l, v, i, s, f);
                if (v instanceof Oyun) {
                    Oyun o = (Oyun) v;
                    String ek = OyunArama.diskteYukluMu(o) ? " · ✓ Yüklü" : "";
                    setText(o.getAd() + "  (" + o.getPlatform() + ek + ")");
                    java.awt.image.BufferedImage ik = KapakServisi.getir().hemenGetir(o, 22, 30, 6);
                    setIcon(ik == null ? null : new ImageIcon(ik));
                    setIconTextGap(10);
                } else {
                    setText("Eşleşen oyun bulunamadı");
                    setIcon(null);
                }
                return this;
            }
        });
        cbOyun.addActionListener(e -> {
            if (!yukleniyor) oyunDegisti();
        });

        cbStrateji.setPreferredSize(new Dimension(180, 42));
        cbStrateji.addActionListener(e -> yonetici.setStrateji(
                cbStrateji.getSelectedIndex() == 0 ? new ZipYedekleme() : new KlasorYedekleme()));

        cbIzle.setOpaque(false);
        cbIzle.setForeground(Tema.YAZI);
        cbIzle.setFont(Tema.NORMAL);
        cbIzle.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        cbIzle.addActionListener(e -> izlemeDegisti());

        lblOyunPoster.setPreferredSize(new Dimension(40, 56));

        JPanel secimSatiri = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        secimSatiri.setOpaque(false);
        secimSatiri.add(lblOyunPoster);
        secimSatiri.add(tfOyunAra);
        secimSatiri.add(cbOyun);
        secimSatiri.add(cbStrateji);
        secimSatiri.add(cbIzle);

        lblKlasor.setFont(Tema.KUCUK);
        lblKlasor.setForeground(Tema.SOLUK);
        lblKlasor.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 0));

        JPanel kartlar = new JPanel(new GridLayout(1, 3, 16, 0));
        kartlar.setOpaque(false);
        kartlar.add(istatistikKarti("TOPLAM YEDEK", lblToplam, 28f));
        kartlar.add(istatistikKarti("SON YEDEK", lblSon, 20f));
        kartlar.add(istatistikKarti("OTOMATİK İZLEME", lblDurum, 28f));

        JPanel orta = new JPanel();
        orta.setOpaque(false);
        orta.setLayout(new BoxLayout(orta, BoxLayout.Y_AXIS));
        secimSatiri.setAlignmentX(LEFT_ALIGNMENT);
        lblKlasor.setAlignmentX(LEFT_ALIGNMENT);
        kartlar.setAlignmentX(LEFT_ALIGNMENT);
        orta.add(secimSatiri);
        orta.add(Box.createVerticalStrut(8));
        orta.add(lblKlasor);
        orta.add(Box.createVerticalStrut(16));
        orta.add(kartlar);

        JPanel ust = new JPanel(new BorderLayout(0, 20));
        ust.setOpaque(false);
        ust.add(baslikBlok, BorderLayout.NORTH);
        ust.add(orta, BorderLayout.CENTER);
        return ust;
    }

    private YuvarlakPanel istatistikKarti(String baslik, JLabel deger, float punto) {
        YuvarlakPanel kart = new YuvarlakPanel(Tema.KART, 22);
        kart.setLayout(new BoxLayout(kart, BoxLayout.Y_AXIS));
        kart.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));
        JLabel b = new JLabel(baslik);
        b.setFont(Tema.KUCUK);
        b.setForeground(Tema.SOLUK);
        deger.setFont(Tema.BASLIK.deriveFont(punto));
        deger.setForeground(Tema.YAZI);
        kart.add(b);
        kart.add(Box.createVerticalStrut(8));
        kart.add(deger);
        return kart;
    }

    private JPanel tabloAlani() {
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
        tablo.setDefaultRenderer(Object.class, new Hucre());

        JTableHeader baslik = tablo.getTableHeader();
        baslik.setReorderingAllowed(false);
        baslik.setBackground(Tema.KART);
        baslik.setForeground(Tema.SOLUK);
        baslik.setFont(Tema.KUCUK.deriveFont(Font.BOLD));
        baslik.setPreferredSize(new Dimension(0, 40));

        tablo.getColumnModel().getColumn(0).setPreferredWidth(80);
        tablo.getColumnModel().getColumn(1).setPreferredWidth(190);
        tablo.getColumnModel().getColumn(2).setPreferredWidth(340);
        tablo.getColumnModel().getColumn(3).setPreferredWidth(90);
        tablo.getColumnModel().getColumn(4).setPreferredWidth(100);

        JScrollPane kaydirma = new JScrollPane(tablo);
        kaydirma.setBorder(BorderFactory.createEmptyBorder());
        kaydirma.getViewport().setBackground(Tema.YUZEY);

        Tema.dinleyiciEkle(() -> {
            tablo.setBackground(Tema.YUZEY);
            tablo.setSelectionBackground(Tema.SECIM);
            baslik.setBackground(Tema.KART);
            kaydirma.getViewport().setBackground(Tema.YUZEY);
        });

        YuvarlakPanel kutu = new YuvarlakPanel(() -> Tema.YUZEY, 22);
        kutu.setLayout(new BorderLayout());
        kutu.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        kutu.add(kaydirma, BorderLayout.CENTER);

        JPanel alan = new JPanel(new BorderLayout());
        alan.setOpaque(false);
        alan.add(kutu, BorderLayout.CENTER);
        return alan;
    }

    private JPanel altAlan() {
        JButton btnYedekle = Dugme.birincil("Şimdi Yedekle");
        JButton btnGeri = Dugme.ikincil("Geri Yükle");
        JButton btnKlasor = Dugme.ikincil("Yedek Klasörünü Aç");
        JButton btnSil = Dugme.tehlike("Sil");
        btnYedekle.addActionListener(e -> yedekAl());
        btnGeri.addActionListener(e -> geriYukle());
        btnKlasor.addActionListener(e -> klasoruAc());
        btnSil.addActionListener(e -> sil());

        JPanel alt = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        alt.setOpaque(false);
        alt.add(btnYedekle);
        alt.add(btnGeri);
        alt.add(btnKlasor);
        alt.add(btnSil);
        return alt;
    }

    private Oyun secili() {
        return (Oyun) cbOyun.getSelectedItem();
    }

    private void oyunlariYukle() {
        Oyun eski = secili();
        int eskiKimlik = eski == null ? 0 : OyunArama.etkinOyunId(eski);
        List<Oyun> liste;
        try {
            liste = oyunDao.listele();
            if (liste.isEmpty()) liste = OyunTarayici.tumunuTara();
        } catch (SQLException ex) {
            liste = OyunTarayici.tumunuTara();
        }
        tumOyunlar = OyunArama.yukluOlanlariUsteSirala(liste);
        acilirListeyiDoldur(OyunArama.filtrele(tumOyunlar, tfOyunAra.getText()), eskiKimlik, false);
    }

    private void oyunAramaUygula() {
        if (yukleniyor) return;
        Oyun eski = secili();
        int eskiKimlik = eski == null ? 0 : OyunArama.etkinOyunId(eski);
        String sorgu = tfOyunAra.getText();
        boolean ilkiniSec = sorgu != null && !sorgu.trim().isEmpty();
        acilirListeyiDoldur(OyunArama.filtrele(tumOyunlar, sorgu), eskiKimlik, ilkiniSec);
    }

    private void acilirListeyiDoldur(List<Oyun> gosterilecekler, int eskiKimlik, boolean ilkiniZorlaSec) {
        yukleniyor = true;
        cbOyun.removeAllItems();
        Oyun sec = null;
        for (Oyun o : gosterilecekler) {
            cbOyun.addItem(o);
            if (!ilkiniZorlaSec && eskiKimlik != 0 && OyunArama.etkinOyunId(o) == eskiKimlik) sec = o;
        }
        if (sec != null) cbOyun.setSelectedItem(sec);
        else if (cbOyun.getItemCount() > 0) cbOyun.setSelectedIndex(0);
        yukleniyor = false;
        oyunDegisti();
    }

    private void oyunDegisti() {
        Oyun o = secili();
        if (isShowing()) {
            Tema.oyunaGoreGuncelle(o);
        }
        if (o == null) {
            lblOyunPoster.setIcon(null);
            lblKlasor.setText("Kütüphanede oyun yok. Önce Oyun Kütüphanesi sayfasından bir oyun ekleyin.");
            cbIzle.setSelected(false);
            cbIzle.setEnabled(false);
        } else {
            java.awt.image.BufferedImage poster = KapakServisi.getir().hemenGetir(o, 40, 56, 10);
            lblOyunPoster.setIcon(poster == null ? null : new ImageIcon(poster));
            String k = o.getSaveKlasoru();
            lblKlasor.setText(k == null || k.isBlank()
                    ? "Bu oyun için save klasörü tanımlanmamış. Oyunu düzenleyip bir save klasörü seçin."
                    : "Save klasörü: " + k);
            cbIzle.setEnabled(true);
            cbIzle.setSelected(yonetici.izleniyor(o.getId()));
        }
        durumGuncelle();
        yedekleriYenile();
    }

    private void durumGuncelle() {
        Oyun o = secili();
        boolean acik = o != null && yonetici.izleniyor(o.getId());
        lblDurum.setText(acik ? "Açık" : "Kapalı");
        lblDurum.setForeground(acik ? Tema.platformRengi("YEREL") : Tema.YAZI);
    }

    private void yedekleriYenile() {
        model.setRowCount(0);
        yedekler = new ArrayList<>();
        Oyun o = secili();
        if (o != null && o.getId() > 0) {
            try {
                yedekler = yedekDao.listele(o.getId());
            } catch (SQLException ignored) {
            }
        }
        int n = yedekler.size();
        for (int i = 0; i < n; i++) {
            SaveYedegi y = yedekler.get(i);
            Path yol = Paths.get(y.getDosyaYolu());
            boolean var = Files.exists(yol);
            String tur = !var ? "EKSİK" : Files.isDirectory(yol) ? "KLASÖR" : "ZIP";
            String boyut = var ? boyutYaz(YedekYoneticisi.boyut(yol)) : "-";
            model.addRow(new Object[]{"v" + (n - i), y.getTarih().format(TARIH),
                    y.getSurumNotu() == null ? "" : y.getSurumNotu(), tur, boyut});
        }
        lblToplam.setText(String.valueOf(n));
        lblSon.setText(n == 0 ? "-" : yedekler.get(0).getTarih().format(TARIH));
    }

    private void izlemeDegisti() {
        Oyun o = secili();
        if (o == null) {
            cbIzle.setSelected(false);
            return;
        }
        if (cbIzle.isSelected()) {
            try {
                yonetici.izlemeBaslat(o);
            } catch (IOException ex) {
                cbIzle.setSelected(false);
                hata(ex.getMessage());
            }
        } else {
            yonetici.izlemeDurdur(o.getId());
        }
        durumGuncelle();
    }

    private boolean saveYok(Oyun o) {
        String k = o.getSaveKlasoru();
        if (k == null || k.isBlank()) {
            bilgi("Bu oyun için save klasörü tanımlanmamış.\nOyun Kütüphanesi sayfasında oyunu düzenleyip bir save klasörü seçin.");
            return true;
        }
        return false;
    }

    private void yedekAl() {
        Oyun o = secili();
        if (o == null) {
            bilgi("Önce bir oyun seçin.");
            return;
        }
        if (saveYok(o)) return;
        String not = JOptionPane.showInputDialog(this,
                "Bu yedek için bir sürüm notu yazabilirsin (boş bırakılabilir):",
                "Şimdi Yedekle", JOptionPane.PLAIN_MESSAGE);
        if (not == null) return;
        String sonNot = not.isBlank() ? "Elle alınan yedek" : not.trim();
        new SwingWorker<SaveYedegi, Void>() {
            @Override
            protected SaveYedegi doInBackground() throws Exception {
                return yonetici.yedekAl(o, sonNot);
            }

            @Override
            protected void done() {
                try {
                    get();
                    yedekleriYenile();
                } catch (Exception ex) {
                    hataGoster(ex);
                }
            }
        }.execute();
    }

    private void geriYukle() {
        Oyun o = secili();
        int i = tablo.getSelectedRow();
        if (o == null || i < 0) {
            bilgi("Önce listeden bir yedek seçin.");
            return;
        }
        if (saveYok(o)) return;
        SaveYedegi y = yedekler.get(i);
        int cevap = JOptionPane.showConfirmDialog(this,
                "\"" + o.getAd() + "\" save dosyaları " + y.getTarih().format(TARIH)
                        + " tarihli yedekle değiştirilecek.\nİşlemden önce mevcut durumun otomatik yedeği alınır.\nDevam edilsin mi?",
                "Geri yükleme onayı", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (cevap != JOptionPane.YES_OPTION) return;
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                yonetici.geriYukle(o, y);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    yedekleriYenile();
                    bilgi("Save dosyaları geri yüklendi.");
                } catch (Exception ex) {
                    hataGoster(ex);
                }
            }
        }.execute();
    }

    private void sil() {
        int i = tablo.getSelectedRow();
        if (i < 0) {
            bilgi("Önce listeden bir yedek seçin.");
            return;
        }
        SaveYedegi y = yedekler.get(i);
        int cevap = JOptionPane.showConfirmDialog(this,
                "Bu yedek kalıcı olarak silinsin mi?\n" + y.getTarih().format(TARIH),
                "Silme onayı", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (cevap != JOptionPane.YES_OPTION) return;
        try {
            yonetici.sil(y);
            yedekleriYenile();
        } catch (SQLException ex) {
            hata("Yedek silinemedi:\n" + ex.getMessage());
        }
    }

    private void klasoruAc() {
        Oyun o = secili();
        Path hedef = o == null ? yonetici.kok() : yonetici.kok().resolve(YedekYoneticisi.temizle(o.getAd()));
        try {
            Files.createDirectories(hedef);
            Desktop.getDesktop().open(hedef.toFile());
        } catch (IOException | UnsupportedOperationException ex) {
            hata("Klasör açılamadı:\n" + hedef);
        }
    }

    private static String boyutYaz(long bayt) {
        if (bayt < 0) return "-";
        if (bayt < 1024) return bayt + " B";
        if (bayt < 1024 * 1024) return (bayt / 1024) + " KB";
        return String.format("%.1f MB", bayt / (1024.0 * 1024.0));
    }

    private void hataGoster(Exception ex) {
        Throwable t = ex instanceof ExecutionException && ex.getCause() != null ? ex.getCause() : ex;
        hata(t.getMessage() == null ? t.toString() : t.getMessage());
    }

    private void bilgi(String mesaj) {
        JOptionPane.showMessageDialog(this, mesaj, "Bilgi", JOptionPane.INFORMATION_MESSAGE);
    }

    private void hata(String mesaj) {
        JOptionPane.showMessageDialog(this, mesaj, "Hata", JOptionPane.ERROR_MESSAGE);
    }

    private static class Hucre extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean s,
                                                       boolean f, int r, int c) {
            super.getTableCellRendererComponent(t, v, s, f, r, c);
            setBorder(BorderFactory.createEmptyBorder(0, 16, 0, 16));
            setHorizontalAlignment(SwingConstants.LEFT);
            setForeground(Tema.YAZI);
            setFont(Tema.NORMAL);
            if (c == 0) {
                setForeground(Tema.VURGU);
                setFont(Tema.KALIN);
            } else if (c == 2 || c == 4) {
                setForeground(Tema.SOLUK);
            } else if (c == 3) {
                setFont(Tema.KUCUK.deriveFont(Font.BOLD));
                setForeground("EKSİK".equals(String.valueOf(v)) ? Tema.TEHLIKE : Tema.platformRengi("STEAM"));
            }
            return this;
        }
    }
}