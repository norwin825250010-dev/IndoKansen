package main.java.controller;

import javafx.fxml.FXML;
import javafx.scene.control.TextField;

/**
 * Controller UI untuk class IdentitasPenumpang (identitas_penumpang.fxml): input nama & NIK.
 * Hanya mengurus komponen tampilan; penyimpanan ke database ada di IdentitasPenumpangDAO.
 */
public class IdentitasPenumpangController {

    @FXML private TextField tfNama;
    @FXML private TextField tfNik;

    public String getNama() { return tfNama.getText().trim(); }

    public String getNik() { return tfNik.getText().trim(); }

    /** @return pesan kesalahan untuk ditampilkan, atau null bila isian sudah benar */
    public String validasi() {
        if (getNama().isEmpty())            return "Nama belum diisi.";
        if (!getNik().matches("\\d{16}"))   return "NIK harus 16 digit angka.";
        return null;
    }

    public void kosongkan() {
        tfNama.clear();
        tfNik.clear();
    }
}
