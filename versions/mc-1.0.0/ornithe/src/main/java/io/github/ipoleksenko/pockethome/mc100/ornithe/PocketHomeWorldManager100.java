package io.github.ipoleksenko.pockethome.mc100.ornithe;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.ExtraBlockEntry;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.runtime.PlatformAdapter;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeRuntime;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.core.util.OfflineUuid;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.storage.RegionWorldStorage;

import java.io.File;
import java.nio.file.Path;
import java.util.Collections;
import java.util.UUID;

/**
 * Thin MC 1.0.0 (Ornithe, pre-netty era) PlatformAdapter delegating all PocketHome
 * lifecycle, state-machine, warmup, void-fall, border, bedrock-restore, one-time extras,
 * and daylight time persistence logic to the shared {@link PocketHomeRuntime}.
 */
public final class PocketHomeWorldManager100 implements PlatformAdapter<World, PlayerEntity> {
    private static volatile PocketHomeWorldManager100 instance;

    private final Minecraft mc;
    private final Path mcSavesDir;
    private Path savesRoot;
    private Path pocketHomeRoot;
    private PocketHomeRuntime<World, PlayerEntity> runtime;

    private World sourceWorld;
    private String sourceWorldName;
    private World pocketWorld;
    private boolean switchingWorlds;
    private long tickCounter;

    private PocketHomeWorldManager100(Minecraft mc) {
        this.mc = mc;
        this.mcSavesDir = new File(mc.gameDir, "saves").toPath().toAbsolutePath().normalize();
    }

    private void ensureWorldRoots(String worldDirName) {
        String safeName = (worldDirName != null && !worldDirName.trim().isEmpty())
            ? worldDirName.trim()
            : (this.mc.world != null && this.mc.world.getData() != null && this.mc.world.getData().getName() != null && !this.mc.world.getData().getName().trim().isEmpty()
                ? this.mc.world.getData().getName().trim()
                : "World");
        this.savesRoot = this.mcSavesDir.resolve(safeName).toAbsolutePath().normalize();
        this.pocketHomeRoot = this.savesRoot.resolve(PocketHomeConstants.SAVES_SUBFOLDER);
        this.pocketHomeRoot.toFile().mkdirs();
    }

    public static synchronized PocketHomeWorldManager100 getOrCreate(Minecraft mc) {
        if (instance == null) {
            instance = new PocketHomeWorldManager100(mc);
        }
        return instance;
    }

    public static PocketHomeWorldManager100 get() { return instance; }
    public static boolean isPocketHomeWorld(World world) { return world != null && world.dimension instanceof PocketHomeDimension100; }
    @Override public boolean isPocketWorld(World world) { return isPocketHomeWorld(world); }

    public boolean isRestoringPlatform() { return this.runtime != null && this.runtime.isRestoringPlatform(); }
    public boolean isSwitchingWorlds() { return this.switchingWorlds; }
    public boolean hasPendingTeleport(UUID playerUuid) { return this.runtime != null && this.runtime.hasPendingTeleport(playerUuid); }

    public UUID currentPlayerUuid() {
        String name = (this.mc.session != null && this.mc.session.username != null && !this.mc.session.username.trim().isEmpty())
            ? this.mc.session.username.trim()
            : "Player";
        return OfflineUuid.fromPlayerName(name);
    }

    public Path getActiveWorldDir() {
        return this.runtime == null ? null : this.runtime.getPlayerWorldDir(currentPlayerUuid());
    }

    public void onStartGame(String worldDirName) {
        if (this.switchingWorlds) return;
        this.sourceWorldName = worldDirName;
        this.sourceWorld = null;
        this.pocketWorld = null;
        ensureWorldRoots(worldDirName);
        PocketHomeClient100.onWorldStarted();
        this.runtime = new PocketHomeRuntime<World, PlayerEntity>(
            this, PocketHomeClient100.getConfigStore(), this.savesRoot, "PocketHome 1.0.0"
        );
    }

    public void onShutdown() {
        if (this.runtime != null) {
            this.runtime.shutdown();
            this.runtime = null;
        }
        this.pocketWorld = null;
        this.sourceWorld = null;
        PocketHomeClient100.onWorldStopped();
    }

