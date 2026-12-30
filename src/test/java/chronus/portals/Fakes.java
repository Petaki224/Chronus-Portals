package chronus.portals;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/** Stand-ins for Bukkit's World, Block and Player, built as proxies: only what the plugin calls. */
final class Fakes {

    private Fakes() {
    }

    /** A world with some blocks; every other block is air. Records which blocks were fetched. */
    static final class FakeWorld {
        final String name;
        final Map<String, Material> blocks = new HashMap<>();
        /** Chunks ("x,z") that are not loaded; all others are. */
        final Set<String> unloaded = new HashSet<>();
        final List<String> fetched = new ArrayList<>();
        final World world;

        FakeWorld(String name) {
            this.name = name;
            world = proxy(World.class, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getName": return name;
                    case "isChunkLoaded":
                        if (args.length == 2) return !unloaded.contains(args[0] + "," + args[1]);
                        return true;
                    case "getBlockAt":
                        int x = (Integer) args[0], y = (Integer) args[1], z = (Integer) args[2];
                        fetched.add(x + "," + y + "," + z);
                        return block(this, x, y, z);
                    default: return standard(proxy, method.getName(), args);
                }
            });
        }

        void set(int x, int y, int z, Material material) {
            blocks.put(x + "," + y + "," + z, material);
        }

        Location at(double x, double y, double z) {
            return new Location(world, x, y, z);
        }
    }

    static Block block(FakeWorld world, int x, int y, int z) {
        return proxy(Block.class, (proxy, method, args) -> {
            switch (method.getName()) {
                case "getType":
                    Material m = world.blocks.get(x + "," + y + "," + z);
                    return m != null ? m : Material.AIR;
                case "getWorld": return world.world;
                case "getX": return x;
                case "getY": return y;
                case "getZ": return z;
                default: return standard(proxy, method.getName(), args);
            }
        });
    }

    /** A player the server has at {@code location[0]}. */
    static Player player(String name, Location[] location) {
        return proxy(Player.class, (proxy, method, args) -> {
            switch (method.getName()) {
                case "getName": return name;
                case "getLocation": return location[0];
                default: return standard(proxy, method.getName(), args);
            }
        });
    }

    private static Object standard(Object proxy, String method, Object[] args) {
        switch (method) {
            case "equals": return proxy == args[0];
            case "hashCode": return System.identityHashCode(proxy);
            case "toString": return "fake";
            default: throw new UnsupportedOperationException(method);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(Fakes.class.getClassLoader(), new Class<?>[] {type}, handler);
    }
}
