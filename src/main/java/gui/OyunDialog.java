package gui;

import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.filechooser.FileNameExtensionFilter;

import dao.OyunDAO;
import model.Oyun;
import servis.KapakServisi;

public class OyunDialog extends JDialog {
    private static final String[] DURUM_ETIKETLERI = {
            "Belirtilmedi", "Oynuyorum", "Bitirdim", "Oynanacak (Backlog)"
    };
    private static final String[] DURUM_KODLARI = {
            Oyun.DURUM_YOK, Oyun.DURUM_OYNUYORUM, Oyun.DURUM_BITIRDIM, Oyun.DURUM_OYNANACAK
    };

    private Oyun sonuc;
    private final JTextField tfAd = new JTextField(26);
    private final JComboBox<String> cbPlatform = new JComboBox<>(new String[]{"STEAM", "EPIC", "RIOT", "YEREL"});
    private final JTextField tfExe = new JTextField(26);
    private final JTextField tfSave = new JTextField(26);
    private final JTextField tfKapak = new JTextField(26);
    private final JSpinner spSaat = new JSpinner(new SpinnerNumberModel(0, 0, 99999, 1));
    private final JSpinner spDakika = new JSpinner(new SpinnerNumberModel(0, 0, 59, 1));
    private final JComboBox<String> cbDurum = new JComboBox<>(DURUM_ETIKETLERI);
    private final JSpinner spPuan = new JSpinner(new SpinnerNumberModel(0, 0, 10, 1));
    private final JCheckBox cbFavori = new JCheckBox("Favori Oyun");
    private final JTextArea taNot = new JTextArea(3, 26);
    private final JLabel lblPoster = new JLabel("Kapak", SwingConstants.CENTER);

