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
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.datatransfer.DataFlavor;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDragEvent;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.dnd.DropTargetEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;

import dao.OyunDAO;
import dao.YamaDAO;
import model.Oyun;
import model.TurkceYama;
import servis.KapakServisi;
import servis.OyunArama;
import servis.OyunKlasorBulucu;
import servis.OyunTarayici;
import servis.YamaYoneticisi;

public class YamalarPaneli extends JPanel {
    private static final DateTimeFormatter TARIH = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final Frame sahip;
    private final OyunDAO oyunDao = new OyunDAO();
    private final YamaDAO yamaDao = new YamaDAO();
    private final YamaYoneticisi yonetici = new YamaYoneticisi(yamaDao);

    private final JTextField tfOyunAra = new JTextField();
    private final JComboBox<Oyun> cbOyun = new JComboBox<>();
    private final JLabel lblOyunPoster = new JLabel();
    private final JLabel lblOyunKlasoru = new JLabel(" ");
    private final JLabel lblDurumKart = new JLabel("Orijinal");
    private final JLabel lblToplamKart = new JLabel("0");
    private final JLabel lblTurKart = new JLabel("-");
    private final JLabel lblBirakBaslik = new JLabel(
            "İndirdiğin Türkçe Yama (.zip, .rar, .7z, .pak veya klasör) dosyasını buraya sürükle-bırak",
            SwingConstants.CENTER);
    private final JLabel lblBirakAlt = new JLabel(
            "veya dosya seçmek için bu alana tıkla  ·  Orijinal oyun dosyaları otomatik yedeklenir",
            SwingConstants.CENTER);

    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"Yama Adı", "Durum", "Yerleşim Türü", "Dosya", "Boyut", "Tarih"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable tablo = new JTable(model);

    private final JButton btnYukle = Dugme.birincil("Yama Yükle");
    private final JButton btnDurumDegistir = Dugme.ikincil("Devre Dışı Bırak (Orijinale Dön)");
    private final JButton btnDetay = Dugme.ikincil("Kurulan Dosyalar");
    private final JButton btnSil = Dugme.tehlike("Kaldır");
    private final JLabel lblAltDurum = new JLabel(" ");

    private List<Oyun> tumOyunlar = new ArrayList<>();
    private List<TurkceYama> yamalar = new ArrayList<>();
    private Path aktifOyunKlasoru;
    private boolean yukleniyor = false;
    private boolean surukleniyor = false;

