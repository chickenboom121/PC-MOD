package com.example.pcmod.browser;

import java.util.ArrayDeque;
import java.util.concurrent.CompletableFuture;

public final class BrowserTab {
    public volatile String url;
    public volatile String title = "New Tab";
    public volatile Page page;
    public volatile boolean loading;
    public int scroll;
    private final ArrayDeque<String> back = new ArrayDeque<>(), fwd = new ArrayDeque<>();
    private volatile int token;

    public BrowserTab(String startUrl) { url = "pcmod:home"; navigate(startUrl, false); }

    public boolean canBack() { return !back.isEmpty(); }
    public boolean canForward() { return !fwd.isEmpty(); }
    public boolean isHome() { return url.startsWith("pcmod:"); }

    public void navigate(String target, boolean push) {
        if (push && !url.equals(target)) { back.push(url); fwd.clear(); }
        load(target);
    }
    public void goBack() { if (canBack()) { fwd.push(url); load(back.pop()); } }
    public void goForward() { if (canForward()) { back.push(url); load(fwd.pop()); } }
    public void reload() { load(url); }

    private void load(String target) {
        url = target; scroll = 0;
        int mine = ++token;
        if (target.startsWith("pcmod:")) { page = null; loading = false; title = "Home"; return; }
        loading = true; title = target; page = null;
        CompletableFuture.supplyAsync(() -> BrowserEngine.fetch(target), BrowserEngine.POOL).thenAccept(p -> {
            if (mine == token) { page = p; title = p.title(); loading = false; }
        });
    }
}
