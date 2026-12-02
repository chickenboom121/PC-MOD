package com.example.pcmod.browser;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Client-side page fetching. Runs off the render thread; every redirect hop is re-validated. */
public final class BrowserEngine {
    private static final int MAX_BYTES = 1_500_000;
    private static final String UA = "Mozilla/5.0 (compatible; MinecraftPcMod/1.0)";
    public static final ExecutorService POOL = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "pcmod-browser"); t.setDaemon(true); return t;
    });
    private static final HttpClient CLIENT = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(8)).build();

    private BrowserEngine() {}

    public static String normalize(String in) {
        in = in.trim();
        if (in.isEmpty()) return "pcmod:home";
        if (in.startsWith("pcmod:")) return in;
        if (in.matches("(?i)^https?://\\S+$")) return in;
        if (!in.contains(" ") && in.contains(".") && !in.endsWith(".")) return "https://" + in;
        return PcConfig.get().searchUrl.replace("%s", URLEncoder.encode(in, StandardCharsets.UTF_8));
    }

    /** Resolve a link against the current page and unwrap DuckDuckGo redirect links. */
    public static String resolve(String base, String href) {
        try {
            URI r = URI.create(base).resolve(href.trim());
            if (r.getHost() != null && r.getHost().endsWith("duckduckgo.com") && "/l/".equals(r.getPath()) && r.getRawQuery() != null) {
                for (String kv : r.getRawQuery().split("&"))
                    if (kv.startsWith("uddg=")) return URLDecoder.decode(kv.substring(5), StandardCharsets.UTF_8);
            }
            return r.toString();
        } catch (Exception e) { return href; }
    }

    public static Page fetch(String start) {
        try {
            URI uri = URI.create(start);
            for (int hop = 0; hop < 6; hop++) {
                String err = PcConfig.get().check(uri);
                if (err != null) return Page.error("Can't open this page", err);
                HttpRequest req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(12))
                    .header("User-Agent", UA).header("Accept", "text/html,text/plain;q=0.9").GET().build();
                HttpResponse<InputStream> res = CLIENT.send(req, HttpResponse.BodyHandlers.ofInputStream());
                int sc = res.statusCode();
                if (sc >= 300 && sc < 400) {
                    Optional<String> loc = res.headers().firstValue("location");
                    res.body().close();
                    if (loc.isEmpty()) return Page.error("Redirect error", "The server sent a redirect without a destination.");
                    uri = uri.resolve(loc.get());
                    continue;
                }
                String type = res.headers().firstValue("content-type").orElse("text/html").toLowerCase();
                if (!type.contains("html") && !type.startsWith("text/plain")) {
                    res.body().close();
                    return Page.error("Unsupported content", "This browser can only show web pages and plain text (got " + type + ").");
                }
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                try (InputStream in = res.body()) {
                    byte[] buf = new byte[8192]; int n;
                    while ((n = in.read(buf)) > 0 && bos.size() < MAX_BYTES) bos.write(buf, 0, n);
                }
                String body = bos.toString(StandardCharsets.UTF_8);
                Page p = type.startsWith("text/plain") ? HtmlParser.plainText(body, uri.toString()) : HtmlParser.parse(body, uri.getHost());
                return sc >= 400 ? new Page("Error " + sc, p.spans()) : p;
            }
            return Page.error("Too many redirects", "The site redirected too many times.");
        } catch (Exception e) {
            return Page.error("Connection problem", String.valueOf(e.getMessage()));
        }
    }
}
