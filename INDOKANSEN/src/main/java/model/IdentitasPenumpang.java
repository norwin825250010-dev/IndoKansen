package main.java.model;
import java.awt.Font;
import java.awt.Graphics;

public class IdentitasPenumpang extends TiketIndoKansen implements CetakTiket {
    private String namaPenumpang;
    private String nomorIdentitas;

    // constructor
    public IdentitasPenumpang(String kodeTiket, String namaPenumpang, String nomorIdentitas) {
        super(kodeTiket);
        this.namaPenumpang = namaPenumpang;
        this.nomorIdentitas = nomorIdentitas;
    }
    // setter
    public void setNamaPenumpang(String namaPenumpang) { this.namaPenumpang = namaPenumpang; }
    public void setNomorIdentitas(String nomorIdentitas) { this.nomorIdentitas = nomorIdentitas; }
    // getter
    public String getNamaPenumpang() { return namaPenumpang; }
    public String getNomorIdentitas() { return nomorIdentitas; }
    // untuk membentuk gambar
    @Override
    public void cetakTiket() {
        System.out.println("Nama : " + namaPenumpang);
        System.out.println("NIK  : " + nomorIdentitas);
    }

    @Override
    public void menggambarTiket(Graphics g, int x, int y) {
        g.setFont(new Font("SansSerif", Font.BOLD, 14));
        g.drawString(namaPenumpang, x, y);
        g.setFont(new Font("SansSerif", Font.PLAIN, 13));
        g.drawString(nomorIdentitas, x, y + 20);
    }
}