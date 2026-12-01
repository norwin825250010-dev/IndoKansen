package main.java.model;
import java.awt.Graphics;

public abstract class TiketIndoKansen {
    protected String kodeTiket;

    public TiketIndoKansen() {}

    //Constructor
    public TiketIndoKansen(String kodeTiket) {
        this.kodeTiket = kodeTiket;
    }
    // setter
    public void setKodeTiket(String kodeTiket) {
        this.kodeTiket = kodeTiket;
    }
    // getter
    public String getKodeTiket() {
        return kodeTiket;
    }
    // untuk membentuk gambar
    public abstract void menggambarTiket(Graphics g, int x, int y);
}