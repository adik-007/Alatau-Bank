package com.bank.repository;

import com.bank.util.JsonUtil;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.List;

/**
 * Общий потокобезопасный помощник чтения и атомарной записи JSON-файлов на диск.
 */
final class JsonFileStorage {

    private JsonFileStorage() {
    }

    static <T> List<T> readList(Path filePath, Type listType) {
        if (!Files.exists(filePath)) {
            return Collections.emptyList();
        }
        try {
            String content = Files.readString(filePath, StandardCharsets.UTF_8);
            if (content.isBlank()) {
                return Collections.emptyList();
            }
            List<T> parsed = JsonUtil.gson().fromJson(content, listType);
            return parsed != null ? parsed : Collections.emptyList();
        } catch (IOException e) {
            throw new IllegalStateException("Ошибка чтения файла хранилища: " + filePath, e);
        }
    }

    static <T> void writeList(Path filePath, List<T> items, Type listType) {
        try {
            Path parent = filePath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            String json = JsonUtil.gson().toJson(items, listType);
            Path tempFile = filePath.resolveSibling(filePath.getFileName() + ".tmp");
            Files.writeString(tempFile, json, StandardCharsets.UTF_8);
            try {
                Files.move(tempFile, filePath,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException moveFallbackEx) {
                try {
                    Files.move(tempFile, filePath, StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException directWriteEx) {
                    Files.deleteIfExists(tempFile);
                    Files.writeString(filePath, json, StandardCharsets.UTF_8);
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Ошибка записи файла хранилища: " + filePath, e);
        }
    }
}
