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
    private DraftForms forms;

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

    /** The in-game item, shop and hologram forms; only while the module runs. */
    public DraftForms forms() {
        return forms;
    }

    @Override
    public void start() {
        forms = new DraftForms(context, editor);
        context.plugin().getServer().getPluginManager().registerEvents(forms, context.plugin());
        chest = new ChestEditor(context, editor, forms);
        context.plugin().getServer().getPluginManager().registerEvents(chest, context.plugin());
    }

    @Override
    public void stop() {
        if (chest != null) {
            chest.closeAll();
            HandlerList.unregisterAll(chest);
            chest = null;
        }
        if (forms != null) {
            forms.closeAll();
            HandlerList.unregisterAll(forms);
            forms = null;
        }
    }
}
