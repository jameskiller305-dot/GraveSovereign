package dev.gravesovereign;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class GraveSovereignPlugin extends JavaPlugin {

    public static final int MAX_CHARGES = 5;

    private NamespacedKey weaponKey;
    private NamespacedKey knightKey;
    private SovereignItem item;
    private RiseOfTheFallen rise;

    private final Map<UUID, Integer> charges = new HashMap<>();
    private final Map<UUID, Integer> hitCounters = new HashMap<>();
    private final Map<UUID, Long> executionCooldowns = new HashMap<>();
    private final Map<UUID, Long> ultimateCooldowns = new HashMap<>();

    /** True while the plugin itself is applying damage, so the passive does not trigger on it. */
    private boolean internalDamage;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        weaponKey = new NamespacedKey(this, "grave_sovereign");
        knightKey = new NamespacedKey(this, "fallen_knight_owner");
        item = new SovereignItem(this);
        rise = new RiseOfTheFallen(this);

        getServer().getPluginManager().registerEvents(new SovereignListener(this), this);
        getServer().getScheduler().runTaskTimer(this, this::tickHud, 10L, 5L);
        getLogger().info("Grave Sovereign enabled. The king rises.");
    }

    @Override
    public void onDisable() {
        if (rise != null) {
            rise.endAll();
        }
    }

    // ------------------------------------------------------------------ accessors

    public NamespacedKey weaponKey() { return weaponKey; }
    public NamespacedKey knightKey() { return knightKey; }
    public RiseOfTheFallen rise() { return rise; }
    public boolean isInternalDamage() { return internalDamage; }

    public boolean isSovereign(ItemStack stack) {
        return item.is(stack);
    }

    // ------------------------------------------------------------------ knights / targeting

    public UUID knightOwner(Entity entity) {
        String raw = entity.getPersistentDataContainer().get(knightKey, PersistentDataType.STRING);
        if (raw == null) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /** Whether the owner's soul energy and knights may harm this entity. */
    public boolean isEnemy(Player owner, Entity entity) {
        if (!(entity instanceof LivingEntity living) || entity instanceof ArmorStand) {
            return false;
        }
        if (!living.isValid() || living.isDead()) {
            return false;
        }
        if (entity.getUniqueId().equals(owner.getUniqueId())) {
            return false;
        }
        UUID knightOwner = knightOwner(entity);
        if (knightOwner != null) {
            return !knightOwner.equals(owner.getUniqueId());
        }
        if (entity instanceof Player other) {
            GameMode mode = other.getGameMode();
            return getConfig().getBoolean("affect-players", true)
                    && (mode == GameMode.SURVIVAL || mode == GameMode.ADVENTURE);
        }
        if (entity instanceof Tameable tameable && tameable.isTamed()) {
            return false;
        }
        if (entity instanceof Enemy) {
            return true;
        }
        if (entity instanceof Mob mob && owner.equals(mob.getTarget())) {
            return true;
        }
        return getConfig().getBoolean("affect-passive-mobs", false);
    }

    public void dealDamage(LivingEntity target, double amount, Player source) {
        internalDamage = true;
        try {
            target.damage(amount, source);
        } finally {
            internalDamage = false;
        }
    }

    // ------------------------------------------------------------------ soul charges (passive)

    public int charges(UUID id) {
        return charges.getOrDefault(id, 0);
    }

    public void registerHit(Player player) {
        UUID id = player.getUniqueId();
        int current = charges(id);
        if (current >= MAX_CHARGES) {
            return;
        }
        int needed = Math.max(1, getConfig().getInt("passive.hits-per-charge", 3));
        int hits = hitCounters.getOrDefault(id, 0) + 1;
        if (hits >= needed) {
            hits = 0;
            current++;
            charges.put(id, current);
            player.getWorld().spawnParticle(org.bukkit.Particle.SOUL, player.getLocation().add(0, 1.2, 0), 8, 0.3, 0.4, 0.3, 0.02);
            player.playSound(player.getLocation(), org.bukkit.Sound.PARTICLE_SOUL_ESCAPE, 0.8f, 0.8f + current * 0.1f);
        }
        hitCounters.put(id, hits);
    }

    public int consumeCharges(UUID id) {
        int c = charges(id);
        charges.remove(id);
        hitCounters.remove(id);
        return c;
    }

    public void clearSoulState(UUID id) {
        charges.remove(id);
        hitCounters.remove(id);
    }

    // ------------------------------------------------------------------ casting

    private long remainingMs(Map<UUID, Long> map, UUID id) {
        Long until = map.get(id);
        if (until == null) {
            return 0L;
        }
        long left = until - System.currentTimeMillis();
        if (left <= 0) {
            map.remove(id);
            return 0L;
        }
        return left;
    }

    public void castExecution(Player player) {
        UUID id = player.getUniqueId();
        if (remainingMs(executionCooldowns, id) > 0) {
            denied(player);
            return;
        }
        long cooldown = getConfig().getLong("royal-execution.cooldown-seconds", 25) * 1000L;
        executionCooldowns.put(id, System.currentTimeMillis() + cooldown);
        int consumed = consumeCharges(id);
        RoyalExecution.cast(this, player, consumed);
    }

    public void castUltimate(Player player) {
        UUID id = player.getUniqueId();
        if (rise.isActive(id) || remainingMs(ultimateCooldowns, id) > 0) {
            denied(player);
            return;
        }
        long cooldown = getConfig().getLong("rise-of-the-fallen.cooldown-seconds", 90) * 1000L;
        ultimateCooldowns.put(id, System.currentTimeMillis() + cooldown);
        rise.start(player);
    }

    private void denied(Player player) {
        player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.6f);
    }

    // ------------------------------------------------------------------ HUD

    private void tickHud() {
        for (Player player : getServer().getOnlinePlayers()) {
            if (isSovereign(player.getInventory().getItemInMainHand())) {
                player.sendActionBar(buildHud(player));
            }
        }
    }

    private Component buildHud(Player player) {
        UUID id = player.getUniqueId();
        int c = charges(id);
        TextComponent.Builder b = Component.text();
        b.append(Component.text("Souls ", SovereignItem.GREEN));
        for (int i = 0; i < MAX_CHARGES; i++) {
            boolean filled = i < c;
            b.append(Component.text(filled ? "\u25C6" : "\u25C7", filled ? SovereignItem.GREEN : NamedTextColor.DARK_GRAY));
        }
        b.append(Component.text("   Execution ", NamedTextColor.GRAY));
        b.append(cooldownText(remainingMs(executionCooldowns, id)));
        b.append(Component.text("   Rise ", NamedTextColor.GRAY));
        if (rise.isActive(id)) {
            b.append(Component.text("ACTIVE", NamedTextColor.GOLD));
        } else {
            b.append(cooldownText(remainingMs(ultimateCooldowns, id)));
        }
        return b.build();
    }

    private Component cooldownText(long ms) {
        if (ms <= 0) {
            return Component.text("READY", SovereignItem.GREEN);
        }
        return Component.text((int) Math.ceil(ms / 1000.0) + "s", NamedTextColor.RED);
    }

    // ------------------------------------------------------------------ commands

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("gravesovereign.admin")) {
            sender.sendMessage(Component.text("You do not have permission.", NamedTextColor.RED));
            return true;
        }
        if (args.length == 0) {
            sender.sendMessage(Component.text("Usage: /" + label + " <give|reload|reset> [player]", NamedTextColor.GRAY));
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "give" -> {
                Player target = resolveTarget(sender, args);
                if (target == null) {
                    return true;
                }
                Map<Integer, ItemStack> leftover = target.getInventory().addItem(item.create());
                for (ItemStack extra : leftover.values()) {
                    target.getWorld().dropItemNaturally(target.getLocation(), extra);
                }
                sender.sendMessage(Component.text("Gave the Grave Sovereign to " + target.getName() + ".", SovereignItem.GREEN));
            }
            case "reload" -> {
                reloadConfig();
                sender.sendMessage(Component.text("Grave Sovereign config reloaded.", SovereignItem.GREEN));
            }
            case "reset" -> {
                Player target = resolveTarget(sender, args);
                if (target == null) {
                    return true;
                }
                UUID id = target.getUniqueId();
                executionCooldowns.remove(id);
                ultimateCooldowns.remove(id);
                clearSoulState(id);
                sender.sendMessage(Component.text("Reset cooldowns and Soul Charges for " + target.getName() + ".", SovereignItem.GREEN));
            }
            default -> sender.sendMessage(Component.text("Usage: /" + label + " <give|reload|reset> [player]", NamedTextColor.GRAY));
        }
        return true;
    }

    private Player resolveTarget(CommandSender sender, String[] args) {
        if (args.length >= 2) {
            Player target = getServer().getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(Component.text("Player not found: " + args[1], NamedTextColor.RED));
            }
            return target;
        }
        if (sender instanceof Player self) {
            return self;
        }
        sender.sendMessage(Component.text("Specify a player.", NamedTextColor.RED));
        return null;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission("gravesovereign.admin")) {
            return out;
        }
        if (args.length == 1) {
            for (String s : List.of("give", "reload", "reset")) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    out.add(s);
                }
            }
        } else if (args.length == 2 && !args[0].equalsIgnoreCase("reload")) {
            for (Player p : getServer().getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) {
                    out.add(p.getName());
                }
            }
        }
        return out;
    }
}
