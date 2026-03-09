package com.example.cloudsync;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.zip.*;

public class ZipUtils {



    // フォルダをZip圧縮する
    public static void zip(Path sourceDirPath, Path zipFilePath) throws IOException {
        if (!Files.exists(sourceDirPath)) {
            System.out.println("CloudSync: ローカルにワールドが存在しないため、アップロードをスキップします。");
            return;
        }

        Files.deleteIfExists(zipFilePath);
        if (zipFilePath.getParent() != null && !Files.exists(zipFilePath.getParent())) {
            Files.createDirectories(zipFilePath.getParent());
        }

        try (ZipOutputStream zs = new ZipOutputStream(Files.newOutputStream(zipFilePath))) {
            if (!Files.exists(sourceDirPath)) return; // ワールドが存在しない場合はスキップ

            Files.walkFileTree(sourceDirPath, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    // ★追加：マイクラが使用中のロックファイルはエラーになるためスキップ
                    if (file.getFileName().toString().equals("session.lock")) {
                        return FileVisitResult.CONTINUE;
                    }

                    zs.putNextEntry(new ZipEntry(sourceDirPath.relativize(file).toString().replace("\\", "/")));
                    Files.copy(file, zs);
                    zs.closeEntry();
                    return FileVisitResult.CONTINUE;
                }
            });
        }
    }

    // Zipファイルを解凍して上書きする
    public static void unzip(Path zipFilePath, Path targetDirPath) throws IOException {
        // 解凍前に古いワールドデータを完全に削除（ゴミを残さないため）
        if (Files.exists(targetDirPath)) {
            deleteDirectory(targetDirPath);
        }
        Files.createDirectories(targetDirPath);

        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipFilePath))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                Path newPath = targetDirPath.resolve(entry.getName());
                if (entry.isDirectory()) {
                    Files.createDirectories(newPath);
                } else {
                    if (newPath.getParent() != null) {
                        Files.createDirectories(newPath.getParent());
                    }
                    Files.copy(zis, newPath, StandardCopyOption.REPLACE_EXISTING);
                }
                zis.closeEntry();
            }
        }
    }

    // フォルダ内を再帰的に削除するメソッド
    private static void deleteDirectory(Path path) throws IOException {
        Files.walkFileTree(path, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }
            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}