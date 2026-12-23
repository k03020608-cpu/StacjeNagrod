package pl.stacje;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class StationListener implements Listener {

    private final StacjePlugin plugin;
    private final StationManager manager;
    private final DisplayService displays;
    private final Map<UUID, Long> lastClick = new HashMap<>();

    public StationListener(StacjePlugin plugin, StationManager manager, DisplayService displays) {
        this.plugin = plugin;
        this.manager = manager;
        this.displays = displays;
    }

    private static Component msg(String text, NamedTextColor color) {
        return Component.text("[Stacja] ", NamedTextColor.GOLD).append(Component.text(text, color));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (e.getHand() != EquipmentSlot.HAND) return;
        Block b = e.getClickedBlock();
        if (b == null) return;
        Station s = manager.at(b);
        if (s == null) return;

        e.setUseInteractedBlock(Event.Result.DENY);
        e.setUseItemInHand(Event.Result.DENY);
        e.setCancelled(true);

        Player p = e.getPlayer();
        long now = System.currentTimeMillis();
        Long last = lastClick.get(p.getUniqueId());
        if (last != null && now - last < 500) return;
        lastClick.put(p.getUniqueId(), now);

        claim(p, s);
    }

    private void claim(Player p, Station s) {
        if (s.reward == null) {
            p.sendMessage(msg("Ta stacja nie ma jeszcze ustawionej nagrody.", NamedTextColor.RED));
            return;
        }
        if (s.closed() && !s.claimed.contains(p.getUniqueId())) {
            p.sendMessage(msg("Ta nagroda została już odebrana przez "
                    + (s.claimerName == null ? "innego gracza" : s.claimerName) + ".", NamedTextColor.RED));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }
        if (s.claimed.contains(p.getUniqueId())) {
            p.sendMessage(msg("Już odebrałeś nagrodę z tej stacji.", NamedTextColor.RED));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        PlayerInventory inv = p.getInventory();
        boolean missing = false;
        Component missingMsg = msg("Brakuje Ci:", NamedTextColor.RED);
        for (Station.Req r : s.requirements) {
            int have = count(inv, r.item);
            if (have < r.amount) {
                missing = true;
                missingMsg = missingMsg.append(Component.newline())
                        .append(Component.text("  • " + (r.amount - have) + "x ", NamedTextColor.YELLOW))
                        .append(ItemNames.of(r.item));
            }
        }
        if (missing) {
            p.sendMessage(missingMsg);
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }

        if (s.consume) {
            for (Station.Req r : s.requirements) {
                take(inv, r.item, r.amount);
            }
        }

        ItemStack give = s.reward.clone();
        Map<Integer, ItemStack> left = inv.addItem(give);
        for (ItemStack rest : left.values()) {
            Location l = p.getLocation();
            l.getWorld().dropItem(l, rest, it -> it.setOwner(p.getUniqueId()));
        }

        s.claimed.add(p.getUniqueId());
        if (s.onlyOne) {
            s.claimerName = p.getName();
        }
        manager.save();
        if (s.onlyOne) {
            displays.refresh(s);
        }

        if (plugin.getConfig().getBoolean("ogloszenie-na-czacie", true)) {
            Component title = (s.title != null && !s.title.isEmpty())
                    ? net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacyAmpersand()
                            .deserialize(s.title)
                    : ItemNames.of(s.reward);
            Bukkit.broadcast(msg("", NamedTextColor.GRAY)
                    .append(Component.text(p.getName(), NamedTextColor.YELLOW))
                    .append(Component.text(" odebrał nagrodę: ", NamedTextColor.GRAY))
                    .append(title));
        }

        p.sendMessage(msg("Odebrałeś nagrodę!", NamedTextColor.GREEN));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
    }

    private static int count(PlayerInventory inv, ItemStack type) {
        int total = 0;
        for (ItemStack it : inv.getStorageContents()) {
            if (it != null && it.isSimilar(type)) total += it.getAmount();
        }
        return total;
    }

    private static void take(PlayerInventory inv, ItemStack type, int amount) {
        int left = amount;
        for (int i = 0; i < 36 && left > 0; i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || !it.isSimilar(type)) continue;
            if (it.getAmount() <= left) {
                left -= it.getAmount();
                inv.setItem(i, null);
            } else {
                it.setAmount(it.getAmount() - left);
                inv.setItem(i, it);
                left = 0;
            }
        }
    }

    // ---------- ochrona bloku ----------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Station s = manager.at(e.getBlock());
        if (s == null) return;
        e.setCancelled(true);
        if (e.getPlayer().hasPermission("stacje.admin")) {
            e.getPlayer().sendMessage(msg("To blok stacji '" + s.id + "'. Usuń ją: /stacja usun " + s.id,
                    NamedTextColor.YELLOW));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> manager.at(b) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> manager.at(b) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        for (Block b : e.getBlocks()) {
            if (manager.at(b) != null) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        for (Block b : e.getBlocks()) {
            if (manager.at(b) != null) {
                e.setCancelled(true);
                return;
            }
        }
    }

    // ---------- hologramy po zaladowaniu chunka ----------

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent e) {
        final String world = e.getWorld().getName();
        final int cx = e.getChunk().getX();
        final int cz = e.getChunk().getZ();
        Bukkit.getScheduler().runTask(plugin, () -> displays.ensureInChunk(world, cx, cz));
    }
}
