package main.java.database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Time;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import main.java.model.Harga;
import main.java.model.InformasiKeberangkatan;

/**
 * DAO untuk class InformasiKeberangkatan -> tabel informasi_keberangkatan (data keberangkatan satu tiket)
 * dan tabel pendukung jadwal + tarif (katalog yang diinput Admin, sumber data saat memesan).
 * Semua query jadwal: dipakai Admin (CRUD) dan Pembeli (daftar jadwal, detail keberangkatan).
 * Tidak ada kode tampilan di class ini (UI ada di controller/*Controller + file FXML).
 *
 * Data jadwal dibawa dalam objek {@link InformasiKeberangkatan} (model dari class diagram):
 *   - tanggal      : "yyyy-MM-dd"
 *   - jamBerangkat : "HH:mm"
 *   - jamSampai    : "HH:mm"
 *   - kodeTiket, kelas, nomorKursi tidak dipakai di sisi admin (null)
 * Harga per kelas disimpan di tabel tarif, dibawa terpisah sebagai Map kelas -> harga.
 *
 * Admin : getSemuaJadwal() / insertJadwal() / updateJadwal() / hapusJadwal().
 * Pembeli: getDaftarJadwal() / getDetailKeberangkatan().
 * Semua operasi tulis berjalan dalam satu transaksi (commit semua atau rollback semua).
 */
public class InformasiKeberangkatanDAO {

    /** Kelas yang tersedia pada setiap jadwal. */
    public static final String[] KELAS = {"Ekonomi", "Bisnis", "Eksekutif"};

    private static final String SQLSTATE_UNIQUE_VIOLATION = "23505";

    /** Satu baris jadwal: id database + data InformasiKeberangkatan + tarif per kelas. */
    public static class Jadwal {
        public final int id;
        public final InformasiKeberangkatan informasi;
        public final Map<String, Double> tarif = new LinkedHashMap<>();

        public Jadwal(int id, InformasiKeberangkatan informasi) {
            this.id = id;
            this.informasi = informasi;
        }
    }

    // ------------------------------------------------------------------
    // READ
    // ------------------------------------------------------------------

