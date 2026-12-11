package gui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.Timer;

import model.Oyun;
import servis.KapakServisi;
import servis.OyunArama;

/**
 * "Bugün Ne Oynasam?" — Kütüphanedeki oyunlar arasından filtreye göre
 * yavaşlayan çark animasyonuyla rastgele bir oyun seçer ve tek tıkla başlatır.
 */
public class OyunSeciciDialog extends JDialog {
    private static final int POSTER_W = 200;
    private static final int POSTER_H = 296;

    private final List<Oyun> tumOyunlar;
    private final Consumer<Oyun> baslatAksiyonu;
    private final Random rastgele = new Random();

    private final JComboBox<String> cbFiltre = new JComboBox<>(new String[]{
            "Sadece Yüklü Olanlar",
            "Tüm Kütüphane",
            "Hiç Oynanmayanlar (0 dk)",
            "Oynanacak Listem (Backlog)",
            "Favori Oyunlarım"
    });
    private final PosterSahnesi sahne = new PosterSahnesi();
    private final JLabel lblOyunAdi = new JLabel("Çarkı çevirmeye hazır", SwingConstants.CENTER);
    private final JLabel lblDetay = new JLabel("Filtre seçip rastgele bir oyun belirle", SwingConstants.CENTER);
    private final JLabel lblRozet = new JLabel("BUGÜN NE OYNASAM?", SwingConstants.CENTER);

    private final JButton btnCevir = Dugme.birincil("Çarkı Çevir");
    private final JButton btnOyna = Dugme.ikincil("Bu Oyunu Başlat");

    private List<Oyun> adaylar = new ArrayList<>();
    private Oyun gosterilenOyun;
    private Oyun secilenOyun;
    private boolean donuyor = false;
    private Timer animasyon;

    public OyunSeciciDialog(Frame sahip, List<Oyun> tumOyunlar, Consumer<Oyun> baslatAksiyonu) {
        super(sahip, "Bugün Ne Oynasam?", true);
        this.tumOyunlar = tumOyunlar != null ? new ArrayList<>(tumOyunlar) : new ArrayList<>();
        this.baslatAksiyonu = baslatAksiyonu;

        JPanel kok = new JPanel(new BorderLayout(0, 16)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Tema.ortamIsiltisiCiz(g2, getWidth(), getHeight());
                g2.dispose();
            }
        };
        kok.setOpaque(false);
        kok.setBorder(BorderFactory.createEmptyBorder(22, 28, 22, 28));

        // Üst başlık + filtre seçici
        JPanel ust = new JPanel(new BorderLayout(12, 10));
        ust.setOpaque(false);
        JLabel baslik = new JLabel("Bugün Ne Oynasam?");
        baslik.setFont(Tema.BASLIK.deriveFont(22f));
        baslik.setForeground(Tema.YAZI);
        cbFiltre.setPreferredSize(new Dimension(235, 36));
        cbFiltre.addActionListener(e -> adaylariYenile());
        ust.add(baslik, BorderLayout.WEST);
        ust.add(cbFiltre, BorderLayout.EAST);
        kok.add(ust, BorderLayout.NORTH);

        // Merkez animasyonlu poster kartı
        JPanel merkez = new JPanel();
        merkez.setOpaque(false);
        merkez.setLayout(new BoxLayout(merkez, BoxLayout.Y_AXIS));

        lblRozet.setFont(Tema.KUCUK.deriveFont(Font.BOLD, 11.5f));
        lblRozet.setForeground(Tema.VURGU);
        lblRozet.setAlignmentX(CENTER_ALIGNMENT);

        sahne.setAlignmentX(CENTER_ALIGNMENT);

        lblOyunAdi.setFont(Tema.BASLIK.deriveFont(20f));
        lblOyunAdi.setForeground(Tema.YAZI);
        lblOyunAdi.setAlignmentX(CENTER_ALIGNMENT);

        lblDetay.setFont(Tema.NORMAL);
        lblDetay.setForeground(Tema.SOLUK);
        lblDetay.setAlignmentX(CENTER_ALIGNMENT);

        merkez.add(lblRozet);
        merkez.add(Box.createVerticalStrut(10));
        merkez.add(sahne);
        merkez.add(Box.createVerticalStrut(14));
        merkez.add(lblOyunAdi);
        merkez.add(Box.createVerticalStrut(4));
        merkez.add(lblDetay);
        kok.add(merkez, BorderLayout.CENTER);

        // Alt butonlar
        btnCevir.addActionListener(e -> carkiCevir());
        btnOyna.setEnabled(false);
        btnOyna.addActionListener(e -> {
            if (secilenOyun != null && baslatAksiyonu != null) {
                Oyun hedef = secilenOyun;
                dispose();
                baslatAksiyonu.accept(hedef);
            }
        });
        JButton btnKapat = Dugme.ikincil("Kapat");
        btnKapat.addActionListener(e -> dispose());

        JPanel alt = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        alt.setOpaque(false);
        alt.add(btnCevir);
        alt.add(btnOyna);
        alt.add(btnKapat);
        kok.add(alt, BorderLayout.SOUTH);

        adaylariYenile();

