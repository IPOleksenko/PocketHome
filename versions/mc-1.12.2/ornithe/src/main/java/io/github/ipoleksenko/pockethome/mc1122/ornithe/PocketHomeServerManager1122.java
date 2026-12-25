package io.github.ipoleksenko.pockethome.mc1122.ornithe;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.ExtraBlockEntry;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.runtime.PlatformAdapter;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeRuntime;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.resource.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.living.player.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.LiteralText;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.gen.WorldGeneratorType;
import net.minecraft.world.storage.AnvilWorldStorage;

import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Thin MC 1.12.2 Ornithe PlatformAdapter powered by {@link PocketHomeRuntime}. */
public final class PocketHomeServerManager1122 implements PlatformAdapter<ServerWorld, ServerPlayerEntity> {
    public static final int DIM_ID_BASE = 1000;
    private static volatile PocketHomeServerManager1122 instance;
    private static final ThreadLocal<Integer> PENDING_DIM_CREATE = new ThreadLocal<Integer>();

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

    public static void markPendingDimCreate(int dimId) { PENDING_DIM_CREATE.set(dimId); }
    public static Integer consumePendingDimCreate() {
        Integer id = PENDING_DIM_CREATE.get();
        PENDING_DIM_CREATE.remove();
        return id;
    }

    private PocketHomeServerManager1122(MinecraftServer server) {
        this.server = server;
        this.savesRoot = server.getFile(server.isSingleplayer() ? "saves/" + server.getWorldSaveName() : server.getWorldSaveName()).toPath().toAbsolutePath().normalize();
        this.pocketHomeRoot = this.savesRoot.resolve(PocketHomeConstants.SAVES_SUBFOLDER);
        this.runtime = new PocketHomeRuntime<ServerWorld, ServerPlayerEntity>(
            this, PocketHomeMod.getConfigStore(), this.savesRoot, "PocketHome 1.12.2 Ornithe"
        );
    }

    public static synchronized PocketHomeServerManager1122 start(MinecraftServer server) {
        instance = new PocketHomeServerManager1122(server);
        return instance;
    }

    public static synchronized void stop() {
        if (instance != null) {
            instance.runtime.shutdown();
            instance.dimToWorld.clear();
            instance = null;
        }
    }

    public static PocketHomeServerManager1122 get() { return instance; }
    public static boolean isPocketHomeDimId(int dimId) { return dimId >= DIM_ID_BASE || (instance != null && instance.dimToUuid.containsKey(dimId)); }
    public static boolean isPocketHomeWorld(World w) { return w != null && w.dimension instanceof PocketHomeDimension1122; }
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
    @Override public UUID getPlayerUuid(ServerPlayerEntity p) { return p.getUuid(); }
    @Override public String getCurrentDimensionKey(ServerPlayerEntity p) {
        if (isPocketHomeWorld(p.world)) {
            UUID owner = this.dimToUuid.get(((PocketHomeDimension1122) p.world.dimension).getPocketDimId());
            return PocketHomeConstants.MOD_ID + ":" + PocketHomeConstants.dimensionPathFor((owner != null ? owner : p.getUuid()).toString());
        }
        return "minecraft:" + p.dimension;
    }
    @Override public double getX(ServerPlayerEntity p) { return p.x; }
    @Override public double getY(ServerPlayerEntity p) { return p.y; }
    @Override public double getZ(ServerPlayerEntity p) { return p.z; }
    @Override public float getYaw(ServerPlayerEntity p) { return p.yaw; }
    @Override public float getPitch(ServerPlayerEntity p) { return p.pitch; }
    @Override public void sendMessage(ServerPlayerEntity p, String msg) { p.sendMessage(new LiteralText("[PocketHome] " + msg)); }

    private static net.minecraft.util.datafix.DataFixerUpper findDataFixer(MinecraftServer server) {
        for (java.lang.reflect.Field f : MinecraftServer.class.getDeclaredFields()) {
            if (net.minecraft.util.datafix.DataFixerUpper.class.isAssignableFrom(f.getType())) {
                try {
                    f.setAccessible(true);
                    return (net.minecraft.util.datafix.DataFixerUpper) f.get(server);
                } catch (IllegalAccessException ignored) {}
            }
        }
        return null;
    }

    @Override
    public ServerWorld getOrCreatePocketWorld(UUID owner, long initialDayTime, PocketHomeConfig cfg) {
        int dimId = allocateDimId(owner);
        ServerWorld existing = this.dimToWorld.get(dimId);
        if (existing != null) return existing;
        AnvilWorldStorage storage = new AnvilWorldStorage(this.pocketHomeRoot.toFile(), owner.toString(), true, findDataFixer(this.server));
        net.minecraft.world.WorldData data = new net.minecraft.world.WorldData(new WorldSettings(0L, this.server.getDefaultGameMode(), false, false, WorldGeneratorType.FLAT), owner.toString());
        ServerWorld world = new ServerWorld(this.server, storage, data, dimId, this.server.profiler);
        world.load();
        world.setTimeOfDay(initialDayTime);
        world.getData().setRaining(false);
        world.getData().setThundering(false);
        world.getData().setSpawnPoint(new BlockPos(0, cfg.getSpawnY(), 0));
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
    @Override public boolean isBedrock(ServerWorld w, int x, int y, int z) { return w.getBlockState(new BlockPos(x, y, z)).getBlock() == Blocks.BEDROCK; }
    @Override public void setBedrock(ServerWorld w, int x, int y, int z) { w.setBlockState(new BlockPos(x, y, z), Blocks.BEDROCK.defaultState(), 2); }

    @Override
    public boolean placeExtraBlock(ServerWorld w, ExtraBlockEntry entry, int wy) {
        Block block = Block.REGISTRY.get(new Identifier(entry.getBlockId()));
        if (block == null || (block == Blocks.AIR && !"minecraft:air".equals(entry.getBlockId()))) return false;
        w.setBlockState(new BlockPos(entry.getRelativeX(), wy, entry.getRelativeZ()), block.defaultState(), 2);
        return true;
    }

    @Override public long getDayTime(ServerWorld w) { return w.getTimeOfDay(); }
    @Override public void setDayTime(ServerWorld w, long t) { w.setTimeOfDay(t); }

    @Override
    public void teleportToWorld(ServerPlayerEntity player, ServerWorld target, double x, double y, double z, float yaw, float pitch) {
        int dimId = target.dimension instanceof PocketHomeDimension1122
            ? ((PocketHomeDimension1122) target.dimension).getPocketDimId()
            : target.dimension.getType().getId();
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
    @Override public void saveWorld(ServerWorld w, boolean force) {
        try { w.save(force, null); } catch (Exception ignored) {}
    }
    @Override public Iterable<ServerPlayerEntity> getOnlinePlayers() { return this.server.getPlayerManager().getAll(); }
}
