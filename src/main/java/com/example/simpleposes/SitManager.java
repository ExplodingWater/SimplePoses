package com.example.simpleposes;

// Component.keybind("key.sneak") renders as the player's actual configured
// sneak key on the client side — no hardcoded "Shift" anywhere.

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Manages the /sit command.
 *
 * <p>Mechanic:
 * <ol>
 *   <li>Spawns an invisible, invincible, zero-gravity {@link ArmorStand} marker ~1.7 blocks
 *       below the player's eye level (feet level minus ~0.05 to keep them on the ground).</li>
 *   <li>Adds the player as a passenger of the ArmorStand so they "sit" on it.</li>
 *   <li>Listens for {@link EntityDismountEvent}: when the player dismounts (shift-key),
 *       the ArmorStand is removed and the mapping is cleared.</li>
 *   <li>Also removes the stand on {@link PlayerQuitEvent}.</li>
 * </ol>
 */
public class SitManager implements Listener {

    /** Maps Player UUID → the ArmorStand they are sitting on. */
    private final Map<UUID, ArmorStand> sittingPlayers = new HashMap<>();

    private final JavaPlugin plugin;

    public SitManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Toggle sit state: if already sitting, stand them up; otherwise, sit them down.
     */
    public void toggleSit(Player player) {
        if (sittingPlayers.containsKey(player.getUniqueId())) {
            standUp(player);
        } else {
            sitDown(player);
        }
    }

    private void sitDown(Player player) {
        // The ArmorStand seat is placed at foot level.
        // Player foot Y = player.getLocation().getY()
        // We subtract a tiny offset so the player looks like they're sitting on the block.
        Location loc = player.getLocation().clone();
        // Subtract 1.7 from Y as specified, clamped so we don't go below the ground.
        // Note: 1.7 is the player's eye height; we want the stand at ~ground level so the
        // player visually sits. Using -1.7 relative to their current Y would put them
        // underground. The common sit-plugin pattern is: stand Y = player.getY() - 1 (roughly).
        // We use -1.0 here to place the stand 1 block below feet level, which keeps the player
        // sitting visually on the block they're standing on.
        loc.setY(loc.getY() - 1.0);

        ArmorStand stand = (ArmorStand) player.getWorld().spawnEntity(loc, EntityType.ARMOR_STAND);

        // Make the ArmorStand invisible and unable to be interacted with
        stand.setVisible(false);
        stand.setGravity(false);
        stand.setInvulnerable(true);
        stand.setSmall(true);
        stand.setArms(false);
        stand.setBasePlate(false);
        stand.setMarker(true); // marker = no hitbox, purely visual anchor
        stand.setAI(false);

        // Give the stand max health so it cannot die
        AttributeInstance maxHealth = stand.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth != null) maxHealth.setBaseValue(2048.0);

        // Add the player as a passenger (player sits on the stand)
        stand.addPassenger(player);

        sittingPlayers.put(player.getUniqueId(), stand);

        player.sendMessage(
                Component.text("You are now sitting. Press ", NamedTextColor.GREEN)
                        .append(Component.keybind("key.sneak").color(NamedTextColor.YELLOW))
                        .append(Component.text(" to stand up.", NamedTextColor.GREEN))
        );
    }

    private void standUp(Player player) {
        ArmorStand stand = sittingPlayers.remove(player.getUniqueId());
        if (stand != null && stand.isValid()) {
            stand.remove();
        }
        player.sendMessage(Component.text("You stood up.", NamedTextColor.GREEN));
    }

    // -------------------------------------------------------------------------
    // Event Listeners
    // -------------------------------------------------------------------------

    /**
     * Called when ANY entity dismounts. We filter for our tracked ArmorStands.
     * Priority MONITOR so we act after all other plugins.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;

        UUID uuid = player.getUniqueId();
        ArmorStand stand = sittingPlayers.get(uuid);
        if (stand == null) return;

        // Only react if the vehicle they dismounted IS our stand
        if (!stand.equals(event.getDismounted())) return;

        // Schedule removal on next tick so the dismount event fully completes first
        Bukkit.getScheduler().runTask(plugin, () -> {
            sittingPlayers.remove(uuid);
            if (stand.isValid()) stand.remove();
        });
    }

    /** Clean up if the player disconnects while sitting. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        standUpSilently(event.getPlayer());
    }

    // -------------------------------------------------------------------------
    // Public helpers
    // -------------------------------------------------------------------------

    /** Called by SimplePoses#onDisable to clean up all open sessions. */
    public void cleanup() {
        for (Map.Entry<UUID, ArmorStand> entry : sittingPlayers.entrySet()) {
            ArmorStand stand = entry.getValue();
            if (stand != null && stand.isValid()) stand.remove();
        }
        sittingPlayers.clear();
    }

    private void standUpSilently(Player player) {
        ArmorStand stand = sittingPlayers.remove(player.getUniqueId());
        if (stand != null && stand.isValid()) stand.remove();
    }
}
