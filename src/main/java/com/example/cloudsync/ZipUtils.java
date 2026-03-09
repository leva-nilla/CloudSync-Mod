package com.example.cloudsync;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Enumeration;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.*;

public class ZipUtils {
    public static float unzipProgress = 0.0f;
    public static float zipProgress = 0.0f;
    public static String currentStatus = "";

    public static void zip(Path sourceDirPath, Path zipFilePath) throws IOException {
        if (!Files.exists(sourceDirPath)) return;
        zipProgress = 0.01f;

        AtomicLong totalFiles = new AtomicLong(0);
        Files.walkFileTree(sourceDirPath, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                totalFiles.incrementAndGet();
                return FileVisitResult.CONTINUE;
            }
        });

        // ★修正：変数を final にし、0 での割り算を防止
        final long total = totalFiles.get() <= 0 ? 1 : totalFiles.get();

        Files.deleteIfExists(zipFilePath);
        if (zipFilePath.getParent() != null) Files.createDirectories(zipFilePath.getParent());

        try (ZipOutputStream zs = new ZipOutputStream(Files.newOutputStream(zipFilePath))) {
            zs.setLevel(Deflater.BEST_SPEED);

            AtomicLong processed = new AtomicLong(0);
            Files.walkFileTree(sourceDirPath, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    if (file.getFileName().toString().equals("session.lock")) return FileVisitResult.CONTINUE;

                    String entryName = sourceDirPath.relativize(file).toString().replace("\\", "/");
                    currentStatus = file.getFileName().toString();

                    zs.putNextEntry(new ZipEntry(entryName));
                    Files.copy(file, zs);
                    zs.closeEntry();

                    // ★修正：finalな total を使用
                    zipProgress = (float) processed.incrementAndGet() / total;
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        zipProgress = 1.0f;
        currentStatus = "Sync Complete!";
    }

    public static void unzip(Path zipFilePath, Path destDirPath) throws IOException {
        if (!Files.exists(zipFilePath)) return;
        unzipProgress = 0.01f;

        try (ZipFile zipFile = new ZipFile(zipFilePath.toFile())) {
            final int total = zipFile.size() <= 0 ? 1 : zipFile.size();
            int processed = 0;

            Enumeration<? extends ZipEntry> entries = zipFile.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                Path entryPath = destDirPath.resolve(entry.getName());
                currentStatus = entry.getName();

                if (entry.isDirectory()) {
                    Files.createDirectories(entryPath);
                } else {
                    Files.createDirectories(entryPath.getParent());
                    try (InputStream is = zipFile.getInputStream(entry)) {
                        Files.copy(is, entryPath, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
                unzipProgress = (float) ++processed / total;
            }
        }
        unzipProgress = 1.0f;
    }
}