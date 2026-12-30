package chronus.portals;

import java.io.File;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

/**
 * Portals to other servers of a Chronus network, for Bukkit 1.2.5 to 1.6.4. A player who steps
 * into a trigger block (water by default) inside a portal is sent to the portal's server: the
 * plugin message {@code connect <server>} on the channel {@code Chronus}, which Chronus handles.
 * When a player is sent is decided by {@link Walker}.
 *
 * <p>With {@code spawn-on-join} every join lands on the spawn of the main world instead of the
 * spot where the player left.
 */
public final class ChronusPortals extends JavaPlugin implements Listener {

    static final String CHANNEL = "Chronus";

    /** The default and the largest value of {@code throwback} in config.yml. */
    static final double THROWBACK_DEFAULT = 0.7, THROWBACK_MAX = 4;

    private final PortalLookup lookup = new PortalLookup();
    private final Walker walker = new Walker(lookup);
    /** /server checks from Chronus: at most one per player per 250 ms (a client can send them too). */
    private final Cooldowns checks = new Cooldowns(250);
    /** The log warning for a player not connected through Chronus: once per player per minute. */
    private final Cooldowns warned = new Cooldowns(60000);
    /** Why portals.yml may not be saved over (it could not be read completely); empty if it may. */
    private final List<String> fileProblems = new ArrayList<String>();
    private boolean stopFlow;
    private double throwback;
    private boolean spawnOnJoin;
    private File portalsFile;

    @Override
    public void onEnable() {
        // A plugin manager can disable and enable the same object: start from nothing.
        lookup.clear();
        walker.clear();
        checks.clear();
        warned.clear();
        fileProblems.clear();

        getConfig().options().copyDefaults(true);
        saveConfig();
        for (String name : getConfig().getStringList("trigger-blocks")) {
            Material material = Material.matchMaterial(name);
            if (material == null) getLogger().warning("Unknown trigger block in config.yml: " + name);
            else lookup.triggers.add(material);
        }
        stopFlow = getConfig().getBoolean("stop-flow", true);
        throwback = getConfig().getDouble("throwback", THROWBACK_DEFAULT);
        if (!validThrowback(throwback)) {
            getLogger().warning("throwback in config.yml must be 0 to " + THROWBACK_MAX + ", not " + throwback
                    + "; using " + THROWBACK_DEFAULT);
            throwback = THROWBACK_DEFAULT;
        }
        spawnOnJoin = getConfig().getBoolean("spawn-on-join", false);
        if (getConfig().getBoolean("always-day", false)) {
            // Minecraft before 1.6 has no doDaylightCycle: hold the clock at noon instead.
            getServer().getScheduler().scheduleSyncRepeatingTask(this, new Runnable() {
                public void run() {
                    for (World world : getServer().getWorlds()) {
                        if (world.getEnvironment() == World.Environment.NORMAL) world.setTime(6000);
                    }
                }
            }, 0, 100);
        }

        portalsFile = new File(getDataFolder(), "portals.yml");
        load();
        getServer().getMessenger().registerOutgoingPluginChannel(this, CHANNEL);
        getServer().getMessenger().registerIncomingPluginChannel(this, CHANNEL, new PluginMessageListener() {
            public void onPluginMessageReceived(String channel, Player player, byte[] message) {
                check(player, message);
            }
        });
        getServer().getPluginManager().registerEvents(this, this);
        for (Player player : getServer().getOnlinePlayers()) {
            walker.joined(player);
            if (player.getListeningPluginChannels().contains(CHANNEL)) message(player, "guard");
        }
        getLogger().info(lookup.all().size() + " portal(s)");
    }

    /** NaN, infinite, negative and very large values would launch players or break movement. */
    static boolean validThrowback(double value) {
        return value >= 0 && value <= THROWBACK_MAX; // false for NaN
    }

    /** Milliseconds from a steady clock (not changed by the system time). */
    private static long now() {
        return System.nanoTime() / 1000000L;
    }

    // ---- permission for /server ------------------------------------------------------------

    /** Chronus registers its channel for the player: tell it this server checks /server. */
    @EventHandler
    public void onRegister(PlayerRegisterChannelEvent event) {
        if (CHANNEL.equals(event.getChannel())) message(event.getPlayer(), "guard");
    }

