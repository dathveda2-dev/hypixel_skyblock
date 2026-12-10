package com.necroclient.api;

/**
 * Entrypoint interface for external NecroClient addons.
 * Addons declare this in fabric.mod.json under:
 *   "entrypoints": { "necroclient-addon": [ "your.pkg.YourAddon" ] }
 */
public interface NecroAddon {
    String getAddonId();

    void onRegister(NecroAddonRegistry registry);
}