    public OyunDialog(Frame sahip, Oyun mevcut) {
        super(sahip, mevcut == null ? "Yeni Oyun" : "Oyunu Düzenle", true);

        if (mevcut != null) {
            tfAd.setText(mevcut.getAd());
            cbPlatform.setSelectedItem(mevcut.getPlatform());
            tfExe.setText(mevcut.getExeYolu());
            if (mevcut.getSaveKlasoru() != null) tfSave.setText(mevcut.getSaveKlasoru());
            if (mevcut.getKapakYolu() != null) tfKapak.setText(mevcut.getKapakYolu());
            int toplam = Math.max(0, mevcut.getToplamSureDk());
            spSaat.setValue(toplam / 60);
            spDakika.setValue(toplam % 60);
            cbFavori.setSelected(mevcut.isFavori());
            spPuan.setValue(mevcut.getPuan());
            for (int i = 0; i < DURUM_KODLARI.length; i++) {
                if (DURUM_KODLARI[i].equals(mevcut.getDurum())) {
                    cbDurum.setSelectedIndex(i);
                    break;
                }
            }
            if (mevcut.getNotlar() != null) taNot.setText(mevcut.getNotlar());
        }

        tfAd.putClientProperty("JTextField.placeholderText", "Örn. The Witcher 3");
        tfExe.putClientProperty("JTextField.placeholderText", "C:\\Oyunlar\\oyun.exe veya steam://rungameid/...");
        tfSave.putClientProperty("JTextField.placeholderText", "Save dosyalarının bulunduğu klasör");
        tfKapak.putClientProperty("JTextField.placeholderText", "Boş bırakılırsa otomatik indirilir");

        JPanel kok = new JPanel(new BorderLayout(22, 16));
        kok.setBackground(Tema.YUZEY);
        kok.setBorder(BorderFactory.createEmptyBorder(22, 26, 20, 26));

        JLabel baslik = new JLabel(mevcut == null ? "Yeni oyun ekle" : "Oyunu düzenle");
        baslik.setFont(Tema.BASLIK.deriveFont(22f));
        baslik.setForeground(Tema.YAZI);
        kok.add(baslik, BorderLayout.NORTH);

        // Sol poster önizleme kartı
        YuvarlakPanel posterKutu = new YuvarlakPanel(Tema.KART, 18);
        posterKutu.setLayout(new BorderLayout());
        posterKutu.setPreferredSize(new Dimension(136, 204));
        lblPoster.setForeground(Tema.SOLUK);
        lblPoster.setFont(Tema.KUCUK);
        posterKutu.add(lblPoster, BorderLayout.CENTER);
        JPanel solSarmal = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 8));
        solSarmal.setOpaque(false);
        solSarmal.add(posterKutu);
        kok.add(solSarmal, BorderLayout.WEST);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        JButton btnExe = Dugme.ikincil("Seç");
        btnExe.addActionListener(e -> dosyaSec(tfExe, JFileChooser.FILES_ONLY, null));
        JButton btnSave = Dugme.ikincil("Seç");
        btnSave.addActionListener(e -> dosyaSec(tfSave, JFileChooser.DIRECTORIES_ONLY, null));
        JButton btnKapak = Dugme.ikincil("Görsel");
        btnKapak.addActionListener(e -> {
            dosyaSec(tfKapak, JFileChooser.FILES_ONLY,
                    new FileNameExtensionFilter("Görsel Dosyaları (.jpg, .png)", "jpg", "jpeg", "png"));
            onizlemeGuncelle(mevcut);
        });

        spSaat.setPreferredSize(new Dimension(88, 32));
        spDakika.setPreferredSize(new Dimension(70, 32));
        JPanel sureSatir = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        sureSatir.setOpaque(false);
        sureSatir.add(spSaat);
        sureSatir.add(solukEtiket("saat"));
        sureSatir.add(spDakika);
        sureSatir.add(solukEtiket("dakika"));

        cbDurum.setPreferredSize(new Dimension(170, 32));
        spPuan.setPreferredSize(new Dimension(62, 32));
        cbFavori.setOpaque(false);
        cbFavori.setForeground(Tema.YAZI);
        cbFavori.setFont(Tema.KALIN);
        cbFavori.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        JPanel etiketSatir = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        etiketSatir.setOpaque(false);
        etiketSatir.add(cbDurum);
        etiketSatir.add(solukEtiket("Puan (0-10):"));
        etiketSatir.add(spPuan);
        etiketSatir.add(cbFavori);

        taNot.setLineWrap(true);
        taNot.setWrapStyleWord(true);
        taNot.setFont(Tema.NORMAL);
        taNot.setBackground(Tema.KART);
        taNot.setForeground(Tema.YAZI);
        taNot.setCaretColor(Tema.YAZI);
        taNot.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        JScrollPane notKaydirma = new JScrollPane(taNot);
        notKaydirma.setPreferredSize(new Dimension(380, 62));
        notKaydirma.setBorder(BorderFactory.createLineBorder(new java.awt.Color(255, 255, 255, 26)));

        satir(form, 0, "Oyun adı", tfAd, null);
        satir(form, 1, "Platform", cbPlatform, null);
        satir(form, 2, "Başlatma yolu", tfExe, btnExe);
        satir(form, 3, "Save klasörü (isteğe bağlı)", tfSave, btnSave);
        satir(form, 4, "Kapak görseli (boşsa otomatik)", tfKapak, btnKapak);
        satir(form, 5, "Toplam oynama süresi", sureSatir, null);
        satir(form, 6, "Durum, Puan ve Favori", etiketSatir, null);
        satir(form, 7, "Kişisel Not (isteğe bağlı)", notKaydirma, null);
        kok.add(form, BorderLayout.CENTER);

        JButton iptal = Dugme.ikincil("İptal");
        iptal.addActionListener(e -> dispose());
        JButton kaydet = Dugme.birincil("Kaydet");
        kaydet.addActionListener(e -> kaydet(mevcut));
        JPanel alt = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        alt.setOpaque(false);
        alt.add(iptal);
        alt.add(kaydet);
        kok.add(alt, BorderLayout.SOUTH);

        onizlemeGuncelle(mevcut);

        setContentPane(kok);
        getRootPane().setDefaultButton(kaydet);
        pack();
        setResizable(false);
        setLocationRelativeTo(sahip);
    }

    private JLabel solukEtiket(String metin) {
        JLabel l = new JLabel(metin);
        l.setFont(Tema.KUCUK);
        l.setForeground(Tema.SOLUK);
        return l;
    }

    private void onizlemeGuncelle(Oyun mevcut) {
        String yol = tfKapak.getText().trim();
        if (!yol.isEmpty() && new File(yol).isFile()) {
            try {
                BufferedImage ham = ImageIO.read(new File(yol));
                if (ham != null) {
                    lblPoster.setText(null);
                    lblPoster.setIcon(new ImageIcon(KapakServisi.kapakKesVeYuvarla(ham, 136, 204, 16)));
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        if (mevcut != null) {
            BufferedImage img = KapakServisi.getir().hemenGetir(mevcut, 136, 204, 16);
            if (img != null) {
                lblPoster.setText(null);
                lblPoster.setIcon(new ImageIcon(img));
            }
        }
    }

    private void satir(JPanel p, int y, String etiket, JComponent alan, JButton buton) {
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0;
        g.gridy = y * 2;
        g.gridwidth = 2;
        g.anchor = GridBagConstraints.WEST;
        g.insets = new Insets(y == 0 ? 0 : 9, 0, 3, 0);
        JLabel l = new JLabel(etiket);
        l.setFont(Tema.KUCUK);
        l.setForeground(Tema.SOLUK);
        p.add(l, g);

        g.gridy = y * 2 + 1;
        g.insets = new Insets(0, 0, 0, 0);
        g.fill = GridBagConstraints.HORIZONTAL;
        g.weightx = 1;
        if (buton == null) {
            p.add(alan, g);
        } else {
            g.gridwidth = 1;
            p.add(alan, g);
            g.gridx = 1;
            g.weightx = 0;
            g.insets = new Insets(0, 8, 0, 0);
            p.add(buton, g);
        }
    }

    private void dosyaSec(JTextField hedef, int mod, FileNameExtensionFilter filtre) {
        JFileChooser fc = new JFileChooser();
        fc.setFileSelectionMode(mod);
        if (filtre != null) fc.setFileFilter(filtre);
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            hedef.setText(fc.getSelectedFile().getAbsolutePath());
        }
    }

    private void kaydet(Oyun mevcut) {
        String ad = tfAd.getText().trim();
        String exe = tfExe.getText().trim();
        if (ad.isEmpty() || exe.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Oyun adı ve başlatma yolu boş olamaz.",
                    "Eksik bilgi", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String save = tfSave.getText().trim();
        String kapak = tfKapak.getText().trim();
        String not = taNot.getText().trim();

        sonuc = OyunDAO.olustur((String) cbPlatform.getSelectedItem(), ad, exe,
                save.isEmpty() ? null : save);
        sonuc.setKapakYolu(kapak.isEmpty() ? null : kapak);
        int girilenSaat = ((Number) spSaat.getValue()).intValue();
        int girilenDk = ((Number) spDakika.getValue()).intValue();
        sonuc.setToplamSureDk(Math.max(0, girilenSaat * 60 + girilenDk));
        sonuc.setFavori(cbFavori.isSelected());
        sonuc.setDurum(DURUM_KODLARI[Math.max(0, cbDurum.getSelectedIndex())]);
        sonuc.setPuan(((Number) spPuan.getValue()).intValue());
        sonuc.setNotlar(not.isEmpty() ? null : not);

        if (mevcut != null) {
            sonuc.setId(mevcut.getId());
            KapakServisi.getir().onbellekTemizle(mevcut);
        }
        dispose();
    }

    public Oyun getSonuc() {
        return sonuc;
    }
}
