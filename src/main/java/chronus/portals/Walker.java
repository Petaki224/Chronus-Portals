package chronus.portals;

import java.util.HashSet;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * Decides when a player who moves is sent through a portal.
 *
 * <ul>
 *   <li>A player is sent when they step into a portal, once: they have to step out before it
 *       sends them again. A player who joins inside a portal (back from the other server, at the
 *       spot where they left) is not sent until they have stepped out of it.</li>
 *   <li>At most once per {@link #COOLDOWN_MILLIS}: stepping in and out quickly does not start a
 *       switch each time.</li>
 *   <li>A move more than {@link #MAX_STEP} blocks from where the server has the player is
 *       ignored. Such a position can only come from a modified client, which could otherwise
 *       use a portal from anywhere, or make the server load far-away chunks.</li>
 * </ul>
 */
final class Walker {

    static final long COOLDOWN_MILLIS = 2000;
    static final double MAX_STEP = 10;

    private final PortalLookup lookup;
    /** Players standing in a portal that must not send them yet: they have to step out first. */
    private final Set<String> waiting = new HashSet<String>();
    private final Cooldowns sent = new Cooldowns(COOLDOWN_MILLIS);

    Walker(PortalLookup lookup) {
        this.lookup = lookup;
    }

    /**
     * A player moved from one spot to another ({@code now} in milliseconds, from a steady clock).
     * Returns the portal to send them through, or null.
     */
    Portal moved(Player player, Location from, Location to, long now) {
        if (to == null || (from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY()
                && from.getBlockZ() == to.getBlockZ() && from.getWorld() == to.getWorld())) {
            return null;
        }
        // Where the server has the player (event.getFrom() also comes from the client).
        Location at = player.getLocation();
        if (at == null || at.getWorld() != to.getWorld() || at.distanceSquared(to) > MAX_STEP * MAX_STEP) {
            return null;
        }
        String name = player.getName();
        Portal portal = lookup.at(to);
        if (portal == null) {
            waiting.remove(name);
            return null;
        }
        if (waiting.contains(name) || !sent.ready(name, now)) {
            return null;
        }
        waiting.add(name);
        return portal;
    }

    /** A player joined (or was online when the plugin started): inside a portal, they wait. */
    void joined(Player player) {
        if (lookup.at(player.getLocation()) != null) {
            waiting.add(player.getName());
        }
    }

    void quit(String player) {
        waiting.remove(player);
        sent.remove(player);
    }

    void clear() {
        waiting.clear();
        sent.clear();
    }
}
