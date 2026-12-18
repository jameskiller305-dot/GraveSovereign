package dev.gravesovereign;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

public final class SovereignItem {

    public static final TextColor GREEN = TextColor.color(0x3DDC5A);

    private final GraveSovereignPlugin plugin;

    public SovereignItem(GraveSovereignPlugin plugin) {
        this.plugin = plugin;
    }

    private static Component line(String text, TextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    public ItemStack create() {
        FileConfiguration c = plugin.getConfig();
        ItemStack stack = new ItemStack(Material.NETHERITE_SWORD);
        ItemMeta meta = stack.getItemMeta();

        meta.displayName(line("Grave Sovereign", GREEN).decoration(TextDecoration.BOLD, true));

        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());

        lore.add(line("Passive \u2014 King's Curse", GREEN));
        lore.add(line("Attacks inflict Wither I for " + c.getInt("passive.wither-seconds", 2) + "s.", NamedTextColor.GRAY));
        lore.add(line("Every " + c.getInt("passive.hits-per-charge", 3) + " hits grant a Soul Charge (max "
                + GraveSovereignPlugin.MAX_CHARGES + ").", NamedTextColor.GRAY));
        lore.add(Component.empty());

        lore.add(line("Ability \u2014 Royal Execution", GREEN).append(line("  [Right-Click]", NamedTextColor.DARK_GRAY)));
        lore.add(line("Slam the earth, sending out a wave of soul energy", NamedTextColor.GRAY));
        lore.add(line("that pulls enemies in and withers them.", NamedTextColor.GRAY));
        lore.add(line("Consumes all Soul Charges for bonus damage.", NamedTextColor.GRAY));
        lore.add(line("Cooldown: " + c.getInt("royal-execution.cooldown-seconds", 25) + "s", NamedTextColor.DARK_GREEN));
        lore.add(Component.empty());

        lore.add(line("Ultimate \u2014 Rise of the Fallen", GREEN).append(line("  [Sneak + Right-Click]", NamedTextColor.DARK_GRAY)));
        lore.add(line("Summon " + c.getInt("rise-of-the-fallen.knights", 4) + " undead knights for "
                + c.getInt("rise-of-the-fallen.duration-seconds", 12) + "s.", NamedTextColor.GRAY));
        lore.add(line("Survivors explode into soul energy when it ends.", NamedTextColor.GRAY));
        lore.add(line("Cooldown: " + c.getInt("rise-of-the-fallen.cooldown-seconds", 90) + "s", NamedTextColor.DARK_GREEN));
        lore.add(Component.empty());

        lore.add(line("\"Once worn by a king who ruled over the living,", NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC, true));
        lore.add(line("now wielded by a king who commands the dead.", NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC, true));
        lore.add(line("His kingdom has fallen,", NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC, true));
        lore.add(line("but his reign will never end.\"", NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC, true));

        meta.lore(lore);
        meta.setEnchantmentGlintOverride(true);
        meta.setUnbreakable(c.getBoolean("item.unbreakable", false));
        meta.getPersistentDataContainer().set(plugin.weaponKey(), PersistentDataType.BYTE, (byte) 1);
        stack.setItemMeta(meta);
        return stack;
    }

    public boolean is(ItemStack stack) {
        if (stack == null || stack.getType() != Material.NETHERITE_SWORD || !stack.hasItemMeta()) {
            return false;
        }
        return stack.getItemMeta().getPersistentDataContainer().has(plugin.weaponKey(), PersistentDataType.BYTE);
    }
}
