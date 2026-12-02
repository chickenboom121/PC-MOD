package com.example.pcmod.browser;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small, forgiving HTML -> text/links converter. No CSS, JS or images. */
public final class HtmlParser {
    private static final int MAX_SPANS = 20000;
    private static final Pattern STRIP = Pattern.compile(
        "<!--.*?-->|<(script|style|svg|noscript|template|iframe)\\b.*?</\\1\\s*>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern TAG = Pattern.compile("<(/?)([a-zA-Z][a-zA-Z0-9]*)([^>]*)>");
    private static final Pattern HREF = Pattern.compile("href\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", Pattern.CASE_INSENSITIVE);
    private static final Set<String> BLOCK = Set.of("p", "div", "section", "article", "header", "footer", "nav", "main", "aside",
        "ul", "ol", "table", "tr", "form", "blockquote", "pre", "dl", "dt", "dd", "figure", "fieldset", "details", "summary", "hr");

    public static Page parse(String html, String fallbackTitle) {
        html = STRIP.matcher(html).replaceAll(" ");
        List<Page.Span> out = new ArrayList<>();
        String title = fallbackTitle;
        String href = null;
        boolean heading = false, inTitle = false;
        StringBuilder titleBuf = new StringBuilder();

        Matcher m = TAG.matcher(html);
        int last = 0;
        while (m.find() && out.size() < MAX_SPANS) {
            appendText(out, html.substring(last, m.start()), href, heading, inTitle, titleBuf);
            last = m.end();
            boolean close = !m.group(1).isEmpty();
            String tag = m.group(2).toLowerCase();
            switch (tag) {
                case "title" -> { inTitle = !close; if (close && titleBuf.length() > 0) title = titleBuf.toString().trim(); }
                case "a" -> {
                    if (close) href = null;
                    else { Matcher h = HREF.matcher(m.group(3)); href = h.find() ? decode(first(h.group(2), h.group(3), h.group(4))) : null; }
                }
                case "h1", "h2", "h3", "h4", "h5", "h6" -> { heading = !close; brk(out, 2); }
                case "br" -> brk(out, 1);
                case "li" -> { brk(out, 1); if (!close) out.add(Page.Span.text("* ", null, false)); }
                case "td", "th" -> { if (close) out.add(Page.Span.text(" | ", null, false)); }
                default -> { if (BLOCK.contains(tag)) brk(out, close ? 2 : 1); }
            }
        }
        if (last < html.length()) appendText(out, html.substring(last), href, heading, inTitle, titleBuf);
        if (title == null || title.isBlank()) title = fallbackTitle;
        return new Page(title, out);
    }

    public static Page plainText(String text, String title) {
        List<Page.Span> out = new ArrayList<>();
        for (String line : text.split("\\R", 3000)) { out.add(Page.Span.text(line.isEmpty() ? " " : line, null, false)); out.add(Page.Span.brk(1)); }
        return new Page(title, out);
    }

    private static String first(String... s) { for (String x : s) if (x != null) return x; return null; }

    private static void brk(List<Page.Span> out, int n) {
        if (out.isEmpty()) return;
        Page.Span l = out.get(out.size() - 1);
        if (l.text() == null) { if (l.breaks() < n) out.set(out.size() - 1, Page.Span.brk(n)); return; }
        out.add(Page.Span.brk(n));
    }

    private static void appendText(List<Page.Span> out, String raw, String href, boolean heading, boolean inTitle, StringBuilder titleBuf) {
        String t = decode(raw).replaceAll("\\s+", " ");
        if (inTitle) { titleBuf.append(t); return; }
        if (t.isBlank() && (out.isEmpty() || out.get(out.size() - 1).text() == null)) return;
        if (!t.isEmpty()) out.add(Page.Span.text(t, href, heading));
    }

    static String decode(String s) {
        if (s.indexOf('&') < 0) return s;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int semi = c == '&' ? s.indexOf(';', i) : -1;
            if (semi > i && semi - i <= 10) {
                String e = s.substring(i + 1, semi);
                String r = switch (e) {
                    case "amp" -> "&"; case "lt" -> "<"; case "gt" -> ">"; case "quot" -> "\""; case "apos" -> "'";
                    case "nbsp" -> " "; case "copy" -> "(c)"; case "ndash", "mdash" -> "-"; case "hellip" -> "...";
                    default -> null;
                };
                if (r == null && e.startsWith("#")) {
                    try {
                        int cp = e.startsWith("#x") || e.startsWith("#X") ? Integer.parseInt(e.substring(2), 16) : Integer.parseInt(e.substring(1));
                        r = new String(Character.toChars(cp));
                    } catch (Exception ignored) { }
                }
                if (r != null) { sb.append(r); i = semi; continue; }
            }
            sb.append(c);
        }
        return sb.toString();
    }
}
