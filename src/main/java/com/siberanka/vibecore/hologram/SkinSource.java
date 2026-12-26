package com.siberanka.vibecore.hologram;

import com.siberanka.vibecore.menu.HeadSpec;
import com.siberanka.vibecore.pack.AnimatedImage;
import com.siberanka.vibecore.pack.SkinFace;
import com.siberanka.vibecore.runtime.ModuleContext;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.bukkit.entity.Player;

/**
 * Face pixels of skins. Skins come from the server's own player profiles, from a texture value written in a
 * design, or from a file of {@code assets/images/}. The only address ever contacted is the official texture
 * server, over HTTPS, without redirects, with timeouts and a size limit. Call from the server thread;
 * downloads and file reads run on a worker.
 */
final class SkinSource {

    private static final Pattern TEXTURE_PATH = Pattern.compile("/texture/[0-9a-f]{32,128}");
    private static final int MAX_BYTES = 64 * 1024;
    private static final int TIMEOUT_MILLIS = 5000;
    private static final long RETRY_MILLIS = 60_000;
    private static final int CACHE = 256;

    /** {@code cells} is null while the skin is loading or could not be loaded. */
    private static final class Skin {
        private int[] cells;
        private boolean loading = true;
        private long failedAt;
    }

    private final ModuleContext context;
    private final Path images;
    private final Map<String, Skin> cache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Skin> eldest) {
            return size() > CACHE;
        }
    };

    SkinSource(ModuleContext context) {
        this.context = context;
        this.images = context.plugin().getDataFolder().toPath().resolve("assets").resolve("images");
    }

    /** The 64 cells of the face, or null while there is nothing to show. */
    int[] face(String source, Player viewer, boolean hat) {
        String location = location(source, viewer);
        if (location == null) {
            return null;
        }
        String key = (hat ? "+" : "-") + location;
        Skin entry = cache.get(key);
        if (entry == null || !entry.loading && entry.cells == null
                && System.currentTimeMillis() - entry.failedAt > RETRY_MILLIS) {
            Skin loading = new Skin();
            cache.put(key, loading);
            var submitted = context.workers().trySubmit(() -> read(location, hat));
            if (submitted.isEmpty()) {
                cache.remove(key);
                return null;
            }
            submitted.get().whenComplete((cells, failure) -> context.tasks().runOnMain(() -> {
                loading.loading = false;
                loading.cells = cells;
                loading.failedAt = System.currentTimeMillis();
            }));
            return null;
        }
        return entry.cells;
    }

    /** A skin file name or an address of the texture server, or null when the player has no known skin. */
    private String location(String source, Player viewer) {
        if (source.startsWith("file:")) {
            return source;
        }
        String url = HeadSpec.textureUrl(source);
        if (url == null) {
            UUID id = source.equals(HeadSpec.VIEWER) ? viewer.getUniqueId() : HeadSpec.uuid(source);
            if (id == null) {
                return null;
            }
            Player online = context.plugin().getServer().getPlayer(id);
            // what the server already knows; nothing is looked up
            var profile = online != null ? online.getPlayerProfile()
                    : context.plugin().getServer().getOfflinePlayer(id).getPlayerProfile();
            var skin = profile.getTextures().getSkin();
            url = skin == null ? null : skin.toString();
        }
        return url == null ? null : official(url);
    }

    /** The HTTPS form of a skin address on the texture server, or null for anything else. */
    static String official(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
        boolean scheme = "http".equals(uri.getScheme()) || "https".equals(uri.getScheme());
        if (!scheme || !"textures.minecraft.net".equals(uri.getHost()) || uri.getUserInfo() != null
                || uri.getPort() != -1 || uri.getQuery() != null || uri.getFragment() != null
                || uri.getRawPath() == null || !TEXTURE_PATH.matcher(uri.getRawPath()).matches()) {
            return null;
        }
        return "https://textures.minecraft.net" + uri.getRawPath();
    }

    private int[] read(String location, boolean hat) throws IOException {
        AnimatedImage picture;
        if (location.startsWith("file:")) {
            var loaded = AnimatedImage.load(images, location.substring(5), "skin");
            if (!loaded.isAccepted()) {
                return null;
            }
            picture = loaded.orThrow();
        } else {
            var decoded = AnimatedImage.read("skin", download(location));
            if (!decoded.isAccepted()) {
                return null;
            }
            picture = decoded.orThrow();
        }
        return SkinFace.cells(picture.frames().getFirst(), hat);
    }

    private static byte[] download(String address) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) URI.create(address).toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(TIMEOUT_MILLIS);
        connection.setReadTimeout(TIMEOUT_MILLIS);
        try {
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                throw new IOException("The texture server answered " + connection.getResponseCode());
            }
            long deadline = System.nanoTime() + TIMEOUT_MILLIS * 1_000_000L;
            try (InputStream in = connection.getInputStream()) {
                var out = new java.io.ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                for (int read; (read = in.read(buffer)) >= 0; ) {
                    out.write(buffer, 0, read);
                    if (out.size() > MAX_BYTES || System.nanoTime() > deadline) {
                        throw new IOException("The skin is too large or too slow");
                    }
                }
                return out.toByteArray();
            }
        } finally {
            connection.disconnect();
        }
    }
}
