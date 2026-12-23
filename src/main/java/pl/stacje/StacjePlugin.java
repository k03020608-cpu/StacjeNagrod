package pl.stacje;

import org.bukkit.plugin.java.JavaPlugin;

public final class StacjePlugin extends JavaPlugin {

    private StationManager manager;
    private DisplayService displays;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        manager = new StationManager(this);
        manager.load();
        displays = new DisplayService(this, manager);

        getServer().getPluginManager().registerEvents(new StationListener(this, manager, displays), this);

        StationCommand cmd = new StationCommand(this, manager, displays);
        var pc = getCommand("stacja");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }
        displays.start();
        getLogger().info("StacjeNagrod wlaczony. Stacji: " + manager.all().size());
    }

    @Override
    public void onDisable() {
        if (displays != null) {
            displays.shutdown();
        }
        if (manager != null) {
            manager.save();
        }
    }
}