    public void requestToggle() {
        if (this.mc.player == null || this.mc.world == null || this.mc.isMultiplayer()) {
            if (this.mc.isMultiplayer()) {
                sendMessage(null, "Singleplayer only on Minecraft 1.0.0 (pre-1.3 client/server split).");
            }
            return;
        }
        if (this.runtime == null) {
            ensureWorldRoots(this.sourceWorldName);
            this.runtime = new PocketHomeRuntime<World, PlayerEntity>(
                this, PocketHomeClient100.getConfigStore(), this.savesRoot, "PocketHome 1.0.0"
            );
        }
        this.runtime.requestToggle(this.mc.player);
    }

    public boolean cancelPending(CancelReason reason) {
        return this.runtime != null && this.mc.player != null && this.runtime.cancelPending(this.mc.player, reason);
    }

    public void executeReturn(String reason) {
        if (this.runtime != null && this.mc.player != null) {
            this.runtime.executeReturn(this.mc.player, reason);
        }
    }

    public void onClientTick() {
        this.tickCounter++;
        if (this.mc.player == null || this.mc.world == null || this.mc.isMultiplayer()) return;
        if (PocketHomeClient100.TOGGLE_KEY != null && this.mc.screen == null) {
            while (PocketHomeClient100.TOGGLE_KEY.consumeClick()) {
                requestToggle();
            }
        }
        if (this.runtime != null) {
            this.runtime.onTick(false);
            if (isPocketHomeWorld(this.mc.world) && this.tickCounter % 100L == 0L) {
                this.runtime.saveAll(true);
            }
        }
    }

    public boolean shouldProtectBlockWrite(World world, int x, int y, int z) {
        return this.runtime != null && this.runtime.shouldProtectBlockWrite(world, x, y, z);
    }

    public boolean isAboveMaxBuild(World world, int y) {
        return this.runtime != null && this.runtime.isAboveMaxBuild(world, y);
    }

    // ---- Shared PlatformAdapter implementation ----

    @Override public String getSourceWorldId() {
        return (this.sourceWorldName != null && !this.sourceWorldName.isEmpty())
            ? this.sourceWorldName
            : this.mc.world.getData().getName();
    }
    @Override public UUID getPlayerUuid(PlayerEntity p) { return currentPlayerUuid(); }
    @Override public String getCurrentDimensionKey(PlayerEntity p) {
        if (isPocketHomeWorld(this.mc.world)) {
            return PocketHomeConstants.MOD_ID + ":" + PocketHomeConstants.dimensionPathFor(currentPlayerUuid().toString());
        }
        int id = (this.mc.world != null && this.mc.world.dimension != null) ? this.mc.world.dimension.id : 0;
        return "minecraft:" + id;
    }
    @Override public double getX(PlayerEntity p) { return p.x; }
    @Override public double getY(PlayerEntity p) { return p.y; }
    @Override public double getZ(PlayerEntity p) { return p.z; }
    @Override public float getYaw(PlayerEntity p) { return p.yaw; }
    @Override public float getPitch(PlayerEntity p) { return p.pitch; }
    @Override public void sendMessage(PlayerEntity p, String msg) {
        if (this.mc.gui != null) this.mc.gui.addChatMessage("[PocketHome] " + msg);
        else System.out.println("[PocketHome] " + msg);
    }

    @Override
    public World getOrCreatePocketWorld(UUID owner, long initialDayTime, PocketHomeConfig cfg) {
        if (!isPocketHomeWorld(this.mc.world)) {
            this.sourceWorld = this.mc.world;
            this.sourceWorld.save(true, null);
        }
        if (this.pocketWorld == null) {
            RegionWorldStorage storage = new RegionWorldStorage(this.pocketHomeRoot.toFile(), owner.toString(), false);
            int mode = this.sourceWorld != null ? this.sourceWorld.getData().getDefaultGamemode() : 0;
            this.pocketWorld = new World(storage, owner.toString(), new WorldSettings(0L, mode, false, false), new PocketHomeDimension100());
            this.pocketWorld.setTime(initialDayTime);
            this.pocketWorld.getData().setRaining(false);
            this.pocketWorld.getData().setThundering(false);
            this.pocketWorld.getData().setSpawnPoint(0, cfg.getSpawnY(), 0);
        }
        return this.pocketWorld;
    }

