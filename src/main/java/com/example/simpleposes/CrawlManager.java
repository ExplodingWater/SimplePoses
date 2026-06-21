package com.example.simpleposes;

// Component.keybind("key.sneak") renders as the player's actual configured
// sneak key on the client side — no hardcoded "Shift" anywhere.

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Manages the /crawl command.
 *
 * <p><b>Mechanic:</b>
 * <ol>
 *   <li>Uses {@link Player#sendBlockChange(Location, org.bukkit.block.data.BlockData)} to send
 *       a client-side fake {@link Material#BARRIER} block directly above the player's head.
 *       This tricks the client into thinking there is a solid 1-block ceiling, forcing the
 *       swimming/crawling animation without actually modifying the world.</li>
 *   <li>Listens for {@link PlayerMoveEvent} to refresh the fake block as the player moves,
 *       so it always stays above them.</li>
 *   <li>Listens for {@link PlayerToggleSneakEvent}: when the player presses Shift while
 *       crawling, the fake block is removed and the crawl state is cleared.</li>
 *   <li>Also restores on disconnect.</li>
 * </ol>
 *
 * <p><b>Note on {@code Player#setPose(Pose.SWIMMING)}:</b>
 * As of Paper 1.21 the {@code setPose} method is <em>read-only</em> / client-authoritative —
 * you cannot reliably force a pose via the server API alone. The fake-barrier approach is the
 * standard, server-safe workaround used by virtually every pose plugin on modern Paper versions.
 */
public class CrawlManager implements Listener {

    /** Set of UUIDs of players currently crawling. */
    private final Set<UUID> crawlingPlayers = new HashSet<>();

    @SuppressWarnings("unused")
    private final JavaPlugin plugin;

    public CrawlManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /**
     * Toggles the crawl state for the given player.
     */
    public void toggleCrawl(Player player) {
        if (crawlingPlayers.contains(player.getUniqueId())) {
            stopCrawl(player, true);
        } else {
            startCrawl(player);
        }
    }

    /** Called from SimplePoses#onDisable. */
    public void cleanup() {
        // Take a snapshot to avoid ConcurrentModificationException
        for (UUID uuid : Set.copyOf(crawlingPlayers)) {
            Player p = plugin.getServer().getPlayer(uuid);
            if (p != null) stopCrawl(p, false);
        }
        crawlingPlayers.clear();
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    private void startCrawl(Player player) {
        crawlingPlayers.add(player.getUniqueId());
        sendFakeBarrier(player);
        player.sendMessage(
                Component.text("Crawling enabled. Press ", NamedTextColor.GREEN)
                        .append(Component.keybind("key.sneak").color(NamedTextColor.YELLOW))
                        .append(Component.text(" or run ", NamedTextColor.GREEN))
                        .append(Component.text("/crawl", NamedTextColor.YELLOW))
                        .append(Component.text(" again to stop.", NamedTextColor.GREEN))
        );
    }

    private void stopCrawl(Player player, boolean notify) {
        crawlingPlayers.remove(player.getUniqueId());
        removeFakeBarrier(player);
        if (notify) {
            player.sendMessage(Component.text("Crawling disabled.", NamedTextColor.YELLOW));
        }
    }

    /**
     * Sends a client-side fake Barrier block 1 block directly above the player's head.
     * The block is at {@code floor(player.getY()) + 1} (inside the crawl space).
     */
    private void sendFakeBarrier(Player player) {
        Location barrierLoc = getBarrierLocation(player);
        player.sendBlockChange(barrierLoc, Material.BARRIER.createBlockData());
    }

    /**
     * Reverts the fake Barrier block to whatever the real block is at that location.
     */
    private void removeFakeBarrier(Player player) {
        Location barrierLoc = getBarrierLocation(player);
        // Sending the real block data restores the client view
        player.sendBlockChange(barrierLoc, barrierLoc.getBlock().getBlockData());
    }

    /**
     * Returns the location one block above the player's feet (block-snapped).
     * We place the barrier at Y = floor(playerY) + 1, which is exactly 1 block
     * above their feet, creating a forced 1-block ceiling.
     */
    private Location getBarrierLocation(Player player) {
        Location loc = player.getLocation().clone();
        // Block Y directly above player feet
        int blockY = (int) Math.floor(loc.getY()) + 1;
        return new Location(loc.getWorld(), loc.getBlockX(), blockY, loc.getBlockZ());
    }

    // -------------------------------------------------------------------------
    // Event Listeners
    // -------------------------------------------------------------------------

    /**
     * Move the fake barrier as the player moves so it always stays directly above them.
     * Only triggers for XZ movement (the barrier must shift horizontally with the player).
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        if (!crawlingPlayers.contains(player.getUniqueId())) return;

        Location from = event.getFrom();
        Location to = event.getTo();

        // Only refresh if the player moved to a different block column
        if (from.getBlockX() == to.getBlockX()
                && from.getBlockZ() == to.getBlockZ()
                && from.getBlockY() == to.getBlockY()) {
            return;
        }

        // Remove old fake barrier at previous position
        Location oldBarrier = getBarrierLocationFor(from);
        player.sendBlockChange(oldBarrier, oldBarrier.getBlock().getBlockData());

        // Place new fake barrier above new position
        sendFakeBarrierAt(player, to);
    }

    private void sendFakeBarrierAt(Player player, Location at) {
        Location barrierLoc = getBarrierLocationFor(at);
        // Only send if the real block there is actually passable (air-like);
        // if there's already a solid block, the crawl pose is natural anyway.
        if (barrierLoc.getBlock().isPassable()) {
            player.sendBlockChange(barrierLoc, Material.BARRIER.createBlockData());
        }
    }

    private Location getBarrierLocationFor(Location playerLoc) {
        return new Location(
                playerLoc.getWorld(),
                playerLoc.getBlockX(),
                (int) Math.floor(playerLoc.getY()) + 1,
                playerLoc.getBlockZ());
    }

    /**
     * Stop crawling when the player sneaks (presses Shift).
     * This makes crawl feel natural — same key used to stand up from sitting.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) return; // only react to sneak press, not release
        Player player = event.getPlayer();
        if (!crawlingPlayers.contains(player.getUniqueId())) return;
        stopCrawl(player, true);
    }

    /** Clean up if the player disconnects while crawling. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (crawlingPlayers.contains(player.getUniqueId())) {
            stopCrawl(player, false);
        }
    }
}
