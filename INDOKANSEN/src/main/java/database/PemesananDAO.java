package main.java.database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.security.SecureRandom;

import main.java.database.HargaDAO.Tarif;
import main.java.model.Pemesanan;

/**
 * DAO untuk class Pemesanan -> tabel pemesanan (kode_booking, tanggal_pemesanan).
 *
 * Satu pemesanan punya tiket (tiket_indokansen, TiketIndoKansenDAO) yang terdiri dari 4 tabel anak:
 *   informasi_keberangkatan (InformasiKeberangkatanDAO), identitas_penumpang (IdentitasPenumpangDAO),
 *   harga (HargaDAO), qr_code (QRCodeDAO).
 * Class ini mengatur transaksi yang menyimpan semuanya sekaligus (ACID).
 */
public class PemesananDAO {

    private static final DateTimeFormatter FMT_BOOKING = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter FMT_WAKTU   = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String SQLSTATE_UNIQUE_VIOLATION = "23505";

    private static final String ALFABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // tanpa O/0/I/1
    private static final SecureRandom RANDOM = new SecureRandom();

    private final TiketIndoKansenDAO tiketDAO = new TiketIndoKansenDAO();
    private final InformasiKeberangkatanDAO informasiDAO = new InformasiKeberangkatanDAO();
    private final IdentitasPenumpangDAO penumpangDAO = new IdentitasPenumpangDAO();
    private final HargaDAO hargaDAO = new HargaDAO();
    private final QRCodeDAO qrDAO = new QRCodeDAO();

    // ------------------------------------------------------------------
    // SIMPAN PEMESANAN (transaksional)
    // ------------------------------------------------------------------

    /**
     * Menyimpan satu pemesanan (1 penumpang, 1 kursi) dalam satu transaksi.
     * Langkah-langkah (semua atau tidak sama sekali):
     *   a. kunci baris jadwal (SELECT ... FOR UPDATE) supaya booking di jadwal yang sama berurutan
     *   b. ambil tarif sesuai jadwal + kelas
     *   c. cek kursi belum terpakai DI KELAS ITU (kursi kelas lain di jadwal yang sama tidak dihitung)
     *   d. insert pemesanan + tiket_indokansen
     *   e. insert informasi_keberangkatan, identitas_penumpang, harga, dan qr_code
     *   f. commit; kalau ada error apa pun -> rollback
     *
     * @throws IllegalArgumentException jika input tidak valid / jadwal atau tarif tidak ditemukan
     * @throws IllegalStateException    jika kursi pada kelas itu sudah dipesan orang lain
     * @throws SQLException             jika terjadi kesalahan database (sudah di-rollback)
     */
    public Pemesanan simpanPemesanan(String namaPenumpang, String nomorIdentitas,
                                     int idJadwal, String kelas, String nomorKursi) throws SQLException {

        validasi(namaPenumpang, "Nama penumpang");
        validasi(nomorIdentitas, "Nomor identitas");
        validasi(kelas, "Kelas");
        validasi(nomorKursi, "Nomor kursi");

        Connection conn = null;
        try {
            conn = PostgreSQLConnection.getConnection();
            conn.setAutoCommit(false);                                   // mulai transaksi
            conn.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);

            // a. kunci jadwal
            if (!kunciJadwal(conn, idJadwal)) {
                throw new IllegalArgumentException("Jadwal dengan id " + idJadwal + " tidak ditemukan");
            }

            // b. tarif (jadwal + kelas)
            Tarif tarif = hargaDAO.cariTarif(conn, idJadwal, kelas);

            // c. cek kursi per kelas
            if (kursiSudahDipesan(conn, idJadwal, kelas, nomorKursi)) {
                throw new IllegalStateException("Kursi " + nomorKursi + " (" + kelas + ") sudah dipesan");
            }

            // d + e. pemesanan, tiket, dan 4 tabel anak
            String kodeBooking = buatKode("IK" + LocalDate.now().format(FMT_BOOKING), 6);
            String kodeTiket   = buatKode("TKT", 8);
            String nomorUnik   = buatKode("", 10);
            String qrData      = qrDAO.generateQRData(kodeBooking, kodeTiket, idJadwal, nomorKursi);

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO pemesanan (kode_booking, tanggal_pemesanan) VALUES (?, ?)")) {
                ps.setString(1, kodeBooking);
                ps.setTimestamp(2, Timestamp.valueOf(LocalDateTime.now()));
                ps.executeUpdate();
            }
            tiketDAO.simpan(conn, kodeTiket, kodeBooking);
            informasiDAO.simpan(conn, kodeTiket, idJadwal, kelas, nomorKursi.trim());
            penumpangDAO.simpan(conn, kodeTiket, namaPenumpang.trim(), nomorIdentitas.trim());
            hargaDAO.simpan(conn, kodeTiket, tarif.harga, nomorUnik);
            qrDAO.simpan(conn, kodeTiket, kodeBooking, qrData);

