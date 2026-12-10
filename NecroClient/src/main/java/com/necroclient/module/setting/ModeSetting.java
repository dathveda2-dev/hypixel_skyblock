package com.necroclient.module.setting;

import java.util.Arrays;
import java.util.List;

public class ModeSetting extends Setting<String> {
    private final List<String> modes;

    public ModeSetting(String name, String description, String defaultMode, String... modes) {
        super(name, description, defaultMode);
        this.modes = Arrays.asList(modes);
    }

    public List<String> getModes() {
        return modes;
    }

    public void cycle(int dir) {
        if (modes.isEmpty()) return;
        int idx = modes.indexOf(getValue());
        if (idx < 0) idx = 0;
        int next = (idx + dir + modes.size()) % modes.size();
        setValue(modes.get(next));
    }

    public boolean is(String mode) {
        return getValue().equalsIgnoreCase(mode);
    }
}
