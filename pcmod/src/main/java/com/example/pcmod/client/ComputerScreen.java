package com.example.pcmod.client;

import com.example.pcmod.ComputerBlock;
import com.example.pcmod.ComputerBlockEntity;
import com.example.pcmod.Net;
import com.example.pcmod.browser.BrowserEngine;
import com.example.pcmod.browser.BrowserTab;
import com.example.pcmod.browser.Page;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.state.BlockState;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The monitor. Deliberately draws everything with fill() + text() only (no vanilla widgets or
 * textures) so the GUI depends on as little of the 26.x rendering API as possible.
 */
public class ComputerScreen extends Screen {
    private static final int LH = 11;
    private static final int BG = 0xFF1B1D22, BAR = 0xFF2B2E36, BAR2 = 0xFF3A3E48, HOVER = 0xFF4C5260,
        TEXT = 0xFFE8EAF0, DIM = 0xFF8D93A3, LINK = 0xFF6CB6FF, HEAD = 0xFFFFD36B, PAGE = 0xFF14161A, ACCENT = 0xFF4C8DFF;

    private record Hit(int x, int y, int w, int h, Runnable action) {}
    private record Seg(String text, int x, int w, String href, boolean heading) {}
    private record Line(List<Seg> segs) {}

    private final BlockPos pos;
    private final int tier;
    private String home;
    private final List<String> bookmarks;
    private final List<BrowserTab> tabs = new ArrayList<>();
    private int active = 0;

    private String address = "", homeQuery = "";
    private boolean addrFocus, homeFocus = true, replaceOnType, showBookmarks;
    private boolean prevOn, desktopPhase;
    private long bootStart = 0, shutdownStart = -1;

    private int sx, sy, sw, sh, mouseX, mouseY;
    private final List<Hit> hits = new ArrayList<>();
    private Page cachedPage; private int cachedWidth = -1; private List<Line> lines = List.of();

    public ComputerScreen(Net.OpenComputer data) {
        super(Component.literal("Computer"));
        this.pos = data.pos();
        this.tier = data.tier();
        this.home = data.home();
        this.bookmarks = new ArrayList<>(data.bookmarks());
        tabs.add(new BrowserTab(home));
    }

    @Override protected void init() { prevOn = state() != null && state().getValue(ComputerBlock.ON); }
    @Override public boolean isPauseScreen() { return false; }