            conn.commit();                                               // f. sukses

            // Susun objek model setelah commit; datanya diambil ulang dari DB agar konsisten.
            return ambilPemesanan(kodeBooking);

        } catch (SQLException e) {
            rollbackQuietly(conn);
            if (SQLSTATE_UNIQUE_VIOLATION.equals(e.getSQLState())
                    && e.getMessage() != null && e.getMessage().contains("uq_informasi_jadwal_kelas_kursi")) {
                throw new IllegalStateException("Kursi " + nomorKursi + " (" + kelas + ") sudah dipesan");
            }
            throw e;
        } catch (RuntimeException e) {
            rollbackQuietly(conn);
            throw e;
        } finally {
            closeQuietly(conn);
        }
    }

    // ------------------------------------------------------------------
    // AMBIL PEMESANAN LENGKAP (dipakai e-ticket baru maupun e-ticket dari Riwayat)
    // ------------------------------------------------------------------

    /**
     * Membaca satu pemesanan beserta penumpang, jadwal, tarif, harga, dan QR-nya dari database, lalu
     * menyusunnya ke objek Pemesanan (listTiket berisi IdentitasPenumpang, InformasiKeberangkatan,
     * Harga, QRCode). Karena semuanya dibaca dari tabel, e-ticket pemesanan lama bisa digambar ulang.
     *
     * @return Pemesanan, atau null jika kode booking tidak ada
     */
    public Pemesanan ambilPemesanan(String kodeBooking) throws SQLException {
        String sql =
            "SELECT p.kode_booking, p.tanggal_pemesanan, t.kode_tiket, ik.nomor_kursi, " +
            "       ip.nama_penumpang, ip.nomor_identitas, " +
            "       ik.nomor_kereta, ik.lokasi_asal, ik.lokasi_tujuan, ik.jam_berangkat, ik.jam_sampai, ik.tanggal, " +
            "       ik.kelas, h.harga_tiket, h.nomor_unik " +
            "FROM pemesanan p " +
            "JOIN tiket_indokansen          t  ON t.kode_booking = p.kode_booking " +
            "JOIN informasi_keberangkatan   ik ON ik.kode_tiket  = t.kode_tiket " +
            "JOIN identitas_penumpang       ip ON ip.kode_tiket  = t.kode_tiket " +
            "JOIN harga                     h  ON h.kode_tiket   = t.kode_tiket " +
            "JOIN qr_code                   q  ON q.kode_tiket   = t.kode_tiket " +
            "WHERE p.kode_booking = ?";

        try (Connection conn = PostgreSQLConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, kodeBooking);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;

                String kodeTiket = rs.getString("kode_tiket");
                String waktu = rs.getTimestamp("tanggal_pemesanan").toLocalDateTime().format(FMT_WAKTU);

                Pemesanan pemesanan = new Pemesanan(rs.getString("kode_booking"), waktu);
                pemesanan.addTiket(IdentitasPenumpangDAO.baca(rs, kodeTiket));
                pemesanan.addTiket(InformasiKeberangkatanDAO.bacaInformasiTiket(rs, kodeTiket, rs.getString("nomor_kursi")));
                pemesanan.addTiket(HargaDAO.baca(rs, kodeTiket));
                pemesanan.addTiket(QRCodeDAO.baca(rs, kodeTiket));
                return pemesanan;
            }
        }
    }

    // ------------------------------------------------------------------
    // DATA UNTUK DASHBOARD
    // ------------------------------------------------------------------

    /** Satu baris riwayat pemesanan untuk tabel dashboard. */
    public static class RingkasanPemesanan {
        public final String kodeBooking, waktu, nama, rute, kursi, kelas;
        public final double harga;

        public RingkasanPemesanan(String kodeBooking, String waktu, String nama, String rute,
                                  String kursi, String kelas, double harga) {
            this.kodeBooking = kodeBooking;
            this.waktu = waktu;
            this.nama = nama;
            this.rute = rute;
            this.kursi = kursi;
            this.kelas = kelas;
            this.harga = harga;
        }
    }

    /** Angka ringkasan untuk kartu statistik. */
    public static class Statistik {
        public final long jumlahPemesanan;
        public final double totalPendapatan;

        public Statistik(long jumlahPemesanan, double totalPendapatan) {
            this.jumlahPemesanan = jumlahPemesanan;
            this.totalPendapatan = totalPendapatan;
        }
    }

    /** Nomor kursi yang sudah dipesan pada satu jadwal DI SATU KELAS. */
    public Set<String> getKursiTerpakai(int idJadwal, String kelas) throws SQLException {
        String sql = "SELECT nomor_kursi FROM informasi_keberangkatan WHERE id_jadwal = ? AND kelas = ?";
        Set<String> hasil = new LinkedHashSet<>();
        try (Connection conn = PostgreSQLConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, idJadwal);
            ps.setString(2, kelas);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) hasil.add(rs.getString("nomor_kursi"));
            }
        }
        return hasil;
    }

    /** Riwayat pemesanan terbaru (maksimal 100 baris). */
    public List<RingkasanPemesanan> getRiwayat() throws SQLException {
        String sql =
            "SELECT p.kode_booking, p.tanggal_pemesanan, ip.nama_penumpang AS nama, ik.lokasi_asal, " +
            "       ik.lokasi_tujuan, ik.nomor_kursi, ik.kelas, h.harga_tiket " +
            "FROM pemesanan p " +
            "JOIN tiket_indokansen        t  ON t.kode_booking = p.kode_booking " +
            "JOIN informasi_keberangkatan ik ON ik.kode_tiket  = t.kode_tiket " +
            "JOIN identitas_penumpang     ip ON ip.kode_tiket  = t.kode_tiket " +
            "JOIN harga                   h  ON h.kode_tiket   = t.kode_tiket " +
            "ORDER BY p.tanggal_pemesanan DESC LIMIT 100";
        List<RingkasanPemesanan> hasil = new ArrayList<>();
        try (Connection conn = PostgreSQLConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                hasil.add(new RingkasanPemesanan(
                        rs.getString("kode_booking"),
                        rs.getTimestamp("tanggal_pemesanan").toLocalDateTime().format(FMT_WAKTU),
                        rs.getString("nama"),
                        rs.getString("lokasi_asal") + " -> " + rs.getString("lokasi_tujuan"),
                        rs.getString("nomor_kursi"),
                        rs.getString("kelas"),
                        rs.getDouble("harga_tiket")));
            }
        }
        return hasil;
    }

    /** Jumlah pemesanan dan total pendapatan (seluruh data, bukan cuma 100 terbaru). */
    public Statistik getStatistik() throws SQLException {
        String sql = "SELECT COUNT(*) AS jumlah, COALESCE(SUM(h.harga_tiket), 0) AS total " +
                     "FROM pemesanan p JOIN tiket_indokansen t ON t.kode_booking = p.kode_booking " +
                     "JOIN harga h ON h.kode_tiket = t.kode_tiket";
        try (Connection conn = PostgreSQLConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return new Statistik(rs.getLong("jumlah"), rs.getDouble("total"));
        }
    }

    /**
     * Menghapus satu pemesanan (khusus Admin). Baris tiket_indokansen beserta informasi_keberangkatan,
     * identitas_penumpang, harga, dan qr_code ikut terhapus (ON DELETE CASCADE), kursinya kosong lagi,
     * dan total pemesanan / pendapatan berkurang.
     *
     * @throws IllegalArgumentException jika kode booking tidak ditemukan (mis. sudah dihapus)
     */
    public void hapusPemesanan(String kodeBooking) throws SQLException {
        try (Connection conn = PostgreSQLConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM pemesanan WHERE kode_booking = ?")) {
            ps.setString(1, kodeBooking);
            if (ps.executeUpdate() == 0) {
                throw new IllegalArgumentException("Pemesanan " + kodeBooking
                        + " tidak ditemukan (mungkin sudah dihapus)");
            }
        }
    }

    // ------------------------------------------------------------------
    // Helper privat
    // ------------------------------------------------------------------

    private boolean kunciJadwal(Connection conn, int idJadwal) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT 1 FROM jadwal WHERE id_jadwal = ? FOR UPDATE")) {
            ps.setInt(1, idJadwal);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** Kursi dianggap terpakai bila tiket lain di jadwal + kelas yang sama sudah memakainya. */
    private boolean kursiSudahDipesan(Connection conn, int idJadwal, String kelas, String nomorKursi)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT 1 FROM informasi_keberangkatan WHERE id_jadwal = ? AND kelas = ? AND nomor_kursi = ?")) {
            ps.setInt(1, idJadwal);
            ps.setString(2, kelas);
            ps.setString(3, nomorKursi);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static String buatKode(String prefix, int panjang) {
        StringBuilder sb = new StringBuilder(prefix);
        for (int i = 0; i < panjang; i++) {
            sb.append(ALFABET.charAt(RANDOM.nextInt(ALFABET.length())));
        }
        return sb.toString();
    }

    private static void validasi(String nilai, String namaField) {
        if (nilai == null || nilai.trim().isEmpty()) {
            throw new IllegalArgumentException(namaField + " tidak boleh kosong");
        }
    }

    private static void rollbackQuietly(Connection conn) {
        if (conn == null) return;
        try {
            conn.rollback();
        } catch (SQLException ignored) {
            // koneksi mungkin sudah putus; tidak ada yang bisa dilakukan
        }
    }

    private static void closeQuietly(Connection conn) {
        if (conn == null) return;
        try {
            conn.setAutoCommit(true);
            conn.close();
        } catch (SQLException ignored) {
        }
    }
}
