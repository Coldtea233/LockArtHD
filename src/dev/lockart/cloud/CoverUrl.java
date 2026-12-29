package dev.lockart.cloud;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class CoverUrl {
    // g8 appends this suffix after any query parameters already on the URL.
    private static final Pattern THUMBNAIL = Pattern.compile(
        "[?&]imageView=1&thumbnail=([0-9]+)[zx]([0-9]+)&type=(?:webp|jpeg)&quality=[0-9]+$");

    static String original(String url) {
        if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) return null;
        Matcher m = THUMBNAIL.matcher(url);
        if (!m.find()) return null;
        return url.substring(0, m.start());
    }
}
