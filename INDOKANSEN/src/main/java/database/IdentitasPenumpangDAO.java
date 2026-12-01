package main.java.database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import main.java.model.IdentitasPenumpang;

/**
 * DAO untuk class IdentitasPenumpang -> tabel identitas_penumpang
 * (kode_tiket, nama_penumpang, nomor_identitas = NIK). Satu baris per tiket.
 */
public class IdentitasPenumpangDAO {

    /** Insert identitas penumpang untuk satu tiket; dipanggil di dalam transaksi pemesanan. */
    public void simpan(Connection conn, String kodeTiket, String nama, String nomorIdentitas) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO identitas_penumpang (kode_tiket, nama_penumpang, nomor_identitas) VALUES (?, ?, ?)")) {
            ps.setString(1, kodeTiket);
            ps.setString(2, nama);
            ps.setString(3, nomorIdentitas);
            ps.executeUpdate();
        }
    }

    // ------------------------------------------------------------------
    // ADMIN: daftar & hapus penumpang (penumpang = satu NIK)
    // ------------------------------------------------------------------

    /** Satu baris penumpang untuk tabel Admin, lengkap dengan jumlah pemesanannya. */
    public static class PenumpangItem {
        public final String nama, nomorIdentitas;
        public final long jumlahPemesanan;

        public PenumpangItem(String nama, String nomorIdentitas, long jumlahPemesanan) {
            this.nama = nama;
            this.nomorIdentitas = nomorIdentitas;
            this.jumlahPemesanan = jumlahPemesanan;
        }
    }

    /** Semua penumpang (per NIK; nama = nama pada pemesanan terbaru) beserta jumlah pemesanannya, urut nama. */
    public List<PenumpangItem> getSemuaPenumpang() throws SQLException {
        String sql =
            "SELECT ip.nomor_identitas, " +
            "       (ARRAY_AGG(ip.nama_penumpang ORDER BY p.tanggal_pemesanan DESC))[1] AS nama, " +
            "       COUNT(*) AS jumlah " +
            "FROM identitas_penumpang ip " +
            "JOIN tiket_indokansen t ON t.kode_tiket = ip.kode_tiket " +
            "JOIN pemesanan p ON p.kode_booking = t.kode_booking " +
            "GROUP BY ip.nomor_identitas " +
            "ORDER BY nama, ip.nomor_identitas";
        List<PenumpangItem> hasil = new ArrayList<>();
        try (Connection conn = PostgreSQLConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                hasil.add(new PenumpangItem(rs.getString("nama"), rs.getString("nomor_identitas"),
                        rs.getLong("jumlah")));
            }
        }
        return hasil;
    }

    /**
     * Menghapus penumpang (semua pemesanan ber-NIK itu) dalam satu transaksi.
     * Penghapusan hanya jalan jika sertakanPemesanan = true; tiket, harga, dan QR ikut terhapus
     * lewat ON DELETE CASCADE dan kursinya kosong lagi.
     *
     * @throws IllegalArgumentException jika penumpang tidak ditemukan (mis. sudah dihapus)
     * @throws IllegalStateException    jika sertakanPemesanan = false
     */
    public void hapusPenumpang(String nomorIdentitas, boolean sertakanPemesanan) throws SQLException {
        Connection conn = null;
        try {
            conn = PostgreSQLConnection.getConnection();
            conn.setAutoCommit(false);

            // kunci baris pemesanan milik NIK ini supaya tidak berubah selama proses
            List<String> kodeBooking = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT p.kode_booking FROM pemesanan p " +
                    "JOIN tiket_indokansen t ON t.kode_booking = p.kode_booking " +
                    "JOIN identitas_penumpang ip ON ip.kode_tiket = t.kode_tiket " +
                    "WHERE ip.nomor_identitas = ? FOR UPDATE OF p")) {
                ps.setString(1, nomorIdentitas);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) kodeBooking.add(rs.getString(1));
                }
            }
            if (kodeBooking.isEmpty()) {
                throw new IllegalArgumentException("Penumpang tidak ditemukan (mungkin sudah dihapus)");
            }
            if (!sertakanPemesanan) {
                throw new IllegalStateException("Penumpang masih punya " + kodeBooking.size()
                        + " pemesanan. Hapus pemesanannya dulu, atau hapus penumpang beserta pemesanannya.");
            }

            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM pemesanan WHERE kode_booking = ?")) {
                for (String kode : kodeBooking) {
                    ps.setString(1, kode);
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            conn.commit();
        } catch (SQLException | RuntimeException e) {
            if (conn != null) {
                try { conn.rollback(); } catch (SQLException ignored) { }
            }
            throw e;
        } finally {
            if (conn != null) {
                try { conn.setAutoCommit(true); conn.close(); } catch (SQLException ignored) { }
            }
        }
    }

    /** Membentuk objek model IdentitasPenumpang dari kolom ip.nama_penumpang & ip.nomor_identitas pada ResultSet gabungan. */
    static IdentitasPenumpang baca(ResultSet rs, String kodeTiket) throws SQLException {
        return new IdentitasPenumpang(kodeTiket, rs.getString("nama_penumpang"), rs.getString("nomor_identitas"));
    }
}
