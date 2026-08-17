package com.cx.common;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class FileSupport {
    private FileSupport() {
    }

    public static void ensureDirectory(Path directory) {
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            throw new IllegalStateException("创建目录失败: " + directory, e);
        }
    }

    public static void writeString(Path file, String content) {
        ensureDirectory(file.getParent());
        try {
            Files.write(file, content.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("写入文件失败: " + file, e);
        }
    }

    public static String readString(Path file) {
        try {
            return new String(readBytes(file), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("读取文件失败: " + file, e);
        }
    }

    public static void writeBytes(Path file, byte[] content) {
        ensureDirectory(file.getParent());
        try {
            Files.write(file, content);
        } catch (IOException e) {
            throw new IllegalStateException("写入文件失败: " + file, e);
        }
    }

    public static byte[] readBytes(Path file) throws IOException {
        return Files.readAllBytes(file);
    }
}