    @Override
    public World resolveSourceWorld(String sourceWorldId, String sourceDimId) {
        if (this.sourceWorld != null) return this.sourceWorld;
        if (sourceWorldId != null) {
            File srcDir = this.mcSavesDir.resolve(sourceWorldId).toFile();
            if (srcDir.isDirectory()) {
                this.sourceWorld = new World(new RegionWorldStorage(this.mcSavesDir.toFile(), sourceWorldId, false), sourceWorldId, new WorldSettings(0L, 0, false, false));
                return this.sourceWorld;
            }
        }
        return null;
    }

    @Override
    public World getDefaultOverworld() {
        if (this.sourceWorld == null) {
            this.sourceWorld = new World(new RegionWorldStorage(this.mcSavesDir.toFile(), "World", false), "World", new WorldSettings(0L, 0, false, false));
        }
        return this.sourceWorld;
    }

    @Override public double[] getWorldSpawn(World w) {
        return new double[]{w.getData().getSpawnX() + 0.5, w.getData().getSpawnY() + 1.0, w.getData().getSpawnZ() + 0.5};
    }
    @Override public boolean isBedrock(World w, int x, int y, int z) { return w.getBlock(x, y, z) == Block.BEDROCK.id; }
    @Override public void setBedrock(World w, int x, int y, int z) { w.setBlock(x, y, z, Block.BEDROCK.id); }

    @Override
    public boolean placeExtraBlock(World w, ExtraBlockEntry entry, int wy) {
        Block block = resolveLegacyBlock(entry.getBlockId());
        if (block == null) return false;
        w.setBlock(entry.getRelativeX(), wy, entry.getRelativeZ(), block.id);
        return true;
    }

    @Override public long getDayTime(World w) { return w.getTime(); }
    @Override public void setDayTime(World w, long t) { w.setTime(t); }

    @Override
    public void teleportToWorld(PlayerEntity player, World target, double x, double y, double z, float yaw, float pitch) {
        this.switchingWorlds = true;
        try {
            player.fallDistance = 0.0F;
            player.velocityY = 0.0;
            this.mc.setWorld(target, isPocketHomeWorld(target) ? "Entering PocketHome..." : "Returning from PocketHome...", player);
            player.setWorld(target);
            this.mc.openScreen(null);
            player.setPositionAndAngles(x, y, z, yaw, pitch);
            player.fallDistance = 0.0F;
            player.velocityY = 0.0;
        } finally {
            this.switchingWorlds = false;
        }
    }

    @Override public void clampPlayerPosition(PlayerEntity p, double x, double y, double z) { p.setPosition(x, y, z); }
    @Override public void tickWorld(World w) {}
    @Override public void saveWorld(World w, boolean force) { w.save(force, null); }
    @Override public Iterable<PlayerEntity> getOnlinePlayers() {
        return this.mc.player == null ? Collections.<PlayerEntity>emptyList() : Collections.singletonList(this.mc.player);
    }

    private static Block resolveLegacyBlock(String rawId) {
        if (rawId == null || rawId.trim().isEmpty()) return null;
        String clean = rawId.trim().toLowerCase();
        if (clean.startsWith("minecraft:")) clean = clean.substring("minecraft:".length());
        try {
            int numeric = Integer.parseInt(clean);
            if (numeric >= 0 && numeric < Block.BY_ID.length) return Block.BY_ID[numeric];
        } catch (NumberFormatException ignored) {}
        if ("stone".equals(clean)) return Block.STONE;
        if ("dirt".equals(clean)) return Block.DIRT;
        if ("cobblestone".equals(clean)) return Block.COBBLESTONE;
        if ("planks".equals(clean) || "oak_planks".equals(clean)) return Block.PLANKS;
        if ("glowstone".equals(clean)) return Block.GLOWSTONE;
        if ("torch".equals(clean)) return Block.TORCH;
        if ("diamond_block".equals(clean)) return Block.DIAMOND_BLOCK;
        if ("bed".equals(clean) || "red_bed".equals(clean)) return Block.BED;
        if ("tnt".equals(clean)) return Block.TNT;
        return null;
    }
}
