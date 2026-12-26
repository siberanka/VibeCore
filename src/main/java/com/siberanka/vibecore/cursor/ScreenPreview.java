package com.siberanka.vibecore.cursor;

import net.kyori.adventure.text.Component;

/** A screen shown from a draft by the in-game builder; called on the main thread. */
public interface ScreenPreview {

    /** The screen as the draft has it now. */
    ScreenDefinition screen();

    /** Design mode changes widgets with clicks and the wheel; otherwise the screen is only tried out. */
    boolean design();

    /** The key of the selected widget, or null. */
    String selected();

    /** A click in design mode on the widget {@code key}, or on empty panel when it is null. */
    void click(String key, double u, double v);

    /** One wheel notch in design mode: -1 up, 1 down. */
    void wheel(int direction);

    /** The swap-hands key in design mode. */
    void nextMode();

    /** The action bar line that explains the controls. */
    Component status();

    /** Something a click would have done while trying the screen out. */
    void effect(String kind, String value);

    /** The viewer closed the preview by sneaking. */
    void left();
}