    /** Semua jadwal (termasuk yang sudah lewat), urut tanggal lalu jam berangkat. */
    public List<Jadwal> getSemuaJadwal() throws SQLException {
        String sql =
            "SELECT j.id_jadwal, j.nomor_kereta, j.lokasi_asal, j.lokasi_tujuan, " +
            "       j.jam_berangkat, j.jam_sampai, j.tanggal, t.kelas, t.harga " +
            "FROM jadwal j LEFT JOIN tarif t ON t.id_jadwal = j.id_jadwal " +
            "ORDER BY j.tanggal, j.jam_berangkat, j.id_jadwal, t.harga";

        Map<Integer, Jadwal> hasil = new LinkedHashMap<>();
        try (Connection conn = PostgreSQLConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int id = rs.getInt("id_jadwal");
                Jadwal jadwal = hasil.get(id);
                if (jadwal == null) {
                    jadwal = new Jadwal(id, bacaInformasi(rs));
                    hasil.put(id, jadwal);
                }
                String kelas = rs.getString("kelas");               // null bila jadwal belum punya tarif
                if (kelas != null) jadwal.tarif.put(kelas, rs.getDouble("harga"));
            }
        }
        return new ArrayList<>(hasil.values());
    }

    // ------------------------------------------------------------------
    // CREATE
    // ------------------------------------------------------------------

    /**
     * Menambah jadwal baru beserta tarif tiap kelasnya.
     *
     * @return id_jadwal yang baru dibuat
     * @throws IllegalArgumentException jika input tidak valid
     * @throws IllegalStateException    jika jadwal yang sama (kereta + tanggal + jam berangkat) sudah ada
     */
    public int insertJadwal(InformasiKeberangkatan info, Map<String, Double> tarif) throws SQLException {
        Data d = validasi(info, tarif);

        String sql =
            "INSERT INTO jadwal (nomor_kereta, lokasi_asal, lokasi_tujuan, jam_berangkat, jam_sampai, tanggal) " +
            "VALUES (?, ?, ?, ?, ?, ?) RETURNING id_jadwal";

        try (Connection conn = PostgreSQLConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int id;
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    isiParameter(ps, d);
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        id = rs.getInt(1);
                    }
                }
                simpanTarif(conn, id, tarif);
                conn.commit();
                return id;
            } catch (SQLException e) {
                rollbackQuietly(conn);
                throw terjemahkan(e);
            } catch (RuntimeException e) {
                rollbackQuietly(conn);
                throw e;
            }
        }
    }

    // ------------------------------------------------------------------
    // UPDATE
    // ------------------------------------------------------------------

    /**
     * Mengubah jadwal (dan tarif tiap kelasnya) berdasarkan id.
     *
     * @throws IllegalArgumentException jika input tidak valid atau id tidak ditemukan
     * @throws IllegalStateException    jika perubahan menabrak jadwal lain yang identik
     */
    public void updateJadwal(int idJadwal, InformasiKeberangkatan info, Map<String, Double> tarif)
            throws SQLException {
        Data d = validasi(info, tarif);

        String sql =
            "UPDATE jadwal SET nomor_kereta = ?, lokasi_asal = ?, lokasi_tujuan = ?, " +
            "                  jam_berangkat = ?, jam_sampai = ?, tanggal = ? " +
            "WHERE id_jadwal = ?";

        try (Connection conn = PostgreSQLConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int baris;
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    isiParameter(ps, d);
                    ps.setInt(7, idJadwal);
                    baris = ps.executeUpdate();
                }
                if (baris == 0) {
                    throw new IllegalArgumentException("Jadwal dengan id " + idJadwal
                            + " tidak ditemukan (mungkin sudah dihapus)");
                }
                simpanTarif(conn, idJadwal, tarif);
                sinkronkanTiket(conn, idJadwal);     // tiket yang sudah dipesan ikut menampilkan jadwal terbaru
                conn.commit();
            } catch (SQLException e) {
                rollbackQuietly(conn);
                throw terjemahkan(e);
            } catch (RuntimeException e) {
                rollbackQuietly(conn);
                throw e;
            }
        }
    }

    /** Menyalin data jadwal terbaru ke informasi_keberangkatan semua tiket yang memakai jadwal itu. */
    private void sinkronkanTiket(Connection conn, int idJadwal) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE informasi_keberangkatan ik SET nomor_kereta = j.nomor_kereta, lokasi_asal = j.lokasi_asal, " +
                "       lokasi_tujuan = j.lokasi_tujuan, jam_berangkat = j.jam_berangkat, " +
                "       jam_sampai = j.jam_sampai, tanggal = j.tanggal " +
                "FROM jadwal j WHERE j.id_jadwal = ik.id_jadwal AND ik.id_jadwal = ?")) {
            ps.setInt(1, idJadwal);
            ps.executeUpdate();
        }
    }

    // ------------------------------------------------------------------
    // SIMPAN INFORMASI KEBERANGKATAN SEBUAH TIKET (dalam transaksi pemesanan)
    // ------------------------------------------------------------------

    /** Insert informasi_keberangkatan satu tiket; data keberangkatan disalin dari jadwal. */
    public void simpan(Connection conn, String kodeTiket, int idJadwal, String kelas, String nomorKursi)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO informasi_keberangkatan (kode_tiket, lokasi_asal, lokasi_tujuan, jam_berangkat, " +
                "       jam_sampai, tanggal, kelas, nomor_kereta, nomor_kursi, id_jadwal) " +
                "SELECT ?, j.lokasi_asal, j.lokasi_tujuan, j.jam_berangkat, j.jam_sampai, j.tanggal, ?, " +
                "       j.nomor_kereta, ?, j.id_jadwal FROM jadwal j WHERE j.id_jadwal = ?")) {
            ps.setString(1, kodeTiket);
            ps.setString(2, kelas);
            ps.setString(3, nomorKursi);
            ps.setInt(4, idJadwal);
            ps.executeUpdate();
        }
    }

    // ------------------------------------------------------------------
    // DELETE
    // ------------------------------------------------------------------

    /**
     * Menghapus jadwal beserta tarifnya.
     * Ditolak bila jadwal sudah punya pemesanan, supaya riwayat tiket penumpang tidak rusak.
     *
     * @throws IllegalArgumentException jika id tidak ditemukan
     * @throws IllegalStateException    jika jadwal sudah memiliki pemesanan
     */
    public void hapusJadwal(int idJadwal) throws SQLException {
        try (Connection conn = PostgreSQLConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                // Kunci baris jadwal: pemesanan baru di jadwal ini (yang juga mengunci baris ini) harus menunggu
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT 1 FROM jadwal WHERE id_jadwal = ? FOR UPDATE")) {
                    ps.setInt(1, idJadwal);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new IllegalArgumentException("Jadwal dengan id " + idJadwal
                                    + " tidak ditemukan (mungkin sudah dihapus)");
                        }
                    }
                }

                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COUNT(*) FROM informasi_keberangkatan WHERE id_jadwal = ?")) {
                    ps.setInt(1, idJadwal);
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        long jumlah = rs.getLong(1);
                        if (jumlah > 0) {
                            throw new IllegalStateException("Jadwal tidak dapat dihapus karena sudah memiliki "
                                    + jumlah + " pemesanan");
                        }
                    }
                }

                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM tarif WHERE id_jadwal = ?")) {
                    ps.setInt(1, idJadwal);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM jadwal WHERE id_jadwal = ?")) {
                    ps.setInt(1, idJadwal);
                    ps.executeUpdate();
                }
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                rollbackQuietly(conn);
                throw e;
            }
        }
    }

    // ------------------------------------------------------------------
    // PEMBELI: daftar jadwal & detail keberangkatan
    // ------------------------------------------------------------------

    private static final DateTimeFormatter FMT_TANGGAL = DateTimeFormatter.ofPattern("dd MMM yyyy");
    private static final DateTimeFormatter FMT_JAM     = DateTimeFormatter.ofPattern("HH:mm");

    /** Satu baris jadwal untuk ComboBox (toString = label yang tampil). */
    public static class JadwalItem {
        public final int id;
        public final String label;

        public JadwalItem(int id, String label) {
            this.id = id;
            this.label = label;
        }

        @Override
        public String toString() { return label; }
    }

    /** Pembungkus hasil query jadwal + tarif. */
    public static class DetailKeberangkatan {
        public final InformasiKeberangkatan informasi;
        public final Harga harga;

        public DetailKeberangkatan(InformasiKeberangkatan informasi, Harga harga) {
            this.informasi = informasi;
            this.harga = harga;
        }
    }

    /** Semua jadwal, urut tanggal lalu jam berangkat. */
    public List<JadwalItem> getDaftarJadwal() throws SQLException {
        String sql = "SELECT id_jadwal, nomor_kereta, lokasi_asal, lokasi_tujuan, jam_berangkat, tanggal " +
                     "FROM jadwal ORDER BY tanggal, jam_berangkat";
        List<JadwalItem> hasil = new ArrayList<>();
        try (Connection conn = PostgreSQLConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String label = rs.getString("nomor_kereta") + "  |  "
                        + rs.getString("lokasi_asal") + " -> " + rs.getString("lokasi_tujuan") + "  |  "
                        + rs.getDate("tanggal").toLocalDate().format(FMT_TANGGAL) + " "
                        + rs.getTime("jam_berangkat").toLocalTime().format(FMT_JAM);
                hasil.add(new JadwalItem(rs.getInt("id_jadwal"), label));
            }
        }
        return hasil;
    }

    /**
     * Informasi keberangkatan + harga untuk (idJadwal, kelas) lewat satu JOIN jadwal -> tarif.
     * kodeTiket dan nomorKursi di objek yang dikembalikan masih null.
     *
     * @return detail, atau null jika jadwal/kelas tidak ditemukan
     */
    public DetailKeberangkatan getDetailKeberangkatan(int idJadwal, String kelas) throws SQLException {
        String sql =
            "SELECT j.nomor_kereta, j.lokasi_asal, j.lokasi_tujuan, j.jam_berangkat, j.jam_sampai, " +
            "       j.tanggal, t.kelas, t.harga " +
            "FROM jadwal j JOIN tarif t ON t.id_jadwal = j.id_jadwal " +
            "WHERE j.id_jadwal = ? AND t.kelas = ?";
        try (Connection conn = PostgreSQLConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, idJadwal);
            ps.setString(2, kelas);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                InformasiKeberangkatan info = bacaInformasiTiket(rs, null, null);
                Harga harga = new Harga(null, rs.getDouble("harga"), null);
                return new DetailKeberangkatan(info, harga);
            }
        }
    }

    /**
     * Membentuk InformasiKeberangkatan untuk e-ticket (tanggal "dd MMM yyyy", jam "HH:mm") dari ResultSet
     * yang memuat kolom jadwal + t.kelas. Dipakai PemesananDAO.
     */
    static InformasiKeberangkatan bacaInformasiTiket(ResultSet rs, String kodeTiket, String nomorKursi)
            throws SQLException {
        return new InformasiKeberangkatan(
                kodeTiket,
                rs.getString("lokasi_asal"),
                rs.getString("lokasi_tujuan"),
                rs.getTime("jam_berangkat").toLocalTime().format(FMT_JAM),
                rs.getTime("jam_sampai").toLocalTime().format(FMT_JAM),
                rs.getDate("tanggal").toLocalDate().format(FMT_TANGGAL),
                rs.getString("kelas"),
                rs.getString("nomor_kereta"),
                nomorKursi);
    }

    // ------------------------------------------------------------------
    // Helper privat
    // ------------------------------------------------------------------

    /** Hasil validasi + parsing input admin. */
    private static class Data {
        String nomorKereta, asal, tujuan;
        LocalTime berangkat, sampai;
        LocalDate tanggal;
    }

    private Data validasi(InformasiKeberangkatan info, Map<String, Double> tarif) {
        if (info == null) throw new IllegalArgumentException("Data jadwal kosong");

        Data d = new Data();
        d.nomorKereta = wajibIsi(info.getNomorKereta(), "Nomor kereta", 20);
        d.asal        = wajibIsi(info.getLokasiAsal(), "Lokasi asal", 60);
        d.tujuan      = wajibIsi(info.getLokasiTujuan(), "Lokasi tujuan", 60);
        if (d.asal.equalsIgnoreCase(d.tujuan)) {
            throw new IllegalArgumentException("Lokasi asal dan lokasi tujuan tidak boleh sama");
        }

        d.berangkat = parseJam(info.getJamBerangkat(), "Jam berangkat");
        d.sampai    = parseJam(info.getJamSampai(), "Jam sampai");
        if (!d.sampai.isAfter(d.berangkat)) {
            throw new IllegalArgumentException("Jam sampai harus lebih akhir dari jam berangkat");
        }

        try {
            d.tanggal = LocalDate.parse(wajibIsi(info.getTanggal(), "Tanggal", 20));
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Format tanggal harus yyyy-MM-dd");
        }

        if (tarif == null || tarif.isEmpty()) {
            throw new IllegalArgumentException("Harga minimal satu kelas harus diisi");
        }
        for (Map.Entry<String, Double> e : tarif.entrySet()) {
            if (e.getKey() == null || e.getKey().trim().isEmpty()) {
                throw new IllegalArgumentException("Nama kelas tidak boleh kosong");
            }
            if (e.getValue() == null || e.getValue() < 0) {
                throw new IllegalArgumentException("Harga kelas " + e.getKey() + " tidak valid");
            }
        }
        return d;
    }

    private static String wajibIsi(String nilai, String namaField, int maks) {
        if (nilai == null || nilai.trim().isEmpty()) {
            throw new IllegalArgumentException(namaField + " tidak boleh kosong");
        }
        String bersih = nilai.trim();
        if (bersih.length() > maks) {
            throw new IllegalArgumentException(namaField + " maksimal " + maks + " karakter");
        }
        return bersih;
    }

    private static LocalTime parseJam(String nilai, String namaField) {
        try {
            return LocalTime.parse(wajibIsi(nilai, namaField, 10));
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(namaField + " harus berformat HH:mm");
        }
    }

    private static void isiParameter(PreparedStatement ps, Data d) throws SQLException {
        ps.setString(1, d.nomorKereta);
        ps.setString(2, d.asal);
        ps.setString(3, d.tujuan);
        ps.setTime(4, Time.valueOf(d.berangkat));
        ps.setTime(5, Time.valueOf(d.sampai));
        ps.setDate(6, java.sql.Date.valueOf(d.tanggal));
    }

    /** Insert tarif per kelas; kalau kelas sudah ada, harganya diperbarui (upsert). */
    private void simpanTarif(Connection conn, int idJadwal, Map<String, Double> tarif) throws SQLException {
        String sql =
            "INSERT INTO tarif (id_jadwal, kelas, harga) VALUES (?, ?, ?) " +
            "ON CONFLICT (id_jadwal, kelas) DO UPDATE SET harga = EXCLUDED.harga";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (Map.Entry<String, Double> e : tarif.entrySet()) {
                ps.setInt(1, idJadwal);
                ps.setString(2, e.getKey().trim());
                ps.setBigDecimal(3, java.math.BigDecimal.valueOf(e.getValue()));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private InformasiKeberangkatan bacaInformasi(ResultSet rs) throws SQLException {
        return new InformasiKeberangkatan(
                null,                                                          // kodeTiket (belum ada)
                rs.getString("lokasi_asal"),
                rs.getString("lokasi_tujuan"),
                rs.getTime("jam_berangkat").toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")),
                rs.getTime("jam_sampai").toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")),
                rs.getDate("tanggal").toLocalDate().toString(),                // yyyy-MM-dd
                null,                                                          // kelas (ada di tarif)
                rs.getString("nomor_kereta"),
                null);                                                         // nomorKursi (belum ada)
    }

    /** Ubah pelanggaran UNIQUE menjadi pesan yang ramah; error lain diteruskan apa adanya. */
    private static SQLException terjemahkan(SQLException e) {
        if (SQLSTATE_UNIQUE_VIOLATION.equals(e.getSQLState())) {
            throw new IllegalStateException(
                    "Jadwal dengan nomor kereta, tanggal, dan jam berangkat yang sama sudah ada");
        }
        return e;
    }

    private static void rollbackQuietly(Connection conn) {
        try {
            conn.rollback();
        } catch (SQLException ignored) {
            // koneksi mungkin sudah putus; tidak ada yang bisa dilakukan
        }
    }
}