    /** "check &lt;line&gt;" from Chronus: a /server line, carried out only with chronus.server. */
    private void check(Player player, byte[] message) {
        if (message.length > Check.MAX_LENGTH * 4) return; // UTF-8: at most 4 bytes a character
        Check check;
        try {
            check = Check.parse(new String(message, "UTF-8"));
        } catch (UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
        if (check == null || !checks.ready(player.getName(), now())) return;
        if (!player.hasPermission("chronus.server")) {
            player.sendMessage(ChatColor.RED + "You don't have permission to use /server.");
        } else if (check.error != null) {
            player.sendMessage(ChatColor.RED + check.error);
        } else {
            message(player, check.run);
        }
    }

    private void message(Player player, String data) {
        try {
            player.sendPluginMessage(this, CHANNEL, data.getBytes("UTF-8"));
        } catch (UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }

    // ---- going through a portal ------------------------------------------------------------

    /** After every other plugin: a move that one of them cancelled (a freeze, a jail) sends nobody. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Portal portal = walker.moved(event.getPlayer(), event.getFrom(), event.getTo(), now());
        if (portal != null) {
            send(event.getPlayer(), portal, event.getFrom().toVector().subtract(event.getTo().toVector()));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        final Player player = event.getPlayer();
        walker.joined(player);
        if (!spawnOnJoin) return;
        // A tick later: a teleport from inside the join event is not reliable on old servers.
        getServer().getScheduler().scheduleSyncDelayedTask(this, new Runnable() {
            public void run() {
                if (player.isOnline()) player.teleport(spawn());
            }
        }, 1L);
    }

    /** The spawn of the main world, raised until there is room for a player (two free blocks). */
    private Location spawn() {
        World world = getServer().getWorlds().get(0);
        Location spawn = world.getSpawnLocation();
        int x = spawn.getBlockX(), y = Math.max(1, spawn.getBlockY()), z = spawn.getBlockZ();
        while (y < world.getMaxHeight() - 2
                && (!passable(world.getBlockAt(x, y, z)) || !passable(world.getBlockAt(x, y + 1, z)))) {
            y++;
        }
        return new Location(world, x + 0.5, y, z + 0.5, spawn.getYaw(), spawn.getPitch());
    }

    /** Blocks a player can stand in (Material.isSolid is not in the 1.2.5 API). */
    private static final Set<Material> PASSABLE = EnumSet.of(Material.AIR, Material.LONG_GRASS,
            Material.DEAD_BUSH, Material.YELLOW_FLOWER, Material.RED_ROSE, Material.SAPLING, Material.SNOW,
            Material.TORCH, Material.SIGN_POST, Material.WALL_SIGN, Material.LADDER, Material.VINE,
            Material.RED_MUSHROOM, Material.BROWN_MUSHROOM, Material.REDSTONE_WIRE, Material.LEVER,
            Material.STONE_BUTTON, Material.STONE_PLATE, Material.WOOD_PLATE, Material.RAILS);

    private static boolean passable(Block block) {
        return PASSABLE.contains(block.getType());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        String name = event.getPlayer().getName();
        walker.quit(name);
        checks.remove(name);
        warned.remove(name);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent event) {
        if (stopFlow && lookup.inPortal(event.getBlock())) event.setCancelled(true);
    }

    private void send(final Player player, final Portal portal, Vector back) {
        if (!player.getListeningPluginChannels().contains(CHANNEL)) {
            player.sendMessage(ChatColor.RED + "This portal only works through the Chronus proxy.");
            if (warned.ready(player.getName(), now())) {
                getLogger().warning(player.getName() + " went into portal " + portal.name
                        + ", but is not connected through Chronus");
            }
        } else {
            message(player, "connect " + portal.server);
        }
        if (throwback <= 0) return;
        // Still here a second later: the switch failed (Chronus told the player why). Push them
        // back the way they came, out of the portal.
        back.setY(0);
        if (back.lengthSquared() == 0) return;
        final Vector push = back.normalize().multiply(throwback).setY(0.3);
        getServer().getScheduler().scheduleSyncDelayedTask(this, new Runnable() {
            public void run() {
                if (player.isOnline() && lookup.at(player.getLocation()) == portal) player.setVelocity(push);
            }
        }, 20L);
    }

    // ---- commands --------------------------------------------------------------------------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase() : "";
        if (sub.equals("create") && (args.length == 3 || args.length == 10)) {
            if (canChange(sender)) create(sender, args);
        } else if (sub.equals("remove") && args.length == 2) {
            if (!canChange(sender)) return true;
            Portal removed = lookup.remove(args[1].toLowerCase());
            if (removed == null) {
                sender.sendMessage(ChatColor.RED + "No portal named " + args[1] + ".");
            } else if (save(sender)) {
                sender.sendMessage(ChatColor.GREEN + "Portal " + removed.name + " removed.");
            }
        } else if (sub.equals("list") && args.length == 1) {
            if (lookup.all().isEmpty()) sender.sendMessage("No portals yet.");
            for (Portal portal : lookup.all()) {
                sender.sendMessage(portal.name + " -> " + portal.server + "  (" + portal.world + " "
                        + portal.corners() + ")");
            }
            for (String problem : fileProblems) {
                sender.sendMessage(ChatColor.RED + "portals.yml: " + problem);
            }
        } else {
            sender.sendMessage("/" + label + " create <name> <server>   (inside a WorldEdit selection)");
            sender.sendMessage("/" + label + " create <name> <server> <world> <x1> <y1> <z1> <x2> <y2> <z2>");
            sender.sendMessage("/" + label + " remove <name>");
            sender.sendMessage("/" + label + " list");
        }
        return true;
    }

    /** Portals may only change if portals.yml was read completely: a save would lose the rest. */
    private boolean canChange(CommandSender sender) {
        if (fileProblems.isEmpty()) return true;
        sender.sendMessage(ChatColor.RED + "Nothing changed: portals.yml has a problem, and saving would lose "
                + "what is in it (" + fileProblems.get(0) + "). Fix the file, then restart the server.");
        return false;
    }

    private void create(CommandSender sender, String[] args) {
        String name = args[1].toLowerCase(), server = args[2].toLowerCase();
        if (!Names.portal(name)) {
            sender.sendMessage(ChatColor.RED + "A portal name is " + Names.PORTAL_RULE + ".");
            return;
        }
        if (!Names.server(server)) {
            sender.sendMessage(ChatColor.RED + "A server name is " + Names.SERVER_RULE + ".");
            return;
        }
        Portal portal;
        if (args.length == 10) {
            int[] c = new int[6];
            try {
                for (int i = 0; i < 6; i++) c[i] = Integer.parseInt(args[4 + i]);
            } catch (NumberFormatException e) {
                sender.sendMessage(ChatColor.RED + "Corners must be whole numbers.");
                return;
            }
            if (getServer().getWorld(args[3]) == null) {
                sender.sendMessage(ChatColor.RED + "No world named " + args[3] + ".");
                return;
            }
            portal = new Portal(name, server, args[3], c[0], c[1], c[2], c[3], c[4], c[5]);
        } else {
            if (!(sender instanceof Player)) {
                sender.sendMessage(ChatColor.RED + "From the console, give the world and the corners.");
                return;
            }
            Location[] box = selection((Player) sender);
            if (box == null) return;
            portal = new Portal(name, server, box[0].getWorld().getName(), box[0].getBlockX(),
                    box[0].getBlockY(), box[0].getBlockZ(), box[1].getBlockX(), box[1].getBlockY(),
                    box[1].getBlockZ());
        }
        boolean replaced = lookup.put(name, portal) != null;
        if (save(sender)) {
            sender.sendMessage(ChatColor.GREEN + "Portal " + name + (replaced ? " replaced" : " made") + ": "
                    + portal.corners() + " -> " + server + ". Fill it with water (or another trigger block).");
        }
    }

    /** The player's WorldEdit selection as {min, max}, or null (and the player is told why). */
    private Location[] selection(Player player) {
        Plugin worldEdit = getServer().getPluginManager().getPlugin("WorldEdit");
        if (worldEdit == null) {
            player.sendMessage(ChatColor.RED + "WorldEdit is not installed: give the corners instead.");
            return null;
        }
        try {
            // WorldEditPlugin.getSelection(Player): Selection, with getMinimumPoint / getMaximumPoint.
            Object selection = worldEdit.getClass().getMethod("getSelection", Player.class).invoke(worldEdit, player);
            if (selection == null) {
                player.sendMessage(ChatColor.RED + "Select the portal with WorldEdit first (//wand).");
                return null;
            }
            Method min = selection.getClass().getMethod("getMinimumPoint");
            Method max = selection.getClass().getMethod("getMaximumPoint");
            return new Location[] {(Location) min.invoke(selection), (Location) max.invoke(selection)};
        } catch (Exception e) {
            getLogger().log(Level.WARNING, "Could not read the WorldEdit selection", e);
            player.sendMessage(ChatColor.RED + "Could not read your WorldEdit selection: give the corners instead.");
            return null;
        }
    }

    // ---- portals.yml -----------------------------------------------------------------------

    private void load() {
        PortalStore.Loaded loaded = PortalStore.load(portalsFile);
        lookup.putAll(loaded.portals);
        fileProblems.addAll(loaded.problems);
        for (String problem : loaded.problems) {
            getLogger().severe("portals.yml: " + problem);
        }
        if (!loaded.problems.isEmpty()) {
            getLogger().severe("The other portals work, but /cportal create and remove are refused until "
                    + portalsFile + " is fixed and the server restarted (saving would lose what is in it)");
        }
    }

    /** Saves the portals; on failure tells the sender. The change is active either way. */
    private boolean save(CommandSender sender) {
        try {
            PortalStore.save(portalsFile, lookup.all());
            return true;
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Could not save " + portalsFile, e);
            sender.sendMessage(ChatColor.RED + "Could not save portals.yml (see the server log). The change "
                    + "works until the server restarts.");
            return false;
        }
    }
}
