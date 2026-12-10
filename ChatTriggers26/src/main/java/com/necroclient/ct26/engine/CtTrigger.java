package com.necroclient.ct26.engine;

import org.mozilla.javascript.Function;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ChatTriggers-compatible Trigger object supporting fluent chaining:
 *   register("chat", (player, msg) => { ... }).setCriteria("${player}: ${msg}")
 *   register("step", () => { ... }).setFps(2)
 *   register("command", (arg) => { ... }).setName("mycmd")
 */
public final class CtTrigger {
    public final String type;
    public final Function callback;
    private boolean registered = true;

    // Chat criteria matching
    private String rawCriteria = null;
    private Pattern criteriaPattern = null;

    // Step timing
    private long intervalMs = 1000L;
    private long lastFireMs = 0L;

    // Command metadata
    private String commandName = null;
    private final List<String> aliases = new ArrayList<>();

    public CtTrigger(String type, Function callback) {
        this.type = type.toLowerCase(Locale.ROOT);
        this.callback = callback;
    }

    public CtTrigger setCriteria(String criteria) {
        this.rawCriteria = criteria;
        if (criteria == null || criteria.isEmpty()) {
            this.criteriaPattern = null;
            return this;
        }
        // Convert CTJS criteria syntax (${var}, ${*}) into regex capture groups
        StringBuilder regex = new StringBuilder("^");
        int i = 0;
        while (i < criteria.length()) {
            if (criteria.startsWith("${", i)) {
                int end = criteria.indexOf('}', i + 2);
                if (end > i) {
                    String token = criteria.substring(i + 2, end);
                    if ("*".equals(token)) {
                        regex.append(".*?");
                    } else {
                        regex.append("(.*?)");
                    }
                    i = end + 1;
                    continue;
                }
            }
            char ch = criteria.charAt(i);
            if ("\\.[]{}()*+-?^$|".indexOf(ch) >= 0) {
                regex.append('\\');
            }
            regex.append(ch);
            i++;
        }
        regex.append("$");
        this.criteriaPattern = Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE);
        return this;
    }

    public CtTrigger setContains() {
        if (rawCriteria != null && !rawCriteria.isEmpty()) {
            this.criteriaPattern = Pattern.compile(Pattern.quote(rawCriteria), Pattern.CASE_INSENSITIVE);
        }
        return this;
    }

    public CtTrigger setFps(double fps) {
        if (fps > 0.0) {
            this.intervalMs = Math.max(10L, Math.round(1000.0 / fps));
        }
        return this;
    }

    public CtTrigger setDelay(double seconds) {
        if (seconds > 0.0) {
            this.intervalMs = Math.max(50L, Math.round(seconds * 1000.0));
        }
        return this;
    }

    public CtTrigger setName(String name) {
        this.commandName = name == null ? null : name.trim().toLowerCase(Locale.ROOT);
        return this;
    }

    public CtTrigger setAliases(String... names) {
        if (names != null) {
            for (String n : names) {
                if (n != null && !n.isBlank()) {
                    aliases.add(n.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        return this;
    }

    public CtTrigger register() {
        this.registered = true;
        return this;
    }

    public CtTrigger unregister() {
        this.registered = false;
        return this;
    }

    public boolean isRegistered() {
        return registered;
    }

    public String getCommandName() {
        return commandName;
    }

    public List<String> getAliases() {
        return aliases;
    }

    public boolean shouldStepFire(long nowMs) {
        if (nowMs - lastFireMs >= intervalMs) {
            lastFireMs = nowMs;
            return true;
        }
        return false;
    }

    /**
     * Matches chat message against criteria (if any). Returns captured args or null if no match.
     */
    public Object[] matchChat(String cleanMsg, String formattedMsg, CtEvent event) {
        if (criteriaPattern == null) {
            return new Object[]{event};
        }
        Matcher m = criteriaPattern.matcher(cleanMsg);
        if (!m.find()) {
            m = criteriaPattern.matcher(formattedMsg);
            if (!m.find()) {
                return null;
            }
        }
        int groups = m.groupCount();
        Object[] args = new Object[groups + 1];
        for (int g = 1; g <= groups; g++) {
            args[g - 1] = m.group(g);
        }
        args[groups] = event;
        return args;
    }

    public static final class CtEvent {
        public boolean cancelled = false;
        public final String message;

        public CtEvent(String message) {
            this.message = message;
        }

        public void cancel() {
            this.cancelled = true;
        }
    }
}
