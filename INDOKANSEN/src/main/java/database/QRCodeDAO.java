package main.java.database;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import main.java.model.QRCode;

/**
 * DAO untuk class QRCode -> tabel qr_code (kode_tiket, kode_booking, qr_data).
 * Hanya berisi query + pembuatan/verifikasi payload QR; tidak ada kode tampilan.
 */
public class QRCodeDAO {

    /** Ukuran sisi QR (px): konstan, dipakai untuk atribut sisi pada objek model QRCode (tidak disimpan di DB). */
    public static final float UKURAN_QR = 90f;

    // Kunci HMAC untuk tanda tangan QR. Jangan hardcode di produksi: isi lewat environment variable.
    private static final String QR_SECRET =
            System.getenv().getOrDefault("INDOKANSEN_QR_SECRET", "dev-only-secret-ganti-di-produksi");

    /** Insert satu baris QR; dipanggil di dalam transaksi pemesanan (memakai koneksi milik transaksi itu). */
    public void simpan(Connection conn, String kodeTiket, String kodeBooking, String qrData) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO qr_code (kode_tiket, kode_booking, qr_data) VALUES (?, ?, ?)")) {
            ps.setString(1, kodeTiket);
            ps.setString(2, kodeBooking);
            ps.setString(3, qrData);
            ps.executeUpdate();
        }
    }

    /** Payload QR yang tersimpan untuk sebuah booking, atau null bila tidak ada. */
    public String ambilQRData(String kodeBooking) throws SQLException {
        try (Connection conn = PostgreSQLConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT qr_data FROM qr_code WHERE kode_booking = ?")) {
            ps.setString(1, kodeBooking);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString("qr_data") : null;
            }
        }
    }

    /** Membentuk objek model QRCode (sisi = UKURAN_QR) untuk satu tiket. */
    static QRCode baca(ResultSet rs, String kodeTiket) throws SQLException {
        return new QRCode(kodeTiket, UKURAN_QR);
    }

    // ------------------------------------------------------------------
    // Payload QR
    // ------------------------------------------------------------------

    /**
     * Membuat string payload QR: "INDOKANSEN|v1|booking|tiket|jadwal|kursi|signature".
     * Signature = HMAC-SHA256 (Base64 URL-safe, dipotong 16 karakter) agar QR tidak mudah dipalsukan.
     * NIK sengaja tidak dimasukkan ke QR (data pribadi, QR bisa difoto orang lain).
     */
    public String generateQRData(String kodeBooking, String kodeTiket, int idJadwal, String nomorKursi) {
        String isi = "INDOKANSEN|v1|" + kodeBooking + "|" + kodeTiket + "|" + idJadwal + "|" + nomorKursi;
        return isi + "|" + tandatangani(isi);
    }

    /** Validasi payload QR saat scan di gerbang (cek format + signature). */
    public boolean verifikasiQR(String qrData) {
        if (qrData == null) return false;
        int idx = qrData.lastIndexOf('|');
        if (idx < 0) return false;
        String isi = qrData.substring(0, idx);
        String sig = qrData.substring(idx + 1);
        return isi.startsWith("INDOKANSEN|v1|") && tandatangani(isi).equals(sig);
    }

    private String tandatangani(String isi) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(QR_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] hasil = mac.doFinal(isi.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hasil).substring(0, 16);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 tidak tersedia", e);
        }
    }
}
