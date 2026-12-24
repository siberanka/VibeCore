package com.siberanka.vibecore.editor;

import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.module.VibeModule;
import com.siberanka.vibecore.runtime.ModuleContext;

/** Drafts, apply and history for the design files; off unless {@code modules.editor} is set. */
public final class EditorModule implements VibeModule {

    private final ModuleContext context;
    private final DesignEditor editor;

    public EditorModule(ModuleContext context, DesignEditor editor) {
        this.context = context;
        this.editor = editor;
    }

    @Override
    public ModuleId id() {
        return ModuleId.EDITOR;
    }

    @Override
    public boolean experimental() {
        return true;
    }

    public DesignEditor editor() {
        return editor;
    }

    @Override
    public void start() {
    }

    @Override
    public void stop() {
    }
}
