package main.java.database;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

import main.java.model.Harga;

/**
 * DAO untuk class Harga.
 *   - tabel harga (kode_tiket, harga_tiket, nomor_unik): harga yang dibayar per tiket
 *   - tabel tarif (daftar harga per jadwal + kelas, diisi Admin): sumber harga saat memesan
 */
public class HargaDAO {

    /** Satu baris tarif: id_tarif + harganya. */
    public static class Tarif {
        public final int idTarif;
        public final double harga;

        public Tarif(int idTarif, double harga) {
            this.idTarif = idTarif;
            this.harga = harga;
        }
    }

    /** Kelas dan harganya untuk satu jadwal (urutan: termurah dulu). */
    public Map<String, Double> getTarifPerKelas(int idJadwal) throws SQLException {
        String sql = "SELECT kelas, harga FROM tarif WHERE id_jadwal = ? ORDER BY harga";
        Map<String, Double> hasil = new LinkedHashMap<>();
        try (Connection conn = PostgreSQLConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, idJadwal);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) hasil.put(rs.getString("kelas"), rs.getDouble("harga"));
            }
        }
        return hasil;
    }

    /**
     * Mencari tarif untuk (jadwal, kelas) di dalam transaksi pemesanan.
     *
     * @throws IllegalArgumentException jika kelas itu tidak punya tarif di jadwal tersebut
     */
    public Tarif cariTarif(Connection conn, int idJadwal, String kelas) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id_tarif, harga FROM tarif WHERE id_jadwal = ? AND kelas = ?")) {
            ps.setInt(1, idJadwal);
            ps.setString(2, kelas);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new IllegalArgumentException(
                            "Tarif kelas '" + kelas + "' tidak tersedia untuk jadwal " + idJadwal);
                }
                return new Tarif(rs.getInt("id_tarif"), rs.getDouble("harga"));
            }
        }
    }

    /** Insert baris tabel harga untuk satu tiket (di dalam transaksi pemesanan). */
    public void simpan(Connection conn, String kodeTiket, double hargaTiket, String nomorUnik) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO harga (kode_tiket, harga_tiket, nomor_unik) VALUES (?, ?, ?)")) {
            ps.setString(1, kodeTiket);
            ps.setBigDecimal(2, BigDecimal.valueOf(hargaTiket));
            ps.setString(3, nomorUnik);
            ps.executeUpdate();
        }
    }

    /** Membentuk objek model Harga dari kolom h.harga_tiket & h.nomor_unik pada ResultSet gabungan. */
    static Harga baca(ResultSet rs, String kodeTiket) throws SQLException {
        return new Harga(kodeTiket, rs.getDouble("harga_tiket"), rs.getString("nomor_unik"));
    }
}
