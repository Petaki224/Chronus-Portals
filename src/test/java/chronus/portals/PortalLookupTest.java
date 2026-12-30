package chronus.portals;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.Material;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import chronus.portals.Fakes.FakeWorld;

/** The index per world and chunk must find exactly what comparing every portal finds. */
class PortalLookupTest {

    private FakeWorld hub;
    private FakeWorld other;
    private PortalLookup lookup;

    @BeforeEach
    void setUp() {
        hub = new FakeWorld("hub");
        other = new FakeWorld("other");
        lookup = new PortalLookup();
        lookup.triggers.add(Material.STATIONARY_WATER);
    }

    private boolean in(FakeWorld world, int x, int y, int z) {
        return lookup.inPortal(Fakes.block(world, x, y, z));
    }

    @Test
    void portalOverChunkBordersAndNegativeCoordinates() {
        // x -17 to 16 crosses chunks -2, -1, 0 and 1; z -1 to 0 crosses chunks -1 and 0.
        lookup.put("p", new Portal("p", "tekkit", "hub", 16, 60, 0, -17, 62, -1));
        for (int x = -17; x <= 16; x++) {
            assertTrue(in(hub, x, 61, -1), "x " + x);
            assertTrue(in(hub, x, 61, 0), "x " + x);
        }
        assertFalse(in(hub, -18, 61, 0));
        assertFalse(in(hub, 17, 61, 0));
        assertFalse(in(hub, 0, 63, 0));
        assertFalse(in(hub, 0, 59, 0));
        assertFalse(in(hub, 0, 61, 1));
        assertFalse(in(hub, 0, 61, -2));
        assertFalse(in(other, 0, 61, 0), "same spot, other world");
    }

    @Test
    void overlappingPortalsTheOldestCounts() {
        hub.set(5, 64, 5, Material.STATIONARY_WATER);
        Portal older = new Portal("older", "a", "hub", 0, 60, 0, 10, 70, 10);
        Portal newer = new Portal("newer", "b", "hub", 5, 60, 5, 6, 70, 6);
        lookup.put(older.name, older);
        lookup.put(newer.name, newer);
        assertSame(older, lookup.at(hub.at(5.5, 64, 5.5)));
        lookup.remove("older");
        assertSame(newer, lookup.at(hub.at(5.5, 64, 5.5)));
    }

    @Test
    void hugePortalIsNotIndexedButStillFound() {
        // 2000 x 2000 chunks: far more than MAX_INDEXED_CHUNKS.
        Portal huge = new Portal("huge", "a", "hub", -16000, 0, -16000, 15999, 255, 15999);
        Portal small = new Portal("small", "b", "hub", 100, 60, 100, 101, 61, 101);
        lookup.put(small.name, small);
        lookup.put(huge.name, huge);
        hub.set(100, 60, 100, Material.STATIONARY_WATER);
        hub.set(-15000, 10, 12000, Material.STATIONARY_WATER);
        assertSame(small, lookup.at(hub.at(100.5, 60, 100.5)), "the small one is older");
        assertSame(huge, lookup.at(hub.at(-14999.5, 10, 12000.5)));
        assertFalse(in(hub, 16000, 10, 0));

        // The huge one first: then it is the oldest, also where the small one lies.
        lookup.clear();
        lookup.triggers.add(Material.STATIONARY_WATER);
        lookup.put(huge.name, huge);
        lookup.put(small.name, small);
        assertSame(huge, lookup.at(hub.at(100.5, 60, 100.5)));
    }

    @Test
    void replaceAndRemoveUpdateTheIndex() {
        lookup.put("p", new Portal("p", "a", "hub", 0, 60, 0, 2, 62, 2));
        assertTrue(in(hub, 1, 61, 1));
        Portal moved = new Portal("p", "a", "hub", 1000, 60, 1000, 1002, 62, 1002);
        assertEquals("p", lookup.put("p", moved).name);
        assertFalse(in(hub, 1, 61, 1), "the old place is gone");
        assertTrue(in(hub, 1001, 61, 1001));
        assertEquals(1, lookup.all().size());
        assertSame(moved, lookup.remove("p"));
        assertNull(lookup.remove("p"));
        assertFalse(in(hub, 1001, 61, 1001));
        assertTrue(lookup.all().isEmpty());
    }

    @Test
    void noBlockIsFetchedOutsideAPortal() {
        lookup.put("p", new Portal("p", "a", "hub", 0, 60, 0, 2, 62, 2));
        hub.unloaded.add("100,100");
        assertNull(lookup.at(hub.at(1600.5, 61, 1600.5)));
        assertNull(lookup.at(hub.at(1.5, 70, 1.5)));
        assertTrue(hub.fetched.isEmpty(), "fetched: " + hub.fetched);
    }
}
