package com.example.pcmod.browser;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.net.InetAddress;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Client-side browser config: config/pcmod.json. Empty allowlist = all public sites allowed. */
public final class PcConfig {
    public String searchUrl = "https://html.duckduckgo.com/html/?q=%s";
    public List<String> allowlist = new ArrayList<>();
    public List<String> blocklist = new ArrayList<>();
    public boolean allowPrivateNetwork = false;

    private static PcConfig instance;

    public static synchronized PcConfig get() {
        if (instance == null) instance = load();
        return instance;
    }

    private static PcConfig load() {
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        Path file = FabricLoader.getInstance().getConfigDir().resolve("pcmod.json");
        try {
            if (Files.exists(file)) {
                try (Reader r = Files.newBufferedReader(file)) {
                    PcConfig c = gson.fromJson(r, PcConfig.class);
                    if (c != null) return c;
                }
            }
            PcConfig c = new PcConfig();
            Files.writeString(file, gson.toJson(c));
            return c;
        } catch (Exception e) {
            return new PcConfig();
        }
    }

    private static boolean matches(String host, List<String> list) {
        for (String d : list) {
            d = d.toLowerCase(Locale.ROOT).trim();
            if (!d.isEmpty() && (host.equals(d) || host.endsWith("." + d))) return true;
        }
        return false;
    }

    /** @return null if the request is allowed, else a human-readable reason. */
    public String check(URI uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) return "Only http and https addresses are supported.";
        String host = uri.getHost();
        if (host == null) return "Invalid address.";
        host = host.toLowerCase(Locale.ROOT);
        if (matches(host, blocklist)) return "This site is blocked in config/pcmod.json.";
        if (!allowlist.isEmpty() && !matches(host, allowlist)) return "This site is not on the allowed list (config/pcmod.json).";
        if (!allowPrivateNetwork) {
            try {
                for (InetAddress a : InetAddress.getAllByName(host)) {
                    byte[] b = a.getAddress();
                    boolean ula = b.length == 16 && (b[0] & 0xFE) == 0xFC;
                    if (a.isLoopbackAddress() || a.isSiteLocalAddress() || a.isLinkLocalAddress()
                        || a.isAnyLocalAddress() || a.isMulticastAddress() || ula)
                        return "Local network addresses are blocked for safety.";
                }
            } catch (Exception e) {
                return "Could not find this site (DNS lookup failed).";
            }
        }
        return null;
    }
}
