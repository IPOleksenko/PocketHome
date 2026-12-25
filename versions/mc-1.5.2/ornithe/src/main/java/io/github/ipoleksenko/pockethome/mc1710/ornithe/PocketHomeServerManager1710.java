package io.github.ipoleksenko.pockethome.mc1710.ornithe;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.ExtraBlockEntry;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.runtime.PlatformAdapter;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeRuntime;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.core.util.OfflineUuid;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.mob.player.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.gen.WorldGeneratorType;
import net.minecraft.world.storage.AnvilWorldStorage;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Thin MC 1.4-1.5.2 Ornithe PlatformAdapter (entity.mob.player + 7-arg ServerWorld + String sendMessage). */
public final class PocketHomeServerManager1710 implements PlatformAdapter<ServerWorld, ServerPlayerEntity> {
    public static final int DIM_ID_BASE = 1000;
    private static volatile PocketHomeServerManager1710 instance;

    private final MinecraftServer server;
    private final Path savesRoot;
    private final Path pocketHomeRoot;
    private final PocketHomeRuntime<ServerWorld, ServerPlayerEntity> runtime;
    private final Map<UUID, Integer> uuidToDim = new ConcurrentHashMap<UUID, Integer>();
    private final Map<Integer, UUID> dimToUuid = new ConcurrentHashMap<Integer, UUID>();
    private final Map<Integer, ServerWorld> dimToWorld = new ConcurrentHashMap<Integer, ServerWorld>();
    private final ThreadLocal<PendingTransfer> pendingTransfer = new ThreadLocal<PendingTransfer>();
    private int nextDimId = DIM_ID_BASE;

    public static final class PendingTransfer {
        public final double x, y, z;
        public final float yaw, pitch;
        public PendingTransfer(double x, double y, double z, float yaw, float pitch) {
            this.x = x; this.y = y; this.z = z; this.yaw = yaw; this.pitch = pitch;
        }
    }

    private PocketHomeServerManager1710(MinecraftServer server) {
        this.server = server;
        this.savesRoot = server.getFile(server.isSingleplayer() ? "saves/" + server.getWorldSaveName() : server.getWorldSaveName()).toPath().toAbsolutePath().normalize();
        this.pocketHomeRoot = this.savesRoot.resolve(PocketHomeConstants.SAVES_SUBFOLDER);
        this.runtime = new PocketHomeRuntime<ServerWorld, ServerPlayerEntity>(
            this, PocketHomeMod.getConfigStore(), this.savesRoot, "PocketHome 1.5.2 Ornithe"
        );
    }

    public static synchronized PocketHomeServerManager1710 start(MinecraftServer server) { instance = new PocketHomeServerManager1710(server); return instance; }
    public static synchronized void stop() {
        if (instance != null) { instance.runtime.shutdown(); instance.dimToWorld.clear(); instance = null; }
    }
    public static PocketHomeServerManager1710 get() { return instance; }
    public static boolean isPocketHomeDimId(int dimId) { return instance != null && instance.dimToUuid.containsKey(dimId); }
    public static boolean isPocketHomeWorld(World w) { return w != null && w.dimension instanceof PocketHomeDimension1710; }
    @Override public boolean isPocketWorld(ServerWorld w) { return isPocketHomeWorld(w); }

    public ServerWorld getPocketWorld(int dimId) { return this.dimToWorld.get(dimId); }
    public Path getPlayerWorldDir(UUID owner) { return this.runtime.getPlayerWorldDir(owner); }
    public void requestToggle(ServerPlayerEntity p) { this.runtime.requestToggle(p); }
    public void executeReturn(ServerPlayerEntity p, String r) { this.runtime.executeReturn(p, r); }
    public boolean cancelPending(ServerPlayerEntity p, CancelReason r) { return this.runtime.cancelPending(p, r); }
    public void tickWorldsAndPlayers() { this.runtime.onTick(true); }
    public void saveAll(boolean force) { this.runtime.saveAll(force); }
    public boolean shouldProtectBlockWrite(World w, int x, int y, int z) { return w instanceof ServerWorld && this.runtime.shouldProtectBlockWrite((ServerWorld) w, x, y, z); }
    public boolean isAboveMaxBuild(World w, int y) { return w instanceof ServerWorld && this.runtime.isAboveMaxBuild((ServerWorld) w, y); }

    public void applyPendingTransfer(Entity entity, ServerWorld destWorld) {
        PendingTransfer t = this.pendingTransfer.get();
        this.pendingTransfer.remove();
        if (t != null) {
            entity.setPositionAndAngles(t.x, t.y, t.z, t.yaw, t.pitch);
            entity.fallDistance = 0.0F;
            entity.velocityY = 0.0;
        }
        destWorld.addEntity(entity);
        destWorld.tickEntity(entity, false);
        entity.setWorld(destWorld);
    }

    private int allocateDimId(UUID owner) {
        Integer existing = this.uuidToDim.get(owner);
        if (existing != null) return existing;
        int id = this.nextDimId++;
        while (this.dimToUuid.containsKey(id)) id = this.nextDimId++;
        this.uuidToDim.put(owner, id);
        this.dimToUuid.put(id, owner);
        return id;
    }

