package com.siberanka.vibecore.pack;

import com.siberanka.vibecore.core.validation.Result;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.regex.Pattern;

/** Pure validation and URL building for the embedded pack host. */
public final class HostAddress {

    public static final int MAX_URL = 256;
    private static final Pattern IPV4 = Pattern.compile("(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})");
    private static final Pattern IPV6 = Pattern.compile("[0-9a-fA-F:.]{2,45}");
    private static final Pattern SHA1 = Pattern.compile("[0-9a-f]{40}");

    private HostAddress() {
    }

    /** Accepts an IP literal or {@code localhost}; host names are refused so binding never resolves DNS. */
    public static boolean validBind(String bind) {
        if (bind.equals("localhost")) {
            return true;
        }
        var matcher = IPV4.matcher(bind);
        if (matcher.matches()) {
            for (int group = 1; group <= 4; group++) {
                if (Integer.parseInt(matcher.group(group)) > 255) {
                    return false;
                }
            }
            return true;
        }
        return bind.indexOf(':') >= 0 && IPV6.matcher(bind).matches();
    }

    /**
     * Normalises the external base URL: http or https, a host, an optional port,
     * no user information, query, fragment or path. Returns it without a trailing slash.
     */
    public static Result<String> publicBase(String text) {
        String value = text.trim();
        if (value.isEmpty() || value.length() > MAX_URL || value.codePoints().anyMatch(
                point -> Character.isWhitespace(point) || Character.isISOControl(point))) {
            return Result.rejected("public-url", "format", "expected an http:// or https:// address without spaces");
        }
        URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException failure) {
            return Result.rejected("public-url", "format", "is not a valid address");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            return Result.rejected("public-url", "scheme", "must start with http:// or https://");
        }
        if (uri.getHost() == null || uri.getHost().isEmpty()) {
            return Result.rejected("public-url", "host", "must contain a host name or address");
        }
        if (uri.getRawUserInfo() != null) {
            return Result.rejected("public-url", "userinfo", "must not contain a user name or password");
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null || value.endsWith("?") || value.contains("#")) {
            return Result.rejected("public-url", "query", "must not contain a query or fragment");
        }
        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        if (!path.isEmpty() && !path.equals("/")) {
            return Result.rejected("public-url", "path",
                    "must be a base address without a path; the pack is served at /<sha1>.zip");
        }
        if (uri.getPort() == 0 || uri.getPort() > 65535) {
            return Result.rejected("public-url", "port", "port is out of range");
        }
        return Result.accepted(scheme + "://" + uri.getRawAuthority());
    }

    /** The content-addressed path of a pack. */
    public static String path(String sha1) {
        return "/" + sha1 + ".zip";
    }

    public static boolean isSha1(String text) {
        return text != null && SHA1.matcher(text).matches();
    }

    /** Full download address of a pack under a normalised base URL. */
    public static String packUrl(String base, String sha1) {
        return base + path(sha1);
    }
}
