package main.java.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Label;

/** Controller UI untuk class Harga (harga.fxml): menampilkan harga tiket kelas yang dipilih. */
public class HargaController {

    @FXML private Label lblHarga;

    /** @param harga harga kelas terpilih, atau null bila kelas belum dipilih */
    public void tampilkan(Double harga) {
        lblHarga.setText(harga == null ? "-" : Rupiah.format(harga));
    }
}
