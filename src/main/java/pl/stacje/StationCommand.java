package pl.stacje;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class StationCommand implements TabExecutor {

    private static final Pattern ID = Pattern.compile("^[a-z0-9_-]{1,32}$");
    private static final List<String> SUB = List.of("stworz", "usun", "przenies", "lista", "info",
            "nagroda", "wymagaj", "usunwymog", "zuzywaj", "tryb", "tytul", "reset", "przeladuj");

    private final StacjePlugin plugin;
    private final StationManager manager;
    private final DisplayService displays;

    public StationCommand(StacjePlugin plugin, StationManager manager, DisplayService displays) {
        this.plugin = plugin;
        this.manager = manager;
        this.displays = displays;
    }

    private static void say(CommandSender s, String text, NamedTextColor c) {
        s.sendMessage(Component.text("[Stacja] ", NamedTextColor.GOLD).append(Component.text(text, c)));
    }

    private static void ok(CommandSender s, String t) {
        say(s, t, NamedTextColor.GREEN);
    }

    private static void err(CommandSender s, String t) {
        say(s, t, NamedTextColor.RED);
    }

    private void help(CommandSender s) {
        say(s, "Komendy:", NamedTextColor.YELLOW);
        String[] l = {
                "/stacja stworz <id>  - stacja na bloku, na który patrzysz",
                "/stacja nagroda <id>  - nagroda = przedmiot w ręce",
                "/stacja wymagaj <id>  - dodaje wymagany przedmiot (ilość = ilość w ręce)",
                "/stacja usunwymog <id> <numer>",
                "/stacja zuzywaj <id> <tak|nie>  - czy zabierać wymagane przedmioty",
                "/stacja tryb <id> <kazdy|jeden>  - każdy gracz raz / tylko pierwszy gracz",
                "/stacja tytul <id> [tekst]  - własny tytuł (kody &), bez tekstu = domyślny",
                "/stacja reset <id> [gracz]  - pozwala odebrać ponownie",
                "/stacja przenies <id>  - przenosi na blok, na który patrzysz",
                "/stacja usun <id>, /stacja lista, /stacja info <id>, /stacja przeladuj"
        };
        for (String x : l) {
            s.sendMessage(Component.text("  " + x, NamedTextColor.GRAY));
        }
    }

    private Block target(Player p) {
        Block b = p.getTargetBlockExact(6);
        if (b == null || b.getType() == Material.AIR) return null;
        return b;
    }

    private void changed(Station st) {
        manager.save();
        displays.refresh(st);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!sender.hasPermission("stacje.admin")) {
            err(sender, "Nie masz uprawnień.");
            return true;
        }
        if (a.length == 0) {
            help(sender);
            return true;
        }
        String sub = a[0].toLowerCase(Locale.ROOT);

        if (sub.equals("lista")) {
            if (manager.all().isEmpty()) {
                say(sender, "Brak stacji.", NamedTextColor.YELLOW);
                return true;
            }
            for (Station s : manager.all()) {
                say(sender, s.id + " - " + s.world + " " + s.x + " " + s.y + " " + s.z
                        + " (wymagań: " + s.requirements.size() + ", odebrało: " + s.claimed.size() + ")",
                        NamedTextColor.YELLOW);
            }
            return true;
        }
        if (sub.equals("przeladuj")) {
            plugin.reloadConfig();
            manager.save();
            manager.load();
            for (Station s : manager.all()) displays.refresh(s);
            ok(sender, "Przeładowano.");
            return true;
        }
        if (!SUB.contains(sub)) {
            help(sender);
            return true;
        }
        if (a.length < 2) {
            err(sender, "Podaj id stacji. Np. /stacja " + sub + " arena1");
            return true;
        }
        String id = a[1].toLowerCase(Locale.ROOT);

        if (sub.equals("stworz")) {
            if (!(sender instanceof Player p)) {
                err(sender, "Tylko z gry.");
                return true;
            }
            if (!ID.matcher(id).matches()) {
                err(sender, "Id: tylko małe litery, cyfry, _ i - (max 32 znaki).");
                return true;
            }
            if (manager.get(id) != null) {
                err(sender, "Stacja o tym id już istnieje.");
                return true;
            }
            Block b = target(p);
            if (b == null) {
                err(sender, "Patrz na blok (max 6 kratek).");
                return true;
            }
            if (manager.at(b) != null) {
                err(sender, "Na tym bloku jest już stacja.");
                return true;
            }
            Station st = new Station(id, b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
            manager.add(st);
            manager.save();
            displays.ensure(st);
            ok(sender, "Utworzono stację '" + id + "'. Teraz: /stacja nagroda " + id
                    + " (z przedmiotem w ręce) i /stacja wymagaj " + id);
            return true;
        }

        Station st = manager.get(id);
        if (st == null) {
            err(sender, "Nie ma stacji '" + id + "'.");
            return true;
        }

        switch (sub) {
            case "usun" -> {
                displays.remove(st);
                manager.remove(st);
                manager.save();
                ok(sender, "Usunięto stację '" + id + "'.");
            }
            case "przenies" -> {
                if (!(sender instanceof Player p)) {
                    err(sender, "Tylko z gry.");
                    return true;
                }
                Block b = target(p);
                if (b == null) {
                    err(sender, "Patrz na blok (max 6 kratek).");
                    return true;
                }
                Station other = manager.at(b);
                if (other != null && other != st) {
                    err(sender, "Na tym bloku jest już inna stacja.");
                    return true;
                }
                displays.remove(st);
                st.world = b.getWorld().getName();
                st.x = b.getX();
                st.y = b.getY();
                st.z = b.getZ();
                manager.reindex();
                manager.save();
                displays.ensure(st);
                ok(sender, "Przeniesiono stację '" + id + "'.");
            }
            case "info" -> {
                say(sender, "Stacja " + st.id + " @ " + st.world + " " + st.x + " " + st.y + " " + st.z,
                        NamedTextColor.YELLOW);
                say(sender, "Nagroda: " + (st.reward == null ? "brak"
                        : st.reward.getAmount() + "x " + st.reward.getType().name()), NamedTextColor.YELLOW);
                say(sender, "Tryb: " + (st.onlyOne ? "tylko pierwszy gracz"
                        + (st.claimerName != null ? " (odebrał: " + st.claimerName + ")" : "")
                        : "każdy gracz raz"), NamedTextColor.YELLOW);
                say(sender, "Zabieranie przedmiotów: " + (st.consume ? "tak" : "nie"), NamedTextColor.YELLOW);
                say(sender, "Tytuł: " + (st.title == null ? "(domyślny)" : st.title), NamedTextColor.YELLOW);
                say(sender, "Odebrało: " + st.claimed.size() + " graczy", NamedTextColor.YELLOW);
                if (st.requirements.isEmpty()) {
                    say(sender, "Wymagania: brak (nagroda za darmo)", NamedTextColor.YELLOW);
                }
                int i = 1;
                for (Station.Req r : st.requirements) {
                    say(sender, i + ". " + r.amount + "x " + r.item.getType().name(), NamedTextColor.YELLOW);
                    i++;
                }
            }
            case "nagroda" -> {
                if (!(sender instanceof Player p)) {
                    err(sender, "Tylko z gry.");
                    return true;
                }
                ItemStack hand = p.getInventory().getItemInMainHand();
                if (hand.getType() == Material.AIR) {
                    err(sender, "Weź przedmiot-nagrodę do ręki.");
                    return true;
                }
                st.reward = hand.clone();
                changed(st);
                ok(sender, "Ustawiono nagrodę (" + hand.getAmount() + "x " + hand.getType().name() + ").");
            }
            case "wymagaj" -> {
                if (!(sender instanceof Player p)) {
                    err(sender, "Tylko z gry.");
                    return true;
                }
                ItemStack hand = p.getInventory().getItemInMainHand();
                if (hand.getType() == Material.AIR) {
                    err(sender, "Weź wymagany przedmiot do ręki (ilość w ręce = wymagana ilość).");
                    return true;
                }
                st.addRequirement(hand);
                changed(st);
                ok(sender, "Dodano wymóg: " + hand.getAmount() + "x " + hand.getType().name() + ".");
            }
            case "usunwymog" -> {
                if (a.length < 3) {
                    err(sender, "Podaj numer: /stacja usunwymog " + id + " <numer> (numery w /stacja info)");
                    return true;
                }
                int n;
                try {
                    n = Integer.parseInt(a[2]);
                } catch (NumberFormatException ex) {
                    err(sender, "Numer musi być liczbą.");
                    return true;
                }
                if (n < 1 || n > st.requirements.size()) {
                    err(sender, "Nie ma wymogu o takim numerze.");
                    return true;
                }
                st.requirements.remove(n - 1);
                changed(st);
                ok(sender, "Usunięto wymóg " + n + ".");
            }
            case "zuzywaj" -> {
                if (a.length < 3) {
                    err(sender, "Użyj: /stacja zuzywaj " + id + " <tak|nie>");
                    return true;
                }
                String v = a[2].toLowerCase(Locale.ROOT);
                if (v.equals("tak") || v.equals("true")) {
                    st.consume = true;
                } else if (v.equals("nie") || v.equals("false")) {
                    st.consume = false;
                } else {
                    err(sender, "Użyj: tak lub nie.");
                    return true;
                }
                changed(st);
                ok(sender, "Zabieranie przedmiotów: " + (st.consume ? "tak" : "nie") + ".");
            }
            case "tryb" -> {
                if (a.length < 3) {
                    err(sender, "Użyj: /stacja tryb " + id + " <kazdy|jeden>");
                    return true;
                }
                String v = a[2].toLowerCase(Locale.ROOT);
                if (v.equals("jeden")) {
                    st.onlyOne = true;
                } else if (v.equals("kazdy")) {
                    st.onlyOne = false;
                    st.claimerName = null;
                } else {
                    err(sender, "Użyj: kazdy lub jeden.");
                    return true;
                }
                changed(st);
                ok(sender, st.onlyOne ? "Tryb: tylko pierwszy gracz." : "Tryb: każdy gracz raz.");
            }
            case "tytul" -> {
                if (a.length < 3) {
                    st.title = null;
                    changed(st);
                    ok(sender, "Przywrócono domyślny tytuł.");
                } else {
                    st.title = String.join(" ", Arrays.copyOfRange(a, 2, a.length));
                    changed(st);
                    ok(sender, "Ustawiono tytuł.");
                }
            }
            case "reset" -> {
                if (a.length < 3) {
                    st.claimed.clear();
                    st.claimerName = null;
                    changed(st);
                    ok(sender, "Wszyscy gracze mogą znów odebrać nagrodę.");
                } else {
                    OfflinePlayer op = plugin.getServer().getOfflinePlayerIfCached(a[2]);
                    if (op == null) {
                        err(sender, "Nie znam gracza '" + a[2] + "' (musiał kiedyś wejść na serwer).");
                        return true;
                    }
                    st.claimed.remove(op.getUniqueId());
                    if (st.claimed.isEmpty()) st.claimerName = null;
                    changed(st);
                    ok(sender, "Gracz " + a[2] + " może znów odebrać nagrodę.");
                }
            }
            default -> help(sender);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission("stacje.admin")) return out;
        if (a.length == 1) {
            for (String s : SUB) if (s.startsWith(a[0].toLowerCase(Locale.ROOT))) out.add(s);
        } else if (a.length == 2 && !a[0].equalsIgnoreCase("stworz") && !a[0].equalsIgnoreCase("lista")
                && !a[0].equalsIgnoreCase("przeladuj")) {
            for (Station s : manager.all()) if (s.id.startsWith(a[1].toLowerCase(Locale.ROOT))) out.add(s.id);
        } else if (a.length == 3 && a[0].equalsIgnoreCase("tryb")) {
            out.add("kazdy");
            out.add("jeden");
        } else if (a.length == 3 && a[0].equalsIgnoreCase("zuzywaj")) {
            out.add("tak");
            out.add("nie");
        }
        return out;
    }
}
