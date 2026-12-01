package main.java.model;
import java.awt.Font;
import java.awt.Graphics;

public class Harga extends TiketIndoKansen implements CetakTiket {
    private double hargaTiket;
    private String nomorUnik;
    // constructor
    public Harga(String kodeTiket, double hargaTiket, String nomorUnik) {
        super(kodeTiket);   
        this.hargaTiket = hargaTiket;
        this.nomorUnik = nomorUnik;
    }
    // setter
    public void setHargaTiket(double hargaTiket) {this.hargaTiket = hargaTiket;}
    public void setNomorUnik(String nomorUnik) {this.nomorUnik = nomorUnik;}
    // getter
    public double getHargaTiket() {return hargaTiket;}
    public String getNomorUnik() {return nomorUnik;}
    // untuk membentuk gambar
    @Override
    public void cetakTiket() {
        System.out.println("Harga : Rp " + hargaTiket);
    }

    @Override
    public void menggambarTiket(Graphics g, int x, int y) {
        g.setFont(new Font("SansSerif", Font.PLAIN, 13));
        g.drawString("Rp" + String.format("%,.0f", hargaTiket).replace(',', '.'), x, y);
        
        g.setFont(new Font("SansSerif", Font.BOLD, 12));
        g.drawString(nomorUnik, x, y + 25);
    }
}