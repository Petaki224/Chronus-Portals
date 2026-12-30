package chronus.portals;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CheckTest {

    @Test
    void serverListIsRun() {
        assertEquals("run /server", Check.parse("check /server").run);
    }

    @Test
    void serverNameIsRunInLowerCase() {
        Check check = Check.parse("check /SERVER Tekkit");
        assertEquals("run /server tekkit", check.run);
        assertNull(check.error);
    }

    @Test
    void tooManyWordsIsUsage() {
        Check check = Check.parse("check /server a b");
        assertNull(check.run);
        assertTrue(check.error.startsWith("Usage"));
    }

    @Test
    void nameChronusCannotHaveIsNoServer() {
        Check check = Check.parse("check /server bad.name");
        assertNull(check.run);
        assertNotNull(check.error);
    }

    @Test
    void longNameIsCutInTheMessage() {
        Check check = Check.parse("check /server " + repeat('x', 60));
        assertTrue(check.error.length() < 60, check.error);
    }

    @Test
    void otherMessagesAreIgnored() {
        assertNull(Check.parse("check /hub"));
        assertNull(Check.parse("check /op Steve"));
        assertNull(Check.parse("guard"));
        assertNull(Check.parse("run /server hub"));
        assertNull(Check.parse("check"));
    }

    @Test
    void overlongMessageIsIgnored() {
        assertNull(Check.parse("check /server " + repeat('x', Check.MAX_LENGTH)));
    }

    @Test
    void names() {
        assertTrue(Names.portal("tekkit_2-a"));
        assertFalse(Names.portal("a.b"));
        assertFalse(Names.portal(""));
        assertFalse(Names.portal("Upper"));
        assertFalse(Names.portal(repeat('a', 33)));
        assertTrue(Names.server(repeat('a', 16)));
        assertFalse(Names.server(repeat('a', 17)));
        assertFalse(Names.server("a b"));
        assertFalse(Names.server(null));
    }

    @Test
    void cooldowns() {
        Cooldowns c = new Cooldowns(1000);
        assertTrue(c.ready("Steve", 0));
        assertFalse(c.ready("Steve", 999));
        assertTrue(c.ready("Alex", 999));
        assertTrue(c.ready("Steve", 1000));
        c.remove("Steve");
        assertTrue(c.ready("Steve", 1001));
    }

    private static String repeat(char c, int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(c);
        return b.toString();
    }
}
