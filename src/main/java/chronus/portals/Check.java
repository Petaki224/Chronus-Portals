package chronus.portals;

/**
 * A "check &lt;line&gt;" message from Chronus: a /server line the player typed, to be carried
 * out only if they have chronus.server. A client can send such messages itself, so only a
 * well-formed /server line is answered, and the answer is rebuilt from its parts.
 */
final class Check {

    /** Longest message taken; Chronus sends at most commands.max-length (default 100) characters. */
    static final int MAX_LENGTH = 256;

    /** The message to send back to Chronus ("run ..."), or null. */
    final String run;
    /** What to tell the player instead, or null. */
    final String error;

    private Check(String run, String error) {
        this.run = run;
        this.error = error;
    }

    /** The answer to a message on the Chronus channel, or null if it is no /server check. */
    static Check parse(String data) {
        if (data.length() > MAX_LENGTH || !data.startsWith("check ")) {
            return null;
        }
        String[] words = data.substring(6).trim().split("\\s+");
        if (!words[0].equalsIgnoreCase("/server")) {
            return null;
        }
        if (words.length == 1) {
            return new Check("run /server", null);
        }
        if (words.length > 2) {
            return new Check(null, "Usage: /server [name], /hub");
        }
        String server = words[1].toLowerCase();
        if (!Names.server(server)) {
            String shown = words[1].length() > 16 ? words[1].substring(0, 16) + "..." : words[1];
            return new Check(null, "There is no server called " + shown + ".");
        }
        return new Check("run /server " + server, null);
    }
}
