package com.bergerkiller.bukkit.coasters.fabric;

import org.bukkit.plugin.java.JavaPlugin;

import com.bergerkiller.bukkit.coasters.TCCoasters;
import com.bergerkiller.bukkit.tc.fabric.TrainCartsAddon;

/** Entrypoint of the mod. TrainCarts loads and enables the plugin when the server starts. */
public final class TCCoastersMod implements TrainCartsAddon {
    @Override
    public JavaPlugin createPlugin() {
        return new TCCoasters();
    }
}
