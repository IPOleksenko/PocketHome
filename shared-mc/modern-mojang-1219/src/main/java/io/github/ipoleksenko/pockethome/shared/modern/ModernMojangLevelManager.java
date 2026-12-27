package io.github.ipoleksenko.pockethome.shared.modern;

import com.google.common.collect.ImmutableList;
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
import io.github.ipoleksenko.pockethome.shared.modern.mixin.MinecraftServerAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.PrimaryLevelData;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single shared modern obfuscated (1.20.1 + 1.21.1) level manager backed by {@link PocketHomeRuntime}.
 * Replaces ~4,740 duplicated lines across Fabric, Quilt, Forge, and NeoForge.
 */
public final class ModernMojangLevelManager implements PlatformAdapter<ServerLevel, ServerPlayer> {
    private final MinecraftServer server;
    private final PocketHomeConfigStore configStore;
    private final ModernMojangCompat compat;
    private final Logger logger;
    private final ResourceKey<DimensionType> pocketDimTypeKey;
    private final ResourceKey<Biome> pocketBiomeKey;
    private final Path savesRoot;
    private final Path pocketHomeRoot;
    private final PocketHomeRuntime<ServerLevel, ServerPlayer> runtime;

    private final Map<UUID, LevelStorageSource.LevelStorageAccess> accesses = new ConcurrentHashMap<>();
    private final Map<UUID, PrimaryLevelData> levelDatas = new ConcurrentHashMap<>();
    private final Map<UUID, ResourceKey<Level>> levelKeys = new ConcurrentHashMap<>();
    private final Set<UUID> creatingWorlds = ConcurrentHashMap.newKeySet();

