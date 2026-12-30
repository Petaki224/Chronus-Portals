package chronus.portals;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import chronus.portals.Fakes.FakeWorld;

class WalkerTest {

    private FakeWorld hub;
    private PortalLookup lookup;
    private Walker walker;
    private Portal portal;
    /** Where the server has the player. */
    private final Location[] at = new Location[1];
    private Player steve;

    @BeforeEach
    void setUp() {
        hub = new FakeWorld("hub");
        lookup = new PortalLookup();
        lookup.triggers.add(Material.WATER);
        lookup.triggers.add(Material.STATIONARY_WATER);
        // A portal of 3 x 3 x 1 at x 10-12, y 64-66, z 0, filled with water.
        portal = new Portal("tekkit", "tekkit", "hub", 10, 64, 0, 12, 66, 0);
        lookup.put(portal.name, portal);
        for (int x = 10; x <= 12; x++) {
            for (int y = 64; y <= 66; y++) {
                hub.set(x, y, 0, Material.STATIONARY_WATER);
            }
        }
        walker = new Walker(lookup);
        at[0] = hub.at(8.5, 64, 0.5);
        steve = Fakes.player("Steve", at);
    }

    /** A step from where the server has the player to (x, y, z); the server then has them there. */
    private Portal step(double x, double y, double z, long now) {
        Location to = hub.at(x, y, z);
        Portal sent = walker.moved(steve, at[0], to, now);
        at[0] = to;
        return sent;
    }

    @Test
    void stepIntoPortalSendsOnce() {
        assertNull(step(9.5, 64, 0.5, 0));
        assertSame(portal, step(10.5, 64, 0.5, 100));
        // Walking on inside the portal does not send again.
        assertNull(step(11.5, 64, 0.5, 5000));
        assertNull(step(12.5, 64, 0.5, 6000));
    }

    @Test
    void stepOutAndInAgainSendsAgainAfterTheCooldown() {
        assertSame(portal, step(10.5, 64, 0.5, 0));
        assertNull(step(9.5, 64, 0.5, 3000));
        assertSame(portal, step(10.5, 64, 0.5, 3100));
    }

    @Test
    void inAndOutQuicklySendsOncePerCooldown() {
        assertSame(portal, step(10.5, 64, 0.5, 0));
        assertNull(step(9.5, 64, 0.5, 300));
        assertNull(step(10.5, 64, 0.5, 600)); // within 2 s
        assertNull(step(9.5, 64, 0.5, 900));
        assertNull(step(10.5, 64, 0.5, 1200));
        // Still inside after the cooldown: the next step in the portal sends.
        assertSame(portal, step(11.5, 64, 0.5, Walker.COOLDOWN_MILLIS + 100));
    }

    @Test
    void farAwayPositionFromTheClientIsIgnoredAndLoadsNothing() {
        at[0] = hub.at(100.5, 64, 100.5); // the server has the player far from the portal
        assertNull(walker.moved(steve, hub.at(100.5, 64, 100.5), hub.at(10.5, 64, 0.5), 0));
        assertTrue(hub.fetched.isEmpty(), "fetched " + hub.fetched);
    }

    @Test
    void positionsOutsideEveryPortalFetchNoBlock() {
        assertNull(step(5.5, 64, 5.5, 0));
        assertNull(step(-1.5, 64, 2.5, 100));
        assertTrue(hub.fetched.isEmpty(), "fetched " + hub.fetched);
    }

    @Test
    void portalInAnUnloadedChunkFetchesNoBlock() {
        hub.unloaded.add("0,0");
        assertNull(step(10.5, 64, 0.5, 0));
        assertTrue(hub.fetched.isEmpty(), "fetched " + hub.fetched);
    }

    @Test
    void emptyPortalSendsNobody() {
        for (int x = 10; x <= 12; x++) {
            for (int y = 64; y <= 66; y++) {
                hub.set(x, y, 0, Material.AIR);
            }
        }
        assertNull(step(10.5, 64, 0.5, 0));
    }

    @Test
    void waterAtHeadHeightSends() {
        hub.set(10, 64, 0, Material.AIR);
        assertSame(portal, step(10.5, 64, 0.5, 0)); // feet in air, head in water at y 65
    }

    @Test
    void otherWorldWithTheSameCoordinatesSendsNobody() {
        FakeWorld nether = new FakeWorld("hub_nether");
        nether.set(10, 64, 0, Material.STATIONARY_WATER);
        at[0] = nether.at(9.5, 64, 0.5);
        assertNull(walker.moved(steve, at[0], nether.at(10.5, 64, 0.5), 0));
    }

    @Test
    void joinInsideThePortalWaitsUntilSteppedOut() {
        at[0] = hub.at(10.5, 64, 0.5);
        walker.joined(steve);
        assertNull(step(11.5, 64, 0.5, 0));
        assertNull(step(9.5, 64, 0.5, 100));
        assertSame(portal, step(10.5, 64, 0.5, 200));
    }

    @Test
    void quitForgetsThePlayer() {
        at[0] = hub.at(10.5, 64, 0.5);
        walker.joined(steve);
        walker.quit("Steve");
        assertSame(portal, step(11.5, 64, 0.5, 0));
    }

    @Test
    void moveWithinOneBlockIsNoStep() {
        at[0] = hub.at(9.1, 64, 0.5);
        assertNull(step(9.9, 64, 0.5, 0));
        assertEquals(0, hub.fetched.size());
    }
}
