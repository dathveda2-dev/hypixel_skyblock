package com.necroclient.ct26;

import com.necroclient.api.NecroAddon;
import com.necroclient.api.NecroAddonRegistry;
import com.necroclient.ct26.engine.CtRuntime;
import com.necroclient.module.Module;
import com.necroclient.module.ModuleCategory;
import com.necroclient.module.setting.BoolSetting;

/**
 * NecroClient addon hook for ChatTriggers 26.2.
 * Automatically adds ChatTriggers & Anti-RAT Sandbox toggles to NecroClient's ESC ClickGUI.
 */
public final class NecroCtAddon implements NecroAddon {
    @Override
    public String getAddonId() {
        return "chattriggers26";
    }

    @Override
    public void onRegister(NecroAddonRegistry registry) {
        Module ctMod = registry.registerModule(new Module(
            "ChatTriggers",
            "Sandboxed CTJS 26.2 JavaScript scripting engine (/ct load)",
            ModuleCategory.CLIENT,
            true
        ));
        BoolSetting sandbox = ctMod.addSetting(new BoolSetting(
            "AntiRatSandbox",
            "Block arbitrary Java reflection, file escape & token access",
            true
        ));

        registry.registerTickListener(mc -> {
            ChatTriggers26Mod.setEnabled(ctMod.isEnabled());
            CtRuntime.getInstance().setSandboxEnabled(sandbox.getValue());
        });
    }
}
