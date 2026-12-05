package com.siberanka.vibecore.hologram;

import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.runtime.ModuleContext;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * The hologram wand: a marked item that places, selects, nudges and cycles
 * holograms. The item is recognised only by a persistent data tag, never by
 * name or lore. The permission is checked on every use, and while the wand
 * is held in the main hand it cannot break or place blocks or hurt anything.
 * Every change goes through {@link HologramModule}, so it is saved atomically
 * and recorded for {@code /vibecore hologram undo}.
 */
public final class HologramWand implements Listener {

    public static final String PERMISSION = "vibecore.hologram.wand";
    private static final long DEBOUNCE_MILLIS = 150;

    private final HologramModule module;
    private final ModuleContext context;
    private final NamespacedKey marker;
    private final Map<UUID, String> selected = new HashMap<>();
    private final Map<UUID, Identifier> designs = new HashMap<>();
    private final Map<UUID, Long> lastUse = new HashMap<>();

    HologramWand(HologramModule module, ModuleContext context) {
        this.module = module;
        this.context = context;
        this.marker = new NamespacedKey(context.plugin(), "hologram_wand");
    }

    /** A new wand item, named for the player's language. */
    public ItemStack create(Player player) {
        ItemStack item = new ItemStack(Material.BLAZE_ROD);
        ItemMeta meta = item.getItemMeta();
        String locale = context.messages().localeOf(player);
        meta.displayName(context.messages().render(locale, "hologram.wand-name")
                .decoration(TextDecoration.ITALIC, false));
        List<Component> lore = new ArrayList<>();
        for (String key : List.of("hologram.wand-lore-1", "hologram.wand-lore-2", "hologram.wand-lore-3")) {
            lore.add(context.messages().render(locale, key).decoration(TextDecoration.ITALIC, false));
        }
        meta.lore(lore);
        meta.getPersistentDataContainer().set(marker, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public boolean isWand(ItemStack item) {
        if (item == null || item.getType() != Material.BLAZE_ROD || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer().has(marker, PersistentDataType.BYTE);
    }

    private boolean holdsWand(Player player) {
        return isWand(player.getInventory().getItemInMainHand());
    }

    private void bar(Player player, String key, String... arguments) {
        player.sendActionBar(context.messages().render(context.messages().localeOf(player), key, arguments));
    }

    /** Every use passes through here: permission first, then a short debounce against double events. */
    private boolean admit(Player player) {
        if (!player.hasPermission(PERMISSION)) {
            long now = System.currentTimeMillis();
            if (now - lastUse.getOrDefault(player.getUniqueId(), 0L) > 1000) {
                lastUse.put(player.getUniqueId(), now);
                bar(player, "hologram.wand-denied");
            }
            return false;
        }
        long now = System.currentTimeMillis();
        Long previous = lastUse.put(player.getUniqueId(), now);
        return previous == null || now - previous >= DEBOUNCE_MILLIS;
    }

    private List<Identifier> designList() {
        return module.catalog().designs().keySet().stream().sorted().toList();
    }

    private Optional<Identifier> design(Player player) {
        List<Identifier> all = designList();
        if (all.isEmpty()) {
            return Optional.empty();
        }
        Identifier chosen = designs.get(player.getUniqueId());
        return Optional.of(chosen != null && all.contains(chosen) ? chosen : all.getFirst());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        if (!isWand(event.getItem())) {
            return;
        }
        event.setCancelled(true);
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
        Player player = event.getPlayer();
        if (event.getHand() != EquipmentSlot.HAND || !admit(player)) {
            return;
        }
        Action action = event.getAction();
        switch (action) {
            case RIGHT_CLICK_BLOCK -> place(player, event.getClickedBlock(), event.getBlockFace());
            case RIGHT_CLICK_AIR -> {
                if (player.isSneaking()) {
                    cycle(player);
                } else {
                    design(player).ifPresentOrElse(design -> bar(player, "hologram.wand-design", "design",
                            design.toString()), () -> bar(player, "hologram.no-designs"));
                }
            }
            case LEFT_CLICK_AIR, LEFT_CLICK_BLOCK -> select(player);
            default -> {
            }
        }
    }

    private void place(Player player, Block block, BlockFace face) {
        Optional<Identifier> design = design(player);
        if (block == null || design.isEmpty()) {
            bar(player, "hologram.no-designs");
            return;
        }
        WandMath.Point point = WandMath.surface(block.getX(), block.getY(), block.getZ(), face.getModX(),
                face.getModY(), face.getModZ());
        Result<HologramPlacements.Placement> placed = module.place(design.get(),
                new Location(block.getWorld(), point.x(), point.y(), point.z()), player.getUniqueId());
        if (placed.isAccepted()) {
            selected.put(player.getUniqueId(), placed.orThrow().id());
            bar(player, "hologram.wand-placed", "id", placed.orThrow().id(), "design", design.get().toString());
        } else {
            bar(player, "hologram.wand-failed");
        }
    }

    private void cycle(Player player) {
        List<Identifier> all = designList();
        if (all.isEmpty()) {
            bar(player, "hologram.no-designs");
            return;
        }
        Identifier current = design(player).orElse(all.getFirst());
        Identifier next = all.get(WandMath.next(all.indexOf(current), all.size()));
        designs.put(player.getUniqueId(), next);
        bar(player, "hologram.wand-design", "design", next.toString());
    }

    private void select(Player player) {
        Location eye = player.getEyeLocation();
        World world = eye.getWorld();
        Optional<HologramPlacements.Placement> found = module.placements()
                .nearest(world.getUID(), eye.getX(), eye.getY(), eye.getZ())
                .filter(placement -> WandMath.withinRange(placement.distanceSquared(eye.getX(), eye.getY(), eye.getZ())));
        if (found.isEmpty()) {
            selected.remove(player.getUniqueId());
            bar(player, "hologram.wand-none-near");
            return;
        }
        selected.put(player.getUniqueId(), found.get().id());
        bar(player, "hologram.wand-selected", "id", found.get().id(), "design", found.get().design().toString());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        if (!player.isSneaking() || !isWand(player.getInventory().getItem(event.getPreviousSlot()))) {
            return;
        }
        int direction = WandMath.scrollDirection(event.getPreviousSlot(), event.getNewSlot());
        if (direction == 0) {
            return;
        }
        event.setCancelled(true);
        if (!admit(player)) {
            return;
        }
        String id = selected.get(player.getUniqueId());
        Optional<HologramPlacements.Placement> moved = id == null ? Optional.empty()
                : module.nudge(id, direction, player.getUniqueId());
        if (moved.isPresent()) {
            bar(player, "hologram.wand-moved", "id", moved.get().id(),
                    "y", String.format(java.util.Locale.ROOT, "%.1f", moved.get().y()));
        } else {
            bar(player, "hologram.wand-select-first");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent event) {
        if (holdsWand(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(BlockDamageEvent event) {
        if (holdsWand(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent event) {
        if (isWand(event.getItemInHand())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player && holdsWand(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntity(PlayerInteractEntityEvent event) {
        if (holdsWand(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        selected.remove(id);
        designs.remove(id);
        lastUse.remove(id);
    }
}
