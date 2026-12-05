package dev.kubedvisual.extras;

import dev.kubedvisual.Extensions;

/** Server side entry point of the optional modules (Tags, Enchantments, World Gen). */
public final class ExtrasModule {
    private ExtrasModule() {}

    /** Called by Kubed Visual when this module is part of the jar. */
    public static void init() {
        Extensions.addServer((action, player, server, id, data) ->
                TagServer.handle(action, player, server, id, data) || DataServer.handle(action, player, server, id, data));
    }
}
