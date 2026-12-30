package chronus.portals;

import java.util.regex.Pattern;

/**
 * Which portal and server names are allowed. Portal names are keys in portals.yml, where Bukkit
 * reads a dot as a nested path ("a.b" would be lost, "a.server" would change portal "a").
 * Server names follow chronus.toml, so a portal can only point to a name Chronus accepts.
 */
final class Names {

    private static final Pattern PORTAL = Pattern.compile("[a-z0-9_-]{1,32}");
    private static final Pattern SERVER = Pattern.compile("[a-z0-9_-]{1,16}");

    static final String PORTAL_RULE = "1-32 of a-z, 0-9, _ and -";
    static final String SERVER_RULE = "1-16 of a-z, 0-9, _ and - (as in chronus.toml)";

    private Names() {
    }

    /** Whether this is a valid portal name (already lower case). */
    static boolean portal(String name) {
        return name != null && PORTAL.matcher(name).matches();
    }

    /** Whether this is a valid server name (already lower case). */
    static boolean server(String name) {
        return name != null && SERVER.matcher(name).matches();
    }
}
