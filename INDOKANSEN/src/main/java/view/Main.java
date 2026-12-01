package main.java.view;

import java.sql.SQLException;

import main.java.database.InformasiKeberangkatanDAO;
import main.java.database.InformasiKeberangkatanDAO.DetailKeberangkatan;
import main.java.database.PemesananDAO;
import main.java.database.QRCodeDAO;
import main.java.model.CetakTiket;
import main.java.model.Pemesanan;
import main.java.model.TiketIndoKansen;

public class Main {
    public static void main(String[] args) {
        InformasiKeberangkatanDAO jadwalDAO = new InformasiKeberangkatanDAO();
        PemesananDAO pemesananDAO = new PemesananDAO();
        QRCodeDAO qrDAO = new QRCodeDAO();

        int idJadwal = 1;
        String kelas = "Bisnis";
        String kursi = args.length > 0 ? args[0] : "5A";   // bisa ganti kursi lewat argumen: java ... App 6B

        try {
            // 1. lihat jadwal + harga dulu
            DetailKeberangkatan detail = jadwalDAO.getDetailKeberangkatan(idJadwal, kelas);
            if (detail == null) {
                System.out.println("Jadwal " + idJadwal + " / kelas " + kelas + " tidak ditemukan di database.");
                return;
            }
            System.out.println("== Pilihan ==");
            detail.informasi.cetakTiket();
            detail.harga.cetakTiket();

            // 2. simpan pemesanan (transaksional)
            Pemesanan p = pemesananDAO.simpanPemesanan("Win", "3171000000000001", idJadwal, kelas, kursi);
            System.out.println("\n== Pemesanan berhasil ==");
            System.out.println("Kode booking : " + p.getKodeBooking());
            System.out.println("Waktu        : " + p.getTanggalPemesanan());
            System.out.println("Kursi        : " + p.getInfo().getNomorKursi());

            // 3. cetak semua komponen tiket
            System.out.println("\n== E-Ticket ==");
            for (TiketIndoKansen t : p.getListTiket()) {
                if (t instanceof CetakTiket) ((CetakTiket) t).cetakTiket();
            }

            // 4. QR data + verifikasi
            String qr = qrDAO.ambilQRData(p.getKodeBooking());
            System.out.println("\nQR data      : " + qr);
            System.out.println("QR valid?    : " + qrDAO.verifikasiQR(qr));

        } catch (IllegalStateException | IllegalArgumentException e) {
            System.out.println("Gagal: " + e.getMessage());      // kursi sudah dipesan / data tidak valid
        } catch (SQLException e) {
            System.out.println("Error database: " + e.getMessage());
        }
    }
}