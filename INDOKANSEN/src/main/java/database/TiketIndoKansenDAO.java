package main.java.database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/**
 * DAO untuk class TiketIndoKansen (abstract) -> tabel tiket_indokansen (kode_tiket, kode_booking).
 * Tabel ini induk dari informasi_keberangkatan, identitas_penumpang, harga, dan qr_code
 * (keempatnya memakai kode_tiket sebagai PK sekaligus FK ke sini).
 * kode_booking mewakili relasi Pemesanan.listTiket (satu pemesanan punya banyak tiket).
 */
public class TiketIndoKansenDAO {

    /** Insert baris tiket; dipanggil di dalam transaksi pemesanan, SETELAH baris pemesanan dibuat. */
    public void simpan(Connection conn, String kodeTiket, String kodeBooking) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO tiket_indokansen (kode_tiket, kode_booking) VALUES (?, ?)")) {
            ps.setString(1, kodeTiket);
            ps.setString(2, kodeBooking);
            ps.executeUpdate();
        }
    }
}
