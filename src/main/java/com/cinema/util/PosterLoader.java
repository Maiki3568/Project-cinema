package com.cinema.util;

import javafx.scene.image.Image;

import java.io.File;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Loads movie posters from classpath resources (bundled offline) or local files chosen by Admin. */
public final class PosterLoader {
    private static final Map<String, Image> CACHE = new ConcurrentHashMap<>();

    private PosterLoader() {}

    public static Image load(String posterUrl, double width, double height) {
        if (posterUrl == null || posterUrl.isBlank()) {
            return loadResource("/images/posters/grand-adventure.png");
        }
        if (posterUrl.startsWith("classpath:")) {
            String path = posterUrl.substring("classpath:".length());
            return loadResource(path);
        }
        File f = new File(posterUrl);
        if (f.exists()) {
            return CACHE.computeIfAbsent(f.getAbsolutePath(),
                    p -> new Image(f.toURI().toString(), width, height, true, true, false));
        }
        if (posterUrl.startsWith("file:") || posterUrl.startsWith("http")) {
            return CACHE.computeIfAbsent(posterUrl,
                    p -> new Image(p, width, height, true, true, true));
        }
        return loadResource("/images/posters/grand-adventure.png");
    }

    private static Image loadResource(String path) {
        String key = "res:" + path;
        return CACHE.computeIfAbsent(key, k -> {
            try (InputStream in = PosterLoader.class.getResourceAsStream(path)) {
                if (in != null) return new Image(in);
            } catch (Exception ignored) {}
            return null;
        });
    }

    public static void clearCache() {
        CACHE.clear();
    }
}
