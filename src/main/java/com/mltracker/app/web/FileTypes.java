package com.mltracker.app.web;

import java.util.Locale;
import java.util.Map;

/** Icon, colour group and label of an artifact, from its file extension. */
public final class FileTypes {

    public record FileType(String icon, String kind, String label) {}

    private static final FileType GENERIC = new FileType("artifact/file", "log", "File");

    private static final Map<String, FileType> BY_EXTENSION = Map.ofEntries(
        Map.entry("pt", new FileType("artifact/model", "model", "PyTorch model")),
        Map.entry("pth", new FileType("artifact/model", "model", "PyTorch model")),
        Map.entry("ckpt", new FileType("artifact/model", "model", "Checkpoint")),
        Map.entry("safetensors", new FileType("artifact/model", "model", "Safetensors model")),
        Map.entry("onnx", new FileType("artifact/model", "model", "ONNX model")),
        Map.entry("h5", new FileType("artifact/model", "model", "Keras model")),
        Map.entry("keras", new FileType("artifact/model", "model", "Keras model")),
        Map.entry("pkl", new FileType("artifact/model", "model", "Pickle")),
        Map.entry("joblib", new FileType("artifact/model", "model", "Joblib model")),
        Map.entry("bin", new FileType("artifact/model", "model", "Binary weights")),
        Map.entry("npy", new FileType("artifact/model", "model", "NumPy array")),
        Map.entry("png", new FileType("artifact/plot", "image", "PNG image")),
        Map.entry("jpg", new FileType("artifact/plot", "image", "JPEG image")),
        Map.entry("jpeg", new FileType("artifact/plot", "image", "JPEG image")),
        Map.entry("svg", new FileType("artifact/plot", "image", "SVG image")),
        Map.entry("gif", new FileType("artifact/plot", "image", "GIF image")),
        Map.entry("csv", new FileType("artifact/csv", "table", "CSV")),
        Map.entry("tsv", new FileType("artifact/csv", "table", "TSV")),
        Map.entry("parquet", new FileType("artifact/csv", "table", "Parquet")),
        Map.entry("json", new FileType("artifact/json", "json", "JSON")),
        Map.entry("jsonl", new FileType("artifact/json", "json", "JSON Lines")),
        Map.entry("yaml", new FileType("artifact/config", "json", "YAML")),
        Map.entry("yml", new FileType("artifact/config", "json", "YAML")),
        Map.entry("toml", new FileType("artifact/config", "json", "TOML")),
        Map.entry("ini", new FileType("artifact/config", "json", "Config")),
        Map.entry("cfg", new FileType("artifact/config", "json", "Config")),
        Map.entry("log", new FileType("artifact/log", "log", "Log")),
        Map.entry("txt", new FileType("artifact/log", "log", "Text")),
        Map.entry("md", new FileType("artifact/report", "log", "Markdown")),
        Map.entry("html", new FileType("artifact/report", "log", "HTML report")),
        Map.entry("pdf", new FileType("artifact/report", "archive", "PDF report")),
        Map.entry("zip", new FileType("artifact/archive", "archive", "ZIP archive")),
        Map.entry("gz", new FileType("artifact/archive", "archive", "Gzip archive")),
        Map.entry("tgz", new FileType("artifact/archive", "archive", "Tar archive")),
        Map.entry("tar", new FileType("artifact/archive", "archive", "Tar archive"))
    );

    private FileTypes() {}

    public static FileType of(String fileName) {
        int dot = fileName == null ? -1 : fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) return GENERIC;
        return BY_EXTENSION.getOrDefault(
            fileName.substring(dot + 1).toLowerCase(Locale.ROOT), GENERIC);
    }
}
