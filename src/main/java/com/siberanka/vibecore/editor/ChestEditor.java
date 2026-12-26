package com.siberanka.vibecore.editor;

import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.runtime.ModuleContext;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * The menu of a draft shown as a chest, to arrange its items by clicking.
 * No real item ever moves: every click is cancelled and applied to the draft
 * file instead, which is saved at once.
 */
public final class ChestEditor implements Listener {

    public static final String PERMISSION = "vibecore.editor.edit";

    /** What one player is editing, and what the next click will place. */
    private static final class Session {
        private final String draft;
        private final String menu;
        private int moving = -1;
        private int copying = -1;
        private Material placing;

        private Session(String draft, String menu) {
            this.draft = draft;
            this.menu = menu;
        }

        private String path() {
            return "menus/" + menu + ".yml";
        }

        private void clear() {
            moving = -1;
            copying = -1;
            placing = null;
        }
    }

    private static final class Holder implements InventoryHolder {
        private final Session session;
        private Inventory inventory;

        private Holder(Session session) {
            this.session = session;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final ModuleContext context;
    private final DesignEditor editor;
    /** The menu each player edited last, for the title and rows commands. */
    private final Map<UUID, Session> sessions = new HashMap<>();

    private final DraftForms forms;

    ChestEditor(ModuleContext context, DesignEditor editor, DraftForms forms) {
        this.forms = forms;
        this.context = context;
        this.editor = editor;
    }

    /**
     * Opens a menu of a draft.
     *
     * @param newRows rows of a menu to create when the draft has none of that id, or 0
     * @return false when the draft has no such menu and none was to be created
     */
    public boolean open(Player player, String draft, Identifier menu, int newRows)
            throws IOException, MenuFile.Refused {
        Session session = new Session(draft, menu.path());
        Path file = file(session);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            if (newRows < 1 || newRows > 6) {
                return false;
            }
            editor.drafts().write(draft, session.path(), MenuFile.create(newRows).getBytes(StandardCharsets.UTF_8));
        }
        show(player, session);
        return true;
    }

    /** Changes the title or rows of the menu the player edited last and shows it again. */
    public boolean edit(Player player, String draftOwnerCheck, Change change) throws IOException, MenuFile.Refused {
        Session session = sessions.get(player.getUniqueId());
        if (session == null || !session.draft.equals(draftOwnerCheck) || !editor.drafts().exists(session.draft)) {
            return false;
        }
        save(player, session, change.apply(read(session)));
        show(player, session);
        return true;
    }

    /** An edit to the text of a menu file. */
    public interface Change {
        String apply(String text) throws MenuFile.Refused;
    }

    /** The draft the player edited last, or null. */
    public String draftOf(Player player) {
        Session session = sessions.get(player.getUniqueId());
        return session == null ? null : session.draft;
    }

