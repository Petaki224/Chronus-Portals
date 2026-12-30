package chronus.portals;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.configuration.file.YamlConfiguration;

/**
 * portals.yml: reading and writing the portals.
 *
 * <p>A file that cannot be read, or has a portal that cannot be used, is never overwritten:
 * saving would lose what is in it. The portals that could be read still work. A save writes a
 * temporary file first and then swaps it in, keeping the previous file as portals.yml.bak, so
 * a crash or a full disk during a save cannot damage the file.
 */
final class PortalStore {

    /** What was read from the file. */
    static final class Loaded {
        final Map<String, Portal> portals = new LinkedHashMap<String, Portal>();
        /** Why the file may not be saved over; empty if it may. */
        final List<String> problems = new ArrayList<String>();
    }

    private PortalStore() {
    }

    static Loaded load(File file) {
        Loaded loaded = new Loaded();
        if (!file.exists()) {
            return loaded;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (Exception e) {
            // The YAML parser's message spans several lines; the first says what is wrong.
            String message = String.valueOf(e.getMessage()).trim().split("\n")[0].trim();
            loaded.problems.add("it cannot be read (" + message + ")");
            return loaded;
        }
        for (String key : yaml.getKeys(false)) {
            String name = key.toLowerCase();
            String server = yaml.getString(key + ".server");
            String world = yaml.getString(key + ".world");
            int[] min = corner(yaml.getString(key + ".min"));
            int[] max = corner(yaml.getString(key + ".max"));
            if (server == null || world == null || min == null || max == null) {
                loaded.problems.add("portal " + key + " is incomplete (it needs server, world, min and max)");
                continue;
            }
            server = server.toLowerCase();
            if (!Names.portal(name)) {
                loaded.problems.add("portal name " + key + " is not allowed: use " + Names.PORTAL_RULE);
                continue;
            }
            if (!Names.server(server)) {
                loaded.problems.add("portal " + key + ": server name " + server + " is not allowed: use " + Names.SERVER_RULE);
                continue;
            }
            if (loaded.portals.containsKey(name)) {
                loaded.problems.add("portal " + key + " is in the file twice");
                continue;
            }
            loaded.portals.put(name, new Portal(name, server, world, min[0], min[1], min[2], max[0], max[1], max[2]));
        }
        return loaded;
    }

    private static int[] corner(String text) {
        if (text == null) {
            return null;
        }
        String[] parts = text.split(",");
        if (parts.length != 3) {
            return null;
        }
        try {
            return new int[] {Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()),
                    Integer.parseInt(parts[2].trim())};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Writes the portals to the file, keeping the previous file as portals.yml.bak. */
    static void save(File file, Collection<Portal> portals) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Portal portal : portals) {
            yaml.set(portal.name + ".server", portal.server);
            yaml.set(portal.name + ".world", portal.world);
            yaml.set(portal.name + ".min", portal.minX + "," + portal.minY + "," + portal.minZ);
            yaml.set(portal.name + ".max", portal.maxX + "," + portal.maxY + "," + portal.maxZ);
        }
        File temp = new File(file.getPath() + ".tmp");
        File backup = new File(file.getPath() + ".bak");
        yaml.save(temp);
        if (file.exists()) {
            if (backup.exists() && !backup.delete()) {
                temp.delete();
                throw new IOException("cannot delete " + backup);
            }
            if (!file.renameTo(backup)) {
                temp.delete();
                throw new IOException("cannot rename " + file + " to " + backup);
            }
        }
        if (!temp.renameTo(file)) {
            backup.renameTo(file); // put the previous file back
            throw new IOException("cannot rename " + temp + " to " + file);
        }
    }
}