    public ModernMojangLevelManager(MinecraftServer server, PocketHomeConfigStore configStore, ModernMojangCompat compat, Logger logger, String logTag) {
        this.server = server;
        this.configStore = configStore;
        this.compat = compat;
        this.logger = logger;
        this.pocketDimTypeKey = ResourceKey.create(Registries.DIMENSION_TYPE, compat.id(PocketHomeConstants.MOD_ID, "pockethome"));
        this.pocketBiomeKey = ResourceKey.create(Registries.BIOME, compat.id(PocketHomeConstants.MOD_ID, "pockethome"));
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

    public static UUID parseCompactUuid(String compact) {
        return UUID.fromString(compact.substring(0, 8) + "-" + compact.substring(8, 12) + "-"
            + compact.substring(12, 16) + "-" + compact.substring(16, 20) + "-" + compact.substring(20, 32));
    }

    public ResourceKey<Level> levelKeyFor(UUID ownerUuid) {
        return ResourceKey.create(Registries.DIMENSION, this.compat.id(PocketHomeConstants.MOD_ID, PocketHomeConstants.dimensionPathFor(ownerUuid.toString())));
    }

    public PocketHomeRuntime<ServerLevel, ServerPlayer> getRuntime() { return this.runtime; }
    public int getLoadedWorldCount() { return this.levelKeys.size(); }
    public void requestToggle(ServerPlayer p) { this.runtime.requestToggle(p); }
    public void executeReturn(ServerPlayer p, String reason) { this.runtime.executeReturn(p, reason); }
    public boolean cancelPending(ServerPlayer p, CancelReason r) { return this.runtime.cancelPending(p, r); }
    public void removePending(UUID uuid) { this.runtime.cancelPending(this.server.getPlayerList().getPlayer(uuid), CancelReason.DISCONNECTED); }
    public void saveAll() { this.runtime.saveAll(true); }
    public void onServerTick() { this.runtime.onTick(true); }

    public void requestExplicitEnter(ServerPlayer player, UUID targetOwnerUuid) {
        boolean isAdmin = player.hasPermissions(2);
        if (!PocketHomeAccessControl.canAccessWorld(player.getUUID(), targetOwnerUuid, isAdmin)) {
            player.sendSystemMessage(Component.literal("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN));
            return;
        }
        if (targetOwnerUuid.equals(player.getUUID())) {
            this.runtime.requestToggle(player);
        } else {
            ServerLevel target = this.runtime.getOrCreatePocketWorld(targetOwnerUuid);
            PocketHomeConfig cfg = this.configStore.getActiveConfig();
            PlatformGeometry geom = cfg.getPlatformGeometry();
            teleportToWorld(player, target, geom.getCenterEntityX(), cfg.getSpawnY(), geom.getCenterEntityZ(), 0.0F, 0.0F);
        }
    }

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

    public void shutdown() {
        this.runtime.shutdown();
        MinecraftServerAccessor accessor = (MinecraftServerAccessor) this.server;
        for (Map.Entry<UUID, ResourceKey<Level>> e : this.levelKeys.entrySet()) {
            ServerLevel lvl = accessor.pockethome$getLevels().remove(e.getValue());
            if (lvl != null) { try { lvl.close(); } catch (Exception ignored) {} }
            LevelStorageSource.LevelStorageAccess acc = this.accesses.remove(e.getKey());
            if (acc != null) { try { acc.close(); } catch (Exception ignored) {} }
        }
        this.levelKeys.clear();
        this.levelDatas.clear();
    }

    // ---- PlatformAdapter implementation ----

    @Override public String getSourceWorldId() { return this.server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString(); }
    @Override public UUID getPlayerUuid(ServerPlayer p) { return p.getUUID(); }
    @Override public String getCurrentDimensionKey(ServerPlayer p) { return p.level().dimension().location().toString(); }
    @Override public boolean isPocketWorld(ServerLevel w) { return ModernMojangShared.isPocketHomeLevel(w); }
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
            Path worldDir = PocketHomePaths.playerWorldDir(this.savesRoot, owner);
            LevelStorageSource storageSource = LevelStorageSource.createDefault(this.pocketHomeRoot);
            access = storageSource.createAccess(owner.toString());
            ((PocketHomeStorageMarker) access).pockethome$markAsPocketHomeRoot();

            GameRules rules = createGameRulesCompat(this.server);
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
            rules.getRule(GameRules.RULE_DOINSOMNIA).set(false, null);
            rules.getRule(GameRules.RULE_DO_PATROL_SPAWNING).set(false, null);
            rules.getRule(GameRules.RULE_DO_TRADER_SPAWNING).set(false, null);
            rules.getRule(GameRules.RULE_DO_WARDEN_SPAWNING).set(false, null);
            rules.getRule(GameRules.RULE_MOBGRIEFING).set(false, null);
            rules.getRule(GameRules.RULE_DOFIRETICK).set(false, null);
            rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
            rules.getRule(GameRules.RULE_DAYLIGHT).set(true, null);
            rules.getRule(GameRules.RULE_KEEPINVENTORY).set(true, null);
            rules.getRule(GameRules.RULE_FALL_DAMAGE).set(false, null);
            rules.getRule(GameRules.RULE_FIRE_DAMAGE).set(false, null);
            rules.getRule(GameRules.RULE_DROWNING_DAMAGE).set(false, null);
            rules.getRule(GameRules.RULE_FREEZE_DAMAGE).set(false, null);

            LevelSettings settings = new LevelSettings(owner.toString(), GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT);
            PrimaryLevelData levelData = new PrimaryLevelData(settings, new WorldOptions(0L, false, false), PrimaryLevelData.SpecialWorldProperty.NONE, Lifecycle.stable());
            levelData.setDayTime(initialDayTime);
            levelData.setGameTime(0L);
            levelData.setInitialized(true);

            try {
                Path levelDat = worldDir.resolve("level.dat");
                if (Files.exists(levelDat)) {
                    CompoundTag root = this.compat.readCompressedNbt(levelDat);
                    applySavedLevelDatTime(root, levelData);
                }
            } catch (Exception ignored) {}

            Holder<DimensionType> dimTypeHolder = getRegistryHolderCompat(this.server.registryAccess(), Registries.DIMENSION_TYPE, this.pocketDimTypeKey);
            Holder<Biome> biomeHolder = getRegistryHolderCompat(this.server.registryAccess(), Registries.BIOME, this.pocketBiomeKey);
            LevelStem stem = new LevelStem(dimTypeHolder, this.compat.createVoidGenerator(biomeHolder));
            ResourceKey<Level> levelKey = levelKeyFor(owner);

            MinecraftServerAccessor accessor = (MinecraftServerAccessor) this.server;
            ServerLevel serverLevel = new ServerLevel(
                this.server, accessor.pockethome$getExecutor(), access, levelData, levelKey, stem, false, 0L, ImmutableList.of(), false, null
            );

            WorldBorder border = serverLevel.getWorldBorder();
            border.setCenter(0.0, 0.0);
            border.setSize(PlatformGeometry.borderDiameterBlocks(cfg.getBorderRadiusChunks()));
            border.setDamagePerBlock(0.0);
            border.setWarningBlocks(4);
            // Do not call serverLevel.setRespawnData(...) here: on 1.21.9+ it delegates globally to
            // MinecraftServer.setRespawnData() and overwrites the server respawn dimension.
            accessor.pockethome$getLevels().put(levelKey, serverLevel);

            this.accesses.put(owner, access);
            this.levelDatas.put(owner, levelData);
            this.levelKeys.put(owner, levelKey);
            return serverLevel;
        } catch (Exception e) {
            if (access != null) { try { access.close(); } catch (IOException ignored) {} }
            throw new RuntimeException("Failed creating PocketHome for " + owner, e);
        } finally {
            this.creatingWorlds.remove(owner);
        }
    }

    @Override
    public ServerLevel resolveSourceWorld(String sourceWorldId, String sourceDimId) {
        if (sourceDimId == null || PocketHomeConstants.isPocketHomeDimensionId(sourceDimId)) return null;
        ResourceLocation src = ResourceLocation.tryParse(sourceDimId);
        return src == null ? null : this.server.getLevel(ResourceKey.create(Registries.DIMENSION, src));
    }

    @Override public ServerLevel getDefaultOverworld() { return this.server.overworld(); }
    @Override public double[] getWorldSpawn(ServerLevel w) {
        BlockPos sp = getSharedSpawnPosCompat(w);
        return new double[]{sp.getX() + 0.5, sp.getY() + 1.0, sp.getZ() + 0.5};
    }
    @Override public boolean isBedrock(ServerLevel w, int x, int y, int z) { return w.getBlockState(new BlockPos(x, y, z)).is(Blocks.BEDROCK); }
    @Override public void setBedrock(ServerLevel w, int x, int y, int z) {
        PocketHomeGenerationGuard.runAuthorizedWrite(() -> w.setBlock(new BlockPos(x, y, z), Blocks.BEDROCK.defaultBlockState(), 3));
    }
    @Override public boolean placeExtraBlock(ServerLevel w, ExtraBlockEntry entry, int wy) {
        BlockState state = ModernMojangBlockHelper.resolveExtraBlockState(entry);
        if (state == null) return false;
        PocketHomeGenerationGuard.runAuthorizedWrite(() -> w.setBlock(new BlockPos(entry.getRelativeX(), wy, entry.getRelativeZ()), state, 3));
        return true;
    }
    @Override public long getDayTime(ServerLevel w) { return w.getDayTime(); }
    @Override public void setDayTime(ServerLevel w, long t) { w.setDayTime(t); }

    @Override
    public void teleportToWorld(ServerPlayer player, ServerLevel target, double x, double y, double z, float yaw, float pitch) {
        if (isPocketWorld(target)) this.compat.sendRegisterDimension(player, target.dimension().location());
        player.fallDistance = 0.0F;
        teleportToCompat(player, target, x, y, z, yaw, pitch);
        player.fallDistance = 0.0F;
        player.setDeltaMovement(player.getDeltaMovement().x, 0.0, player.getDeltaMovement().z);
        player.connection.send(new ClientboundSetEntityMotionPacket(player));
        player.connection.send(new ClientboundInitializeBorderPacket(target.getWorldBorder()));
        player.connection.send(new ClientboundSetTimePacket(target.getGameTime(), target.getDayTime(), target.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)));
    }

