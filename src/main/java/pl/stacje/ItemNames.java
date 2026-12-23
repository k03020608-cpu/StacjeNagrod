package pl.stacje;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class ItemNames {

    private ItemNames() {
    }

    public static Component of(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (meta.hasDisplayName() && meta.displayName() != null) {
                return meta.displayName().decoration(TextDecoration.ITALIC, false);
            }
            if (meta.hasItemName()) {
                return meta.itemName().decoration(TextDecoration.ITALIC, false);
            }
        }
        String prefix = item.getType().isBlock() ? "block" : "item";
        String key = prefix + ".minecraft." + item.getType().getKey().getKey();
        return Component.translatable(key).color(NamedTextColor.WHITE);
    }
}