    public YamalarPaneli(Frame sahip) {
        this.sahip = sahip;
        setOpaque(false);
        setLayout(new BorderLayout(0, 18));
        setBorder(BorderFactory.createEmptyBorder(26, 32, 24, 32));

        add(ustAlan(), BorderLayout.NORTH);
        add(ortaAlan(), BorderLayout.CENTER);
        add(altAlan(), BorderLayout.SOUTH);

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                oyunlariYukle();
            }
        });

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
        JLabel baslik = new JLabel("Türkçe Yamalar");
        baslik.setFont(Tema.BASLIK);
        baslik.setForeground(Tema.YAZI);
        JLabel alt = new JLabel("İndirdiğin yamayı bırak; oyun klasörleriyle uğraşmadan tek tıkla kur veya orijinale dön");
        alt.setFont(Tema.NORMAL);
        alt.setForeground(Tema.SOLUK);
        baslikBlok.add(baslik);
        baslikBlok.add(Box.createVerticalStrut(4));
        baslikBlok.add(alt);

        tfOyunAra.putClientProperty("JTextField.placeholderText", "Oyun adı yazarak bul... (ör: rdr, gta)");
        tfOyunAra.setPreferredSize(new Dimension(245, 42));
        tfOyunAra.setFont(Tema.NORMAL);
        tfOyunAra.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { oyunAramaUygula(); }
            @Override public void removeUpdate(DocumentEvent e) { oyunAramaUygula(); }
            @Override public void changedUpdate(DocumentEvent e) { oyunAramaUygula(); }
        });
        tfOyunAra.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    tfOyunAra.setText("");
                } else if (e.getKeyCode() == KeyEvent.VK_DOWN && cbOyun.getItemCount() > 0) {
                    int yeni = Math.min(cbOyun.getItemCount() - 1, cbOyun.getSelectedIndex() + 1);
                    cbOyun.setSelectedIndex(yeni);
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_UP && cbOyun.getItemCount() > 0) {
                    int yeni = Math.max(0, cbOyun.getSelectedIndex() - 1);
                    cbOyun.setSelectedIndex(yeni);
                    e.consume();
                }
            }
        });

        cbOyun.setPreferredSize(new Dimension(320, 42));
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

        JButton btnKlasorSec = Dugme.ikincil("Oyun Klasörünü Seç");
        JButton btnKlasorAc = Dugme.ikincil("Oyun Klasörünü Aç");
        btnKlasorSec.addActionListener(e -> oyunKlasoruSec());
        btnKlasorAc.addActionListener(e -> oyunKlasoruAc());

        lblOyunPoster.setPreferredSize(new Dimension(40, 56));

        JPanel secimSatiri = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        secimSatiri.setOpaque(false);
        secimSatiri.add(lblOyunPoster);
        secimSatiri.add(tfOyunAra);
        secimSatiri.add(cbOyun);
        secimSatiri.add(btnKlasorSec);
        secimSatiri.add(btnKlasorAc);

        lblOyunKlasoru.setFont(Tema.KUCUK);
        lblOyunKlasoru.setForeground(Tema.SOLUK);
        lblOyunKlasoru.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 0));

        JPanel kartlar = new JPanel(new GridLayout(1, 3, 16, 0));
        kartlar.setOpaque(false);
        kartlar.add(istatistikKarti("OYUN DİL DURUMU", lblDurumKart, 24f));
        kartlar.add(istatistikKarti("KAYITLI YAMA", lblToplamKart, 26f));
        kartlar.add(istatistikKarti("AKTİF YERLEŞİM", lblTurKart, 18f));

        JPanel orta = new JPanel();
        orta.setOpaque(false);
        orta.setLayout(new BoxLayout(orta, BoxLayout.Y_AXIS));
        secimSatiri.setAlignmentX(LEFT_ALIGNMENT);
        lblOyunKlasoru.setAlignmentX(LEFT_ALIGNMENT);
        kartlar.setAlignmentX(LEFT_ALIGNMENT);
        orta.add(secimSatiri);
        orta.add(Box.createVerticalStrut(8));
        orta.add(lblOyunKlasoru);
        orta.add(Box.createVerticalStrut(14));
        orta.add(kartlar);

        JPanel ust = new JPanel(new BorderLayout(0, 16));
        ust.setOpaque(false);
        ust.add(baslikBlok, BorderLayout.NORTH);
        ust.add(orta, BorderLayout.CENTER);
        return ust;
    }

    private YuvarlakPanel istatistikKarti(String baslik, JLabel deger, float punto) {
        YuvarlakPanel kart = new YuvarlakPanel(Tema.KART, 20);
        kart.setLayout(new BoxLayout(kart, BoxLayout.Y_AXIS));
        kart.setBorder(BorderFactory.createEmptyBorder(15, 20, 15, 20));
        JLabel b = new JLabel(baslik);
        b.setFont(Tema.KUCUK);
        b.setForeground(Tema.SOLUK);
        deger.setFont(Tema.BASLIK.deriveFont(punto));
        deger.setForeground(Tema.YAZI);
        kart.add(b);
        kart.add(Box.createVerticalStrut(6));
        kart.add(deger);
        return kart;
    }

    private JPanel ortaAlan() {
        JPanel birakKutusu = surukleBirakAlani();

        tablo.setRowHeight(46);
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
        tablo.getSelectionModel().addListSelectionListener(e -> secimDegisti());
        tablo.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && tablo.getSelectedRow() >= 0) detayGoster();
            }
        });

        JTableHeader baslik = tablo.getTableHeader();
        baslik.setReorderingAllowed(false);
        baslik.setBackground(Tema.KART);
        baslik.setForeground(Tema.SOLUK);
        baslik.setFont(Tema.KUCUK.deriveFont(Font.BOLD));
        baslik.setPreferredSize(new Dimension(0, 38));

        tablo.getColumnModel().getColumn(0).setPreferredWidth(250);
        tablo.getColumnModel().getColumn(1).setPreferredWidth(120);
        tablo.getColumnModel().getColumn(2).setPreferredWidth(180);
        tablo.getColumnModel().getColumn(3).setPreferredWidth(90);
        tablo.getColumnModel().getColumn(4).setPreferredWidth(100);
        tablo.getColumnModel().getColumn(5).setPreferredWidth(140);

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

        JPanel orta = new JPanel(new BorderLayout(0, 14));
        orta.setOpaque(false);
        orta.add(birakKutusu, BorderLayout.NORTH);
        orta.add(tabloKutu, BorderLayout.CENTER);
        return orta;
    }

    private JPanel surukleBirakAlani() {
        JPanel kutu = new JPanel(new BorderLayout(0, 4)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(surukleniyor ? Tema.SECIM : Tema.YUZEY);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 20, 20);

                float[] kesik = {8f, 6f};
                g2.setStroke(new BasicStroke(surukleniyor ? 2.2f : 1.5f,
                        BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, kesik, 0f));
                g2.setColor(surukleniyor ? Tema.VURGU : Tema.alfa(Tema.VURGU, 95));
                g2.drawRoundRect(2, 2, getWidth() - 5, getHeight() - 5, 18, 18);
                g2.dispose();
            }
        };
        kutu.setOpaque(false);
        kutu.setPreferredSize(new Dimension(0, 88));
        kutu.setBorder(BorderFactory.createEmptyBorder(18, 24, 18, 24));
        kutu.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        lblBirakBaslik.setFont(Tema.KALIN.deriveFont(15f));
        lblBirakBaslik.setForeground(Tema.YAZI);
        lblBirakAlt.setFont(Tema.KUCUK);
        lblBirakAlt.setForeground(Tema.SOLUK);

        kutu.add(lblBirakBaslik, BorderLayout.CENTER);
        kutu.add(lblBirakAlt, BorderLayout.SOUTH);

        kutu.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                yamaSecVeKur();
            }

            @Override
            public void mouseEntered(MouseEvent e) {
                surukleniyor = true;
                kutu.repaint();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                surukleniyor = false;
                kutu.repaint();
            }
        });

        new DropTarget(kutu, DnDConstants.ACTION_COPY, new DropTargetAdapter() {
            @Override
            public void dragEnter(DropTargetDragEvent dtde) {
                if (dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    surukleniyor = true;
                    kutu.repaint();
                    dtde.acceptDrag(DnDConstants.ACTION_COPY);
                } else {
                    dtde.rejectDrag();
                }
            }

            @Override
            public void dragExit(DropTargetEvent dte) {
                surukleniyor = false;
                kutu.repaint();
            }

            @Override
            @SuppressWarnings("unchecked")
            public void drop(DropTargetDropEvent dtde) {
                surukleniyor = false;
                kutu.repaint();
                try {
                    if (!dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                        dtde.rejectDrop();
                        return;
                    }
                    dtde.acceptDrop(DnDConstants.ACTION_COPY);
                    List<File> dosyalar = (List<File>) dtde.getTransferable()
                            .getTransferData(DataFlavor.javaFileListFlavor);
                    dtde.dropComplete(true);
                    if (dosyalar != null && !dosyalar.isEmpty()) {
                        yamaKurIslemi(dosyalar.get(0).toPath());
                    }
                } catch (Exception ex) {
                    dtde.dropComplete(false);
                    hata("Sürüklenen dosya okunamadı:\n" + ex.getMessage());
                }
            }
        }, true);

        return kutu;
    }

    private JPanel altAlan() {
        btnYukle.addActionListener(e -> yamaSecVeKur());
        btnDurumDegistir.addActionListener(e -> durumDegistir());
        btnDetay.addActionListener(e -> detayGoster());
        btnSil.addActionListener(e -> sil());

        JPanel sol = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        sol.setOpaque(false);
        sol.add(btnYukle);
        sol.add(btnDurumDegistir);
        sol.add(btnDetay);
        sol.add(btnSil);

        lblAltDurum.setFont(Tema.KALIN);
        lblAltDurum.setForeground(Tema.platformRengi("YEREL"));
        JPanel sag = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        sag.setOpaque(false);
        sag.add(lblAltDurum);

        JPanel alt = new JPanel(new BorderLayout());
        alt.setOpaque(false);
        alt.add(sol, BorderLayout.WEST);
        alt.add(sag, BorderLayout.EAST);
        return alt;
    }

    private Oyun seciliOyun() {
        return (Oyun) cbOyun.getSelectedItem();
    }

    private TurkceYama seciliYama() {
        int i = tablo.getSelectedRow();
        return (i >= 0 && i < yamalar.size()) ? yamalar.get(i) : null;
    }

    public void oyunuSec(Oyun hedef) {
        if (hedef == null) return;
        yukleniyor = true;
        tfOyunAra.setText("");
        yukleniyor = false;
        oyunlariYukle();
        int arananKimlik = OyunArama.etkinOyunId(hedef);
        for (int i = 0; i < cbOyun.getItemCount(); i++) {
            Oyun o = cbOyun.getItemAt(i);
            if (OyunArama.etkinOyunId(o) == arananKimlik) {
                cbOyun.setSelectedIndex(i);
                break;
            }
        }
    }

    private void oyunlariYukle() {
        Oyun eski = seciliOyun();
        int eskiKimlik = eski == null ? 0 : OyunArama.etkinOyunId(eski);
        List<Oyun> liste;
        try {
            liste = oyunDao.listele();
            if (liste.isEmpty()) {
                liste = OyunTarayici.tumunuTara();
            }
        } catch (SQLException ex) {
            liste = OyunTarayici.tumunuTara();
        }
        OyunArama.yukluOnbellekTemizle();
        tumOyunlar = OyunArama.yukluOlanlariUsteSirala(liste);
        acilirListeyiDoldur(OyunArama.filtrele(tumOyunlar, tfOyunAra.getText()), eskiKimlik, false);
    }

    private void oyunAramaUygula() {
        if (yukleniyor) return;
        Oyun eski = seciliOyun();
        int eskiKimlik = eski == null ? 0 : OyunArama.etkinOyunId(eski);
        String sorgu = tfOyunAra.getText();
        List<Oyun> eslesenler = OyunArama.filtrele(tumOyunlar, sorgu);
        // Kullanıcı arama kutusuna yazı yazdığında en yüksek puanlı ilk eşleşmeyi otomatik seç
        boolean enIyiEslesmeyiSec = sorgu != null && !sorgu.trim().isEmpty();
        acilirListeyiDoldur(eslesenler, eskiKimlik, enIyiEslesmeyiSec);
    }

    private void acilirListeyiDoldur(List<Oyun> gosterilecekler, int eskiKimlik, boolean ilkiniZorlaSec) {
        yukleniyor = true;
        cbOyun.removeAllItems();
        Oyun secilecek = null;
        for (Oyun o : gosterilecekler) {
            cbOyun.addItem(o);
            if (!ilkiniZorlaSec && eskiKimlik != 0 && OyunArama.etkinOyunId(o) == eskiKimlik) {
                secilecek = o;
            }
        }
        if (secilecek != null) {
            cbOyun.setSelectedItem(secilecek);
        } else if (cbOyun.getItemCount() > 0) {
            cbOyun.setSelectedIndex(0);
        }
        yukleniyor = false;
        oyunDegisti();
    }

    private void oyunDegisti() {
        Oyun o = seciliOyun();
        if (isShowing()) {
            Tema.oyunaGoreGuncelle(o);
        }
        if (o == null) {
            aktifOyunKlasoru = null;
            lblOyunPoster.setIcon(null);
            lblOyunKlasoru.setText("Kütüphanede oyun yok. Önce Oyun Kütüphanesi sekmesinden oyun ekleyin.");
            lblOyunKlasoru.setForeground(Tema.SOLUK);
        } else {
            java.awt.image.BufferedImage poster = KapakServisi.getir().hemenGetir(o, 40, 56, 10);
            lblOyunPoster.setIcon(poster == null ? null : new ImageIcon(poster));
            aktifOyunKlasoru = OyunKlasorBulucu.bul(o, yamaDao);
            if (aktifOyunKlasoru != null) {
                lblOyunKlasoru.setText("●  Oyun klasörü otomatik algılandı: " + aktifOyunKlasoru);
                lblOyunKlasoru.setForeground(Tema.platformRengi("YEREL"));
            } else {
                lblOyunKlasoru.setText("!  Oyun klasörü otomatik bulunamadı. Lütfen \"Oyun Klasörünü Seç\" ile bir kez gösterin.");
                lblOyunKlasoru.setForeground(new Color(0xF5B951));
            }
        }
        yamalariYenile();
    }

    private void yamalariYenile() {
        model.setRowCount(0);
        yamalar = new ArrayList<>();
        Oyun o = seciliOyun();
        if (o != null) {
            try {
                yamalar = yamaDao.listele(OyunArama.etkinOyunId(o));
            } catch (SQLException ignored) {
            }
        }

        TurkceYama aktifYama = null;
        for (TurkceYama y : yamalar) {
            if (y.isAktif()) aktifYama = y;
            model.addRow(new Object[]{
                    y.getYamaAdi(),
                    y.isAktif() ? "AKTİF" : "DEVRE DIŞI",
                    y.getKurulumTuru(),
                    y.getDosyaSayisi() + " dosya",
                    boyutYaz(y.getBoyutBayt()),
                    y.getTarih().format(TARIH)
            });
        }

        lblToplamKart.setText(String.valueOf(yamalar.size()));
        if (aktifYama != null) {
            lblDurumKart.setText("● Türkçe Aktif");
            lblDurumKart.setForeground(Tema.platformRengi("YEREL"));
            lblTurKart.setText(aktifYama.getKurulumTuru());
        } else {
            lblDurumKart.setText("Orijinal");
            lblDurumKart.setForeground(Tema.YAZI);
            lblTurKart.setText("-");
        }

        if (!yamalar.isEmpty()) {
            tablo.setRowSelectionInterval(0, 0);
        }
        secimDegisti();
    }

    private void secimDegisti() {
        TurkceYama y = seciliYama();
        if (y == null) {
            btnDurumDegistir.setEnabled(false);
            btnDetay.setEnabled(false);
            btnSil.setEnabled(false);
            btnDurumDegistir.setText("Etkinleştir / Devre Dışı");
        } else {
            btnDurumDegistir.setEnabled(true);
            btnDetay.setEnabled(true);
            btnSil.setEnabled(true);
            btnDurumDegistir.setText(y.isAktif() ? "Devre Dışı Bırak (Orijinale Dön)" : "Yamayı Etkinleştir");
        }
    }

    private void oyunKlasoruSec() {
        Oyun o = seciliOyun();
        if (o == null) {
            bilgi("Önce bir oyun seçin.");
            return;
        }
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("\"" + o.getAd() + "\" Kurulum Klasörünü Seçin");
        fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (aktifOyunKlasoru != null && Files.isDirectory(aktifOyunKlasoru)) {
            fc.setCurrentDirectory(aktifOyunKlasoru.toFile());
        }
        if (fc.showOpenDialog(sahip) != JFileChooser.APPROVE_OPTION) return;
        Path secilen = OyunKlasorBulucu.kokKlasoreCik(fc.getSelectedFile().toPath());
        aktifOyunKlasoru = secilen;
        try {
            yamaDao.ozelOyunKlasoruKaydet(OyunArama.etkinOyunId(o), secilen.toString());
        } catch (SQLException ignored) {
        }
        lblOyunKlasoru.setText("●  Oyun klasörü ayarlandı: " + secilen);
        lblOyunKlasoru.setForeground(Tema.platformRengi("YEREL"));
    }

    private void oyunKlasoruAc() {
        if (aktifOyunKlasoru == null || !Files.isDirectory(aktifOyunKlasoru)) {
            bilgi("Açılacak geçerli bir oyun klasörü bulunamadı.");
            return;
        }
        try {
            Desktop.getDesktop().open(aktifOyunKlasoru.toFile());
        } catch (IOException | UnsupportedOperationException ex) {
            hata("Klasör açılamadı:\n" + aktifOyunKlasoru);
        }
    }

    private void yamaSecVeKur() {
        Oyun o = seciliOyun();
        if (o == null) {
            bilgi("Önce üstten Türkçe yama kurmak istediğiniz oyunu seçin.");
            return;
        }
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("\"" + o.getAd() + "\" İçin İndirilen Türkçe Yamayı Seçin (.zip, .rar, .7z, .pak veya Klasör)");
        fc.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
        fc.addChoosableFileFilter(new FileNameExtensionFilter(
                "Türkçe Yama Paketleri (.zip, .rar, .7z, .pak)", "zip", "rar", "7z", "pak"));
        if (fc.showOpenDialog(sahip) != JFileChooser.APPROVE_OPTION) return;
        yamaKurIslemi(fc.getSelectedFile().toPath());
    }

    private void yamaKurIslemi(Path kaynak) {
        Oyun o = seciliOyun();
        if (o == null) {
            bilgi("Önce üstten bir oyun seçin.");
            return;
        }
        if (aktifOyunKlasoru == null || !Files.isDirectory(aktifOyunKlasoru)) {
            int c = JOptionPane.showConfirmDialog(this,
                    "\"" + o.getAd() + "\" oyununun kurulu olduğu klasör otomatik bulunamadı.\n"
                            + "Şimdi oyunun klasörünü seçmek ister misiniz?",
                    "Oyun Klasörü Gerekli", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
            if (c == JOptionPane.YES_OPTION) {
                oyunKlasoruSec();
            }
            if (aktifOyunKlasoru == null || !Files.isDirectory(aktifOyunKlasoru)) return;
        }

        Path hedefOyunKlasoru = aktifOyunKlasoru;
        mesgul(true, "Yama analiz ediliyor ve kuruluyor...");
        new SwingWorker<TurkceYama, Void>() {
            @Override
            protected TurkceYama doInBackground() throws Exception {
                return yonetici.yamaEkleVeKur(o, kaynak, hedefOyunKlasoru, null);
            }

            @Override
            protected void done() {
                mesgul(false, null);
                try {
                    TurkceYama kurulan = get();
                    yamalariYenile();
                    altDurum("✔ \"" + kurulan.getYamaAdi() + "\" kuruldu ("
                            + kurulan.getDosyaSayisi() + " dosya · " + kurulan.getKurulumTuru() + ")",
                            Tema.platformRengi("YEREL"));
                } catch (Exception ex) {
                    hataGoster(ex);
                }
            }
        }.execute();
    }

    private void durumDegistir() {
        TurkceYama y = seciliYama();
        if (y == null) return;
        boolean hedefAktif = !y.isAktif();
        mesgul(true, hedefAktif ? "Yama yeniden etkinleştiriliyor..." : "Orijinal oyun dosyaları geri yükleniyor...");
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                if (hedefAktif) yonetici.etkinlestir(y);
                else yonetici.devreDisiBirak(y);
                return null;
            }

            @Override
            protected void done() {
                mesgul(false, null);
                try {
                    get();
                    yamalariYenile();
                    altDurum(hedefAktif
                                    ? "✔ Türkçe yama etkinleştirildi."
                                    : "✔ Yama devre dışı bırakıldı, oyun orijinal haline döndü.",
                            Tema.platformRengi("YEREL"));
                } catch (Exception ex) {
                    hataGoster(ex);
                }
            }
        }.execute();
    }

    private void detayGoster() {
        TurkceYama y = seciliYama();
        if (y == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append("Yama Adı: ").append(y.getYamaAdi()).append("\n");
        sb.append("Durum: ").append(y.isAktif() ? "AKTİF (Oyunda kurulu)" : "DEVRE DIŞI (Orijinal dosyalar yüklü)").append("\n");
        sb.append("Oyun Klasörü: ").append(y.getOyunKlasoru()).append("\n");
        sb.append("Yerleşim Stratejisi: ").append(y.getKurulumTuru()).append("\n\n");
        sb.append("--- Kurulan Dosyalar (").append(y.getKurulanDosyalar().size()).append(") ---\n");
        for (String d : y.getKurulanDosyalar()) {
            sb.append(" • ").append(d).append("\n");
        }
        if (y.getAciklama() != null && !y.getAciklama().isBlank()) {
            sb.append("\n--- Yama Notu (Arşivden Otomatik Okundu) ---\n");
            sb.append(y.getAciklama()).append("\n");
        }

        JTextArea ta = new JTextArea(sb.toString(), 18, 56);
        ta.setEditable(false);
        ta.setLineWrap(true);
        ta.setWrapStyleWord(true);
        ta.setFont(Tema.KUCUK);
        ta.setBackground(Tema.ARKA);
        ta.setForeground(Tema.YAZI);
        ta.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        ta.setCaretPosition(0);

        JScrollPane sp = new JScrollPane(ta);
        sp.setPreferredSize(new Dimension(620, 360));
        JOptionPane.showMessageDialog(this, sp, "Türkçe Yama Detayları", JOptionPane.PLAIN_MESSAGE);
    }

    private void sil() {
        TurkceYama y = seciliYama();
        if (y == null) return;
        String ekMesaj = y.isAktif()
                ? "\nYama şu anda aktif olduğu için önce oyunun orijinal dosyaları geri yüklenecek."
                : "";
        int cevap = JOptionPane.showConfirmDialog(this,
                "\"" + y.getYamaAdi() + "\" yaması tamamen kaldırılsın mı?" + ekMesaj,
                "Yamayı Kaldır", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (cevap != JOptionPane.YES_OPTION) return;

        mesgul(true, "Yama kaldırılıyor ve orijinal dosyalar korunuyor...");
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                yonetici.sil(y);
                return null;
            }

            @Override
            protected void done() {
                mesgul(false, null);
                try {
                    get();
                    yamalariYenile();
                    altDurum("Yama kaldırıldı ve oyun dosyaları temizlendi.", Tema.SOLUK);
                } catch (Exception ex) {
                    hataGoster(ex);
                }
            }
        }.execute();
    }

    private void mesgul(boolean m, String mesaj) {
        btnYukle.setEnabled(!m);
        cbOyun.setEnabled(!m);
        if (m) {
            btnDurumDegistir.setEnabled(false);
            btnSil.setEnabled(false);
            if (mesaj != null) altDurum(mesaj, Tema.VURGU);
        } else {
            secimDegisti();
        }
    }

    private void altDurum(String metin, Color renk) {
        lblAltDurum.setText(metin);
        lblAltDurum.setForeground(renk);
    }

    private static String boyutYaz(long bayt) {
        if (bayt < 0) return "-";
        if (bayt < 1024) return bayt + " B";
        if (bayt < 1024 * 1024) return (bayt / 1024) + " KB";
        return String.format("%.1f MB", bayt / (1024.0 * 1024.0));
    }

    private void hataGoster(Exception ex) {
        Throwable t = ex instanceof ExecutionException && ex.getCause() != null ? ex.getCause() : ex;
        String msg = t.getMessage() == null ? t.toString() : t.getMessage();
        altDurum("Hata: " + msg, Tema.TEHLIKE);
        hata(msg);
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
                setFont(Tema.KALIN);
            } else if (c == 1) {
                boolean aktif = "AKTİF".equals(String.valueOf(v));
                setFont(Tema.KUCUK.deriveFont(Font.BOLD));
                setForeground(aktif ? Tema.platformRengi("YEREL") : Tema.SOLUK);
            } else if (c == 2) {
                setFont(Tema.KUCUK.deriveFont(Font.BOLD));
                setForeground(Tema.platformRengi("STEAM"));
            } else {
                setForeground(Tema.SOLUK);
            }
            return this;
        }
    }
}
