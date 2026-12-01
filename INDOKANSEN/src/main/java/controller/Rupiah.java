package main.java.controller;

/** Format angka menjadi "Rp150.000" untuk tampilan. */
public final class Rupiah {
    private Rupiah() {}

    public static String format(double nilai) {
        return "Rp" + String.format("%,.0f", nilai).replace(',', '.');
    }
}
