package io.github.ipoleksenko.pockethome.shared.unobf;

import com.mojang.serialization.Lifecycle;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.ExtraBlockEntry;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.geometry.PlatformGeometry;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;
import io.github.ipoleksenko.pockethome.core.runtime.PlatformAdapter;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeRuntime;
import io.github.ipoleksenko.pockethome.core.security.PocketHomeAccessControl;
import io.github.ipoleksenko.pockethome.core.security.PocketHomePaths;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import io.github.ipoleksenko.pockethome.shared.unobf.mixin.MinecraftServerAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.clock.ClockNetworkState;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single shared unobfuscated 26.x level manager backed by {@link PocketHomeRuntime}.
 * Eliminates 6 duplicate 450-line PocketHomeLevelManager copies across 26.2 & 26.4.1
 * Fabric, Quilt, Forge, and NeoForge.
 */
public final class PocketHomeUnobfLevelManager implements PlatformAdapter<ServerLevel, ServerPlayer> {
    private static final ResourceKey<DimensionType> POCKET_DIM_TYPE_KEY = ResourceKey.create(
        Registries.DIMENSION_TYPE,
        Identifier.fromNamespaceAndPath(PocketHomeConstants.MOD_ID, "pockethome")
    );
    private static final ResourceKey<Biome> POCKET_BIOME_KEY = ResourceKey.create(
        Registries.BIOME,
        Identifier.fromNamespaceAndPath(PocketHomeConstants.MOD_ID, "pockethome")
    );

    private final MinecraftServer server;
    private final PocketHomeConfigStore configStore;
    private final UnobfCompat compat;
    private final Logger logger;
    private final Path savesRoot;
    private final Path pocketHomeRoot;
    private final PocketHomeRuntime<ServerLevel, ServerPlayer> runtime;

    private final Map<UUID, LevelStorageSource.LevelStorageAccess> accesses = new ConcurrentHashMap<>();
    private final Map<UUID, PrimaryLevelData> levelDatas = new ConcurrentHashMap<>();
    private final Map<UUID, ResourceKey<Level>> levelKeys = new ConcurrentHashMap<>();
    private final Map<UUID, Long> pocketDayTimes = new ConcurrentHashMap<>();
    private final Set<UUID> creatingWorlds = ConcurrentHashMap.newKeySet();
    private long tickCounter = 0L;

    public PocketHomeUnobfLevelManager(MinecraftServer server, PocketHomeConfigStore configStore, UnobfCompat compat, Logger logger, String logTag) {
        this.server = server;
        this.configStore = configStore;
        this.compat = compat;
        this.logger = logger;
        Path worldRoot = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
                this.savesRoot = worldRoot;
        this.pocketHomeRoot = PocketHomePaths.pocketHomeRoot(this.savesRoot);
        try {
            Files.createDirectories(this.pocketHomeRoot);
        } catch (IOException e) {
            logger.error("[PocketHome] Failed creating root {}", this.pocketHomeRoot, e);
        }
        this.runtime = new PocketHomeRuntime<>(this, configStore, this.savesRoot, logTag);
    }

    public static ResourceKey<Level> levelKeyFor(UUID ownerUuid) {
        return ResourceKey.create(
            Registries.DIMENSION,
            Identifier.fromNamespaceAndPath(PocketHomeConstants.MOD_ID, PocketHomeConstants.dimensionPathFor(ownerUuid.toString()))
        );
    }

    public static UUID parseCompactUuid(String compact) {
        return UUID.fromString(compact.substring(0, 8) + "-" + compact.substring(8, 12) + "-"
            + compact.substring(12, 16) + "-" + compact.substring(16, 20) + "-" + compact.substring(20, 32));
    }

    public PocketHomeRuntime<ServerLevel, ServerPlayer> getRuntime() { return this.runtime; }
    public int getLoadedWorldCount() { return this.levelKeys.size(); }
    public void requestToggle(ServerPlayer player) { this.runtime.requestToggle(player); }
    public boolean executeEnterImmediate(ServerPlayer player) { return this.runtime.executeEnter(player); }
    public boolean executeReturn(ServerPlayer player, String reason) { return this.runtime.executeReturn(player, reason); }
    public ServerLevel getLoadedPocketWorld(UUID ownerUuid) { return this.runtime.getLoadedPocketWorld(ownerUuid); }
    public Path getWorldDir(UUID ownerUuid) { return this.runtime.getPlayerWorldDir(ownerUuid); }
    public boolean cancelPending(ServerPlayer player, CancelReason reason) { return this.runtime.cancelPending(player, reason); }
    public void removePending(UUID playerUuid) { this.runtime.cancelPending(this.server.getPlayerList().getPlayer(playerUuid), CancelReason.DISCONNECTED); }
    public void saveAll() { this.runtime.saveAll(true); }

