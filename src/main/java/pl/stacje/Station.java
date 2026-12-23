package pl.stacje;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class Station {

    public static final class Req {
        public final ItemStack item; // amount = 1
        public int amount;

        public Req(ItemStack item, int amount) {
            this.item = item;
            this.amount = amount;
        }
    }

    public final String id;
    public String world;
    public int x, y, z;
    public String title; // moze byc null
    public boolean consume = true;
    public boolean onlyOne = false; // true = nagrode odbiera tylko pierwszy gracz
    public String claimerName; // kto odebral (tryb jeden)
    public ItemStack reward; // moze byc null
    public final List<Req> requirements = new ArrayList<>();
    public final Set<UUID> claimed = new HashSet<>();

    // dane tylko w pamieci
    public UUID itemDisplay;
    public UUID textDisplay;
    public double angle = 0;

    public Station(String id, String world, int x, int y, int z) {
        this.id = id;
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public String key() {
        return key(world, x, y, z);
    }

    public static String key(String world, int x, int y, int z) {
        return world + ";" + x + ";" + y + ";" + z;
    }

    public World getWorld() {
        return Bukkit.getWorld(world);
    }

    public Location blockLocation() {
        World w = getWorld();
        return w == null ? null : new Location(w, x, y, z);
    }

    public boolean inChunk(String worldName, int cx, int cz) {
        return world.equals(worldName) && (x >> 4) == cx && (z >> 4) == cz;
    }

    public boolean closed() {
        return onlyOne && !claimed.isEmpty();
    }

    /** Dodaje wymog; laczy z istniejacym, jesli to ten sam przedmiot. */
    public void addRequirement(ItemStack stack) {
        ItemStack one = stack.clone();
        one.setAmount(1);
        for (Req r : requirements) {
            if (r.item.isSimilar(one)) {
                r.amount += stack.getAmount();
                return;
            }
        }
        requirements.add(new Req(one, stack.getAmount()));
    }
}
