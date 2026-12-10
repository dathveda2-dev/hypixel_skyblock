package com.necroclient.ct26.api;

import com.necroclient.ct26.engine.CtTrigger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Sandboxed ChatTriggers 2.x/3.x + 26.2 API bridge.
 * All 2D/3D rendering goes through Minecraft 26.2 Blaze3D (GuiGraphicsExtractor & Gizmos),
 * guaranteeing 100% Native Vulkan and OpenGL compatibility.
 * FileLib is strictly jailed inside config/ChatTriggers/ to prevent RAT/token theft.
 */
public final class CtApiBridge {
    private static GuiGraphicsExtractor currentGui = null;
    private static Path ctRootDir;

    private CtApiBridge() {}

    public static void setRootDir(Path rootDir) {
        ctRootDir = rootDir.toAbsolutePath().normalize();
    }

    public static void setCurrentGui(GuiGraphicsExtractor g) {
        currentGui = g;
    }

    // =========================================================================
    // ChatLib
    // =========================================================================
    public static final class ChatLibApi {
        public void chat(Object msg) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.player != null) {
                String s = addColor(String.valueOf(msg));
                mc.execute(() -> {
                    if (mc.player != null) {
                        mc.player.sendSystemMessage(Component.literal(s));
                    }
                });
            }
        }

        public void simulateChat(Object msg) {
            chat(msg);
        }

        public void say(String msg) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getConnection() != null && msg != null) {
                mc.execute(() -> {
                    if (mc.getConnection() != null) {
                        mc.getConnection().sendChat(msg);
                    }
                });
            }
        }

        public void command(String cmd) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getConnection() != null && cmd != null) {
                String clean = cmd.startsWith("/") ? cmd.substring(1) : cmd;
                mc.execute(() -> {
                    if (mc.getConnection() != null) {
                        mc.getConnection().sendCommand(clean);
                    }
                });
            }
        }

        public void actionBar(Object msg) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.player != null) {
                String s = addColor(String.valueOf(msg));
                mc.execute(() -> {
                    if (mc.player != null) {
                        mc.player.sendOverlayMessage(Component.literal(s));
                    }
                });
            }
        }

        public String removeFormatting(String s) {
            return s == null ? "" : s.replaceAll("[§&][0-9a-fk-orA-FK-OR]", "");
        }

        public String addColor(String s) {
            return s == null ? "" : s.replace('&', '§');
        }

        public String getChatMessage(Object event) {
            if (event instanceof CtTrigger.CtEvent e) {
                return e.message == null ? "" : e.message;
            }
            return event == null ? "" : event.toString();
        }
    }

    // =========================================================================
    // Player
    // =========================================================================
    public static final class PlayerApi {
        public String getName() {
            Minecraft mc = Minecraft.getInstance();
            return (mc != null && mc.player != null) ? mc.player.getName().getString() : "";
        }

        public String getUUID() {
            Minecraft mc = Minecraft.getInstance();
            return (mc != null && mc.player != null) ? mc.player.getUUID().toString() : "";
        }

        public double getX() { Minecraft mc = Minecraft.getInstance(); return (mc != null && mc.player != null) ? mc.player.getX() : 0; }
        public double getY() { Minecraft mc = Minecraft.getInstance(); return (mc != null && mc.player != null) ? mc.player.getY() : 0; }
        public double getZ() { Minecraft mc = Minecraft.getInstance(); return (mc != null && mc.player != null) ? mc.player.getZ() : 0; }
        public float getYaw() { Minecraft mc = Minecraft.getInstance(); return (mc != null && mc.player != null) ? mc.player.getYRot() : 0; }
        public float getPitch() { Minecraft mc = Minecraft.getInstance(); return (mc != null && mc.player != null) ? mc.player.getXRot() : 0; }
        public float getHP() { Minecraft mc = Minecraft.getInstance(); return (mc != null && mc.player != null) ? mc.player.getHealth() : 0; }
        public float getMaxHP() { Minecraft mc = Minecraft.getInstance(); return (mc != null && mc.player != null) ? mc.player.getMaxHealth() : 20; }
        public boolean isSneaking() { Minecraft mc = Minecraft.getInstance(); return mc != null && mc.player != null && mc.player.isCrouching(); }
        public boolean isSprinting() { Minecraft mc = Minecraft.getInstance(); return mc != null && mc.player != null && mc.player.isSprinting(); }

        public ItemWrapper getHeldItem() {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.player == null) return null;
            ItemStack st = mc.player.getMainHandItem();
            return st.isEmpty() ? null : new ItemWrapper(st);
        }

        public String lookingAt() {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.hitResult == null || mc.level == null) return "";
            if (mc.hitResult instanceof BlockHitResult bhr) {
                return BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(bhr.getBlockPos()).getBlock()).toString();
            }
            if (mc.hitResult instanceof EntityHitResult ehr) {
                return ehr.getEntity().getDisplayName().getString();
            }
            return "";
        }
    }

    public static final class ItemWrapper {
        private final ItemStack stack;
        public ItemWrapper(ItemStack stack) { this.stack = stack; }
        public String getName() { return stack.getHoverName().getString(); }
        public String getRegistryName() { return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(); }
        public int getStackSize() { return stack.getCount(); }
        public int getID() { return BuiltInRegistries.ITEM.getId(stack.getItem()); }
    }

    // =========================================================================
    // World
    // =========================================================================
    public static final class WorldApi {
        public boolean isLoaded() {
            Minecraft mc = Minecraft.getInstance();
            return mc != null && mc.level != null && mc.player != null;
        }

        public long getTime() {
            Minecraft mc = Minecraft.getInstance();
            return (mc != null && mc.level != null) ? mc.level.getGameTime() : 0L;
        }

        public String getBlockAt(int x, int y, int z) {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.level == null) return "minecraft:air";
            return BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(new BlockPos(x, y, z)).getBlock()).toString();
        }

        public EntityWrapper[] getAllPlayers() {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.level == null) return new EntityWrapper[0];
            List<EntityWrapper> list = new ArrayList<>();
            for (Player p : mc.level.players()) {
                list.add(new EntityWrapper(p));
            }
            return list.toArray(new EntityWrapper[0]);
        }

        public EntityWrapper[] getAllEntities() {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.level == null) return new EntityWrapper[0];
            List<EntityWrapper> list = new ArrayList<>();
            for (Entity e : mc.level.entitiesForRendering()) {
                list.add(new EntityWrapper(e));
            }
            return list.toArray(new EntityWrapper[0]);
        }

        public void playSound(String id, float vol, float pitch) {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.level == null || mc.player == null || id == null) return;
            Identifier loc = Identifier.tryParse(id.contains(":") ? id : "minecraft:" + id);
            if (loc == null) return;
            SoundEvent se = SoundEvent.createVariableRangeEvent(loc);
            mc.execute(() -> {
                if (mc.level != null && mc.player != null) {
                    mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(), se, SoundSource.PLAYERS, vol, pitch, false);
                }
            });
        }
    }

    public static final class EntityWrapper {
        private final Entity e;
        public EntityWrapper(Entity e) { this.e = e; }
        public String getName() { return e.getDisplayName().getString(); }
        public String getUUID() { return e.getUUID().toString(); }
        public String getClassName() { return e.getClass().getSimpleName(); }
        public double getX() { return e.getX(); }
        public double getY() { return e.getY(); }
        public double getZ() { return e.getZ(); }
        public float getWidth() { return e.getBbWidth(); }
        public float getHeight() { return e.getBbHeight(); }
        public boolean isInvisible() { return e.isInvisible(); }
        public float getHP() { return (e instanceof LivingEntity l) ? l.getHealth() : 0f; }
        public float getMaxHP() { return (e instanceof LivingEntity l) ? l.getMaxHealth() : 0f; }
        public double distanceTo(double x, double y, double z) { return Math.sqrt(e.distanceToSqr(x, y, z)); }
    }

    // =========================================================================
    // Scoreboard & TabList & Client
    // =========================================================================
    public static final class ScoreboardApi {
        public String getTitle() {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.level == null) return "";
            Objective obj = mc.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
            return obj != null ? obj.getDisplayName().getString() : "";
        }

        public String[] getLines() {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.level == null) return new String[0];
            Scoreboard sb = mc.level.getScoreboard();
            Objective obj = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
            if (obj == null) return new String[0];
            List<String> lines = new ArrayList<>();
            for (PlayerScoreEntry entry : sb.listPlayerScores(obj)) {
                if (entry.display() != null) {
                    lines.add(entry.display().getString());
                } else {
                    PlayerTeam team = sb.getPlayersTeam(entry.owner());
                    lines.add(PlayerTeam.formatNameForTeam(team, entry.ownerName()).getString());
                }
            }
            return lines.toArray(new String[0]);
        }
    }

    public static final class TabListApi {
        public String[] getNames() {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null) return new String[0];
            ClientPacketListener conn = mc.getConnection();
            if (conn == null) return new String[0];
            List<String> list = new ArrayList<>();
            for (PlayerInfo info : conn.getListedOnlinePlayers()) {
                Component disp = info.getTabListDisplayName();
                list.add(disp != null ? disp.getString() : info.getProfile().name());
            }
            return list.toArray(new String[0]);
        }
    }

    public static final class ClientApi {
        public int getFPS() {
            Minecraft mc = Minecraft.getInstance();
            return mc != null ? mc.getFps() : 0;
        }

        public boolean isInGui() {
            Minecraft mc = Minecraft.getInstance();
            return mc != null && mc.gui.screen() != null;
        }

        public void showTitle(String title, String subtitle, int fadeIn, int stay, int fadeOut) {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null) return;
            mc.execute(() -> {
                mc.gui.hud.setTimes(fadeIn, stay, fadeOut);
                if (title != null) mc.gui.hud.setTitle(Component.literal(title.replace('&', '§')));
                if (subtitle != null) mc.gui.hud.setSubtitle(Component.literal(subtitle.replace('&', '§')));
            });
        }
    }

    // =========================================================================
    // Renderer (2D HUD via GuiGraphicsExtractor - Vulkan + OpenGL)
    // =========================================================================
    public static final class RendererApi {
        public static final class ScreenApi {
            public int getWidth() { return currentGui != null ? currentGui.guiWidth() : 0; }
            public int getHeight() { return currentGui != null ? currentGui.guiHeight() : 0; }
        }

        public final ScreenApi screen = new ScreenApi();
        public final int WHITE = 0xFFFFFFFF;
        public final int BLACK = 0xFF000000;
        public final int RED = 0xFFFF5555;
        public final int GREEN = 0xFF55FF55;
        public final int AQUA = 0xFF55FFFF;
        public final int GOLD = 0xFFFFAA00;
        public final int YELLOW = 0xFFFFFF55;
        public final int LIGHT_PURPLE = 0xFFFF55FF;
        public final int DARK_PURPLE = 0xFFAA00AA;
        public final int GRAY = 0xFFAAAAAA;

        public int color(int r, int g, int b, int a) {
            return ((a & 0xFF) << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
        }

        public int color(int r, int g, int b) {
            return color(r, g, b, 255);
        }

        public int getScreenWidth() {
            return currentGui != null ? currentGui.guiWidth() : 0;
        }

        public int getScreenHeight() {
            return currentGui != null ? currentGui.guiHeight() : 0;
        }

        public int getStringWidth(String text) {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || text == null) return 0;
            return mc.font.width(text.replace('&', '§'));
        }

        public void drawString(String text, float x, float y) {
            drawString(text, x, y, false);
        }

        public void drawStringWithShadow(String text, float x, float y) {
            drawString(text, x, y, true);
        }

        public void drawString(String text, float x, float y, boolean shadow) {
            Minecraft mc = Minecraft.getInstance();
            if (currentGui == null || mc == null || text == null) return;
            currentGui.text(mc.font, text.replace('&', '§'), Math.round(x), Math.round(y), 0xFFFFFFFF, shadow);
        }

        public void drawRect(int color, float x, float y, float w, float h) {
            if (currentGui == null) return;
            int ix = Math.round(x);
            int iy = Math.round(y);
            currentGui.fill(ix, iy, ix + Math.round(w), iy + Math.round(h), color);
        }
    }

    // =========================================================================
    // RenderLib / 3D Compat Bridge (via Blaze3D Gizmos - Vulkan + OpenGL!)
    // =========================================================================
    public static final class RenderLibApi {
        public void drawEspBox(double x, double y, double z, double w, double h, float r, float g, float b, float a, boolean phase) {
            int stroke = toArgb(r, g, b, a);
            AABB box = new AABB(x - w / 2.0, y, z - w / 2.0, x + w / 2.0, y + h, z + w / 2.0);
            var gizmo = Gizmos.cuboid(box, GizmoStyle.stroke(stroke, 2.0f));
            if (phase) gizmo.setAlwaysOnTop();
        }

        public void drawInnerEspBox(double x, double y, double z, double w, double h, float r, float g, float b, float a, boolean phase) {
            int fill = toArgb(r, g, b, Math.min(0.45f, a));
            int stroke = toArgb(r, g, b, Math.min(1.0f, a + 0.35f));
            AABB box = new AABB(x - w / 2.0, y, z - w / 2.0, x + w / 2.0, y + h, z + w / 2.0);
            var gizmo = Gizmos.cuboid(box, GizmoStyle.strokeAndFill(stroke, 1.8f, fill));
            if (phase) gizmo.setAlwaysOnTop();
        }

        public void drawBaritoneEspBox(double x, double y, double z, double w, double h, float r, float g, float b, float a, boolean phase) {
            drawEspBox(x + w / 2.0, y, z + w / 2.0, w, h, r, g, b, a, phase);
        }

        public void drawLine(double x1, double y1, double z1, double x2, double y2, double z2, float r, float g, float b, float a, float width, boolean phase) {
            var gizmo = Gizmos.line(new Vec3(x1, y1, z1), new Vec3(x2, y2, z2), toArgb(r, g, b, a), width);
            if (phase) gizmo.setAlwaysOnTop();
        }

        public void drawBeacon(double x, double y, double z, float r, float g, float b, float a, boolean phase) {
            int col = toArgb(r, g, b, a);
            var line = Gizmos.line(new Vec3(x + 0.5, y, z + 0.5), new Vec3(x + 0.5, y + 64.0, z + 0.5), col, 2.6f);
            if (phase) line.setAlwaysOnTop();
            drawInnerEspBox(x + 0.5, y, z + 0.5, 1.0, 1.0, r, g, b, a * 0.4f, phase);
        }

        public void drawString3D(String text, double x, double y, double z, boolean phase) {
            var g = Gizmos.billboardText(text.replace('&', '§'), new Vec3(x, y, z), net.minecraft.gizmos.TextGizmo.Style.whiteAndCentered().withScale(0.75f));
            if (phase) g.setAlwaysOnTop();
        }

        private static int toArgb(float r, float g, float b, float a) {
            int ir = Math.max(0, Math.min(255, Math.round(r <= 1.0f ? r * 255f : r)));
            int ig = Math.max(0, Math.min(255, Math.round(g <= 1.0f ? g * 255f : g)));
            int ib = Math.max(0, Math.min(255, Math.round(b <= 1.0f ? b * 255f : b)));
            int ia = Math.max(0, Math.min(255, Math.round(a <= 1.0f ? a * 255f : a)));
            return (ia << 24) | (ir << 16) | (ig << 8) | ib;
        }
    }

    // =========================================================================
    // FileLib (STRICTLY JAILED inside config/ChatTriggers/ — Anti-RAT!)
    // =========================================================================
    public static final class FileLibApi {
        private Path safeResolve(String moduleName, String fileName) {
            if (ctRootDir == null) return null;
            Path target = ctRootDir.resolve("modules").resolve(moduleName).resolve(fileName).normalize();
            if (!target.startsWith(ctRootDir)) {
                throw new SecurityException("ChatTriggers26 Sandbox blocked path escape: " + fileName);
            }
            return target;
        }

        public String read(String moduleName, String fileName) {
            try {
                Path p = safeResolve(moduleName, fileName);
                if (p == null || !Files.exists(p)) return null;
                return Files.readString(p, StandardCharsets.UTF_8);
            } catch (Exception e) {
                return null;
            }
        }

        public boolean write(String moduleName, String fileName, String content) {
            try {
                Path p = safeResolve(moduleName, fileName);
                if (p == null) return false;
                Files.createDirectories(p.getParent());
                Files.writeString(p, content == null ? "" : content, StandardCharsets.UTF_8);
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        public boolean exists(String moduleName, String fileName) {
            try {
                Path p = safeResolve(moduleName, fileName);
                return p != null && Files.exists(p);
            } catch (Exception e) {
                return false;
            }
        }

        public boolean delete(String moduleName, String fileName) {
            try {
                Path p = safeResolve(moduleName, fileName);
                return p != null && Files.deleteIfExists(p);
            } catch (Exception e) {
                return false;
            }
        }
    }
}