    public ServerLevel resolveDynamicWorld(String dimensionId) {
        String compact = PocketHomeConstants.extractCompactUuidFromDimensionId(dimensionId);
        if (compact == null) return null;
        try {
            return this.runtime.getOrCreatePocketWorld(parseCompactUuid(compact));
        } catch (Exception e) {
            this.logger.error("[PocketHome] Failed lazy-resolving {}", dimensionId, e);
            return null;
        }
    }

    public void onServerTick() {
        this.tickCounter++;
        this.runtime.onTick(false);
        for (Map.Entry<UUID, ResourceKey<Level>> entry : this.levelKeys.entrySet()) {
            UUID owner = entry.getKey();
            ServerLevel level = this.server.getLevel(entry.getValue());
            if (level == null) continue;
            if (Boolean.TRUE.equals(level.getGameRules().get(GameRules.ADVANCE_TIME))) {
                this.pocketDayTimes.compute(owner, (k, v) -> (v == null ? 1000L : v) + 1L);
            }
            if (this.tickCounter % 20L == 0L) {
                ClientboundSetTimePacket pkt = timePacketFor(owner, level);
                for (ServerPlayer p : level.players()) p.connection.send(pkt);
            }
        }
    }

    private ClientboundSetTimePacket timePacketFor(UUID owner, ServerLevel level) {
        long dayTime = this.pocketDayTimes.getOrDefault(owner, 1000L);
        Holder<WorldClock> clock = this.server.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK).getOrThrow(WorldClocks.OVERWORLD);
        return new ClientboundSetTimePacket(level.getGameTime(), Map.of(clock, new ClockNetworkState(dayTime, 0.0F, 1.0F)));
    }

    public void shutdown() {
        this.runtime.shutdown();
        MinecraftServerAccessor accessor = (MinecraftServerAccessor) this.server;
        for (Map.Entry<UUID, ResourceKey<Level>> e : this.levelKeys.entrySet()) {
            ServerLevel lvl = accessor.pockethome$getLevels().remove(e.getValue());
            if (lvl != null) {
                try { lvl.close(); } catch (Exception ignored) {}
            }
            LevelStorageSource.LevelStorageAccess acc = this.accesses.remove(e.getKey());
            if (acc != null) {
                try { acc.close(); } catch (Exception ignored) {}
            }
        }
        this.levelKeys.clear();
        this.levelDatas.clear();
        this.pocketDayTimes.clear();
    }

    // ---- PlatformAdapter implementation ----

    @Override public String getSourceWorldId() { return this.server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString(); }
    @Override public UUID getPlayerUuid(ServerPlayer p) { return p.getUUID(); }
    @Override public String getCurrentDimensionKey(ServerPlayer p) { return p.level().dimension().identifier().toString(); }
    @Override public boolean isPocketWorld(ServerLevel w) { return PocketHomeUnobfShared.isPocketHomeLevel(w); }
    @Override public double getX(ServerPlayer p) { return p.getX(); }
    @Override public double getY(ServerPlayer p) { return p.getY(); }
    @Override public double getZ(ServerPlayer p) { return p.getZ(); }
    @Override public float getYaw(ServerPlayer p) { return p.getYRot(); }
    @Override public float getPitch(ServerPlayer p) { return p.getXRot(); }
    @Override public void sendMessage(ServerPlayer p, String msg) { p.sendSystemMessage(Component.literal("[PocketHome] " + msg)); }

    @Override
    public ServerLevel getOrCreatePocketWorld(UUID owner, long initialDayTime, PocketHomeConfig cfg) {
        ResourceKey<Level> existingKey = this.levelKeys.get(owner);
        if (existingKey != null) {
            ServerLevel existing = this.server.getLevel(existingKey);
            if (existing != null) return existing;
        }
        if (!this.creatingWorlds.add(owner)) return null;
        LevelStorageSource.LevelStorageAccess access = null;
        try {
            LevelStorageSource storageSource = LevelStorageSource.createDefault(this.pocketHomeRoot);
            access = storageSource.createAccess(owner.toString());
            ((PocketHomeStorageMarker) access).pockethome$markAsPocketHomeRoot();

            LevelSettings.DifficultySettings diff = new LevelSettings.DifficultySettings(Difficulty.NORMAL, false, false);
            LevelSettings settings = new LevelSettings(owner.toString(), GameType.SURVIVAL, diff, true, WorldDataConfiguration.DEFAULT);
            PrimaryLevelData levelData = new PrimaryLevelData(settings, PrimaryLevelData.SpecialWorldProperty.NONE, Lifecycle.stable());
            levelData.setGameTime(0L);
            levelData.setInitialized(true);

            Holder<DimensionType> dimTypeHolder = this.server.registryAccess().lookupOrThrow(Registries.DIMENSION_TYPE).getOrThrow(POCKET_DIM_TYPE_KEY);
            Holder<Biome> biomeHolder = this.server.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(POCKET_BIOME_KEY);
            LevelStem stem = this.compat.createPocketStem(dimTypeHolder, biomeHolder);
            ResourceKey<Level> levelKey = levelKeyFor(owner);

            MinecraftServerAccessor accessor = (MinecraftServerAccessor) this.server;
            ServerLevel serverLevel = this.compat.createServerLevel(this.server, accessor.pockethome$getExecutor(), access, levelData, levelKey, stem);

            GameRules rules = serverLevel.getGameRules();
            rules.set(GameRules.SPAWN_MOBS, false, this.server);
            rules.set(GameRules.SPAWN_MONSTERS, false, this.server);
            rules.set(GameRules.SPAWN_PATROLS, false, this.server);
            rules.set(GameRules.SPAWN_PHANTOMS, false, this.server);
            rules.set(GameRules.SPAWN_WANDERING_TRADERS, false, this.server);
            rules.set(GameRules.SPAWN_WARDENS, false, this.server);
            rules.set(GameRules.MOB_GRIEFING, false, this.server);
            rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0, this.server);
            rules.set(GameRules.ADVANCE_WEATHER, false, this.server);
            rules.set(GameRules.ADVANCE_TIME, true, this.server);
            rules.set(GameRules.KEEP_INVENTORY, true, this.server);
            rules.set(GameRules.FALL_DAMAGE, false, this.server);
            rules.set(GameRules.FIRE_DAMAGE, false, this.server);
            rules.set(GameRules.DROWNING_DAMAGE, false, this.server);
            rules.set(GameRules.FREEZE_DAMAGE, false, this.server);

            WorldBorder border = serverLevel.getWorldBorder();
            border.setCenter(0.0, 0.0);
            border.setSize(PlatformGeometry.borderDiameterBlocks(cfg.getBorderRadiusChunks()));
            border.setDamagePerBlock(0.0);
            border.setWarningBlocks(4);
            accessor.pockethome$getLevels().put(levelKey, serverLevel);
            // Do not call serverLevel.setRespawnData(...) here: on 1.21.9+ it delegates globally to
            // MinecraftServer.setRespawnData() and overwrites the server respawn dimension, breaking
            // /schedule timers that anchor to findRespawnDimension().getGameTime().
            this.pocketDayTimes.put(owner, initialDayTime);

            this.accesses.put(owner, access);
            this.levelDatas.put(owner, levelData);
            this.levelKeys.put(owner, levelKey);
            return serverLevel;
        } catch (Exception e) {
            if (access != null) {
                try { access.close(); } catch (IOException ignored) {}
            }
            throw new RuntimeException("Failed creating PocketHome for " + owner, e);
        } finally {
            this.creatingWorlds.remove(owner);
        }
    }

    @Override
    public ServerLevel resolveSourceWorld(String sourceWorldId, String sourceDimId) {
        if (sourceDimId == null || PocketHomeConstants.isPocketHomeDimensionId(sourceDimId)) return null;
        Identifier src = Identifier.tryParse(sourceDimId);
        return src == null ? null : this.server.getLevel(ResourceKey.create(Registries.DIMENSION, src));
    }

    @Override public ServerLevel getDefaultOverworld() { return this.server.overworld(); }

    @Override
    public double[] getWorldSpawn(ServerLevel w) {
        BlockPos sp = w.getRespawnData().pos();
        return new double[]{sp.getX() + 0.5, sp.getY() + 1.0, sp.getZ() + 0.5};
    }

    @Override public boolean isBedrock(ServerLevel w, int x, int y, int z) { return w.getBlockState(new BlockPos(x, y, z)).is(Blocks.BEDROCK); }
    @Override public void setBedrock(ServerLevel w, int x, int y, int z) {
        PocketHomeGenerationGuard.runAuthorizedWrite(() -> w.setBlock(new BlockPos(x, y, z), Blocks.BEDROCK.defaultBlockState(), 3));
    }

    @Override
    public boolean placeExtraBlock(ServerLevel w, ExtraBlockEntry entry, int wy) {
        Identifier bid = Identifier.tryParse(entry.getBlockId());
        Optional<Holder.Reference<Block>> opt = bid == null ? Optional.empty() : BuiltInRegistries.BLOCK.get(bid);
        if (opt.isEmpty() || (opt.get().value() == Blocks.AIR && !"minecraft:air".equals(entry.getBlockId()))) return false;
        PocketHomeGenerationGuard.runAuthorizedWrite(() -> w.setBlock(new BlockPos(entry.getRelativeX(), wy, entry.getRelativeZ()), opt.get().value().defaultBlockState(), 3));
        return true;
    }

    @Override
    public long getDayTime(ServerLevel w) {
        String compact = PocketHomeConstants.extractCompactUuidFromDimensionId(w.dimension().identifier().toString());
        return compact == null ? 1000L : this.pocketDayTimes.getOrDefault(parseCompactUuid(compact), 1000L);
    }

    @Override
    public void setDayTime(ServerLevel w, long t) {
        String compact = PocketHomeConstants.extractCompactUuidFromDimensionId(w.dimension().identifier().toString());
        if (compact != null) this.pocketDayTimes.put(parseCompactUuid(compact), t);
    }

    @Override
    public void teleportToWorld(ServerPlayer player, ServerLevel target, double x, double y, double z, float yaw, float pitch) {
        if (isPocketWorld(target)) {
            this.compat.sendRegisterDimension(player, target.dimension().identifier());
        }
        player.resetFallDistance();
        player.teleportTo(target, x, y, z, Set.of(), yaw, pitch, false);
        player.resetFallDistance();
        player.setDeltaMovement(new Vec3(player.getDeltaMovement().x, 0.0, player.getDeltaMovement().z));
        player.connection.send(new ClientboundSetEntityMotionPacket(player));
        player.connection.send(new ClientboundInitializeBorderPacket(target.getWorldBorder()));
        if (isPocketWorld(target)) {
            String compact = PocketHomeConstants.extractCompactUuidFromDimensionId(target.dimension().identifier().toString());
            UUID owner = compact == null ? player.getUUID() : parseCompactUuid(compact);
            player.connection.send(timePacketFor(owner, target));
        } else {
            player.connection.send(this.server.clockManager().createFullSyncPacket());
            this.compat.clearInvulnerableTime(player);
        }
    }

    @Override
    public void clampPlayerPosition(ServerPlayer player, double x, double y, double z) {
        player.teleportTo(player.level(), x, y, z, Set.of(), player.getYRot(), player.getXRot(), false);
    }

    @Override public void tickWorld(ServerLevel w) {}

    @Override
    public void saveWorld(ServerLevel w, boolean force) {
        try {
            w.save(null, true, false);
            String compact = PocketHomeConstants.extractCompactUuidFromDimensionId(w.dimension().identifier().toString());
            if (compact != null) {
                UUID owner = parseCompactUuid(compact);
                LevelStorageSource.LevelStorageAccess acc = this.accesses.get(owner);
                PrimaryLevelData data = this.levelDatas.get(owner);
                if (acc != null && data != null) acc.saveDataTag(data);
            }
        } catch (Exception e) {
            this.logger.error("[PocketHome] Failed saving {}", w.dimension().identifier(), e);
        }
    }

    @Override public Iterable<ServerPlayer> getOnlinePlayers() { return this.server.getPlayerList().getPlayers(); }

    public boolean canAccessOwnOrAdmin(ServerPlayer actor, UUID ownerUuid) {
        return PocketHomeAccessControl.canAccessWorld(actor.getUUID(), ownerUuid, false);
    }
}
