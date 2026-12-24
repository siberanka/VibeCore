package com.siberanka.vibecore.editor;

import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.module.VibeModule;
import com.siberanka.vibecore.runtime.ModuleContext;
import org.bukkit.event.HandlerList;

/** Drafts, apply and history for the design files; off unless {@code modules.editor} is set. */
public final class EditorModule implements VibeModule {

    private final ModuleContext context;
    private final DesignEditor editor;
    private ChestEditor chest;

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

    /** The in-game menu editor; only while the module runs. */
    public ChestEditor chest() {
        return chest;
    }

    @Override
    public void start() {
        chest = new ChestEditor(context, editor);
        context.plugin().getServer().getPluginManager().registerEvents(chest, context.plugin());
    }

    @Override
    public void stop() {
        if (chest != null) {
            chest.closeAll();
            HandlerList.unregisterAll(chest);
            chest = null;
        }
    }
}
