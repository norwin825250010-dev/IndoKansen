package main.java.model;
import java.awt.Color;
import java.awt.Graphics;

public class QRCode extends TiketIndoKansen implements CetakTiket {
    private float sisi;

    // constructor
    public QRCode(String kodeTiket, float sisi) {
        super(kodeTiket);
        this.sisi = sisi;   
    }
    // setter
    public void setSisi(float sisi) {this.sisi = sisi;}
    // getter
    public float getSisi() {return sisi;}
    // untuk membentuk gambar
    @Override
    public void cetakTiket() {
        System.out.println("QR Code OK");
    }
    @Override
    public void menggambarTiket(Graphics g, int x, int y) {
        int sz = (int) sisi;

        // Matriks 21x21 modul (ukuran QR versi 1). Isi modul data diturunkan dari kodeTiket, sehingga
        // setiap pemesanan (kodeTiket unik) mendapat gambar QR yang berbeda, dan pemesanan yang sama
        // selalu menghasilkan gambar yang sama setiap kali digambar ulang.
        int steps = 21;
        int bs = Math.max(1, sz / steps);
        boolean[][] modul = susunModul(steps, getKodeTiket());

        for (int i = 0; i < steps; i++) {
            for (int j = 0; j < steps; j++) {
                g.setColor(modul[i][j] ? Color.BLACK : Color.WHITE);
                g.fillRect(x + (i * bs), y + (j * bs), bs, bs);
            }
        }

        // Bingkai luar berwarna hitam
        g.setColor(Color.BLACK);
        g.drawRect(x, y, steps * bs, steps * bs);
    }

    /**
     * Menyusun matriks modul: tiga pola sudut ("finder") seperti QR asli, sisanya modul data
     * dari hash SHA-256 kodeTiket. Catatan: ini gambar visual, bukan QR yang bisa dipindai kamera.
     */
    private static boolean[][] susunModul(int steps, String kode) {
        byte[] bit = hash(kode == null ? "" : kode, 2 * 32);     // 512 bit > 21*21 = 441 modul
        boolean[][] m = new boolean[steps][steps];
        int n = 0;
        for (int i = 0; i < steps; i++) {
            for (int j = 0; j < steps; j++, n++) {
                m[i][j] = ((bit[n / 8] >> (n % 8)) & 1) == 1;
            }
        }
        // pola sudut kiri-atas, kanan-atas, kiri-bawah (7x7 + 1 modul pemisah putih)
        for (int[] sudut : new int[][] { {0, 0}, {steps - 7, 0}, {0, steps - 7} }) {
            int ox = sudut[0], oy = sudut[1];
            for (int dx = -1; dx <= 7; dx++) {
                for (int dy = -1; dy <= 7; dy++) {
                    int px = ox + dx, py = oy + dy;
                    if (px < 0 || py < 0 || px >= steps || py >= steps) continue;
                    boolean dalam = dx >= 0 && dx <= 6 && dy >= 0 && dy <= 6;
                    boolean hitam = dalam && (dx == 0 || dx == 6 || dy == 0 || dy == 6
                            || (dx >= 2 && dx <= 4 && dy >= 2 && dy <= 4));
                    m[px][py] = hitam;
                }
            }
        }
        return m;
    }

    /** Menghasilkan 'panjang' byte dari SHA-256(kode + penghitung). */
    private static byte[] hash(String kode, int panjang) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hasil = new byte[panjang];
            for (int blok = 0; blok * 32 < panjang; blok++) {
                md.reset();
                byte[] h = md.digest((kode + "#" + blok).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                System.arraycopy(h, 0, hasil, blok * 32, Math.min(32, panjang - blok * 32));
            }
            return hasil;
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 tidak tersedia", e);
        }
    }
}
