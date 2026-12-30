package chronus.portals;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

/**
 * The portals, and which of them a spot is in. A spot comes from the client, so it can be
 * anywhere: the coordinates are compared with the portal boxes first, and a block is only
 * fetched inside a box and in a loaded chunk. Fetching a block in an unloaded chunk would load
 * the chunk, or generate it.
 *
 * <p>Every water or lava flow and every move asks this, so the portals are indexed per world
 * and per chunk: a spot is only compared with the portals that reach into its chunk. When
 * portals overlap, the oldest one counts, as before the index.
 */
final class PortalLookup {

    /**
     * A portal over more chunks than this is not indexed but compared every time: one huge
     * box would otherwise fill the index with millions of entries.
     */
    static final int MAX_INDEXED_CHUNKS = 4096;

    /** By lower-case name, in the order they were made. */
    private final Map<String, Portal> portals = new LinkedHashMap<String, Portal>();
    /** Per world, per chunk ({@link #chunkKey}): the portals that reach into that chunk, oldest first. */
    private final Map<String, Map<Long, List<Portal>>> index = new HashMap<String, Map<Long, List<Portal>>>();
    /** The portals too big for the index, oldest first. */
    private final List<Portal> big = new ArrayList<Portal>();
    /** Each portal's place in {@link #portals}: 0 is the oldest. */
    private final Map<Portal, Integer> age = new IdentityHashMap<Portal, Integer>();
    /** The blocks that send a player inside a portal (water by default). */
    final Set<Material> triggers = EnumSet.noneOf(Material.class);

    void clear() {
        portals.clear();
        triggers.clear();
        rebuild();
    }

    /** The portals, in the order they were made (read-only). */
    Collection<Portal> all() {
        return Collections.unmodifiableCollection(portals.values());
    }

    /** Adds a portal, or replaces the one with that name; gives the replaced one, or null. */
    Portal put(String name, Portal portal) {
        Portal replaced = portals.put(name, portal);
        rebuild();
        return replaced;
    }

    void putAll(Map<String, Portal> more) {
        portals.putAll(more);
        rebuild();
    }

    /** Removes the portal with that name; gives it, or null if there was none. */
    Portal remove(String name) {
        Portal removed = portals.remove(name);
        if (removed != null) {
            rebuild();
        }
        return removed;
    }

    /** The portal whose trigger block a player at this spot stands in (feet or head), or null. */
    Portal at(Location location) {
        World world = location.getWorld();
        if (world == null) {
            return null;
        }
        int x = location.getBlockX(), y = location.getBlockY(), z = location.getBlockZ();
        Portal portal = triggerAt(world, x, y, z);
        return portal != null ? portal : triggerAt(world, x, y + 1, z);
    }

    private Portal triggerAt(World world, int x, int y, int z) {
        Portal portal = first(world.getName(), x, y, z);
        if (portal == null || !world.isChunkLoaded(x >> 4, z >> 4)) {
            return null;
        }
        return triggers.contains(world.getBlockAt(x, y, z).getType()) ? portal : null;
    }

    /** Whether the block is inside any portal (its trigger block or not). */
    boolean inPortal(Block block) {
        return first(block.getWorld().getName(), block.getX(), block.getY(), block.getZ()) != null;
    }

    /** The oldest portal whose box holds these coordinates, or null. Fetches no block. */
    private Portal first(String world, int x, int y, int z) {
        Portal found = null;
        Map<Long, List<Portal>> chunks = index.get(world);
        List<Portal> here = chunks != null ? chunks.get(chunkKey(x >> 4, z >> 4)) : null;
        if (here != null) {
            for (Portal portal : here) {
                if (portal.contains(world, x, y, z)) {
                    found = portal;
                    break;
                }
            }
        }
        for (Portal portal : big) {
            if (found != null && age.get(portal) > age.get(found)) {
                break;
            }
            if (portal.contains(world, x, y, z)) {
                return portal;
            }
        }
        return found;
    }

    /** Builds the index again from {@link #portals}; portals change rarely. */
    private void rebuild() {
        index.clear();
        big.clear();
        age.clear();
        int n = 0;
        for (Portal portal : portals.values()) {
            age.put(portal, n++);
            int x1 = portal.minX >> 4, x2 = portal.maxX >> 4, z1 = portal.minZ >> 4, z2 = portal.maxZ >> 4;
            if ((long) (x2 - x1 + 1) * (z2 - z1 + 1) > MAX_INDEXED_CHUNKS) {
                big.add(portal);
                continue;
            }
            Map<Long, List<Portal>> chunks = index.get(portal.world);
            if (chunks == null) {
                chunks = new HashMap<Long, List<Portal>>();
                index.put(portal.world, chunks);
            }
            for (int cx = x1; cx <= x2; cx++) {
                for (int cz = z1; cz <= z2; cz++) {
                    Long key = chunkKey(cx, cz);
                    List<Portal> list = chunks.get(key);
                    if (list == null) {
                        list = new ArrayList<Portal>(1);
                        chunks.put(key, list);
                    }
                    list.add(portal);
                }
            }
        }
    }

    static long chunkKey(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) | (chunkZ & 0xffffffffL);
    }
}