    @Override public void clampPlayerPosition(ServerPlayer player, double x, double y, double z) {
        teleportToCompat(player, (ServerLevel) player.level(), x, y, z, player.getYRot(), player.getXRot());
    }
    @Override public void tickWorld(ServerLevel w) {
        String compact = PocketHomeConstants.extractCompactUuidFromDimensionId(w.dimension().location().toString());
        if (compact == null) return;
        PrimaryLevelData data = this.levelDatas.get(parseCompactUuid(compact));
        if (data != null) {
            data.setGameTime(data.getGameTime() + 1L);
            if (w.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)) {
                data.setDayTime(data.getDayTime() + 1L);
            }
        }
    }
    @Override public void saveWorld(ServerLevel w, boolean force) {
        try {
            w.save(null, true, false);
            String compact = PocketHomeConstants.extractCompactUuidFromDimensionId(w.dimension().location().toString());
            if (compact != null) {
                UUID owner = parseCompactUuid(compact);
                LevelStorageSource.LevelStorageAccess acc = this.accesses.get(owner);
                PrimaryLevelData data = this.levelDatas.get(owner);
                if (acc != null && data != null) acc.saveDataTag(this.server.registryAccess(), data);
            }
        } catch (Exception e) {
            this.logger.error("[PocketHome] Failed saving {}", w.dimension().location(), e);
        }
    }
    @Override public Iterable<ServerPlayer> getOnlinePlayers() { return this.server.getPlayerList().getPlayers(); }

    public static void applySavedLevelDatTime(CompoundTag root, PrimaryLevelData levelData) {
        if (root == null) return;
        net.minecraft.nbt.Tag dataTag = root.get("Data");
        if (!(dataTag instanceof CompoundTag data)) return;
        Long dayTime = parseNbtLong(data.get("DayTime"));
        if (dayTime != null) levelData.setDayTime(dayTime);
        Long gameTime = parseNbtLong(data.get("Time"));
        if (gameTime != null) levelData.setGameTime(gameTime);
    }

    private static Long parseNbtLong(net.minecraft.nbt.Tag tag) {
        if (tag == null) return null;
        String s = tag.toString().trim();
        if (s.endsWith("L") || s.endsWith("l")) s = s.substring(0, s.length() - 1);
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    public static <T> Holder<T> getRegistryHolderCompat(net.minecraft.core.RegistryAccess access, ResourceKey<? extends Registry<T>> regKey, ResourceKey<T> key) {
        try {
            Object reg = access.getClass().getMethod("registryOrThrow", ResourceKey.class).invoke(access, regKey);
            return (Holder<T>) reg.getClass().getMethod("getHolderOrThrow", ResourceKey.class).invoke(reg, key);
        } catch (NoSuchMethodException ignored) {
        } catch (Exception e) {
            throw new RuntimeException("Failed resolving registry holder for " + key, e);
        }
        try {
            Object reg = access.getClass().getMethod("lookupOrThrow", ResourceKey.class).invoke(access, regKey);
            return (Holder<T>) reg.getClass().getMethod("getOrThrow", ResourceKey.class).invoke(reg, key);
        } catch (Exception e) {
            throw new RuntimeException("Failed resolving lookup holder for " + key, e);
        }
    }

    public static GameRules createGameRulesCompat(MinecraftServer server) {
        try {
            return GameRules.class.getConstructor().newInstance();
        } catch (NoSuchMethodException ignored) {
        } catch (Exception e) {
            throw new RuntimeException("Failed constructing GameRules()", e);
        }
        try {
            Object features = server.getWorldData().enabledFeatures();
            for (java.lang.reflect.Constructor<?> ctor : GameRules.class.getConstructors()) {
                Class<?>[] p = ctor.getParameterTypes();
                if (p.length == 1 && p[0].isAssignableFrom(features.getClass())) {
                    return (GameRules) ctor.newInstance(features);
                }
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed constructing GameRules(FeatureFlagSet)", e);
        }
        throw new RuntimeException("No compatible GameRules constructor found");
    }

    public static void teleportToCompat(ServerPlayer player, ServerLevel target, double x, double y, double z, float yaw, float pitch) {
        try {
            for (java.lang.reflect.Method m : ServerPlayer.class.getMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 8
                    && p[0] == ServerLevel.class
                    && p[1] == double.class && p[2] == double.class && p[3] == double.class
                    && p[4] == java.util.Set.class
                    && p[5] == float.class && p[6] == float.class
                    && p[7] == boolean.class) {
                    m.invoke(player, target, x, y, z, java.util.Set.of(), yaw, pitch, false);
                    return;
                }
            }
            for (java.lang.reflect.Method m : ServerPlayer.class.getMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 7
                    && p[0] == ServerLevel.class
                    && p[1] == double.class && p[2] == double.class && p[3] == double.class
                    && p[4] == java.util.Set.class
                    && p[5] == float.class && p[6] == float.class) {
                    m.invoke(player, target, x, y, z, java.util.Set.of(), yaw, pitch);
                    return;
                }
            }
            for (java.lang.reflect.Method m : ServerPlayer.class.getMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 6
                    && p[0] == ServerLevel.class
                    && p[1] == double.class && p[2] == double.class && p[3] == double.class
                    && p[4] == float.class && p[5] == float.class) {
                    m.invoke(player, target, x, y, z, yaw, pitch);
                    return;
                }
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed invoking ServerPlayer.teleportTo compat", e);
        }
        throw new RuntimeException("No compatible ServerPlayer.teleportTo signature found");
    }

    private static BlockPos getSharedSpawnPosCompat(ServerLevel level) {
        try {
            return (BlockPos) level.getClass().getMethod("getSharedSpawnPos").invoke(level);
        } catch (NoSuchMethodException ignored) {
        } catch (Exception e) {
            throw new RuntimeException("Failed invoking getSharedSpawnPos", e);
        }
        try {
            Object respawnData = level.getClass().getMethod("getRespawnData").invoke(level);
            return (BlockPos) respawnData.getClass().getMethod("pos").invoke(respawnData);
        } catch (Exception e) {
            throw new RuntimeException("Failed invoking getRespawnData().pos()", e);
        }
    }
}
