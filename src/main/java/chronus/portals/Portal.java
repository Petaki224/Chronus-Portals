package chronus.portals;

import org.bukkit.block.Block;

/** A portal: a box of blocks in one world that sends a player to a server of the network. */
final class Portal {

    final String name;
    final String server;
    final String world;
    final int minX, minY, minZ, maxX, maxY, maxZ;

    Portal(String name, String server, String world, int x1, int y1, int z1, int x2, int y2, int z2) {
        this.name = name;
        this.server = server;
        this.world = world;
        minX = Math.min(x1, x2); minY = Math.min(y1, y2); minZ = Math.min(z1, z2);
        maxX = Math.max(x1, x2); maxY = Math.max(y1, y2); maxZ = Math.max(z1, z2);
    }

    boolean contains(Block block) {
        return block.getWorld().getName().equals(world)
                && block.getX() >= minX && block.getX() <= maxX
                && block.getY() >= minY && block.getY() <= maxY
                && block.getZ() >= minZ && block.getZ() <= maxZ;
    }

    String corners() {
        return minX + "," + minY + "," + minZ + " to " + maxX + "," + maxY + "," + maxZ;
    }
}
