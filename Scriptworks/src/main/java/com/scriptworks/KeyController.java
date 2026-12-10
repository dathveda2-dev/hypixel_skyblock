package com.scriptworks;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import java.util.Locale;

public class KeyController {
    public static KeyMapping getKeyMapping(Minecraft client, String keyName) {
        if (client == null || client.options == null) {
            return null;
        }

        switch (keyName.trim().toLowerCase(Locale.ROOT)) {
            case "forward":
            case "up":
            case "w":
                return client.options.keyUp;
            case "back":
            case "backward":
            case "down":
            case "s":
                return client.options.keyDown;
            case "left":
            case "a":
                return client.options.keyLeft;
            case "right":
            case "d":
                return client.options.keyRight;
            case "jump":
            case "space":
                return client.options.keyJump;
            case "sneak":
            case "shift":
                return client.options.keyShift;
            case "sprint":
            case "ctrl":
                return client.options.keySprint;
            case "attack":
            case "click":
            case "leftclick":
            case "lclick":
                return client.options.keyAttack;
            case "use":
            case "rightclick":
            case "rclick":
                return client.options.keyUse;
            default:
                return null;
        }
    }

    public static void setKey(Minecraft client, String keyName, boolean pressed) {
        KeyMapping km = getKeyMapping(client, keyName);
        if (km != null) {
            km.setDown(pressed);
        }
    }

    public static void releaseAll(Minecraft client) {
        if (client == null || client.options == null) {
            return;
        }
        client.options.keyUp.setDown(false);
        client.options.keyDown.setDown(false);
        client.options.keyLeft.setDown(false);
        client.options.keyRight.setDown(false);
        client.options.keyJump.setDown(false);
        client.options.keyShift.setDown(false);
        client.options.keySprint.setDown(false);
        client.options.keyAttack.setDown(false);
        client.options.keyUse.setDown(false);
    }
}
