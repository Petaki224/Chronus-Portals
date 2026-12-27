package chronus.portals;

import java.io.File;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.lang.reflect.Method;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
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
 *
 * <p>A player who is inside a portal when they join (back from the other server, at the spot
 * where they left) is not sent again until they have stepped out of it. With {@code spawn-on-join}
 * every join lands on the spawn of the main world instead.
 */
public final class ChronusPortals extends JavaPlugin implements Listener {

    static final String CHANNEL = "Chronus";

    private final Map<String, Portal> portals = new LinkedHashMap<String, Portal>();
    /** Players standing in a portal that must not send them yet: they have to step out first. */
    private final Set<String> waiting = new HashSet<String>();
    private final Set<Material> triggers = EnumSet.noneOf(Material.class);
    private boolean stopFlow;
    private double throwback;
    private boolean spawnOnJoin;
    private File portalsFile;

    @Override
    public void onEnable() {
        getConfig().options().copyDefaults(true);
        saveConfig();
        for (String name : getConfig().getStringList("trigger-blocks")) {
            Material material = Material.matchMaterial(name);
            if (material == null) getLogger().warning("Unknown trigger block in config.yml: " + name);
            else triggers.add(material);
        }
        stopFlow = getConfig().getBoolean("stop-flow", true);
        throwback = getConfig().getDouble("throwback", 0.7);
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
            if (portalAt(player.getLocation()) != null) waiting.add(player.getName());
            if (player.getListeningPluginChannels().contains(CHANNEL)) message(player, "guard");
        }
        getLogger().info(portals.size() + " portal(s)");
    }

    // ---- permission for /server ------------------------------------------------------------

    /** Chronus registers its channel for the player: tell it this server checks /server. */
    @EventHandler
    public void onRegister(PlayerRegisterChannelEvent event) {
        if (CHANNEL.equals(event.getChannel())) message(event.getPlayer(), "guard");
    }

    /** "check &lt;line&gt;" from Chronus: a /server line, carried out only with chronus.server. */
    private void check(Player player, byte[] message) {
        String data;
        try {
            data = new String(message, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
        if (!data.startsWith("check ")) return;
        if (player.hasPermission("chronus.server")) {
            message(player, "run " + data.substring(6));
        } else {
            player.sendMessage(ChatColor.RED + "You don't have permission to use /server.");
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

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom(), to = event.getTo();
        if (to == null || (from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY()
                && from.getBlockZ() == to.getBlockZ() && from.getWorld() == to.getWorld())) {
            return;
        }
        Player player = event.getPlayer();
        Portal portal = portalAt(to);
        if (portal == null) {
            waiting.remove(player.getName());
            return;
        }
        if (!waiting.add(player.getName())) return;
        send(player, portal, from.toVector().subtract(to.toVector()));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        final Player player = event.getPlayer();
        if (portalAt(player.getLocation()) != null) waiting.add(player.getName());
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
        waiting.remove(event.getPlayer().getName());
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent event) {
        if (stopFlow && inPortal(event.getBlock())) event.setCancelled(true);
    }

    private void send(final Player player, final Portal portal, Vector back) {
        if (!player.getListeningPluginChannels().contains(CHANNEL)) {
            player.sendMessage(ChatColor.RED + "This portal only works through the Chronus proxy.");
            getLogger().warning(player.getName() + " went into portal " + portal.name
                    + ", but is not connected through Chronus");
        } else {
            try {
                player.sendPluginMessage(this, CHANNEL, ("connect " + portal.server).getBytes("UTF-8"));
            } catch (UnsupportedEncodingException e) {
                throw new AssertionError(e);
            }
        }
        if (throwback <= 0) return;
        // Still here a second later: the switch failed (Chronus told the player why). Push them
        // back the way they came, out of the portal.
        back.setY(0);
        if (back.lengthSquared() == 0) return;
        final Vector push = back.normalize().multiply(throwback).setY(0.3);
        getServer().getScheduler().scheduleSyncDelayedTask(this, new Runnable() {
            public void run() {
                if (player.isOnline() && portalAt(player.getLocation()) == portal) player.setVelocity(push);
            }
        }, 20L);
    }

    /** The portal whose trigger block a player at this spot stands in (feet or head), or null. */
    private Portal portalAt(Location location) {
        Block feet = location.getBlock();
        Portal portal = triggerPortal(feet);
        return portal != null ? portal : triggerPortal(feet.getRelative(BlockFace.UP));
    }

    private Portal triggerPortal(Block block) {
        if (!triggers.contains(block.getType())) return null;
        for (Portal portal : portals.values()) {
            if (portal.contains(block)) return portal;
        }
        return null;
    }

    private boolean inPortal(Block block) {
        for (Portal portal : portals.values()) {
            if (portal.contains(block)) return true;
        }
        return false;
    }

    // ---- commands --------------------------------------------------------------------------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase() : "";
        if (sub.equals("create") && (args.length == 3 || args.length == 10)) {
            create(sender, args);
        } else if (sub.equals("remove") && args.length == 2) {
            Portal removed = portals.remove(args[1].toLowerCase());
            if (removed == null) {
                sender.sendMessage(ChatColor.RED + "No portal named " + args[1] + ".");
            } else {
                save();
                sender.sendMessage(ChatColor.GREEN + "Portal " + removed.name + " removed.");
            }
        } else if (sub.equals("list") && args.length == 1) {
            if (portals.isEmpty()) sender.sendMessage("No portals yet.");
            for (Portal portal : portals.values()) {
                sender.sendMessage(portal.name + " -> " + portal.server + "  (" + portal.world + " "
                        + portal.corners() + ")");
            }
        } else {
            sender.sendMessage("/" + label + " create <name> <server>   (inside a WorldEdit selection)");
            sender.sendMessage("/" + label + " create <name> <server> <world> <x1> <y1> <z1> <x2> <y2> <z2>");
            sender.sendMessage("/" + label + " remove <name>");
            sender.sendMessage("/" + label + " list");
        }
        return true;
    }

    private void create(CommandSender sender, String[] args) {
        String name = args[1].toLowerCase(), server = args[2];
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
        boolean replaced = portals.put(name, portal) != null;
        save();
        sender.sendMessage(ChatColor.GREEN + "Portal " + name + (replaced ? " replaced" : " made") + ": "
                + portal.corners() + " -> " + server + ". Fill it with water (or another trigger block).");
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
        YamlConfiguration file = YamlConfiguration.loadConfiguration(portalsFile);
        for (String name : file.getKeys(false)) {
            String server = file.getString(name + ".server");
            String world = file.getString(name + ".world");
            int[] min = corner(file.getString(name + ".min"));
            int[] max = corner(file.getString(name + ".max"));
            if (server == null || world == null || min == null || max == null) {
                getLogger().warning("Portal " + name + " in portals.yml is incomplete; skipped");
                continue;
            }
            portals.put(name.toLowerCase(), new Portal(name.toLowerCase(), server, world,
                    min[0], min[1], min[2], max[0], max[1], max[2]));
        }
    }

    private static int[] corner(String text) {
        if (text == null) return null;
        String[] parts = text.split(",");
        if (parts.length != 3) return null;
        try {
            return new int[] {Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()),
                    Integer.parseInt(parts[2].trim())};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void save() {
        YamlConfiguration file = new YamlConfiguration();
        for (Portal portal : portals.values()) {
            file.set(portal.name + ".server", portal.server);
            file.set(portal.name + ".world", portal.world);
            file.set(portal.name + ".min", portal.minX + "," + portal.minY + "," + portal.minZ);
            file.set(portal.name + ".max", portal.maxX + "," + portal.maxY + "," + portal.maxZ);
        }
        try {
            file.save(portalsFile);
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Could not save " + portalsFile, e);
        }
    }
}
