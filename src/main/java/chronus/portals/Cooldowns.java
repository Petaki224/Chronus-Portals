package chronus.portals;

import java.util.HashMap;
import java.util.Map;

/** When each player last did something, to let them do it again only after a gap. */
final class Cooldowns {

    private final long gapMillis;
    private final Map<String, Long> last = new HashMap<String, Long>();

    Cooldowns(long gapMillis) {
        this.gapMillis = gapMillis;
    }

    /**
     * Whether the player may do it now ({@code now} in milliseconds, from a steady clock). If so,
     * the gap starts again from now.
     */
    boolean ready(String player, long now) {
        Long before = last.get(player);
        if (before != null && now - before < gapMillis) {
            return false;
        }
        last.put(player, now);
        return true;
    }

    void remove(String player) {
        last.remove(player);
    }

    void clear() {
        last.clear();
    }
}