        setContentPane(kok);
        setSize(520, 560);
        setResizable(false);
        setLocationRelativeTo(sahip);
    }

    private void adaylariYenile() {
        int secim = cbFiltre.getSelectedIndex();
        adaylar = new ArrayList<>();
        for (Oyun o : tumOyunlar) {
            if (secim == 0 && !OyunArama.diskteYukluMu(o)) continue;
            if (secim == 2 && o.getToplamSureDk() > 0) continue;
            if (secim == 3 && !Oyun.DURUM_OYNANACAK.equals(o.getDurum())) continue;
            if (secim == 4 && !o.isFavori()) continue;
            adaylar.add(o);
        }
        // Yüklü oyun yoksa kullanıcıyı boş ekranla bırakmamak için tüm kütüphaneye düş
        if (adaylar.isEmpty() && secim == 0 && !tumOyunlar.isEmpty()) {
            cbFiltre.setSelectedIndex(1);
            return;
        }

        if (adaylar.isEmpty()) {
            gosterilenOyun = null;
            secilenOyun = null;
            lblOyunAdi.setText("Bu filtrede oyun yok");
            lblDetay.setText("Farklı bir filtre seçerek tekrar deneyebilirsin.");
            btnCevir.setEnabled(false);
            btnOyna.setEnabled(false);
        } else {
            gosterilenOyun = adaylar.get(0);
            lblOyunAdi.setText(adaylar.size() + " oyun hazır");
            lblDetay.setText("Rastgele seçim için \"Çarkı Çevir\" butonuna bas");
            btnCevir.setEnabled(true);
        }
        sahne.repaint();
    }

    private void carkiCevir() {
        if (donuyor || adaylar.isEmpty()) return;
        donuyor = true;
        secilenOyun = null;
        btnCevir.setEnabled(false);
        btnOyna.setEnabled(false);
        cbFiltre.setEnabled(false);
        lblRozet.setText("SEÇİLİYOR...");
        lblRozet.setForeground(Tema.VURGU);

        Oyun kazanan = adaylar.get(rastgele.nextInt(adaylar.size()));
        int toplamAdim = Math.min(24, Math.max(14, adaylar.size() * 2));
        int[] adim = {0};

        animasyon = new Timer(45, null);
        animasyon.addActionListener(e -> {
            adim[0]++;
            if (adim[0] < toplamAdim) {
                Oyun sonraki = adaylar.get(rastgele.nextInt(adaylar.size()));
                gosterilenOyun = sonraki;
                lblOyunAdi.setText(sonraki.getAd());
                lblDetay.setText(sonraki.getPlatform() + "  ·  " + Tema.sureYaz(sonraki.getToplamSureDk()));
                sahne.repaint();

                // Çark gibi kademeli yavaşlama
                int yeniGecikme = 45 + (int) Math.pow(adim[0] / (double) toplamAdim, 2.2) * 230;
                animasyon.setDelay(yeniGecikme);
            } else {
                animasyon.stop();
                donuyor = false;
                gosterilenOyun = kazanan;
                secilenOyun = kazanan;
                Tema.oyunaGoreGuncelle(kazanan);

                lblRozet.setText("BUGÜNÜN SEÇİLEN OYUNU!");
                lblRozet.setForeground(Tema.BASARI);
                lblOyunAdi.setText(kazanan.getAd());

                StringBuilder det = new StringBuilder();
                det.append(kazanan.getPlatform())
                        .append("  ·  ").append(Tema.sureYaz(kazanan.getToplamSureDk()));
                if (kazanan.getPuan() > 0) det.append("  ·  Puan: ").append(kazanan.getPuan()).append("/10");
                if (!kazanan.getDurumEtiket().isEmpty()) det.append("  ·  ").append(kazanan.getDurumEtiket());
                lblDetay.setText(det.toString());

                btnCevir.setText("Tekrar Çevir");
                btnCevir.setEnabled(true);
                btnOyna.setEnabled(true);
                cbFiltre.setEnabled(true);
                sahne.repaint();
                repaint();
            }
        });
        animasyon.start();
    }

    @Override
    public void dispose() {
        if (animasyon != null) animasyon.stop();
        super.dispose();
    }

    private class PosterSahnesi extends JPanel {
        PosterSahnesi() {
            setOpaque(false);
            setPreferredSize(new Dimension(POSTER_W + 16, POSTER_H + 16));
            setMaximumSize(new Dimension(POSTER_W + 16, POSTER_H + 16));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int x = 8, y = 8;
            // Dış neon parlama halkası
            if (secilenOyun != null && !donuyor) {
                g2.setColor(Tema.alfa(Tema.VURGU, 90));
                g2.setStroke(new BasicStroke(6f));
                g2.drawRoundRect(x - 2, y - 2, POSTER_W + 4, POSTER_H + 4, 22, 22);
            }

            if (gosterilenOyun != null) {
                BufferedImage img = KapakServisi.getir().hemenGetir(gosterilenOyun, POSTER_W, POSTER_H, 18);
                if (img != null) {
                    g2.drawImage(img, x, y, null);
                }
            } else {
                g2.setColor(Tema.KART);
                g2.fillRoundRect(x, y, POSTER_W, POSTER_H, 18, 18);
            }

            g2.setPaint(new GradientPaint(x, y, Tema.VURGU, x + POSTER_W, y + POSTER_H, Tema.VURGU_IKINCIL));
            g2.setStroke(new BasicStroke(donuyor ? 2.8f : 2.2f));
            g2.drawRoundRect(x, y, POSTER_W - 1, POSTER_H - 1, 18, 18);
            g2.dispose();
        }
    }
}