    private BlockState state() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        BlockState s = mc.level.getBlockState(pos);
        return s.getBlock() instanceof ComputerBlock ? s : null;
    }
    private BrowserTab tab() { return tabs.get(active); }

    private void click() { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.4f)); }
    private void keyClick() { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.9f, 0.35f)); }
    private void send(int action, String data) { ClientPlayNetworking.send(new Net.ComputerAction(pos, action, data)); }
    private void saveBookmarks() { send(Net.ComputerAction.SAVE_BOOKMARKS, String.join("\n", bookmarks)); }

    private void go(String input) {
        BrowserTab t = tab();
        t.navigate(BrowserEngine.normalize(input), true);
        addrFocus = false; homeFocus = t.isHome(); homeQuery = "";
    }

    private String fit(String s, int px) {
        if (font.width(s) <= px) return s;
        while (s.length() > 1 && font.width(s + "..") > px) s = s.substring(0, s.length() - 1);
        return s + "..";
    }

    // ------------------------------------------------------------------ drawing
    private void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, boolean enabled, int base, Runnable r) {
        boolean hover = enabled && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        g.fill(x, y, x + w, y + h, hover ? HOVER : base);
        g.text(font, label, x + (w - font.width(label)) / 2, y + (h - 8) / 2, enabled ? TEXT : DIM);
        if (enabled) hits.add(new Hit(x, y, w, h, r));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        mouseX = mx; mouseY = my; hits.clear();
        int bx = 8, by = 8, bw = width - 16, bh = height - 16;
        sx = bx + 5; sy = by + 5; sw = bw - 10; sh = bh - 10;
        g.fill(bx, by, bx + bw, by + bh, 0xFF0C0C0E);               // bezel
        g.fill(bx + 2, by + 2, bx + bw - 2, by + bh - 2, 0xFF25252A);
        g.fill(sx, sy, sx + sw, sy + sh, 0xFF000000);                // glass

        BlockState st = state();
        if (st == null) { onClose(); return; }
        boolean on = st.getValue(ComputerBlock.ON), powered = st.getValue(ComputerBlock.POWERED);
        long now = System.currentTimeMillis();
        if (on != prevOn) { if (on) bootStart = now; else shutdownStart = now; prevOn = on; }

        desktopPhase = false;
        if (!on) {
            if (shutdownStart > 0 && now - shutdownStart < 1300) drawShutdown(g, now - shutdownStart);
            else drawOff(g, powered);
        } else if (now - bootStart < ComputerBlockEntity.bootMillis(tier)) {
            drawBoot(g, (float) (now - bootStart) / ComputerBlockEntity.bootMillis(tier));
        } else {
            desktopPhase = true;
            drawDesktop(g, now);
        }
        if (on && !desktopPhase) { /* boot in progress: no taskbar */ }
    }

    private void drawOff(GuiGraphicsExtractor g, boolean powered) {
        int cx = sx + sw / 2, cy = sy + sh / 2;
        String msg = powered ? "Computer is off" : "No power - needs redstone signal " + ComputerBlockEntity.minSignal(tier) + "+";
        g.text(font, msg, cx - font.width(msg) / 2, cy - 20, powered ? DIM : 0xFFFF6B6B);
        button(g, cx - 40, cy, 80, 18, "Power on", powered, powered ? 0xFF1F6B3A : BAR2, () -> { click(); send(Net.ComputerAction.TOGGLE_POWER, ""); });
        String hw = ComputerBlockEntity.tierName(tier) + " hardware";
        g.text(font, hw, cx - font.width(hw) / 2, cy + 28, 0xFF555B6A);
    }

    private void drawBoot(GuiGraphicsExtractor g, float p) {
        int cx = sx + sw / 2, cy = sy + sh / 2;
        String logo = p < 0.25f ? "PcBIOS v1.0  -  memory check " + (int) (p * 4 * 100) + "%" : "PcOS";
        g.text(font, logo, cx - font.width(logo) / 2, cy - 14, p < 0.25f ? DIM : HEAD);
        if (p >= 0.25f) {
            int w = 120, x = cx - w / 2, y = cy + 4;
            g.fill(x, y, x + w, y + 5, BAR2);
            g.fill(x, y, x + (int) (w * ((p - 0.25f) / 0.75f)), y + 5, ACCENT);
        }
    }

    private void drawShutdown(GuiGraphicsExtractor g, long elapsed) {
        int cx = sx + sw / 2, cy = sy + sh / 2;
        String s = "Shutting down" + ".".repeat((int) (elapsed / 250) % 4);
        g.text(font, s, cx - font.width(s) / 2, cy - 4, TEXT);
    }

    private void spinner(GuiGraphicsExtractor g, int cx, int cy, long now) {
        int head = (int) (now / 90 % 8);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            int x = cx + (int) Math.round(Math.cos(a) * 5), y = cy + (int) Math.round(Math.sin(a) * 5);
            int fade = 255 - ((head - i + 8) % 8) * 28;
            g.fill(x - 1, y - 1, x + 1, y + 1, 0xFF000000 | (fade << 16) | (fade << 8) | 0xFF);
        }
    }

    private void drawDesktop(GuiGraphicsExtractor g, long now) {
        BrowserTab t = tab();
        g.fill(sx, sy, sx + sw, sy + sh, BG);

        // --- tab strip
        g.fill(sx, sy, sx + sw, sy + 14, 0xFF111216);
        int tabW = Math.min(110, (sw - 20) / Math.max(1, tabs.size()));
        for (int i = 0; i < tabs.size(); i++) {
            int x = sx + i * tabW, idx = i;
            boolean act = i == active;
            g.fill(x + 1, sy + 2, x + tabW - 1, sy + 14, act ? BAR : 0xFF1A1C21);
            g.text(font, fit(tabs.get(i).title, tabW - 20), x + 5, sy + 4, act ? TEXT : DIM);
            hits.add(new Hit(x, sy, tabW - 14, 14, () -> { click(); active = idx; syncAddress(); }));
            if (tabs.size() > 1) button(g, x + tabW - 13, sy + 3, 10, 10, "x", true, act ? BAR : 0xFF1A1C21, () -> closeTab(idx));
        }
        if (tabs.size() < ComputerBlockEntity.maxTabs(tier))
            button(g, sx + tabs.size() * tabW + 3, sy + 2, 12, 12, "+", true, BAR2, this::newTab);

        // --- toolbar
        int ty = sy + 14;
        g.fill(sx, ty, sx + sw, ty + 20, BAR);
        int x = sx + 3;
        button(g, x, ty + 2, 16, 16, "<", t.canBack(), BAR2, () -> { click(); t.goBack(); syncAddress(); }); x += 18;
        button(g, x, ty + 2, 16, 16, ">", t.canForward(), BAR2, () -> { click(); t.goForward(); syncAddress(); }); x += 18;
        button(g, x, ty + 2, 16, 16, t.loading ? "x" : "R", true, BAR2, () -> { click(); t.reload(); }); x += 18;
        button(g, x, ty + 2, 16, 16, "H", true, BAR2, () -> { click(); go(home); }); x += 20;
        int right = sx + sw - 3;
        boolean bookmarked = bookmarks.contains(t.url);
        right -= 16; button(g, right, ty + 2, 16, 16, "B", true, showBookmarks ? ACCENT : BAR2, () -> { click(); showBookmarks = !showBookmarks; });
        right -= 18; button(g, right, ty + 2, 16, 16, "*", !t.isHome(), bookmarked ? 0xFFB8860B : BAR2, () -> toggleBookmark(t.url));
        int ax = x, aw = right - 4 - ax;
        g.fill(ax, ty + 2, ax + aw, ty + 18, addrFocus ? 0xFF0B0C0F : PAGE);
        if (addrFocus) g.fill(ax, ty + 17, ax + aw, ty + 18, ACCENT);
        String shown = addrFocus ? address + ((now / 500) % 2 == 0 ? "_" : "") : (t.isHome() ? "Search or type a URL" : t.url);
        g.text(font, fit(shown, aw - 8), ax + 4, ty + 6, addrFocus ? TEXT : (t.isHome() ? DIM : 0xFFB8BDCC));
        hits.add(new Hit(ax, ty + 2, aw, 16, () -> { addrFocus = true; homeFocus = false; address = t.isHome() ? "" : t.url; replaceOnType = true; }));
        if (t.loading) {
            int seg = (int) (now / 6 % (sw + 80)) - 80;
            g.fill(Math.max(sx, sx + seg), ty + 19, Math.min(sx + sw, sx + seg + 80), ty + 20, ACCENT);
            spinner(g, ax + aw - 10, ty + 10, now);
        }

        // --- content
        int cy = ty + 20, ch = sy + sh - 16 - cy;
        g.fill(sx, cy, sx + sw, cy + ch, PAGE);
        if (t.isHome()) drawHome(g, cy, ch, now);
        else if (t.page == null) {
            String s = "Loading " + fit(t.url, sw - 80) + "...";
            g.text(font, s, sx + sw / 2 - font.width(s) / 2, cy + ch / 2 - 4, DIM);
            spinner(g, sx + sw / 2, cy + ch / 2 - 18, now);
        } else drawPage(g, t, cy, ch);

        // --- bookmarks panel
        if (showBookmarks) drawBookmarks(g, cy, ch);

        // --- taskbar
        int tby = sy + sh - 16;
        g.fill(sx, tby, sx + sw, sy + sh, 0xFF101114);
        g.fill(sx, tby, sx + sw, tby + 1, BAR2);
        g.text(font, "PcOS", sx + 5, tby + 4, HEAD);
        String info = ComputerBlockEntity.tierName(tier) + "  |  tabs " + tabs.size() + "/" + ComputerBlockEntity.maxTabs(tier);
        g.text(font, info, sx + sw - 60 - font.width(info), tby + 4, DIM);
        button(g, sx + sw - 54, tby + 2, 50, 12, "Shut down", true, 0xFF7A2630, () -> { click(); send(Net.ComputerAction.TOGGLE_POWER, ""); });
    }

    private void drawHome(GuiGraphicsExtractor g, int cy, int ch, long now) {
        int cx = sx + sw / 2, y = cy + Math.max(10, ch / 4 - 20);
        String logo = "P c S e a r c h";
        g.text(font, logo, cx - font.width(logo) / 2, y, HEAD);
        int w = Math.min(260, sw - 40), x = cx - w / 2;
        g.fill(x, y + 18, x + w, y + 36, BAR);
        g.fill(x, y + 35, x + w, y + 36, homeFocus ? ACCENT : BAR2);
        String q = homeQuery.isEmpty() && !homeFocus ? "Search the web or type a URL" : homeQuery + (homeFocus && (now / 500) % 2 == 0 ? "_" : "");
        g.text(font, fit(q, w - 10), x + 5, y + 23, homeQuery.isEmpty() ? DIM : TEXT);
        hits.add(new Hit(x, y + 18, w, 18, () -> { homeFocus = true; addrFocus = false; }));
        int by = y + 52;
        g.text(font, "Bookmarks", x, by - 2, DIM);
        for (int i = 0; i < Math.min(8, bookmarks.size()); i++) {
            String u = bookmarks.get(i);
            int rowY = by + 10 + i * 14;
            boolean hv = mouseX >= x && mouseX < x + w && mouseY >= rowY && mouseY < rowY + 13;
            g.fill(x, rowY, x + w, rowY + 13, hv ? HOVER : BAR);
            g.text(font, fit(u, w - 8), x + 4, rowY + 3, LINK);
            hits.add(new Hit(x, rowY, w, 13, () -> { click(); go(u); }));
        }
    }

    private void drawPage(GuiGraphicsExtractor g, BrowserTab t, int cy, int ch) {
        Page p = t.page;
        int cw = sw - 18;
        if (p != cachedPage || cw != cachedWidth) { buildLines(p, cw); cachedPage = p; cachedWidth = cw; }
        int total = lines.size() * LH + 8;
        int maxScroll = Math.max(0, total - ch);
        t.scroll = Math.max(0, Math.min(t.scroll, maxScroll));
        int first = t.scroll / LH;
        for (int i = first; i < lines.size(); i++) {
            int y = cy + 4 + i * LH - t.scroll;
            if (y > cy + ch - 2) break;
            if (y < cy) continue;
            for (Seg s : lines.get(i).segs()) {
                int x = sx + 8 + s.x();
                boolean link = s.href() != null;
                boolean hv = link && mouseX >= x && mouseX < x + s.w() && mouseY >= y && mouseY < y + 10;
                g.text(font, s.text(), x, y, link ? (hv ? 0xFF9CCBFF : LINK) : s.heading() ? HEAD : TEXT);
                if (link && hv) g.fill(x, y + 9, x + s.w() - 3, y + 10, LINK);
                if (link) { String href = s.href(); hits.add(new Hit(x, y, s.w(), 10, () -> { click(); go(BrowserEngine.resolve(t.url, href)); })); }
            }
        }
        if (maxScroll > 0) {                                           // scrollbar
            int bx = sx + sw - 6, thumb = Math.max(14, ch * ch / total);
            int ty = cy + (int) ((long) (ch - thumb) * t.scroll / maxScroll);
            g.fill(bx, cy, bx + 4, cy + ch, 0xFF1E2026);
            g.fill(bx, ty, bx + 4, ty + thumb, 0xFF5A6070);
        }
    }

    private void buildLines(Page p, int cw) {
        List<Line> out = new ArrayList<>();
        List<Seg> cur = new ArrayList<>();
        int x = 0;
        for (Page.Span s : p.spans()) {
            if (out.size() > 6000) break;
            if (s.text() == null) {
                if (!cur.isEmpty()) { out.add(new Line(cur)); cur = new ArrayList<>(); x = 0; }
                if (s.breaks() > 1 && !out.isEmpty() && !out.get(out.size() - 1).segs().isEmpty()) out.add(new Line(List.of()));
                continue;
            }
            String txt = s.text().trim();
            if (txt.isEmpty()) { if (x > 0) x += font.width(" "); continue; }
            for (String w : txt.split("\\s+")) {
                int ww = font.width(w + " ");
                if (x > 0 && x + ww > cw) { out.add(new Line(cur)); cur = new ArrayList<>(); x = 0; }
                cur.add(new Seg(w + " ", x, ww, s.href(), s.heading()));
                x += ww;
            }
        }
        if (!cur.isEmpty()) out.add(new Line(cur));
        lines = out;
    }

    private void drawBookmarks(GuiGraphicsExtractor g, int cy, int ch) {
        int w = Math.min(190, sw / 2), x = sx + sw - w;
        g.fill(x, cy, x + w, cy + ch, 0xF0181A20);
        g.fill(x, cy, x + 1, cy + ch, BAR2);
        g.text(font, "Bookmarks", x + 6, cy + 5, HEAD);
        button(g, x + w - 62, cy + 3, 58, 12, "Set as home", !tab().isHome(), BAR2, () -> {
            home = tab().url; send(Net.ComputerAction.SET_HOME, home); click(); });
        for (int i = 0; i < bookmarks.size() && 20 + (i + 1) * 13 < ch; i++) {
            String u = bookmarks.get(i);
            int ry = cy + 20 + i * 13, idx = i;
            boolean hv = mouseX >= x + 2 && mouseX < x + w - 14 && mouseY >= ry && mouseY < ry + 12;
            if (hv) g.fill(x + 2, ry, x + w - 2, ry + 12, HOVER);
            g.text(font, fit(u.replaceFirst("^https?://", ""), w - 28), x + 5, ry + 2, LINK);
            hits.add(new Hit(x + 2, ry, w - 18, 12, () -> { click(); go(u); }));
            button(g, x + w - 13, ry + 1, 10, 10, "x", true, BAR, () -> { click(); bookmarks.remove(idx); saveBookmarks(); });
        }
        if (bookmarks.isEmpty()) g.text(font, "Press * to bookmark a page", x + 6, cy + 22, DIM);
    }

    // ------------------------------------------------------------------ actions
    private void syncAddress() { address = tab().isHome() ? "" : tab().url; addrFocus = false; homeFocus = tab().isHome(); }
    private void newTab() { click(); tabs.add(new BrowserTab(home)); active = tabs.size() - 1; syncAddress(); }
    private void closeTab(int i) {
        click();
        if (tabs.size() <= 1) return;
        tabs.remove(i);
        active = Math.min(active, tabs.size() - 1);
        syncAddress();
    }
    private void toggleBookmark(String url) {
        click();
        if (!bookmarks.remove(url)) { if (bookmarks.size() < 50) bookmarks.add(url); }
        saveBookmarks();
    }

    // ------------------------------------------------------------------ input
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) return super.mouseClicked(event, doubleClick);
        double mx = event.x(), my = event.y();
        boolean wasAddr = addrFocus;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (mx >= h.x() && mx < h.x() + h.w() && my >= h.y() && my < h.y() + h.h()) { h.action().run(); return true; }
        }
        if (wasAddr) addrFocus = false;
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sxAmt, double syAmt) {
        if (!desktopPhase) return false;
        tab().scroll = Math.max(0, tab().scroll - (int) (syAmt * 33));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int k = event.key();
        if (!desktopPhase) return super.keyPressed(event);
        boolean ctrl = event.hasControlDown();
        BrowserTab t = tab();
        if (ctrl && k == GLFW.GLFW_KEY_T && tabs.size() < ComputerBlockEntity.maxTabs(tier)) { newTab(); return true; }
        if (ctrl && k == GLFW.GLFW_KEY_W) { closeTab(active); return true; }
        if (ctrl && k == GLFW.GLFW_KEY_L) { addrFocus = true; homeFocus = false; address = t.isHome() ? "" : t.url; replaceOnType = true; return true; }
        if (ctrl && k == GLFW.GLFW_KEY_D && !t.isHome()) { toggleBookmark(t.url); return true; }
        if (k == GLFW.GLFW_KEY_F5) { t.reload(); return true; }

        if (addrFocus || (homeFocus && t.isHome())) {
            boolean addr = addrFocus;
            String cur = addr ? address : homeQuery;
            if (k == GLFW.GLFW_KEY_ESCAPE && addr) { addrFocus = false; return true; }
            if (k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER) { go(cur); return true; }
            if (k == GLFW.GLFW_KEY_BACKSPACE) {
                if (addr && replaceOnType) { cur = ""; replaceOnType = false; }
                else if (!cur.isEmpty()) cur = cur.substring(0, cur.length() - 1);
                keyClick();
            } else if (ctrl && k == GLFW.GLFW_KEY_V) {
                String clip = Minecraft.getInstance().keyboardHandler.getClipboard().replaceAll("[\\r\\n]", " ");
                if (addr && replaceOnType) { cur = ""; replaceOnType = false; }
                cur = (cur + clip);
                if (cur.length() > 300) cur = cur.substring(0, 300);
            } else return super.keyPressed(event);
            if (addr) address = cur; else homeQuery = cur;
            return true;
        }
        if (k == GLFW.GLFW_KEY_PAGE_DOWN || k == GLFW.GLFW_KEY_SPACE) { t.scroll += 120; return true; }
        if (k == GLFW.GLFW_KEY_PAGE_UP) { t.scroll = Math.max(0, t.scroll - 120); return true; }
        if (k == GLFW.GLFW_KEY_DOWN) { t.scroll += 22; return true; }
        if (k == GLFW.GLFW_KEY_UP) { t.scroll = Math.max(0, t.scroll - 22); return true; }
        if (k == GLFW.GLFW_KEY_HOME) { t.scroll = 0; return true; }
        if (k == GLFW.GLFW_KEY_LEFT && event.hasAltDown()) { t.goBack(); syncAddress(); return true; }
        if (k == GLFW.GLFW_KEY_RIGHT && event.hasAltDown()) { t.goForward(); syncAddress(); return true; }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        int cp = event.codepoint();
        if (!desktopPhase || cp < 32 || cp == 127) return false;
        String s = new String(Character.toChars(cp));
        if (addrFocus) {
            if (replaceOnType) { address = ""; replaceOnType = false; }
            if (address.length() < 300) address += s;
            keyClick(); return true;
        }
        if (homeFocus && tab().isHome()) {
            if (homeQuery.length() < 300) homeQuery += s;
            keyClick(); return true;
        }
        return false;
    }
}
