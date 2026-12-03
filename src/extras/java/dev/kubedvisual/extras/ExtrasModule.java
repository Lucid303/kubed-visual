package dev.kubedvisual.extras;

import dev.kubedvisual.Extensions;

/** Server side entry point of the optional modules (Tag Forge, Enchantment Forge, World Gen Forge). */
public final class ExtrasModule {
    private ExtrasModule() {}

    /** Called by Kubed Visual when this module is part of the jar. */
    public static void init() {
        Extensions.addServer((action, player, server, id, data) ->
                TagServer.handle(action, player, server, id, data) || DataServer.handle(action, player, server, id, data));
    }
}
