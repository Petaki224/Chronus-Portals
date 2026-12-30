package chronus.portals;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerMoveEvent;
import org.junit.jupiter.api.Test;

class ChronusPortalsTest {

    /** A move another plugin cancelled (a freeze, a jail) must not reach the portal. */
    @Test
    void moveHandlerRunsLastAndSkipsCancelledMoves() throws Exception {
        EventHandler handler = ChronusPortals.class.getMethod("onMove", PlayerMoveEvent.class)
                .getAnnotation(EventHandler.class);
        assertEquals(EventPriority.MONITOR, handler.priority());
        assertTrue(handler.ignoreCancelled());
    }

    @Test
    void throwbackRange() {
        assertTrue(ChronusPortals.validThrowback(0));
        assertTrue(ChronusPortals.validThrowback(ChronusPortals.THROWBACK_DEFAULT));
        assertTrue(ChronusPortals.validThrowback(ChronusPortals.THROWBACK_MAX));
        assertFalse(ChronusPortals.validThrowback(-0.1));
        assertFalse(ChronusPortals.validThrowback(4.1));
        assertFalse(ChronusPortals.validThrowback(Double.NaN));
        assertFalse(ChronusPortals.validThrowback(Double.POSITIVE_INFINITY));
    }

    /** plugin.yml carries the version from pom.xml (Maven fills it in). */
    @Test
    void pluginYmlVersion() {
        InputStream in = ChronusPortals.class.getResourceAsStream("/plugin.yml");
        String yml = new Scanner(in, StandardCharsets.UTF_8.name()).useDelimiter("\\A").next();
        assertTrue(yml.contains("version: " + System.getProperty("project.version")), yml);
    }
}
