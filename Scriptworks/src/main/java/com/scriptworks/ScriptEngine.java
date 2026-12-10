package com.scriptworks;

import com.mojang.blaze3d.systems.RenderSystem;
import com.scriptworks.pathfinding.AStarPathfinder;
import com.scriptworks.skyblock.DwarvenHelper;
import com.scriptworks.skyblock.PestHelper;
import com.scriptworks.skyblock.SkyHanniBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.BlockDestructionProgress;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.luaj.vm2.*;
import org.luaj.vm2.lib.OneArgFunction;
import org.luaj.vm2.lib.TwoArgFunction;
import org.luaj.vm2.lib.VarArgFunction;
import org.luaj.vm2.lib.ZeroArgFunction;
import org.luaj.vm2.lib.jse.JsePlatform;

import java.util.*;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class ScriptEngine {
    private final Random random = new Random();
    private final HumanCamera humanCamera = new HumanCamera();
    private final Map<String, Long> timedReleases = new HashMap<>();
    private final Set<String> activeDirections = new HashSet<>();

    // Lua Execution & Thread State
    private Globals globals;
    private volatile Thread scriptWorkerThread = null;
    private final Object luaLock = new Object();
    private volatile boolean isRunning = false;

    // Reactive event listeners registered via bot.on(...)
    private final List<LuaValue> standingOnCallbacks = new ArrayList<>();
    private final List<LuaValue> lookingAtCallbacks = new ArrayList<>();
    private final List<LuaValue> stuckCallbacks = new ArrayList<>();
    private final List<LuaValue> fallingCallbacks = new ArrayList<>();
    private final List<LuaValue> stopCallbacks = new ArrayList<>();
    private final Set<Identifier> scriptedBlocks = new LinkedHashSet<>();

    // Mining & Stuck Watchdog tracking
    private volatile BlockPos lockedMiningPos = null;
    private volatile Identifier lockedMiningBlockId = null;
    private volatile long miningStartTime = 0;
    private volatile int lastBreakStage = -1;
    private volatile long lastStageChangeTime = 0;
    private volatile boolean isMiningStuck = false;
    private volatile long stuckResetUntil = 0;
    private volatile int consecutiveStuckCount = 0;
    private final Map<BlockPos, Long> temporaryBlacklist = new HashMap<>();

    // Titanium transformation tracking
    private volatile boolean lastBlockTurnedToTitanium = false;
    private volatile BlockPos lastTitaniumSpawnPos = null;
    private volatile long lastTitaniumSpawnTime = 0;

    // Movement stall tracking (for lane turns and boundary detection)
    private double lastStallX = Double.NaN;
    private double lastStallZ = Double.NaN;
    private volatile int consecutiveStalledTicks = 0;

    public void updateStallTracking(Minecraft client) {
        if (client == null || client.player == null) return;
        double cx = client.player.getX();
        double cz = client.player.getZ();
        if (Double.isNaN(lastStallX) || Double.isNaN(lastStallZ)) {
            lastStallX = cx;
            lastStallZ = cz;
            consecutiveStalledTicks = 0;
            return;
        }
        double dx = cx - lastStallX;
        double dz = cz - lastStallZ;
        lastStallX = cx;
        lastStallZ = cz;
        if (dx * dx + dz * dz < 0.0006) {
            consecutiveStalledTicks++;
        } else {
            consecutiveStalledTicks = 0;
        }
    }

    public HumanCamera getHumanCamera() {
        return humanCamera;
    }

    public BlockPos getLockedMiningPos() {
        return lockedMiningPos;
    }

    public boolean isCurrentTargetTitanium() {
        return isTitaniumBlock(lockedMiningBlockId);
    }

    public static boolean isTitaniumBlock(Identifier id) {
        if (id == null) return false;
        String p = id.getPath().toLowerCase(Locale.ROOT);
        return p.contains("diorite");
    }

    public static boolean isMithrilBlock(Identifier id) {
        if (id == null) return false;
        String p = id.getPath().toLowerCase(Locale.ROOT);
        return p.contains("prismarine") || p.contains("terracotta") || p.contains("wool");
    }

    /**
     * Executes a task on the Minecraft Game/Render Thread and returns its result synchronously.
     * Prevents any "Rendersystem called from wrong thread" exceptions.
     */
    public <T> T callOnRenderThread(Callable<T> task) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) return null;
        if (client.isSameThread()) {
            try {
                return task.call();
            } catch (Exception e) {
                return null;
            }
        }

        CompletableFuture<T> future = new CompletableFuture<>();
        client.execute(() -> {
            try {
                future.complete(task.call());
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });

        try {
            return future.get(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Dispatches a Runnable to the Minecraft Game/Render Thread asynchronously or immediately if already on it.
     */
    public void runOnRenderThread(Runnable task) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        if (client.isSameThread()) {
            task.run();
        } else {
            client.execute(task);
        }
    }

    public synchronized void compileAndLoad(String script) {
        Minecraft client = Minecraft.getInstance();
        reset(client);

        if (script == null || script.trim().isEmpty()) {
            return;
        }

        final String scriptToRun = script;
        isRunning = true;

        scriptWorkerThread = new Thread(() -> runScript(scriptToRun), "Scriptworks-Worker");
        scriptWorkerThread.setDaemon(true);
        scriptWorkerThread.start();
    }

    private void runScript(String script) {
        Minecraft client = Minecraft.getInstance();
        Thread currentWorker = Thread.currentThread();

        try {
            globals = JsePlatform.standardGlobals();
            setupLuaEnvironment(globals);

            LuaValue chunk = globals.load(script, "script");

            synchronized (luaLock) {
                chunk.call();

                // If reactive listeners were registered (e.g. Garden_Farming with bot.on),
                // keep the script thread alive while the bot is active.
                while (isRunning && currentWorker == scriptWorkerThread && hasActiveCallbacks()) {
                    try {
                        luaLock.wait(500);
                    } catch (InterruptedException e) {
                        break;
                    }
                }
            }
        } catch (LuaError le) {
            le.printStackTrace();
            if (le.getCause() != null) {
                le.getCause().printStackTrace();
            }
            if (isRunning && currentWorker == scriptWorkerThread && !Thread.currentThread().isInterrupted()) {
                String errMsg = le.getMessage();
                if (errMsg != null && !errMsg.contains("interrupted")) {
                    runOnRenderThread(() -> {
                        if (client != null && client.player != null) {
                            client.player.sendSystemMessage(
                                Component.literal("§c[Scriptworks] Lua Runtime Error: " + errMsg));
                        }
                    });
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
            if (isRunning && currentWorker == scriptWorkerThread && !Thread.currentThread().isInterrupted()) {
                runOnRenderThread(() -> {
                    if (client != null && client.player != null) {
                        client.player.sendSystemMessage(
                            Component.literal("§c[Scriptworks] Error: " + e.getMessage()));
                    }
                });
            }
        } finally {
            if (currentWorker == scriptWorkerThread) {
                isRunning = false;
                scriptWorkerThread = null;
                runOnRenderThread(() -> {
                    KeyController.releaseAll(Minecraft.getInstance());
                    timedReleases.clear();
                    activeDirections.clear();
                });
            }
        }
    }

    private boolean hasActiveCallbacks() {
        return !standingOnCallbacks.isEmpty() || !lookingAtCallbacks.isEmpty()
            || !stuckCallbacks.isEmpty() || !fallingCallbacks.isEmpty();
    }

    private void setupLuaEnvironment(Globals g) {
        // 1. Global wait(ms) / sleep(ms) pauses worker thread cleanly without blocking Minecraft Render thread
        VarArgFunction waitFunc = new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                long ms = (long) (args.arg1().isnumber() ? args.arg1().todouble() : 50.0);
                if (ms > 0 && isRunning) {
                    synchronized (luaLock) {
                        try {
                            luaLock.wait(ms);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    }
                }
                return LuaValue.NONE;
            }
        };
        g.set("wait", waitFunc);
        g.set("sleep", waitFunc);

        // 2. Global print(...) / log(...) outputs safely to in-game chat
        VarArgFunction printFunc = new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                StringBuilder sb = new StringBuilder();
                int n = args.narg();
                for (int i = 1; i <= n; i++) {
                    sb.append(args.arg(i).tojstring());
                    if (i < n) sb.append(" ");
                }
                final String text = sb.toString();
                runOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    if (client != null && client.player != null) {
                        client.player.sendSystemMessage(Component.literal("§d[Scriptworks] §f" + text));
                    }
                });
                return LuaValue.NONE;
            }
        };
        g.set("print", printFunc);
        g.set("log", printFunc);

        // 3. Global chat(msg) / say(msg) sends command or chat message
        OneArgFunction chatFunc = new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue arg) {
                final String msg = arg.tojstring();
                runOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    if (client != null && client.player != null && client.player.connection != null && !msg.isEmpty()) {
                        if (msg.startsWith("/")) {
                            client.player.connection.sendCommand(msg.substring(1));
                        } else {
                            client.player.connection.sendChat(msg);
                        }
                    }
                });
                return LuaValue.NONE;
            }
        };
        g.set("chat", chatFunc);
        g.set("say", chatFunc);

        // 4. Comprehensive `bot` module table
        LuaTable bot = new LuaTable();

        // bot.isRunning()
        bot.set("isRunning", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(isRunning);
            }
        });

        // bot.stop(reason)
        bot.set("stop", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue arg) {
                final String reason = arg.isstring() ? arg.tojstring() : "Script called bot.stop()";
                runOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    ScriptworksClient.getInstance().disengage(client, reason);
                });
                return LuaValue.NONE;
            }
        });

        // bot.hold(key)
        bot.set("hold", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue arg) {
                final String key = arg.tojstring().toLowerCase(Locale.ROOT);
                runOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    KeyController.setKey(client, key, true);
                    recordDirection(key);
                });
                return LuaValue.NONE;
            }
        });

        // bot.release(key)
        bot.set("release", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue arg) {
                final String key = arg.tojstring().toLowerCase(Locale.ROOT);
                runOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    if (key.equals("all")) {
                        KeyController.releaseAll(client);
                        activeDirections.clear();
                        timedReleases.clear();
                    } else {
                        KeyController.setKey(client, key, false);
                        activeDirections.remove(key);
                        timedReleases.remove(key);
                    }
                });
                return LuaValue.NONE;
            }
        });

        // bot.click(key, [durationMs])
        bot.set("click", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                final String key = args.arg(1).tojstring().toLowerCase(Locale.ROOT);
                final long duration = args.narg() >= 2 && args.arg(2).isnumber() ? args.arg(2).tolong() : 100;
                runOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    KeyController.setKey(client, key, true);
                    timedReleases.put(key, System.currentTimeMillis() + duration);
                });
                return LuaValue.NONE;
            }
        });

        // bot.jump()
        bot.set("jump", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                runOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    KeyController.setKey(client, "jump", true);
                    timedReleases.put("jump", System.currentTimeMillis() + 120);
                });
                return LuaValue.NONE;
            }
        });

        // bot.selectSlot(slotNum 1-9)
        bot.set("selectSlot", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue arg) {
                final int slot = arg.toint();
                runOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    if (client != null && client.player != null && slot >= 1 && slot <= 9) {
                        client.player.getInventory().setSelectedSlot(slot - 1);
                    }
                });
                return LuaValue.NONE;
            }
        });

        // bot.resetBreak()
        bot.set("resetBreak", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                runOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    KeyController.setKey(client, "attack", false);
                    stuckResetUntil = System.currentTimeMillis() + 140;
                    lastStageChangeTime = System.currentTimeMillis();
                    miningStartTime = System.currentTimeMillis();
                    isMiningStuck = false;

                    consecutiveStuckCount++;
                    if (consecutiveStuckCount >= 2 && lockedMiningPos != null) {
                        final BlockPos stuckPos = lockedMiningPos.immutable();
                        temporaryBlacklist.put(stuckPos, System.currentTimeMillis() + 15000);
                        lockedMiningPos = null;
                        lockedMiningBlockId = null;
                        consecutiveStuckCount = 0;
                        if (client.player != null) {
                            client.player.sendSystemMessage(Component.literal("§d[Scriptworks] §eBlock break stuck after 2 attempts. Skipping for 15s... 🍃"));
                        }
                    }
                });
                return LuaValue.TRUE;
            }
        });

        // bot.lookAt(target, [options])
        bot.set("lookAt", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                LuaValue target = args.arg(1);
                LuaValue opts = args.arg(2);
                long glideMs = 380;
                float inaccuracy = 0.2f;
                boolean waitGlide = true;

                if (opts.istable()) {
                    if (opts.get("glide").isnumber()) glideMs = opts.get("glide").tolong();
                    if (opts.get("inaccuracy").isnumber()) inaccuracy = (float) opts.get("inaccuracy").todouble();
                    if (opts.get("wait").isboolean()) waitGlide = opts.get("wait").toboolean();
                }

                final long finalGlide = glideMs;
                final float finalInacc = inaccuracy;
                Vec3 targetVec = null;

                if (target.istable()) {
                    if (target.get("faceX").isnumber() && target.get("faceY").isnumber() && target.get("faceZ").isnumber()) {
                        double fx = target.get("faceX").todouble();
                        double fy = target.get("faceY").todouble();
                        double fz = target.get("faceZ").todouble();
                        targetVec = new Vec3(fx, fy, fz);
                    } else if (target.get("x").isnumber() && target.get("y").isnumber() && target.get("z").isnumber()) {
                        double x = target.get("x").todouble() + 0.5;
                        double y = target.get("y").todouble() + 0.5;
                        double z = target.get("z").todouble() + 0.5;
                        targetVec = new Vec3(x, y, z);
                    }
                }

                if (targetVec == null) return LuaValue.FALSE;
                final Vec3 finalTarget = targetVec;

                Boolean aimed = callOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    return aimAtVec(client, finalTarget, finalGlide, finalInacc);
                });

                if (aimed != null && aimed && waitGlide) {
                    while (isRunning && humanCamera.isGliding()) {
                        synchronized (luaLock) {
                            try {
                                luaLock.wait(10);
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                                break;
                            }
                        }
                    }
                }

                return LuaValue.valueOf(aimed != null && aimed);
            }
        });

        // bot.lookAngles(yaw, pitch, [options])
        bot.set("lookAngles", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                final float yaw = (float) args.arg(1).todouble();
                final float pitch = (float) args.arg(2).todouble();
                LuaValue opts = args.arg(3);
                long glideMs = 350;
                float inaccuracy = 0.0f;
                boolean waitGlide = true;

                if (opts.istable()) {
                    if (opts.get("glide").isnumber()) glideMs = opts.get("glide").tolong();
                    if (opts.get("inaccuracy").isnumber()) inaccuracy = (float) opts.get("inaccuracy").todouble();
                    if (opts.get("wait").isboolean()) waitGlide = opts.get("wait").toboolean();
                }

                final long finalGlide = glideMs;
                final float finalInacc = inaccuracy;

                runOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    humanCamera.startGlide(client, yaw, pitch, finalGlide, finalInacc);
                });

                if (waitGlide) {
                    while (isRunning && humanCamera.isGliding()) {
                        synchronized (luaLock) {
                            try {
                                luaLock.wait(10);
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                                break;
                            }
                        }
                    }
                }
                return LuaValue.TRUE;
            }
        });

        // bot.findNearestOre(options)
        bot.set("findNearestOre", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue arg) {
                if (!isRunning) return LuaValue.NIL;

                final List<Identifier> targetIds = new ArrayList<>();
                double rVal = 4.8;

                if (arg.istable()) {
                    LuaValue typesVal = arg.get("types");
                    if (typesVal.istable()) {
                        int len = typesVal.length();
                        for (int i = 1; i <= len; i++) {
                            String t = typesVal.get(i).tojstring().trim();
                            if (!t.isEmpty()) {
                                if (!t.contains(":")) t = "minecraft:" + t;
                                Identifier id = Identifier.tryParse(t);
                                if (id != null) targetIds.add(id);
                            }
                        }
                    } else if (typesVal.isstring()) {
                        for (String t : typesVal.tojstring().split(",")) {
                            String clean = t.trim();
                            if (!clean.isEmpty()) {
                                if (!clean.contains(":")) clean = "minecraft:" + clean;
                                Identifier id = Identifier.tryParse(clean);
                                if (id != null) targetIds.add(id);
                            }
                        }
                    }
                    if (arg.get("range").isnumber()) {
                        rVal = arg.get("range").todouble();
                    }
                }

                if (targetIds.isEmpty()) return LuaValue.NIL;
                final double range = rVal;

                // Safely execute block perception query on the Render Thread
                LuaValue result = callOnRenderThread(() -> {
                    scriptedBlocks.addAll(targetIds);

                    Minecraft client = Minecraft.getInstance();
                    BlockCandidate cand = searchNearestBlock(client, targetIds, range);
                    if (cand == null) return LuaValue.NIL;

                    // Lock mining target
                    lockedMiningPos = cand.pos;
                    lockedMiningBlockId = cand.blockId;
                    miningStartTime = System.currentTimeMillis();
                    lastStageChangeTime = System.currentTimeMillis();
                    lastBreakStage = -1;
                    isMiningStuck = false;
                    stuckResetUntil = 0;
                    lastBlockTurnedToTitanium = false;
                    consecutiveStuckCount = 0;

                    return createOreTable(cand);
                });

                return result != null ? result : LuaValue.NIL;
            }
        });

        // bot.findNearestEntity(options)
        bot.set("findNearestEntity", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue arg) {
                if (!isRunning) return LuaValue.NIL;

                String tVal = "hostile";
                double rVal = 4.5;
                if (arg.istable()) {
                    if (arg.get("type").isstring()) tVal = arg.get("type").tojstring();
                    if (arg.get("range").isnumber()) rVal = arg.get("range").todouble();
                }
                final String type = tVal;
                final double range = rVal;

                LuaValue result = callOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    if (client == null || client.player == null || client.level == null) return LuaValue.NIL;

                    Entity closest = null;
                    double closestDistSq = range * range;
                    Vec3 pPos = client.player.position();

                    for (Entity e : client.level.entitiesForRendering()) {
                        if (e == client.player || !e.isAlive() || !(e instanceof LivingEntity)) continue;
                        double distSq = e.position().distanceToSqr(pPos);
                        if (distSq <= closestDistSq && matchesEntityType(e, type)) {
                            closest = e;
                            closestDistSq = distSq;
                        }
                    }

                    if (closest == null) return LuaValue.NIL;
                    final Entity foundEntity = closest;

                    LuaTable ent = new LuaTable();
                    ent.set("id", LuaValue.valueOf(foundEntity.getId()));
                    ent.set("name", LuaValue.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(foundEntity.getType()).toString()));
                    ent.set("x", LuaValue.valueOf(foundEntity.getX()));
                    ent.set("y", LuaValue.valueOf(foundEntity.getY()));
                    ent.set("z", LuaValue.valueOf(foundEntity.getZ()));
                    Vec3 eye = foundEntity.getEyePosition().add(0, -0.1, 0);
                    ent.set("faceX", LuaValue.valueOf(eye.x));
                    ent.set("faceY", LuaValue.valueOf(eye.y));
                    ent.set("faceZ", LuaValue.valueOf(eye.z));

                    if (foundEntity instanceof LivingEntity le) {
                        ent.set("health", LuaValue.valueOf(le.getHealth()));
                    }

                    ent.set("isAlive", new ZeroArgFunction() {
                        @Override
                        public LuaValue call() {
                            return LuaValue.valueOf(foundEntity.isAlive());
                        }
                    });

                    return ent;
                });

                return result != null ? result : LuaValue.NIL;
            }
        });

        // bot.getStandingOn()
        bot.set("getStandingOn", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                LuaValue result = callOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    if (client != null && client.player != null && client.level != null) {
                        BlockPos below = client.player.blockPosition().below();
                        Identifier id = BuiltInRegistries.BLOCK.getKey(client.level.getBlockState(below).getBlock());
                        return LuaValue.valueOf(id.toString());
                    }
                    return LuaValue.valueOf("minecraft:air");
                });
                return result != null ? result : LuaValue.valueOf("minecraft:air");
            }
        });

        // bot.isLookingAt(types)
        bot.set("isLookingAt", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue arg) {
                LuaValue result = callOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    if (client == null || client.level == null) return LuaValue.FALSE;

                    BlockPos checkPos = null;
                    if (client.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
                        checkPos = bhr.getBlockPos();
                    } else if (lockedMiningPos != null && !humanCamera.isGliding()) {
                        checkPos = lockedMiningPos;
                    }

                    if (checkPos == null) return LuaValue.FALSE;

                    // If locked target transformed, looking_at returns false
                    if (lockedMiningPos != null && checkPos.equals(lockedMiningPos) && lockedMiningBlockId != null) {
                        BlockState curState = client.level.getBlockState(lockedMiningPos);
                        Identifier curId = BuiltInRegistries.BLOCK.getKey(curState.getBlock());
                        if (!curId.equals(lockedMiningBlockId)) {
                            return LuaValue.FALSE;
                        }
                    }

                    Identifier hitBlockId = BuiltInRegistries.BLOCK.getKey(client.level.getBlockState(checkPos).getBlock());

                    if (arg.istable()) {
                        int len = arg.length();
                        for (int i = 1; i <= len; i++) {
                            String t = arg.get(i).tojstring().trim();
                            if (matchesBlock(hitBlockId, t)) return LuaValue.TRUE;
                        }
                    } else if (arg.isstring()) {
                        for (String t : arg.tojstring().split(",")) {
                            if (matchesBlock(hitBlockId, t.trim())) return LuaValue.TRUE;
                        }
                    }
                    return LuaValue.FALSE;
                });
                return result != null ? result : LuaValue.FALSE;
            }
        });

        // bot.getPosition()
        bot.set("getPosition", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                LuaTable pos = callOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    LuaTable t = new LuaTable();
                    if (client != null && client.player != null) {
                        t.set("x", LuaValue.valueOf(client.player.getX()));
                        t.set("y", LuaValue.valueOf(client.player.getY()));
                        t.set("z", LuaValue.valueOf(client.player.getZ()));
                    }
                    return t;
                });
                return pos != null ? pos : new LuaTable();
            }
        });

        // bot.getYaw(), bot.getPitch(), bot.getHealth(), bot.isMoving()
        bot.set("getYaw", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                Double yaw = callOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    return client != null && client.player != null ? (double) client.player.getYRot() : 0.0;
                });
                return LuaValue.valueOf(yaw != null ? yaw : 0.0);
            }
        });
        bot.set("getPitch", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                Double pitch = callOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    return client != null && client.player != null ? (double) client.player.getXRot() : 0.0;
                });
                return LuaValue.valueOf(pitch != null ? pitch : 0.0);
            }
        });
        bot.set("getHealth", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                Double hp = callOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    return client != null && client.player != null ? (double) client.player.getHealth() : 20.0;
                });
                return LuaValue.valueOf(hp != null ? hp : 20.0);
            }
        });
        bot.set("isMoving", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(!activeDirections.isEmpty());
            }
        });

        // bot.on(eventName, callback)
        bot.set("on", new TwoArgFunction() {
            @Override
            public LuaValue call(LuaValue eventArg, LuaValue callbackArg) {
                String ev = eventArg.tojstring().toLowerCase(Locale.ROOT);
                if (callbackArg.isfunction()) {
                    synchronized (luaLock) {
                        if (ev.equals("standing_on") || ev.equals("block")) {
                            standingOnCallbacks.add(callbackArg);
                        } else if (ev.equals("looking_at")) {
                            lookingAtCallbacks.add(callbackArg);
                        } else if (ev.equals("stuck")) {
                            stuckCallbacks.add(callbackArg);
                        } else if (ev.equals("falling")) {
                            fallingCallbacks.add(callbackArg);
                        } else if (ev.equals("stop")) {
                            stopCallbacks.add(callbackArg);
                        }
                    }
                }
                return LuaValue.NONE;
            }
        });

        // bot.setSpeed(spd) / bot.getSpeed()
        bot.set("setSpeed", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue arg) {
                HudConfig.getInstance().setFarmSpeed(arg.todouble());
                return LuaValue.NONE;
            }
        });
        bot.set("getSpeed", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(HudConfig.getInstance().getFarmSpeed());
            }
        });

        // 3D A* Pathfinding Engine
        bot.set("pathfindTo", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                if (!isRunning) return LuaValue.FALSE;
                double tx = args.arg(1).todouble();
                double ty = args.arg(2).todouble();
                double tz = args.arg(3).todouble();
                LuaValue opts = args.arg(4);
                boolean sprint = true;
                if (opts.istable() && opts.get("sprint").isboolean()) {
                    sprint = opts.get("sprint").toboolean();
                }

                Minecraft client = Minecraft.getInstance();
                if (client == null || client.player == null || client.level == null) return LuaValue.FALSE;

                BlockPos start = client.player.blockPosition();
                BlockPos goal = BlockPos.containing(tx, ty, tz);

                List<Vec3> path = callOnRenderThread(() -> AStarPathfinder.findPath(client.level, start, goal));
                if (path == null || path.isEmpty()) {
                    runOnRenderThread(() -> {
                        if (client.player != null) {
                            client.player.sendSystemMessage(Component.literal(
                                String.format(Locale.ROOT, "§d[Scriptworks] §cNo path found towards (%.1f, %.1f, %.1f)!", tx, ty, tz)));
                        }
                    });
                    return LuaValue.FALSE;
                }

                return LuaValue.valueOf(followPath(client, path, sprint));
            }
        });

        // bot.goToZone(zoneName) - Uses SkyHanni navigation if present, falls back to built-in A*
        bot.set("goToZone", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue arg) {
                if (!isRunning) return LuaValue.FALSE;
                String zoneKey = arg.tojstring().toLowerCase(Locale.ROOT).trim();
                Minecraft client = Minecraft.getInstance();
                if (client == null || client.player == null) return LuaValue.FALSE;

                // 1. Try SkyHanni navigation first
                if (SkyHanniBridge.isAvailable()) {
                    SkyHanniBridge.startNavigation(client, zoneKey);
                    // Give SkyHanni brief moment to compute path
                    synchronized (luaLock) {
                        try {
                            luaLock.wait(180);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    }
                    if (SkyHanniBridge.hasActivePath()) {
                        List<Vec3> shPath = SkyHanniBridge.getActivePath();
                        if (!shPath.isEmpty()) {
                            runOnRenderThread(() -> {
                                if (client.player != null) {
                                    client.player.sendSystemMessage(Component.literal(
                                        "§d[Scriptworks] §aFollowing SkyHanni navigation line to §e" + zoneKey + "§a... ✨"));
                                }
                            });
                            return LuaValue.valueOf(followPath(client, shPath, true));
                        }
                    }
                }

                // 2. Fallback to built-in waypoints & A*
                BlockPos targetBp = DwarvenHelper.ZONE_WAYPOINTS.get(zoneKey);
                if (targetBp == null) {
                    for (Map.Entry<String, BlockPos> entry : DwarvenHelper.ZONE_WAYPOINTS.entrySet()) {
                        if (entry.getKey().contains(zoneKey) || zoneKey.contains(entry.getKey())) {
                            targetBp = entry.getValue();
                            break;
                        }
                    }
                }

                if (targetBp == null) {
                    runOnRenderThread(() -> {
                        if (client.player != null) {
                            client.player.sendSystemMessage(
                                Component.literal("§d[Scriptworks] §cUnknown Dwarven zone: " + zoneKey));
                        }
                    });
                    return LuaValue.FALSE;
                }

                BlockPos start = client.player.blockPosition();
                final BlockPos finalGoal = targetBp;
                List<Vec3> path = callOnRenderThread(() -> AStarPathfinder.findPath(client.level, start, finalGoal));
                if (path == null || path.isEmpty()) {
                    return LuaValue.FALSE;
                }
                return LuaValue.valueOf(followPath(client, path, true));
            }
        });

        // bot.hasSkyHanniPath() - Returns true if SkyHanni is actively rendering a navigation line
        bot.set("hasSkyHanniPath", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                Boolean hasPath = callOnRenderThread(SkyHanniBridge::hasActivePath);
                return LuaValue.valueOf(hasPath != null && hasPath);
            }
        });

        // bot.followSkyHanniPath() - Follows SkyHanni's active checkpoint line
        bot.set("followSkyHanniPath", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                if (!isRunning) return LuaValue.FALSE;
                Minecraft client = Minecraft.getInstance();
                if (client == null || client.player == null) return LuaValue.FALSE;

                List<Vec3> path = callOnRenderThread(SkyHanniBridge::getActivePath);
                if (path == null || path.isEmpty()) return LuaValue.FALSE;

                return LuaValue.valueOf(followPath(client, path, false));
            }
        });

        // bot.getZone() - Returns current location name (e.g. "cliffside", "ramparts", "royal_mines", etc.)
        bot.set("getZone", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                String zone = callOnRenderThread(() -> DwarvenHelper.getCurrentZone(Minecraft.getInstance()));
                return LuaValue.valueOf(zone != null ? zone : "unknown");
            }
        });

        // bot.getCommissions() - Returns table of active commissions with progress and completion state
        bot.set("getCommissions", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return callOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    List<DwarvenHelper.Commission> comms = DwarvenHelper.parseCommissions(client);
                    LuaTable table = new LuaTable();
                    for (int i = 0; i < comms.size(); i++) {
                        DwarvenHelper.Commission c = comms.get(i);
                        LuaTable item = new LuaTable();
                        item.set("name", LuaValue.valueOf(c.name));
                        item.set("progress", LuaValue.valueOf(c.progress));
                        item.set("max", LuaValue.valueOf(c.max));
                        item.set("percent", LuaValue.valueOf(c.percent));
                        item.set("completed", LuaValue.valueOf(c.completed));
                        item.set("zone", LuaValue.valueOf(c.zone));
                        item.set("isEventGated", LuaValue.valueOf(c.isEventGated));
                        item.set("isEventActive", LuaValue.valueOf(c.isEventActive));
                        item.set("canCompleteNow", LuaValue.valueOf(c.canCompleteNow));
                        item.set("priority", LuaValue.valueOf(c.priority));
                        table.set(i + 1, item);
                    }
                    return table;
                });
            }
        });

        // bot.getOptimalCommission() - Returns the smartest active commission to pursue
        bot.set("getOptimalCommission", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return callOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    DwarvenHelper.Commission best = DwarvenHelper.getOptimalCommission(client);
                    if (best == null) return LuaValue.NIL;

                    LuaTable item = new LuaTable();
                    item.set("name", LuaValue.valueOf(best.name));
                    item.set("progress", LuaValue.valueOf(best.progress));
                    item.set("max", LuaValue.valueOf(best.max));
                    item.set("percent", LuaValue.valueOf(best.percent));
                    item.set("completed", LuaValue.valueOf(best.completed));
                    item.set("zone", LuaValue.valueOf(best.zone));
                    item.set("isEventGated", LuaValue.valueOf(best.isEventGated));
                    item.set("isEventActive", LuaValue.valueOf(best.isEventActive));
                    item.set("canCompleteNow", LuaValue.valueOf(best.canCompleteNow));
                    item.set("priority", LuaValue.valueOf(best.priority));
                    return item;
                });
            }
        });

        // bot.claimCommissions() - Dispatches Royal Pigeon or claims from King/Emissary
        bot.set("claimCommissions", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                runOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    if (client != null && client.player != null && client.player.connection != null) {
                        client.player.connection.sendCommand("pigeon");
                    }
                });
                return LuaValue.TRUE;
            }
        });

        // bot.useAbility() - Activates Mining Speed Boost / Pickaxe Ability
        bot.set("useAbility", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                runOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    KeyController.setKey(client, "use", true);
                    timedReleases.put("use", System.currentTimeMillis() + 80);
                });
                return LuaValue.TRUE;
            }
        });

        // bot.isAbilityReady() - Checks if Mining Speed Boost is available
        bot.set("isAbilityReady", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                Boolean ready = callOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    List<String> sb = DwarvenHelper.getScoreboardLines(client);
                    for (String l : sb) {
                        String lower = l.toLowerCase(Locale.ROOT);
                        if (lower.contains("pickaxe ability") || lower.contains("mining speed boost") || lower.contains("ability")) {
                            if (l.contains("Ready") || l.contains("AVAILABLE") || l.contains("✔")) {
                                return true;
                            }
                        }
                    }
                    return false;
                });
                return LuaValue.valueOf(ready != null && ready);
            }
        });

        // bot.getScoreboard() - Returns list of active scoreboard strings
        bot.set("getScoreboard", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return callOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    List<String> lines = DwarvenHelper.getScoreboardLines(client);
                    LuaTable t = new LuaTable();
                    for (int i = 0; i < lines.size(); i++) {
                        t.set(i + 1, LuaValue.valueOf(lines.get(i)));
                    }
                    return t;
                });
            }
        });

        // bot.getTabList() - Returns list of active tab entries
        bot.set("getTabList", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return callOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    List<String> lines = DwarvenHelper.getTabListLines(client);
                    LuaTable t = new LuaTable();
                    for (int i = 0; i < lines.size(); i++) {
                        t.set(i + 1, LuaValue.valueOf(lines.get(i)));
                    }
                    return t;
                });
            }
        });

        // --- FARMING & NAVIGATION PRIMITIVES ---

        // bot.isStalled([thresholdTicks]) - Detects if player horizontal movement has ceased (hit farm wall)
        bot.set("isStalled", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                int threshold = args.narg() >= 1 && args.arg(1).isnumber() ? args.arg(1).toint() : 3;
                return LuaValue.valueOf(consecutiveStalledTicks >= threshold);
            }
        });

        // bot.resetStall() - Clears stall counter (e.g. after lane switch)
        bot.set("resetStall", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                consecutiveStalledTicks = 0;
                lastStallX = Double.NaN;
                lastStallZ = Double.NaN;
                return LuaValue.TRUE;
            }
        });

        // bot.snapToCardinal([yawOffset, pitch, glideMs]) - Aligns camera to nearest 90-degree axis + offset
        bot.set("snapToCardinal", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                float yawOffset = args.narg() >= 1 && args.arg(1).isnumber() ? (float) args.arg(1).todouble() : 0.0f;
                float targetPitch = args.narg() >= 2 && args.arg(2).isnumber() ? (float) args.arg(2).todouble() : 0.0f;
                long glideMs = args.narg() >= 3 && args.arg(3).isnumber() ? args.arg(3).tolong() : 320L;

                runOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    if (client == null || client.player == null) return;
                    float curYaw = client.player.getYRot();
                    float nearestCardinal = Math.round(curYaw / 90.0f) * 90.0f;
                    float targetYaw = nearestCardinal + yawOffset;
                    humanCamera.startGlide(client, targetYaw, targetPitch, glideMs, 0.0f);
                });
                return LuaValue.TRUE;
            }
        });

        // bot.warpGarden() - Sends /warp garden safely
        bot.set("warpGarden", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                runOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    if (client != null && client.player != null && client.player.connection != null) {
                        client.player.connection.sendCommand("warp garden");
                    }
                });
                return LuaValue.TRUE;
            }
        });

        // --- PEST DETECTION & GARDEN PLOT NAVIGATION ---

        // bot.getPests() - Returns table of all currently rendered pests in the Garden
        bot.set("getPests", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return callOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    List<PestHelper.PestTarget> pests = PestHelper.findPests(client);
                    LuaTable table = new LuaTable();
                    for (int i = 0; i < pests.size(); i++) {
                        PestHelper.PestTarget pt = pests.get(i);
                        LuaTable entry = new LuaTable();
                        entry.set("id", LuaValue.valueOf(pt.entity.getId()));
                        entry.set("name", LuaValue.valueOf(pt.name));
                        entry.set("x", LuaValue.valueOf(pt.pos.x));
                        entry.set("y", LuaValue.valueOf(pt.pos.y));
                        entry.set("z", LuaValue.valueOf(pt.pos.z));
                        entry.set("distance", LuaValue.valueOf(Math.sqrt(pt.distanceSq)));
                        table.set(i + 1, entry);
                    }
                    return table;
                });
            }
        });

        // bot.findNearestPest() - Returns closest live pest table or nil
        bot.set("findNearestPest", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return callOnRenderThread(() -> {
                    Minecraft client = Minecraft.getInstance();
                    PestHelper.PestTarget pt = PestHelper.findNearestPest(client);
                    if (pt == null) return LuaValue.NIL;

                    LuaTable entry = new LuaTable();
                    entry.set("id", LuaValue.valueOf(pt.entity.getId()));
                    entry.set("name", LuaValue.valueOf(pt.name));
                    entry.set("x", LuaValue.valueOf(pt.pos.x));
                    entry.set("y", LuaValue.valueOf(pt.pos.y));
                    entry.set("z", LuaValue.valueOf(pt.pos.z));
                    entry.set("distance", LuaValue.valueOf(Math.sqrt(pt.distanceSq)));
                    return entry;
                });
            }
        });

        // bot.getPestCount() - Returns active pest count from scoreboard
        bot.set("getPestCount", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                Integer count = callOnRenderThread(() -> PestHelper.getPestCount(Minecraft.getInstance()));
                return LuaValue.valueOf(count != null ? count : 0);
            }
        });

        // bot.getInfestedPlots() - Returns array of plot IDs with active pests
        bot.set("getInfestedPlots", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return callOnRenderThread(() -> {
                    List<Integer> plots = PestHelper.getInfestedPlots(Minecraft.getInstance());
                    LuaTable t = new LuaTable();
                    for (int i = 0; i < plots.size(); i++) {
                        t.set(i + 1, LuaValue.valueOf(plots.get(i)));
                    }
                    return t;
                });
            }
        });

        // bot.goToPlot(plotId) - Pathfinds directly to the specified Garden plot center (1-24)
        bot.set("goToPlot", new OneArgFunction() {
            @Override
            public LuaValue call(LuaValue arg) {
                int plotId = arg.toint();
                BlockPos center = PestHelper.PLOT_CENTERS.get(plotId);
                if (center == null) {
                    runOnRenderThread(() -> {
                        Minecraft client = Minecraft.getInstance();
                        if (client != null && client.player != null) {
                            client.player.sendSystemMessage(Component.literal("§d[Scriptworks] §cInvalid Plot ID: " + plotId));
                        }
                    });
                    return LuaValue.FALSE;
                }

                Minecraft client = Minecraft.getInstance();
                if (client == null || client.player == null) return LuaValue.FALSE;

                BlockPos start = client.player.blockPosition();
                List<Vec3> path = callOnRenderThread(() -> AStarPathfinder.findPath(client.level, start, center));
                if (path == null || path.isEmpty()) return LuaValue.FALSE;

                return LuaValue.valueOf(followPath(client, path, false));
            }
        });

        // bot.huntPest([target]) - Autonomously navigates to, aims at, and vacuums/eliminates the pest
        bot.set("huntPest", new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                if (!isRunning) return LuaValue.FALSE;
                Minecraft client = Minecraft.getInstance();
                if (client == null || client.player == null || client.level == null) return LuaValue.FALSE;

                PestHelper.PestTarget target = callOnRenderThread(() -> PestHelper.findNearestPest(client));
                if (target == null) return LuaValue.FALSE;

                // Auto-equip Vacuum from hotbar if not currently held
                callOnRenderThread(() -> {
                    if (client.player == null) return null;
                    for (int i = 0; i < 9; i++) {
                        ItemStack item = client.player.getInventory().getItem(i);
                        if (!item.isEmpty()) {
                            String name = DwarvenHelper.cleanFormatting(item.getHoverName().getString()).toLowerCase(Locale.ROOT);
                            if (name.contains("vacuum")) {
                                client.player.getInventory().setSelectedSlot(i);
                                break;
                            }
                        }
                    }
                    return null;
                });

                runOnRenderThread(() -> {
                    if (client.player != null) {
                        client.player.sendSystemMessage(Component.literal(
                            String.format(Locale.ROOT, "§d[Scriptworks] §aLocking onto §e%s§a (%.1fm away)... 🧹", target.name, Math.sqrt(target.distanceSq))));
                    }
                });

                // Pathfind closer if beyond reach (> 4m)
                if (target.distanceSq > 16.0) {
                    BlockPos pPos = client.player.blockPosition();
                    BlockPos targetPos = BlockPos.containing(target.pos.x, target.pos.y, target.pos.z);
                    List<Vec3> path = callOnRenderThread(() -> AStarPathfinder.findPath(client.level, pPos, targetPos));
                    if (path != null && !path.isEmpty()) {
                        followPath(client, path, false);
                    }
                }

                // Vacuum tracking loop (holds Right-Click 'use' and smoothly tracks target)
                long attackTimeout = System.currentTimeMillis() + 4500;
                boolean eliminated = false;

                try {
                    while (isRunning && System.currentTimeMillis() < attackTimeout) {
                        Boolean alive = callOnRenderThread(() -> {
                            Entity current = client.level.getEntity(target.entity.getId());
                            return current != null && !current.isRemoved() && current.isAlive();
                        });

                        if (alive == null || !alive) {
                            eliminated = true;
                            break;
                        }

                        callOnRenderThread(() -> {
                            if (client.player == null) return null;
                            Vec3 ePos = target.entity.position();
                            Vec3 eye = client.player.getEyePosition();
                            double dx = ePos.x - eye.x;
                            double dy = (ePos.y + target.entity.getEyeHeight() * 0.5) - eye.y;
                            double dz = ePos.z - eye.z;
                            double distH = Math.sqrt(dx * dx + dz * dz);
                            float targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                            float targetPitch = (float) -Math.toDegrees(Math.atan2(dy, distH));

                            // Real-time smooth tracking without noise restarts
                            humanCamera.trackTarget(client, targetYaw, targetPitch);

                            // Hold Vacuum channel (use / right-click)
                            KeyController.setKey(client, "use", true);

                            // Approach if beyond vacuum sweet-spot (> 2.8m)
                            if (distH > 2.8) {
                                KeyController.setKey(client, "forward", true);
                                if (client.player.horizontalCollision && client.player.onGround()) {
                                    KeyController.setKey(client, "jump", true);
                                } else {
                                    KeyController.setKey(client, "jump", false);
                                }
                            } else {
                                KeyController.setKey(client, "forward", false);
                                KeyController.setKey(client, "jump", false);
                            }

                            return null;
                        });

                        synchronized (luaLock) {
                            try {
                                luaLock.wait(50);
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                                break;
                            }
                        }
                    }
                } finally {
                    runOnRenderThread(() -> {
                        KeyController.setKey(client, "use", false);
                        KeyController.setKey(client, "attack", false);
                        KeyController.setKey(client, "forward", false);
                        KeyController.setKey(client, "jump", false);
                    });
                }

                if (eliminated) {
                    runOnRenderThread(() -> {
                        if (client.player != null) {
                            client.player.sendSystemMessage(Component.literal("§d[Scriptworks] §aPest §e" + target.name + "§a eliminated! ✨"));
                        }
                    });
                    return LuaValue.TRUE;
                } else {
                    // Pest took too long or was obstructed - blacklist temporarily so bot advances to next pest
                    PestHelper.blacklistPest(target.entity.getId(), 20000);
                    runOnRenderThread(() -> {
                        if (client.player != null) {
                            client.player.sendSystemMessage(Component.literal("§d[Scriptworks] §cPest §e" + target.name + "§c stubborn or obstructed. Switching to next pest... ⏩"));
                        }
                    });
                    return LuaValue.FALSE;
                }
            }
        });

        g.set("bot", bot);
    }

    private boolean followPath(Minecraft client, List<Vec3> path, boolean sprint) {
        if (path == null || path.isEmpty()) return false;

        runOnRenderThread(() -> {
            if (client.player != null) {
                client.player.sendSystemMessage(Component.literal(
                    String.format(Locale.ROOT, "§d[Scriptworks] §aFollowing path (%d waypoints)... 🍃", path.size())));
            }
        });

        long lastMoveTime = System.currentTimeMillis();
        Vec3 lastPos = client.player != null ? client.player.position() : Vec3.ZERO;

        for (int i = 0; i < path.size(); i++) {
            if (!isRunning) break;
            Vec3 target = path.get(i);
            boolean isLast = (i == path.size() - 1);
            // 2.25 distSq (1.5m radius) allows smooth traversal at 300-400% speed without overshooting
            double reachRadiusSq = isLast ? 0.9 : 2.25;

            int loopCount = 0;
            while (isRunning) {
                if (client.player == null) break;
                Vec3 pPos = client.player.position();
                double dx = target.x - pPos.x;
                double dz = target.z - pPos.z;
                double distSq = dx * dx + dz * dz;

                if (distSq <= reachRadiusSq) {
                    break;
                }

                if (loopCount % 10 == 0) {
                    double movedSq = pPos.distanceToSqr(lastPos);
                    if (movedSq > 0.08) {
                        lastMoveTime = System.currentTimeMillis();
                        lastPos = pPos;
                    } else if (System.currentTimeMillis() - lastMoveTime > 2500) {
                        // Stuck detection while walking
                        runOnRenderThread(() -> {
                            KeyController.setKey(client, "forward", false);
                            KeyController.setKey(client, "sprint", false);
                            KeyController.setKey(client, "jump", false);
                        });
                        return false;
                    }
                }

                // Look-ahead: aim smoothly at next waypoint along curve if available
                Vec3 lookTarget = (i + 1 < path.size()) ? path.get(i + 1) : target;
                double lookDx = lookTarget.x - pPos.x;
                double lookDz = lookTarget.z - pPos.z;
                float targetYaw = (float) Math.toDegrees(Math.atan2(-lookDx, lookDz));
                float targetPitch = 4.0f;

                runOnRenderThread(() -> {
                    humanCamera.startGlide(client, targetYaw, targetPitch, 80, 0.0f);
                    KeyController.setKey(client, "forward", true);
                    KeyController.setKey(client, "sprint", sprint);
                    // Only pulse jump if obstructed by full block step in front (prevents Jump Boost IV bouncing)
                    if (client.player.horizontalCollision && client.player.onGround() && target.y > client.player.getY() + 0.35) {
                        KeyController.setKey(client, "jump", true);
                    } else {
                        KeyController.setKey(client, "jump", false);
                    }
                });

                synchronized (luaLock) {
                    try {
                        luaLock.wait(25);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
                loopCount++;
            }
        }

        runOnRenderThread(() -> {
            KeyController.setKey(client, "forward", false);
            KeyController.setKey(client, "sprint", false);
            KeyController.setKey(client, "jump", false);
        });

        return true;
    }

    private boolean matchesBlock(Identifier id, String target) {
        if (target.isEmpty()) return true;
        if (!target.contains(":")) target = "minecraft:" + target;
        return id.toString().equalsIgnoreCase(target) || id.getPath().equalsIgnoreCase(target);
    }

    private LuaTable createOreTable(BlockCandidate cand) {
        LuaTable ore = new LuaTable();
        ore.set("x", LuaValue.valueOf(cand.pos.getX()));
        ore.set("y", LuaValue.valueOf(cand.pos.getY()));
        ore.set("z", LuaValue.valueOf(cand.pos.getZ()));
        ore.set("name", LuaValue.valueOf(cand.blockId.toString()));
        ore.set("path", LuaValue.valueOf(cand.blockId.getPath()));
        ore.set("isTitanium", LuaValue.valueOf(isTitaniumBlock(cand.blockId)));
        ore.set("faceX", LuaValue.valueOf(cand.hitPoint.x));
        ore.set("faceY", LuaValue.valueOf(cand.hitPoint.y));
        ore.set("faceZ", LuaValue.valueOf(cand.hitPoint.z));

        final BlockPos targetPos = cand.pos;
        final Identifier expectedId = cand.blockId;

        ore.set("isBroken", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                if (!isRunning || lockedMiningPos == null || !lockedMiningPos.equals(targetPos)) {
                    return LuaValue.TRUE;
                }
                Boolean broken = callOnRenderThread(() -> isTargetBroken(targetPos, expectedId));
                return LuaValue.valueOf(broken != null && broken);
            }
        });

        ore.set("isTitaniumSpawn", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(lastBlockTurnedToTitanium && targetPos.equals(lastTitaniumSpawnPos));
            }
        });

        ore.set("isStuck", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(isMiningStuck);
            }
        });

        ore.set("getBreakStage", new ZeroArgFunction() {
            @Override
            public LuaValue call() {
                return LuaValue.valueOf(lastBreakStage >= 0 ? lastBreakStage : -1);
            }
        });

        return ore;
    }

    private boolean isTargetBroken(BlockPos pos, Identifier originalId) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.level == null || pos == null) return true;
        if (temporaryBlacklist.containsKey(pos)) return true;

        BlockState state = client.level.getBlockState(pos);
        if (state.isAir()) return true;
        Identifier curId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return curId.getPath().contains("bedrock") || (originalId != null && !curId.equals(originalId));
    }

    private boolean aimAtVec(Minecraft client, Vec3 targetPos, long glideMs, float inaccuracy) {
        if (client == null || client.player == null) return false;
        Vec3 eyePos = client.player.getEyePosition();
        double dx = targetPos.x - eyePos.x;
        double dy = targetPos.y - eyePos.y;
        double dz = targetPos.z - eyePos.z;
        double distXZ = Math.sqrt(dx * dx + dz * dz);
        float targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float targetPitch = (float) -Math.toDegrees(Math.atan2(dy, distXZ));

        humanCamera.startGlide(client, targetYaw, targetPitch, glideMs, inaccuracy);
        return true;
    }

    private static class BlockCandidate {
        BlockPos pos;
        Vec3 hitPoint;
        Identifier blockId;
        float targetYaw;
        float targetPitch;
        double angularStroke;
        double distToEye;
        double score;
    }

    private BlockCandidate searchNearestBlock(Minecraft client, List<Identifier> targetIds, double range) {
        if (client.player == null || client.level == null || targetIds.isEmpty()) return null;

        Vec3 eyePos = client.player.getEyePosition();
        float currentYaw = client.player.getYRot();
        float currentPitch = client.player.getXRot();

        BlockPos ppos = client.player.blockPosition();
        int r = (int) Math.ceil(range);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        long now = System.currentTimeMillis();

        // Prune expired blacklist entries
        temporaryBlacklist.entrySet().removeIf(entry -> now >= entry.getValue());

        List<BlockCandidate> candidates = new ArrayList<>();

        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    cursor.set(ppos.getX() + dx, ppos.getY() + dy, ppos.getZ() + dz);

                    // Skip temporary blacklisted stuck blocks
                    if (temporaryBlacklist.containsKey(cursor)) {
                        continue;
                    }

                    // Exclude freshly transformed titanium position (for 6.0s) to allow mining other blocks
                    if (lastTitaniumSpawnPos != null && cursor.equals(lastTitaniumSpawnPos) && (now - lastTitaniumSpawnTime < 6000)) {
                        continue;
                    }

                    BlockState state = client.level.getBlockState(cursor);
                    if (state.isAir()) continue;

                    Identifier blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
                    if (!targetIds.contains(blockId)) continue;

                    Vec3 center = Vec3.atCenterOf(cursor);
                    double distSq = center.distanceToSqr(eyePos);
                    if (distSq > range * range) continue;

                    ClipContext clip = new ClipContext(eyePos, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player);
                    BlockHitResult hit = client.level.clip(clip);
                    if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(cursor)) {
                        continue;
                    }

                    Direction face = hit.getDirection();
                    Vec3 hitPoint = center.add(face.getStepX() * 0.49, face.getStepY() * 0.49, face.getStepZ() * 0.49);

                    double tdx = hitPoint.x - eyePos.x;
                    double tdy = hitPoint.y - eyePos.y;
                    double tdz = hitPoint.z - eyePos.z;
                    double distXZ = Math.sqrt(tdx * tdx + tdz * tdz);
                    float tYaw = (float) Math.toDegrees(Math.atan2(-tdx, tdz));
                    float tPitch = (float) -Math.toDegrees(Math.atan2(tdy, distXZ));

                    float diffYaw = Math.abs(Mth.wrapDegrees(tYaw - currentYaw));
                    float diffPitch = Math.abs(tPitch - currentPitch);
                    double angularStroke = Math.hypot(diffYaw, diffPitch * 1.15f);

                    BlockCandidate cand = new BlockCandidate();
                    cand.pos = cursor.immutable();
                    cand.hitPoint = hitPoint;
                    cand.blockId = blockId;
                    cand.targetYaw = tYaw;
                    cand.targetPitch = tPitch;
                    cand.angularStroke = angularStroke;
                    cand.distToEye = Math.sqrt(distSq);

                    // Human Priority Scoring: Prioritize pure mithril and manageable strokes
                    double score = angularStroke;
                    boolean isTitanium = isTitaniumBlock(blockId);
                    boolean isPureMithril = blockId.getPath().contains("prismarine_bricks");

                    if (isTitanium) {
                        // Give modest bonus to nearby Titanium, but never whip violently across the screen
                        if (angularStroke <= 25.0) {
                            score -= 15.0;
                        } else {
                            score += 45.0; // Avoid snapping to faraway titanium
                        }
                    } else if (isPureMithril) {
                        if (angularStroke <= 35.0) {
                            score -= 15.0;
                        }
                    }

                    score += (cand.distToEye / range) * 5.0;
                    cand.score = score;
                    candidates.add(cand);
                }
            }
        }

        if (candidates.isEmpty()) return null;

        candidates.sort(Comparator.comparingDouble(c -> c.score));
        return candidates.get(0);
    }

    private boolean matchesEntityType(Entity e, String type) {
        String lower = type.toLowerCase(Locale.ROOT).trim();
        if (lower.isEmpty() || lower.equals("all") || lower.equals("any")) return true;
        if (lower.equals("hostile") || lower.equals("monster") || lower.equals("mob")) return e instanceof Monster;
        if (lower.equals("animal") || lower.equals("passive")) return e instanceof Animal;
        if (lower.equals("player")) return e instanceof Player;

        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        return id.getPath().equalsIgnoreCase(lower) || id.toString().equalsIgnoreCase(lower);
    }

    public synchronized void tick(Minecraft client) {
        long now = System.currentTimeMillis();

        // 1. Tick human smooth camera gliding on the Render Thread
        humanCamera.tick(client);

        // 2. Handle timed key releases
        timedReleases.entrySet().removeIf(entry -> {
            if (now >= entry.getValue()) {
                KeyController.setKey(client, entry.getKey(), false);
                activeDirections.remove(entry.getKey());
                return true;
            }
            return false;
        });

        // 3. Handle stuck reset auto-reengage
        if (stuckResetUntil > 0 && now >= stuckResetUntil) {
            KeyController.setKey(client, "attack", true);
            stuckResetUntil = 0;
            miningStartTime = now;
            lastStageChangeTime = now;
            isMiningStuck = false;
        }

        // 4. Update block break stage & anti-stuck watchdog
        if (lockedMiningPos != null && client != null && client.level != null) {
            BlockState state = client.level.getBlockState(lockedMiningPos);
            Identifier curId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            boolean isBroken = state.isAir() || curId.getPath().contains("bedrock") ||
                               (lockedMiningBlockId != null && !curId.equals(lockedMiningBlockId));

            if (isBroken) {
                if (lockedMiningBlockId != null && isMithrilBlock(lockedMiningBlockId) && isTitaniumBlock(curId)) {
                    lastBlockTurnedToTitanium = true;
                    lastTitaniumSpawnPos = lockedMiningPos.immutable();
                    lastTitaniumSpawnTime = now;
                }
                lastBreakStage = -1;
                isMiningStuck = false;
                consecutiveStuckCount = 0;
            } else {
                boolean isAttacking = client.options != null && client.options.keyAttack.isDown();
                if (isAttacking && !humanCamera.isGliding()) {
                    int currentStage = getBlockBreakStage(client, lockedMiningPos);
                    if (currentStage < 0 && client.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
                        currentStage = getBlockBreakStage(client, bhr.getBlockPos());
                    }

                    if (currentStage != lastBreakStage && currentStage >= 0) {
                        lastBreakStage = currentStage;
                        lastStageChangeTime = now;
                        isMiningStuck = false;
                    } else {
                        long timeSinceChange = now - lastStageChangeTime;
                        long totalMining = now - miningStartTime;

                        // Titanium takes 3-4x longer to break than Mithril; use higher thresholds to avoid false-positive stuck loops
                        boolean isTitanium = lockedMiningBlockId != null && isTitaniumBlock(lockedMiningBlockId);
                        long maxStageStagnantTime = isTitanium ? 2500 : 1200;
                        long maxInitialMiningTime = isTitanium ? 5500 : 1600;

                        if ((lastBreakStage >= 0 && timeSinceChange > maxStageStagnantTime) || 
                            (lastBreakStage == -1 && totalMining > maxInitialMiningTime)) {
                            isMiningStuck = true;
                        }
                    }
                } else {
                    lastStageChangeTime = now;
                    miningStartTime = now;
                    isMiningStuck = false;
                }
            }
        }

        // 5. Reactive event dispatching for bot.on("standing_on", ...)
        if (isRunning && !standingOnCallbacks.isEmpty() && client != null && client.player != null && client.level != null) {
            BlockPos below = client.player.blockPosition().below();
            Identifier underId = BuiltInRegistries.BLOCK.getKey(client.level.getBlockState(below).getBlock());
            triggerBlock(underId);
        }
    }

    public int getBlockBreakStage(Minecraft client, BlockPos pos) {
        if (client == null || pos == null || client.level == null) return -1;
        try {
            var map = client.level.destructionProgress();
            if (map != null) {
                var set = map.get(pos.asLong());
                if (set != null && !set.isEmpty()) {
                    int maxProg = -1;
                    for (BlockDestructionProgress bdp : set) {
                        if (bdp.getProgress() > maxProg) {
                            maxProg = bdp.getProgress();
                        }
                    }
                    if (maxProg >= 0) return maxProg;
                }
            }
        } catch (Exception ignored) {}

        return -1;
    }

    private void recordDirection(String key) {
        if (key.equals("forward") || key.equals("back") || key.equals("left") || key.equals("right") ||
            key.equals("up") || key.equals("down") || key.equals("w") || key.equals("s") || key.equals("a") || key.equals("d")) {
            activeDirections.add(key);
        }
    }

    public synchronized boolean isMoving() {
        return !activeDirections.isEmpty();
    }

    public synchronized Set<Identifier> getScriptedBlocks() {
        return new LinkedHashSet<>(scriptedBlocks);
    }

    public synchronized boolean hasTrigger(Identifier blockId) {
        return !standingOnCallbacks.isEmpty();
    }

    public synchronized boolean hasLookingAtTrigger(Identifier blockId) {
        return !lookingAtCallbacks.isEmpty();
    }

    public void triggerBlock(Identifier blockId) {
        if (!standingOnCallbacks.isEmpty()) {
            synchronized (luaLock) {
                LuaValue arg = LuaValue.valueOf(blockId.toString());
                for (LuaValue cb : standingOnCallbacks) {
                    try {
                        cb.call(arg);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        }
    }

    public void triggerLookingAt(Identifier blockId) {
        if (!lookingAtCallbacks.isEmpty()) {
            synchronized (luaLock) {
                LuaValue arg = LuaValue.valueOf(blockId.toString());
                for (LuaValue cb : lookingAtCallbacks) {
                    try {
                        cb.call(arg);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        }
    }

    public void triggerStuck(Minecraft client) {
        if (!stuckCallbacks.isEmpty()) {
            synchronized (luaLock) {
                for (LuaValue cb : stuckCallbacks) {
                    try {
                        cb.call();
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        } else {
            ScriptworksClient.getInstance().disengage(client, "Stuck detected! Disengaged automation.");
        }
    }

    public void triggerFalling(Minecraft client) {
        if (!fallingCallbacks.isEmpty()) {
            synchronized (luaLock) {
                for (LuaValue cb : fallingCallbacks) {
                    try {
                        cb.call();
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        } else {
            ScriptworksClient.getInstance().disengage(client, "Emergency stop! Fall/Void detected.");
        }
    }

    public void triggerStop(Minecraft client) {
        humanCamera.stop();
        if (!stopCallbacks.isEmpty()) {
            synchronized (luaLock) {
                for (LuaValue cb : stopCallbacks) {
                    try {
                        cb.call();
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        }
    }

    public synchronized void reset(Minecraft client) {
        humanCamera.stop();
        isRunning = false;

        synchronized (luaLock) {
            luaLock.notifyAll();
        }

        if (scriptWorkerThread != null && scriptWorkerThread.isAlive() && scriptWorkerThread != Thread.currentThread()) {
            scriptWorkerThread.interrupt();
            try {
                scriptWorkerThread.join(300);
            } catch (InterruptedException ignored) {}
            scriptWorkerThread = null;
        }

        standingOnCallbacks.clear();
        lookingAtCallbacks.clear();
        stuckCallbacks.clear();
        fallingCallbacks.clear();
        stopCallbacks.clear();
        scriptedBlocks.clear();

        timedReleases.clear();
        activeDirections.clear();

        lockedMiningPos = null;
        lockedMiningBlockId = null;
        miningStartTime = 0;
        lastBreakStage = -1;
        lastStageChangeTime = 0;
        isMiningStuck = false;
        stuckResetUntil = 0;
        consecutiveStuckCount = 0;
        lastBlockTurnedToTitanium = false;
        lastTitaniumSpawnPos = null;
        lastTitaniumSpawnTime = 0;

        consecutiveStalledTicks = 0;
        lastStallX = Double.NaN;
        lastStallZ = Double.NaN;

        runOnRenderThread(() -> KeyController.releaseAll(client));
    }
}
