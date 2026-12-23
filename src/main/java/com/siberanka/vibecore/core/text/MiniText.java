package com.siberanka.vibecore.core.text;

/** MiniMessage throws on the legacy colour sign, so a stray one must never reach it. */
public final class MiniText {

    private MiniText() {
    }

    /** The template with every legacy sign turned into a plain {@code &}, which is shown as written. */
    public static String clean(String template) {
        return template.indexOf('\u00a7') < 0 ? template : template.replace('\u00a7', '&');
    }
}
