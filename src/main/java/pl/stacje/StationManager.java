package pl.stacje;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class StationManager {

    private final StacjePlugin plugin;
    private final File file;
    private final Map<String, Station> byId = new LinkedHashMap<>();
    private final Map<String, Station> byLoc = new LinkedHashMap<>();

    public StationManager(StacjePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "stations.yml");
    }

    public Collection<Station> all() {
        return new ArrayList<>(byId.values());
    }

    public Station get(String id) {
        return byId.get(id.toLowerCase());
    }

    public Station at(Block b) {
        return byLoc.get(Station.key(b.getWorld().getName(), b.getX(), b.getY(), b.getZ()));
    }

    public Station at(Location l) {
        if (l.getWorld() == null) return null;
        return byLoc.get(Station.key(l.getWorld().getName(), l.getBlockX(), l.getBlockY(), l.getBlockZ()));
    }

    public void add(Station s) {
        byId.put(s.id, s);
        byLoc.put(s.key(), s);
    }

    public void remove(Station s) {
        byId.remove(s.id);
        byLoc.remove(s.key());
    }

    /** Wywolaj PRZED zmiana wspolrzednych, zeby zaktualizowac indeks. */
    public void reindex() {
        byLoc.clear();
        for (Station s : byId.values()) {
            byLoc.put(s.key(), s);
        }
    }

    // ---------- zapis / odczyt ----------

    public static String encode(ItemStack item) {
        return Base64.getEncoder().encodeToString(item.serializeAsBytes());
    }

    public static ItemStack decode(String s) {
        return ItemStack.deserializeBytes(Base64.getDecoder().decode(s));
    }

    public void load() {
        byId.clear();
        byLoc.clear();
        if (!file.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yml.getConfigurationSection("stations");
        if (root == null) return;
        for (String id : root.getKeys(false)) {
            ConfigurationSection c = root.getConfigurationSection(id);
            if (c == null) continue;
            try {
                Station s = new Station(id, c.getString("world", "world"),
                        c.getInt("x"), c.getInt("y"), c.getInt("z"));
                s.title = c.getString("title");
                s.consume = c.getBoolean("consume", true);
                s.onlyOne = c.getBoolean("only-one", false);
                s.claimerName = c.getString("claimer");
                String rw = c.getString("reward");
                if (rw != null && !rw.isEmpty()) {
                    s.reward = decode(rw);
                }
                ConfigurationSection rs = c.getConfigurationSection("requirements");
                if (rs != null) {
                    List<String> keys = new ArrayList<>(rs.getKeys(false));
                    for (String k : keys) {
                        ConfigurationSection r = rs.getConfigurationSection(k);
                        if (r == null) continue;
                        ItemStack it = decode(r.getString("item", ""));
                        it.setAmount(1);
                        s.requirements.add(new Station.Req(it, Math.max(1, r.getInt("amount", 1))));
                    }
                }
                for (String u : c.getStringList("claimed")) {
                    try {
                        s.claimed.add(UUID.fromString(u));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                add(s);
            } catch (Exception e) {
                plugin.getLogger().warning("Nie udalo sie wczytac stacji '" + id + "': " + e.getMessage());
            }
        }
    }

    public void save() {
        YamlConfiguration yml = new YamlConfiguration();
        for (Station s : byId.values()) {
            String p = "stations." + s.id + ".";
            yml.set(p + "world", s.world);
            yml.set(p + "x", s.x);
            yml.set(p + "y", s.y);
            yml.set(p + "z", s.z);
            yml.set(p + "title", s.title);
            yml.set(p + "consume", s.consume);
            yml.set(p + "only-one", s.onlyOne);
            yml.set(p + "claimer", s.claimerName);
            if (s.reward != null) {
                yml.set(p + "reward", encode(s.reward));
            }
            int i = 0;
            for (Station.Req r : s.requirements) {
                yml.set(p + "requirements." + i + ".item", encode(r.item));
                yml.set(p + "requirements." + i + ".amount", r.amount);
                i++;
            }
            List<String> cl = new ArrayList<>();
            for (UUID u : s.claimed) cl.add(u.toString());
            yml.set(p + "claimed", cl);
        }
        try {
            plugin.getDataFolder().mkdirs();
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Nie udalo sie zapisac stations.yml: " + e.getMessage());
        }
    }
}
