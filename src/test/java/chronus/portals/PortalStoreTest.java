package chronus.portals;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PortalStoreTest {

    @TempDir
    File dir;

    private File file() {
        return new File(dir, "portals.yml");
    }

    private void write(String text) throws IOException {
        Files.write(file().toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    private String read(File f) throws IOException {
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
    }

    @Test
    void noFileIsNoPortalsAndNoProblem() {
        PortalStore.Loaded loaded = PortalStore.load(file());
        assertTrue(loaded.portals.isEmpty());
        assertTrue(loaded.problems.isEmpty());
    }

    @Test
    void saveAndLoadAgain() throws IOException {
        PortalStore.save(file(), Arrays.asList(
                new Portal("tekkit", "tekkit", "world", 12, 66, 0, 10, 64, 0),
                new Portal("survival", "survival", "world", -3, 70, -3, -1, 72, -3)));
        PortalStore.Loaded loaded = PortalStore.load(file());
        assertTrue(loaded.problems.isEmpty(), loaded.problems.toString());
        assertEquals(Arrays.asList("tekkit", "survival"), Arrays.asList(loaded.portals.keySet().toArray()));
        Portal tekkit = loaded.portals.get("tekkit");
        assertEquals("tekkit", tekkit.server);
        assertEquals("world", tekkit.world);
        assertEquals("10,64,0 to 12,66,0", tekkit.corners());
    }

    @Test
    void secondSaveKeepsTheFirstAsBackupAndLeavesNoTemporaryFile() throws IOException {
        PortalStore.save(file(), Arrays.asList(new Portal("a", "hub", "world", 0, 0, 0, 1, 1, 1)));
        String first = read(file());
        PortalStore.save(file(), Arrays.asList(new Portal("b", "hub", "world", 0, 0, 0, 1, 1, 1)));
        assertEquals(first, read(new File(dir, "portals.yml.bak")));
        assertTrue(read(file()).contains("b:"));
        assertFalse(new File(dir, "portals.yml.tmp").exists());
    }

    @Test
    void brokenYamlIsAProblemAndGivesNoPortals() throws IOException {
        write("tekkit:\n  server: tekkit\n world: [unclosed\n");
        PortalStore.Loaded loaded = PortalStore.load(file());
        assertTrue(loaded.portals.isEmpty());
        assertEquals(1, loaded.problems.size(), loaded.problems.toString());
        assertTrue(loaded.problems.get(0).contains("cannot be read"));
        assertFalse(loaded.problems.get(0).contains("\n"), "one line, for chat: " + loaded.problems.get(0));
    }

    @Test
    void incompletePortalIsAProblemButTheOthersLoad() throws IOException {
        write("tekkit:\n  server: tekkit\n  world: world\n  min: 10,64,0\n  max: 12,66,0\n"
                + "broken:\n  server: hub\n  world: world\n");
        PortalStore.Loaded loaded = PortalStore.load(file());
        assertEquals(Arrays.asList("tekkit"), Arrays.asList(loaded.portals.keySet().toArray()));
        assertEquals(1, loaded.problems.size());
        assertTrue(loaded.problems.get(0).contains("broken"));
    }

    @Test
    void dottedNameFromAnOldVersionIsAProblem() throws IOException {
        // 0.1.0 saved "a.b" as a nested path: a -> b -> server, ...
        write("a:\n  b:\n    server: hub\n    world: world\n    min: 0,0,0\n    max: 1,1,1\n");
        PortalStore.Loaded loaded = PortalStore.load(file());
        assertTrue(loaded.portals.isEmpty());
        assertEquals(1, loaded.problems.size());
    }

    @Test
    void serverNameIsLowerCasedAndCheckedLikeChronus() throws IOException {
        write("tekkit:\n  server: Tekkit\n  world: world\n  min: 0,0,0\n  max: 1,1,1\n"
                + "bad:\n  server: my.server\n  world: world\n  min: 0,0,0\n  max: 1,1,1\n");
        PortalStore.Loaded loaded = PortalStore.load(file());
        assertEquals("tekkit", loaded.portals.get("tekkit").server);
        assertFalse(loaded.portals.containsKey("bad"));
        assertEquals(1, loaded.problems.size());
    }

    @Test
    void sameNameTwiceIsAProblem() throws IOException {
        write("hub:\n  server: hub\n  world: world\n  min: 0,0,0\n  max: 1,1,1\n"
                + "HUB:\n  server: hub\n  world: world\n  min: 5,5,5\n  max: 6,6,6\n");
        PortalStore.Loaded loaded = PortalStore.load(file());
        assertEquals(1, loaded.portals.size());
        assertEquals(1, loaded.problems.size());
    }
}
