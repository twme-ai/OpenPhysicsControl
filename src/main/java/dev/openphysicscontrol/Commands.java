package dev.openphysicscontrol;

import java.util.Locale;

/** Builds the commands that chat buttons run, so a click behaves exactly like typing the command. */
final class Commands {
    // The registered name rather than an alias, which another plugin could claim.
    private static final String ROOT = "/openphysics ";

    private Commands() {
    }

    static String world(boolean running, String world) {
        return ROOT + (running ? "on" : "off") + ' ' + world;
    }

    static String set(Rule rule, boolean enabled, String world) {
        return ROOT + "set " + rule.key() + ' ' + (enabled ? "on" : "off") + ' ' + world;
    }

    static String override(String subcommand, Rule rule, Enum<?> key, String state, String world) {
        return ROOT + subcommand + ' ' + rule.key() + ' ' + key.name().toLowerCase(Locale.ROOT)
            + ' ' + state + ' ' + world;
    }
}
