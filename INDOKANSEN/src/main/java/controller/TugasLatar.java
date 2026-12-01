package main.java.controller;

import java.sql.SQLException;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

import javafx.concurrent.Task;

/** Menjalankan pekerjaan berat (akses database) di thread lain; hasilnya diteruskan ke thread JavaFX. */
public final class TugasLatar {
    private TugasLatar() {}

    public static <T> void jalankan(Callable<T> kerja, Consumer<T> berhasil, Consumer<Throwable> gagal) {
        Task<T> task = new Task<>() {
            @Override protected T call() throws Exception { return kerja.call(); }
        };
        task.setOnSucceeded(e -> berhasil.accept(task.getValue()));
        task.setOnFailed(e -> gagal.accept(task.getException()));
        Thread t = new Thread(task, "db-worker");
        t.setDaemon(true);
        t.start();
    }

    /** Pesan galat yang enak dibaca untuk ditampilkan ke pengguna. */
    public static String pesan(Throwable e) {
        if (e instanceof IllegalArgumentException || e instanceof IllegalStateException) return e.getMessage();
        if (e instanceof SQLException) return "Kesalahan database: " + e.getMessage();
        return e.getMessage() != null ? e.getMessage() : e.toString();
    }
}
