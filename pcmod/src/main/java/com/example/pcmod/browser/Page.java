package com.example.pcmod.browser;

import java.util.List;

/** A parsed page: flat list of inline spans. text == null means a line break (breaks = 1 line, 2 = paragraph gap). */
public record Page(String title, List<Span> spans) {
    public record Span(String text, String href, boolean heading, int breaks) {
        public static Span text(String t, String href, boolean heading) { return new Span(t, href, heading, 0); }
        public static Span brk(int n) { return new Span(null, null, false, n); }
    }

    public static Page error(String title, String message) {
        return new Page(title, List.of(Span.text(title, null, true), Span.brk(2), Span.text(message, null, false)));
    }
}
