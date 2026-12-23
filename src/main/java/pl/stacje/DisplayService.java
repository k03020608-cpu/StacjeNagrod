package pl.stacje;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class DisplayService {

    private final StacjePlugin plugin;
    private final StationManager manager;
    private BukkitTask healTask;
    private BukkitTask rotateTask;

    public DisplayService(StacjePlugin plugin, StationManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    public void start() {
        int heal = Math.max(20, plugin.getConfig().getInt("heal-interval-ticks", 100));
        healTask = Bukkit.getScheduler().runTaskTimer(plugin, this::ensureAll, 20L, heal);

        if (plugin.getConfig().getBoolean("rotate", true)) {
            int interval = Math.max(1, plugin.getConfig().getInt("rotation-interval-ticks", 20));
            rotateTask = Bukkit.getScheduler().runTaskTimer(plugin, this::rotateAll, interval, interval);
        }
        ensureAll();
    }

    public void shutdown() {
        if (healTask != null) healTask.cancel();
        if (rotateTask != null) rotateTask.cancel();
        for (Station s : manager.all()) {
            remove(s);
        }
    }

    public void ensureAll() {
        for (Station s : manager.all()) {
            ensure(s);
        }
    }

    public void ensureInChunk(String world, int cx, int cz) {
        for (Station s : manager.all()) {
            if (s.inChunk(world, cx, cz)) {
                ensure(s);
            }
        }
    }

    /** Usuwa i tworzy od nowa (po zmianie wymagan, nagrody, tytulu). */
    public void refresh(Station s) {
        remove(s);
        ensure(s);
    }

    public void remove(Station s) {
        removeEntity(s.itemDisplay);
        removeEntity(s.textDisplay);
        s.itemDisplay = null;
        s.textDisplay = null;
    }

    private void removeEntity(UUID id) {
        if (id == null) return;
        Entity e = Bukkit.getEntity(id);
        if (e != null) e.remove();
    }

    private Entity find(UUID id) {
        if (id == null) return null;
        Entity e = Bukkit.getEntity(id);
        return (e != null && e.isValid()) ? e : null;
    }

    public void ensure(Station s) {
        World w = s.getWorld();
        if (w == null) return;
        if (!w.isChunkLoaded(s.x >> 4, s.z >> 4)) return;

        double top = s.y + 1.0;
        double cx = s.x + 0.5;
        double cz = s.z + 0.5;

        // tekst
        if (find(s.textDisplay) == null) {
            double h = plugin.getConfig().getDouble("text-height", 2.3);
            Location loc = new Location(w, cx, top + h, cz);
            TextDisplay td = w.spawn(loc, TextDisplay.class, d -> {
                d.setPersistent(false);
                d.text(buildText(s));
                d.setBillboard(Display.Billboard.CENTER);
                d.setBackgroundColor(Color.fromARGB(120, 0, 0, 0));
                d.setLineWidth(300);
                d.setShadowed(true);
                d.setAlignment(TextDisplay.TextAlignment.CENTER);
            });
            s.textDisplay = td.getUniqueId();
        }

        // przedmiot
        if (s.reward == null || s.closed()) {
            if (s.itemDisplay != null) {
                removeEntity(s.itemDisplay);
                s.itemDisplay = null;
            }
        } else if (find(s.itemDisplay) == null) {
            double h = plugin.getConfig().getDouble("item-height", 1.2);
            float scale = (float) plugin.getConfig().getDouble("item-scale", 1.5);
            ItemStack shown = s.reward.clone();
            shown.setAmount(1);
            Location loc = new Location(w, cx, top + h, cz);
            ItemDisplay.ItemDisplayTransform mode = ItemDisplay.ItemDisplayTransform.GROUND;
            try {
                mode = ItemDisplay.ItemDisplayTransform.valueOf(
                        plugin.getConfig().getString("item-display-mode", "GROUND").toUpperCase());
            } catch (IllegalArgumentException ignored) {
            }
            final ItemDisplay.ItemDisplayTransform fmode = mode;
            ItemDisplay idisp = w.spawn(loc, ItemDisplay.class, d -> {
                d.setPersistent(false);
                d.setItemStack(shown);
                d.setItemDisplayTransform(fmode);
                d.setBillboard(Display.Billboard.FIXED);
                d.setTransformation(new Transformation(
                        new Vector3f(0, 0, 0),
                        new Quaternionf().rotationY((float) Math.toRadians(s.angle)),
                        new Vector3f(scale, scale, scale),
                        new Quaternionf()));
            });
            s.itemDisplay = idisp.getUniqueId();
        }
    }

    private void rotateAll() {
        double step = plugin.getConfig().getDouble("rotation-step-degrees", 45);
        int interval = Math.max(1, plugin.getConfig().getInt("rotation-interval-ticks", 20));
        float scale = (float) plugin.getConfig().getDouble("item-scale", 1.5);
        for (Station s : manager.all()) {
            Entity e = find(s.itemDisplay);
            if (!(e instanceof ItemDisplay d)) continue;
            s.angle = (s.angle + step) % 360.0;
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(interval);
            d.setTransformation(new Transformation(
                    new Vector3f(0, 0, 0),
                    new Quaternionf().rotationY((float) Math.toRadians(s.angle)),
                    new Vector3f(scale, scale, scale),
                    new Quaternionf()));
        }
    }

    public Component buildText(Station s) {
        List<Component> lines = new ArrayList<>();

        Component title;
        if (s.title != null && !s.title.isEmpty()) {
            title = LegacyComponentSerializer.legacyAmpersand().deserialize(s.title);
        } else if (s.reward != null) {
            title = ItemNames.of(s.reward).color(NamedTextColor.GOLD);
        } else {
            title = Component.text("Nagroda", NamedTextColor.GOLD);
        }
        lines.add(title.decorate(TextDecoration.BOLD));

        if (s.closed()) {
            lines.add(Component.text("Odebrane przez " + (s.claimerName == null ? "gracza" : s.claimerName),
                    NamedTextColor.RED));
            return Component.join(JoinConfiguration.newlines(), lines);
        }
        if (s.reward == null) {
            lines.add(Component.text("(brak nagrody - admin: /stacja nagroda)", NamedTextColor.RED));
        } else if (s.requirements.isEmpty()) {
            lines.add(Component.text("Za darmo!", NamedTextColor.GREEN));
        } else {
            lines.add(Component.text("Wymagane przedmioty:", NamedTextColor.GRAY));
            for (Station.Req r : s.requirements) {
                lines.add(Component.text("• " + r.amount + "x ", NamedTextColor.YELLOW)
                        .append(ItemNames.of(r.item)));
            }
            if (!s.consume) {
                lines.add(Component.text("(przedmioty nie znikają)", NamedTextColor.DARK_GRAY));
            }
        }
        if (s.onlyOne) {
            lines.add(Component.text("Tylko pierwszy gracz!", NamedTextColor.LIGHT_PURPLE));
        }
        lines.add(Component.text("Kliknij PPM, aby odebrać", NamedTextColor.GREEN));

        return Component.join(JoinConfiguration.newlines(), lines);
    }
}
