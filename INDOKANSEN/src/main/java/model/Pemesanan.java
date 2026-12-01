package main.java.model;
import java.util.ArrayList;

public class Pemesanan {
    private String kodeBooking;
    private String tanggalPemesanan;
    private ArrayList<TiketIndoKansen> listTiket;

    // constructor
    public Pemesanan(String kodeBooking, String tanggalPemesanan) {
        this.kodeBooking = kodeBooking;
        this.tanggalPemesanan = tanggalPemesanan;
        this.listTiket = new ArrayList<>();
    }
    // setter
    public void setKodeBooking(String kodeBooking) {this.kodeBooking = kodeBooking;}
    public void setTanggalPemesanan(String tanggalPemesanan) {this.tanggalPemesanan = tanggalPemesanan;}

    public void addTiket(TiketIndoKansen tiket) {listTiket.add(tiket);} 
    // getter
    public String getKodeBooking() {return kodeBooking;}
    public String getTanggalPemesanan() {return tanggalPemesanan;}
    public ArrayList<TiketIndoKansen> getListTiket() {return listTiket;}

    // ===== BARU: helper untuk mengambil tiap komponen dari listTiket =====
    public InformasiKeberangkatan getInfo() {
        for (TiketIndoKansen t : listTiket)
            if (t instanceof InformasiKeberangkatan) return (InformasiKeberangkatan) t;
        return null;
    }
    public IdentitasPenumpang getIdentitas() {
        for (TiketIndoKansen t : listTiket)
            if (t instanceof IdentitasPenumpang) return (IdentitasPenumpang) t;
        return null;
    }
    public Harga getHarga() {
        for (TiketIndoKansen t : listTiket)
            if (t instanceof Harga) return (Harga) t;
        return null;
    }
    public QRCode getQR() {
        for (TiketIndoKansen t : listTiket)
            if (t instanceof QRCode) return (QRCode) t;
        return null;
    }
}