    void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Holder) {
                player.closeInventory();
            }
        }
        sessions.clear();
    }

    private Path file(Session session) throws IOException {
        return AtomicFiles.resolveContained(editor.drafts().files(session.draft), session.path());
    }

    private String read(Session session) throws IOException {
        Path file = file(session);
        if (Files.size(file) > 256 * 1024) {
            throw new IOException("The menu file is too large");
        }
        return Files.readString(file);
    }

    private void save(Player player, Session session, String text) throws IOException {
        editor.drafts().write(session.draft, session.path(), text.getBytes(StandardCharsets.UTF_8));
        editor.note(player.getName() + "(" + player.getUniqueId() + ")",
                "edit " + session.draft + " " + session.path());
    }

    private void show(Player player, Session session) throws IOException, MenuFile.Refused {
        MenuFile.Layout layout = MenuFile.layout(read(session));
        session.clear();
        context.chatInput().cancelViewer(player.getUniqueId());
        Holder holder = new Holder(session);
        holder.inventory = Bukkit.createInventory(holder, layout.rows() * 9,
                context.messages().render(context.messages().localeOf(player), "editor.title.layout",
                        "draft", session.draft, "menu", session.menu));
        render(holder, layout);
        sessions.put(player.getUniqueId(), session);
        player.openInventory(holder.inventory);
        context.messages().send(player, "editor.menu-help");
    }

    private void render(Holder holder, MenuFile.Layout layout) {
        Session session = holder.session;
        holder.inventory.clear();
        for (int slot : layout.pageSlots()) {
            holder.inventory.setItem(slot, icon(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "paged area",
                    List.of("filled by pages; edit the file"), false));
        }
        layout.items().forEach((slot, item) -> {
            Material material = material(item.material());
            List<String> lore = new ArrayList<>();
            lore.add(item.key() + " (" + item.material() + ")");
            if (item.acts()) {
                lore.add("has click actions");
            }
            boolean selected = slot == session.moving || slot == session.copying;
            if (selected) {
                lore.add(slot == session.moving ? "moving: click the new slot" : "copying: click an empty slot");
            }
            holder.inventory.setItem(slot, icon(material == null ? Material.BARRIER : material,
                    item.name() == null ? item.key() : item.name(), lore, selected));
        });
    }

    /** Names are shown as written, so formatting tags stay visible. */
    private static ItemStack icon(Material material, String name, List<String> lore, boolean glow) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(plain(name, NamedTextColor.WHITE));
        meta.lore(lore.stream().map(line -> plain(line, NamedTextColor.GRAY)).toList());
        if (glow) {
            meta.setEnchantmentGlintOverride(true);
        }
        stack.setItemMeta(meta);
        return stack;
    }

    private static Component plain(String text, NamedTextColor colour) {
        return Component.text(text, colour).decoration(TextDecoration.ITALIC, false);
    }

    private static Material material(String key) {
        Material material = Material.matchMaterial(key);
        return material != null && !material.isLegacy() && material.isItem() && !material.isAir() ? material : null;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Holder holder)) {
            return;
        }
        event.setCancelled(true);
        Player player = (Player) event.getWhoClicked();
        Session session = holder.session;
        if (!player.hasPermission(PERMISSION) || !player.hasPermission("vibecore.editor.use")
                || !editor.drafts().exists(session.draft)) {
            context.tasks().runOnMain(player::closeInventory);
            return;
        }
        int slot = event.getRawSlot();
        if (slot < 0) {
            return;
        }
        ClickType click = event.getClick();
        if (click == ClickType.SHIFT_LEFT && slot < holder.inventory.getSize()) {
            context.tasks().runOnMain(() -> inspect(player, session, slot));
            return;
        }
        boolean remove = click == ClickType.DROP || click == ClickType.CONTROL_DROP;
        // other shift clicks, number keys and double clicks must not act as the plain click
        if (click != ClickType.LEFT && click != ClickType.RIGHT && !remove) {
            return;
        }
        try {
            MenuFile.Layout layout;
            if (slot >= holder.inventory.getSize()) {
                if (remove) {
                    return;
                }
                choose(player, session, event.getCurrentItem());
                layout = MenuFile.layout(read(session));
            } else {
                String text = read(session);
                String changed = clicked(session, MenuFile.layout(text), text, slot, click.isRightClick(), remove);
                if (changed != null) {
                    save(player, session, changed);
                }
                layout = MenuFile.layout(changed == null ? text : changed);
            }
            if (layout.rows() * 9 != holder.inventory.getSize()) {
                context.tasks().runOnMain(player::closeInventory);
                return;
            }
            render(holder, layout);
        } catch (MenuFile.Refused refused) {
            session.clear();
            context.messages().send(player, "editor.menu-refused", "reason", context.messages()
                    .reason(context.messages().localeOf(player), refused.getMessage()));
        } catch (IOException failure) {
            context.plugin().getLogger().log(Level.WARNING, "The menu editor could not save", failure);
            context.messages().send(player, "editor.failed");
            context.tasks().runOnMain(player::closeInventory);
        }
    }

    /** Opens the properties of the item in a slot. */
    private void inspect(Player player, Session session, int slot) {
        try {
            MenuFile.Item item = MenuFile.layout(read(session)).items().get(slot);
            Result<Identifier> menu = Identifier.parse("menu", session.menu);
            if (item == null || !menu.isAccepted()) {
                return;
            }
            forms.item(player, session.draft, menu.orThrow(), item.key(), () -> {
                try {
                    show(player, session);
                } catch (IOException | MenuFile.Refused failure) {
                    player.closeInventory();
                    context.messages().send(player, "editor.failed");
                }
            });
        } catch (IOException | MenuFile.Refused failure) {
            context.messages().send(player, "editor.failed");
        }
    }

    /** A click on an item of the player's own inventory picks what to add. */
    private void choose(Player player, Session session, ItemStack stack) {
        if (stack == null || stack.getType().isAir()) {
            return;
        }
        Material chosen = stack.getType() == session.placing ? null : stack.getType();
        session.clear();
        session.placing = chosen;
        if (chosen != null) {
            context.messages().send(player, "editor.menu-placing", "material", chosen.getKey().getKey());
        }
    }

    /** @return the changed file text, or null when the click only selected something */
    private static String clicked(Session session, MenuFile.Layout layout, String text, int slot, boolean right,
                                  boolean remove) throws MenuFile.Refused {
        boolean taken = layout.items().containsKey(slot);
        if (remove) {
            session.clear();
            return taken ? MenuFile.delete(text, slot) : null;
        }
        if (session.moving >= 0) {
            int from = session.moving;
            session.clear();
            return from == slot ? null : MenuFile.move(text, from, slot);
        }
        if (session.copying >= 0 && !taken) {
            return MenuFile.copy(text, session.copying, slot);
        }
        if (session.placing != null && !taken) {
            return MenuFile.place(text, slot, session.placing.getKey().getKey());
        }
        session.clear();
        if (taken) {
            if (right) {
                session.copying = slot;
            } else {
                session.moving = slot;
            }
        }
        return null;
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof Holder holder && event.getPlayer() instanceof Player player
                && event.getReason() != InventoryCloseEvent.Reason.OPEN_NEW) {
            context.messages().send(player, "editor.menu-saved", "draft", holder.session.draft);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        sessions.remove(event.getPlayer().getUniqueId());
    }
}
