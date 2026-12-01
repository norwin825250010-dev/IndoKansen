package main.java.model;
import java.awt.Font;
import java.awt.Graphics;

public class InformasiKeberangkatan extends TiketIndoKansen implements CetakTiket {
    private String lokasiAsal;
    private String lokasiTujuan;
    private String jamBerangkat;
    private String jamSampai;
    private String tanggal;
    private String kelas;
    private String nomorKereta;
    private String nomorKursi;

    // constructor
    public InformasiKeberangkatan(String kodeTiket, String lokasiAsal, String lokasiTujuan, 
                                String jamBerangkat, String jamSampai, String tanggal, 
                                String kelas, String nomorKereta, String nomorKursi) {
        super(kodeTiket); // dihubungin ke super class
        this.lokasiAsal = lokasiAsal;
        this.lokasiTujuan = lokasiTujuan;
        this.jamBerangkat = jamBerangkat;
        this.jamSampai = jamSampai;
        this.tanggal = tanggal;
        this.kelas = kelas;
        this.nomorKereta = nomorKereta;
        this.nomorKursi = nomorKursi;
    }

    // setter
    public void setLokasiAsal(String LokasiAsal) { this.lokasiAsal = LokasiAsal; }
    public void setLokasiTujuan(String LokasiTujuan) { this.lokasiTujuan = LokasiTujuan; }
    public void setJamBerangkat(String jamBerangkat) { this.jamBerangkat = jamBerangkat;}
    public void setJamSampai(String jamSampai) {this.jamSampai = jamSampai;}
    public void setTanggal(String tanggal) {this.tanggal = tanggal;}
    public void setKelas(String kelas) {this.kelas = kelas;}
    public void setNomorKereta(String nomorKereta) {this.nomorKereta = nomorKereta;}
    public void setNomorKursi(String nomorKursi) {this.nomorKursi = nomorKursi;}
    
    // getter
    public String getLokasiAsal() {return lokasiAsal;}
    public String getLokasiTujuan() {return lokasiTujuan;}
    public String getJamBerangkat() {return jamBerangkat;}
    public String getJamSampai() {return jamSampai;}
    public String getTanggal() {return tanggal;}
    public String getKelas() {return kelas;}
    public String getNomorKereta() {return nomorKereta;}
    public String getNomorKursi() {return nomorKursi;}

    // untuk membentuk gambar
    @Override
    public void cetakTiket() {
        System.out.println("Rute : " + lokasiAsal + " -> " + lokasiTujuan);
    }

    @Override
    public void menggambarTiket(Graphics g, int x, int y) {
        // Stasiun Asal, Nomor Kereta, & Stasiun Tujuan
        g.setFont(new Font("SansSerif", Font.BOLD, 18));
        g.drawString(lokasiAsal, x, y);
        
        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        g.drawString(nomorKereta, x + 210, y - 2);
        
        g.setFont(new Font("SansSerif", Font.BOLD, 18));
        g.drawString(lokasiTujuan, x + 400, y);

        // Jam Berangkat, Kursi + Kelas, Jam Sampai
        g.setFont(new Font("SansSerif", Font.BOLD, 16));
        g.drawString(jamBerangkat, x, y + 35);
        
        g.setFont(new Font("SansSerif", Font.PLAIN, 13));
        g.drawString(nomorKursi + "   " + kelas, x + 155, y + 35);
        
        g.setFont(new Font("SansSerif", Font.BOLD, 16));
        g.drawString(jamSampai, x + 400, y + 35);

        // Tanggal Berangkat & Tanggal Sampai
        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        g.drawString(tanggal, x, y + 55);
        g.drawString(tanggal, x + 400, y + 55);
    }
}