    @Override public String getSourceWorldId() { return this.server.getWorldSaveName(); }
    @Override public UUID getPlayerUuid(ServerPlayerEntity p) { return OfflineUuid.fromPlayerName(p.getName()); }
    @Override public String getCurrentDimensionKey(ServerPlayerEntity p) {
        if (isPocketHomeWorld(p.world)) {
            UUID owner = this.dimToUuid.get(p.dimension);
            return PocketHomeConstants.MOD_ID + ":" + PocketHomeConstants.dimensionPathFor((owner != null ? owner : getPlayerUuid(p)).toString());
        }
        return "minecraft:" + p.dimension;
    }
    @Override public double getX(ServerPlayerEntity p) { return p.x; }
    @Override public double getY(ServerPlayerEntity p) { return p.y; }
    @Override public double getZ(ServerPlayerEntity p) { return p.z; }
    @Override public float getYaw(ServerPlayerEntity p) { return p.yaw; }
    @Override public float getPitch(ServerPlayerEntity p) { return p.pitch; }
    @Override public void sendMessage(ServerPlayerEntity p, String msg) { p.sendMessage("[PocketHome] " + msg); }

    @Override
    public ServerWorld getOrCreatePocketWorld(UUID owner, long initialDayTime, PocketHomeConfig cfg) {
        int dimId = allocateDimId(owner);
        ServerWorld existing = this.dimToWorld.get(dimId);
        if (existing != null) return existing;
        AnvilWorldStorage storage = new AnvilWorldStorage(this.pocketHomeRoot.toFile(), owner.toString(), true);
        WorldSettings settings = new WorldSettings(0L, this.server.getDefaultGameMode(), false, false, WorldGeneratorType.FLAT);
        ServerWorld world = new ServerWorld(this.server, storage, owner.toString(), dimId, settings, this.server.profiler, this.server.getLogger());
        world.setTimeOfDay(initialDayTime);
        world.getData().setRaining(false);
        world.getData().setThundering(false);
        world.getData().setSpawnPoint(0, cfg.getSpawnY(), 0);
        this.dimToWorld.put(dimId, world);
        return world;
    }

    @Override
    public ServerWorld resolveSourceWorld(String sourceWorldId, String sourceDimId) {
        if (sourceDimId == null || !sourceDimId.startsWith("minecraft:")) return null;
        try { return this.server.getWorld(Integer.parseInt(sourceDimId.substring("minecraft:".length()))); }
        catch (NumberFormatException ignored) { return null; }
    }

    @Override public ServerWorld getDefaultOverworld() { return this.server.getWorld(0); }
    @Override public double[] getWorldSpawn(ServerWorld w) {
        return new double[]{w.getData().getSpawnX() + 0.5, w.getData().getSpawnY() + 1.0, w.getData().getSpawnZ() + 0.5};
    }
    @Override public boolean isBedrock(ServerWorld w, int x, int y, int z) { return w.getBlock(x, y, z) == Block.BEDROCK.id; }
    @Override public void setBedrock(ServerWorld w, int x, int y, int z) { w.setBlockWithMetadata(x, y, z, Block.BEDROCK.id, 0, 2); }

    @Override
    public boolean placeExtraBlock(ServerWorld w, ExtraBlockEntry entry, int wy) {
        Block block = resolveBlock(entry.getBlockId());
        if (block == null) return false;
        w.setBlockWithMetadata(entry.getRelativeX(), wy, entry.getRelativeZ(), block.id, 0, 2);
        return true;
    }

    private static Block resolveBlock(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        String clean = raw.trim().toLowerCase();
        if (clean.startsWith("minecraft:")) clean = clean.substring("minecraft:".length());
        try {
            int num = Integer.parseInt(clean);
            if (num >= 0 && num < Block.BY_ID.length) return Block.BY_ID[num];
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

    @Override public long getDayTime(ServerWorld w) { return w.getTimeOfDay(); }
    @Override public void setDayTime(ServerWorld w, long t) { w.setTimeOfDay(t); }

    @Override
    public void teleportToWorld(ServerPlayerEntity player, ServerWorld target, double x, double y, double z, float yaw, float pitch) {
        int dimId = target.dimension.id;
        this.pendingTransfer.set(new PendingTransfer(x, y, z, yaw, pitch));
        player.fallDistance = 0.0F;
        player.velocityY = 0.0;
        this.server.getPlayerManager().changeDimension(player, dimId);
        player.fallDistance = 0.0F;
        player.velocityY = 0.0;
        player.networkHandler.teleport(x, y, z, yaw, pitch);
    }

    @Override public void clampPlayerPosition(ServerPlayerEntity p, double x, double y, double z) {
        p.networkHandler.teleport(x, y, z, p.yaw, p.pitch);
    }
    @Override public void tickWorld(ServerWorld w) { w.tick(); w.tickEntities(); }
    @Override public void saveWorld(ServerWorld w, boolean force) { try { w.save(force, null); } catch (Exception ignored) {} }
    @Override public Iterable<ServerPlayerEntity> getOnlinePlayers() {
        List<ServerPlayerEntity> out = new ArrayList<ServerPlayerEntity>();
        for (Object o : this.server.getPlayerManager().players) out.add((ServerPlayerEntity) o);
        return out;
    }
}