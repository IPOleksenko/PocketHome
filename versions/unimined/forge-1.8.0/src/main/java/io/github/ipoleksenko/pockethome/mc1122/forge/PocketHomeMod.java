package io.github.ipoleksenko.pockethome.mc1122.forge;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.ExtraBlockEntry;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.geometry.BlockCoordinate;
import io.github.ipoleksenko.pockethome.core.geometry.PlatformGeometry;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.security.PocketHomeAccessControl;
import io.github.ipoleksenko.pockethome.core.security.PocketHomePaths;
import io.github.ipoleksenko.pockethome.core.state.PlayerTeleportRecord;
import io.github.ipoleksenko.pockethome.core.state.PocketHomeWorldState;
import io.github.ipoleksenko.pockethome.core.state.ReturnPoint;
import io.github.ipoleksenko.pockethome.core.state.TeleportStateMachine;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.core.teleport.PendingTeleport;
import io.github.ipoleksenko.pockethome.core.teleport.PendingTeleportManager;
import io.github.ipoleksenko.pockethome.core.teleport.TeleportRequestHandler;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeLocalization;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import io.github.ipoleksenko.pockethome.core.util.MiniJson;
import net.minecraft.block.Block;
import net.minecraft.block.BlockCommandBlock;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.network.play.server.S03PacketTimeUpdate;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.GameRules;
import net.minecraft.world.Teleporter;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.border.WorldBorder;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.EntityInteractEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.terraingen.DecorateBiomeEvent;
import net.minecraftforge.event.terraingen.OreGenEvent;
import net.minecraftforge.event.terraingen.PopulateChunkEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.ExplosionEvent;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.IWorldGenerator;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppedEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod(
    modid = PocketHomeConstants.MOD_ID,
    name = PocketHomeConstants.MOD_NAME,
    version = PocketHomeConstants.MOD_VERSION,
    acceptableRemoteVersions = "*",
    guiFactory = "io.github.ipoleksenko.pockethome.mc1122.forge.PocketHomeGuiFactory"
)
public final class PocketHomeMod {
    public static final Logger LOGGER = LogManager.getLogger(PocketHomeConstants.MOD_NAME);
    public static final int VERSION_TOP_EXCLUSIVE_Y = 256;
    private static final int PROVIDER_ID = 19999;
    private static final int DIM_ID_BASE = 20000;
    private static final int DEFAULT_BIOME_ID = 213;

    public static PocketHomeConfigStore CONFIG_STORE;
    public static BiomePocketHome POCKET_BIOME;

    private static final Map<UUID, Integer> UUID_TO_DIM = new ConcurrentHashMap<UUID, Integer>();
    private static final Map<Integer, UUID> DIM_TO_UUID = new ConcurrentHashMap<Integer, UUID>();
    private static final Map<UUID, PlayerTeleportRecord> RECORDS = new ConcurrentHashMap<UUID, PlayerTeleportRecord>();
    private static final PendingTeleportManager PENDING = new PendingTeleportManager();
    private static Path savesRoot;
    private static long tickCounter = 0L;
    private static int nextDimId = DIM_ID_BASE;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        Path configDir = event.getModConfigurationDirectory().toPath();
        PocketHomeLocalization.loadOverrides(configDir.resolve(PocketHomeConstants.MOD_ID).resolve("lang"), "en_us");
        CONFIG_STORE = new PocketHomeConfigStore(configDir.resolve(PocketHomeConstants.CONFIG_FILE_NAME), VERSION_TOP_EXCLUSIVE_Y);
        PocketHomeForgeConfig.init(configDir.resolve("pockethome.cfg").toFile(), VERSION_TOP_EXCLUSIVE_Y);
        try {
            CONFIG_STORE.saveCandidate(PocketHomeForgeConfig.readAndValidate(VERSION_TOP_EXCLUSIVE_Y));
        } catch (IOException e) {
            LOGGER.error("[PocketHome] Failed syncing Forge config; using defaults.", e);
        }
        POCKET_BIOME = new BiomePocketHome(DEFAULT_BIOME_ID);
        BiomeDictionary.registerBiomeType(POCKET_BIOME, BiomeDictionary.Type.END);
        DimensionManager.registerProviderType(PROVIDER_ID, WorldProviderPocketHome.class, false);
        PocketHomeNetwork.register();
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.TERRAIN_GEN_BUS.register(this);
        MinecraftForge.ORE_GEN_BUS.register(this);
        LOGGER.info("[PocketHome] Initialized by {} (MC 1.8.x Forge)", PocketHomeConstants.AUTHOR);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (event.getSide().isClient()) {
            PocketHomeClientHandler.register();
            MinecraftForge.EVENT_BUS.register(new PocketHomeClientHandler());
        }
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        installWorldGeneratorIsolation();
    }

    @SuppressWarnings("unchecked")
    public static synchronized void installWorldGeneratorIsolation() {
        try {
            java.lang.reflect.Field gensField = GameRegistry.class.getDeclaredField("worldGenerators");
            java.lang.reflect.Field idxField = GameRegistry.class.getDeclaredField("worldGeneratorIndex");
            java.lang.reflect.Field sortedField = GameRegistry.class.getDeclaredField("sortedGeneratorList");
            gensField.setAccessible(true);
            idxField.setAccessible(true);
            sortedField.setAccessible(true);
            java.util.Set<IWorldGenerator> gens = (java.util.Set<IWorldGenerator>) gensField.get(null);
            Map<IWorldGenerator, Integer> idx = (Map<IWorldGenerator, Integer>) idxField.get(null);
            java.util.List<IWorldGenerator> snapshot = new java.util.ArrayList<IWorldGenerator>(gens);
            int wrapped = 0;
            for (IWorldGenerator gen : snapshot) {
                if (gen instanceof PocketHomeWorldGenFilter) continue;
                Integer weight = idx.remove(gen);
                gens.remove(gen);
                PocketHomeWorldGenFilter filter = new PocketHomeWorldGenFilter(gen);
                gens.add(filter);
                if (weight != null) idx.put(filter, weight);
                wrapped++;
            }
            if (wrapped > 0) sortedField.set(null, null);
        } catch (Throwable t) {
            LOGGER.warn("[PocketHome] Could not wrap Forge IWorldGenerators: {}", t.getMessage());
        }
    }

    private static final class PocketHomeWorldGenFilter implements IWorldGenerator {
        private final IWorldGenerator delegate;
        PocketHomeWorldGenFilter(IWorldGenerator delegate) { this.delegate = delegate; }
        @Override
        public void generate(java.util.Random random, int chunkX, int chunkZ, World world,
                             net.minecraft.world.chunk.IChunkProvider chunkGenerator,
                             net.minecraft.world.chunk.IChunkProvider chunkProvider) {
            if (isPocketHomeWorld(world)) return;
            delegate.generate(random, chunkX, chunkZ, world, chunkGenerator, chunkProvider);
        }
    }

    @Mod.EventHandler
    public void onServerStarting(FMLServerStartingEvent event) {
        installWorldGeneratorIsolation();
        try {
            PocketHomeForgeConfig.CONFIG.load();
            CONFIG_STORE.saveCandidate(PocketHomeForgeConfig.readAndValidate(VERSION_TOP_EXCLUSIVE_Y));
        } catch (IOException ignored) {}
        CONFIG_STORE.lockForActiveWorld();
        Path worldDir = event.getServer().worldServers[0].getSaveHandler().getWorldDirectory().toPath().toAbsolutePath().normalize();
        savesRoot = worldDir;
        loadDimensionRegistry();
        event.registerServerCommand(new PocketHomeCommand());
    }

    @Mod.EventHandler
    public void onServerStopped(FMLServerStoppedEvent event) {
        saveDimensionRegistry();
        for (Integer dimId : DIM_TO_UUID.keySet()) {
            if (DimensionManager.isDimensionRegistered(dimId)) DimensionManager.unregisterDimension(dimId);
        }
        UUID_TO_DIM.clear(); DIM_TO_UUID.clear(); RECORDS.clear(); PENDING.clear();
        LAST_FOOD_LEVEL.clear(); SPAWN_SNAPSHOTS.clear();
        CONFIG_STORE.unlockAfterWorldStopped();
    }

    @SubscribeEvent
    public void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (!PocketHomeConstants.MOD_ID.equals(event.modID) || PocketHomeForgeConfig.CONFIG == null) return;
        if (event.isWorldRunning || CONFIG_STORE.isLocked()) {
            PocketHomeForgeConfig.CONFIG.load();
            LOGGER.warn("[PocketHome] {}", PocketHomeMessages.CONFIG_LOCKED_EN);
            return;
        }
        PocketHomeConfig validated = PocketHomeForgeConfig.readAndValidate(VERSION_TOP_EXCLUSIVE_Y);
        PocketHomeForgeConfig.CONFIG.save();
        try { CONFIG_STORE.saveCandidate(validated); } catch (IOException ignored) {}
    }

    public static UUID getOwnerUuidForDimId(int dimId) { return DIM_TO_UUID.get(dimId); }
    public static boolean isPocketHomeWorld(World world) { return world != null && DIM_TO_UUID.containsKey(world.provider.getDimensionId()); }
    public static int getLoadedCount() { return UUID_TO_DIM.size(); }

    private static String dimIdStringFor(int dimId) {
        UUID owner = DIM_TO_UUID.get(dimId);
        return owner == null ? "dim:" + dimId : PocketHomeConstants.MOD_ID + ":" + PocketHomeConstants.dimensionPathFor(owner.toString());
    }

    private static synchronized int getOrRegisterDimId(UUID ownerUuid) {
        Integer existing = UUID_TO_DIM.get(ownerUuid);
        if (existing != null) return existing;
        int id = nextDimId++;
        while (DimensionManager.isDimensionRegistered(id)) id = nextDimId++;
        UUID_TO_DIM.put(ownerUuid, id);
        DIM_TO_UUID.put(id, ownerUuid);
        DimensionManager.registerDimension(id, PROVIDER_ID);
        saveDimensionRegistry();
        return id;
    }

    private static void loadDimensionRegistry() {
        if (savesRoot == null) return;
        Path file = PocketHomePaths.pocketHomeRoot(savesRoot).resolve("dimension_registry.json");
        if (!Files.exists(file)) return;
        try {
            Map<String, Object> map = MiniJson.parseObject(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
            for (Map.Entry<String, Object> e : map.entrySet()) {
                UUID u = UUID.fromString(e.getKey());
                int d = ((Number) e.getValue()).intValue();
                UUID_TO_DIM.put(u, d);
                DIM_TO_UUID.put(d, u);
                if (!DimensionManager.isDimensionRegistered(d)) DimensionManager.registerDimension(d, PROVIDER_ID);
                nextDimId = Math.max(nextDimId, d + 1);
            }
        } catch (Exception e) {
            LOGGER.warn("[PocketHome] Could not load dimension registry: {}", e.getMessage());
        }
    }

    private static void saveDimensionRegistry() {
        if (savesRoot == null) return;
        Path file = PocketHomePaths.pocketHomeRoot(savesRoot).resolve("dimension_registry.json");
        try {
            Files.createDirectories(file.getParent());
            Map<String, Object> map = new LinkedHashMap<String, Object>();
            for (Map.Entry<UUID, Integer> e : UUID_TO_DIM.entrySet()) map.put(e.getKey().toString(), e.getValue());
            Files.write(file, (MiniJson.stringify(map) + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {}
    }

    public static void requestToggle(MinecraftServer server, EntityPlayerMP player) {
        PlayerTeleportRecord rec = RECORDS.getOrDefault(player.getUniqueID(), PlayerTeleportRecord.initial(player.getUniqueID(), System.currentTimeMillis()));
        TeleportRequestHandler.Action act = TeleportRequestHandler.resolveToggleAction(rec, dimIdStringFor(player.dimension));
        if (act == TeleportRequestHandler.Action.RETURN_TO_SOURCE) {
            executeReturn(server, player, "hotkey");
        } else if (act == TeleportRequestHandler.Action.ENTER_OWN) {
            int delay = CONFIG_STORE.getActiveConfig().getTeleportDelaySeconds();
            PendingTeleportManager.ScheduleResult res = PENDING.scheduleOrCheck(player.getUniqueID(), PendingTeleport.Direction.ENTER, player.posX, player.posY, player.posZ, delay, tickCounter);
            if (res.getStatus() == PendingTeleportManager.ScheduleStatus.EXECUTE_NOW) executeEnter(server, player, player.getUniqueID());
            else if (res.getStatus() == PendingTeleportManager.ScheduleStatus.SCHEDULED) player.addChatMessage(new ChatComponentText("[PocketHome] Teleporting in " + delay + " second(s)..."));
        }
    }

    private static final class ExactTeleporter extends Teleporter {
        private final double x, y, z;
        private final float yaw, pitch;
        ExactTeleporter(WorldServer world, double x, double y, double z, float yaw, float pitch) {
            super(world);
            this.x = x; this.y = y; this.z = z; this.yaw = yaw; this.pitch = pitch;
        }
        @Override public void placeInPortal(Entity e, float rotationYaw) {
            e.setLocationAndAngles(x, y, z, yaw, pitch);
            e.motionX = 0; e.motionY = 0; e.motionZ = 0;
        }
        @Override public boolean placeInExistingPortal(Entity e, float rotationYaw) { return false; }
        @Override public boolean makePortal(Entity e) { return false; }
        @Override public void removeStalePortalLocations(long time) {}
    }

    public static void executeEnter(MinecraftServer server, EntityPlayerMP player, UUID ownerUuid) {
        if (!PocketHomeAccessControl.canAccessWorld(player.getUniqueID(), ownerUuid, player.canCommandSenderUseCommand(2, "pockethome"))) {
            player.addChatMessage(new ChatComponentText("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN));
            return;
        }
        if (isPocketHomeWorld(player.worldObj)) { executeReturn(server, player, "reenter_guard"); return; }
        int dimId = getOrRegisterDimId(ownerUuid);
        DimensionManager.initDimension(dimId);
        WorldServer target = DimensionManager.getWorld(dimId);
        if (target == null) return;
        PocketHomeConfig cfg = CONFIG_STORE.getActiveConfig();
        configureWorld(target, ownerUuid, cfg);
        ReturnPoint rp = new ReturnPoint(server.getFolderName(), String.valueOf(player.dimension), player.posX, player.posY, player.posZ, player.rotationYaw, player.rotationPitch, System.currentTimeMillis());
        PlayerTeleportRecord rec = RECORDS.getOrDefault(player.getUniqueID(), PlayerTeleportRecord.initial(player.getUniqueID(), System.currentTimeMillis()));
        TeleportStateMachine.TransitionResult begin = TeleportStateMachine.beginEnter(rec, dimIdStringFor(player.dimension), dimIdStringFor(dimId), rp, System.currentTimeMillis());
        if (!begin.isAccepted()) return;
        captureSpawnSnapshot(player);
        PlatformGeometry geom = cfg.getPlatformGeometry();
        server.getConfigurationManager().transferPlayerToDimension(player, dimId, new ExactTeleporter(target, geom.getCenterEntityX(), cfg.getSpawnY(), geom.getCenterEntityZ(), 0F, 0F));
        player.setLocationAndAngles(geom.getCenterEntityX(), cfg.getSpawnY(), geom.getCenterEntityZ(), 0F, 0F);
        player.playerNetServerHandler.setPlayerLocation(geom.getCenterEntityX(), cfg.getSpawnY(), geom.getCenterEntityZ(), 0F, 0F);
        player.fallDistance = 0F; player.motionX = 0; player.motionY = 0; player.motionZ = 0;
        player.playerNetServerHandler.sendPacket(new S12PacketEntityVelocity(player));
        RECORDS.put(player.getUniqueID(), TeleportStateMachine.completeEnter(begin.getRecord(), System.currentTimeMillis()).getRecord());
    }

    public static void executeReturn(MinecraftServer server, EntityPlayerMP player, String reason) {
        PlayerTeleportRecord rec = RECORDS.getOrDefault(player.getUniqueID(), PlayerTeleportRecord.initial(player.getUniqueID(), System.currentTimeMillis()));
        TeleportStateMachine.TransitionResult begin = TeleportStateMachine.beginReturn(rec, dimIdStringFor(player.dimension), System.currentTimeMillis());
        if (!begin.isAccepted()) return;
        ReturnPoint rp = begin.getRecord().getReturnPoint();
        int destDim = 0; boolean fallback = true;
        if (rp != null) {
            try {
                int parsed = Integer.parseInt(rp.getSourceDimensionId());
                if (DimensionManager.isDimensionRegistered(parsed) && !DIM_TO_UUID.containsKey(parsed)) { destDim = parsed; fallback = false; }
            } catch (NumberFormatException ignored) {}
        }
        WorldServer destWorld = server.worldServerForDimension(destDim);
        double dx = fallback ? destWorld.getSpawnPoint().getX() + 0.5 : rp.getX();
        double dy = fallback ? destWorld.getSpawnPoint().getY() + 1.0 : rp.getY();
        double dz = fallback ? destWorld.getSpawnPoint().getZ() + 0.5 : rp.getZ();
        float yaw = fallback ? 0F : rp.getYaw();
        float pitch = fallback ? 0F : rp.getPitch();
        player.fallDistance = 0F;
        server.getConfigurationManager().transferPlayerToDimension(player, destDim, new ExactTeleporter(destWorld, dx, dy, dz, yaw, pitch));
        player.setLocationAndAngles(dx, dy, dz, yaw, pitch);
        player.playerNetServerHandler.setPlayerLocation(dx, dy, dz, yaw, pitch);
        restoreAndClearSpawnSnapshot(player);
        player.fallDistance = 0F; player.motionY = 0;
        player.playerNetServerHandler.sendPacket(new S12PacketEntityVelocity(player));
        player.hurtResistantTime = 0;
        RECORDS.put(player.getUniqueID(), TeleportStateMachine.completeReturn(begin.getRecord(), System.currentTimeMillis()).getRecord());
        if (fallback) player.addChatMessage(new ChatComponentText("[PocketHome] " + String.format(PocketHomeMessages.FALLBACK_DIMENSION_MISSING_EN, rp == null ? "<missing>" : rp.getSourceDimensionId())));
    }

    private static void configureWorld(WorldServer level, UUID ownerUuid, PocketHomeConfig cfg) {
        GameRules rules = level.getGameRules();
        rules.setOrCreateGameRule("doMobSpawning", "false");
        rules.setOrCreateGameRule("mobGriefing", "false");
        rules.setOrCreateGameRule("doFireTick", "false");
        rules.setOrCreateGameRule("doDaylightCycle", "true");
        rules.setOrCreateGameRule("keepInventory", "true");
        WorldBorder border = level.getWorldBorder();
        border.setCenter(0.0, 0.0);
        border.setTransition(PlatformGeometry.borderDiameterBlocks(cfg.getBorderRadiusChunks()));
        PlatformGeometry geom = cfg.getPlatformGeometry();
        IBlockState bedrock = Blocks.bedrock.getDefaultState();
        for (BlockCoordinate c : geom.allPlatformBlocks()) {
            BlockPos pos = new BlockPos(c.getX(), c.getY(), c.getZ());
            if (level.getBlockState(pos).getBlock() != Blocks.bedrock) level.setBlockState(pos, bedrock, 3);
        }
        try {
            Path stateFile = PocketHomePaths.worldStateFile(savesRoot, ownerUuid);
            PocketHomeWorldState state = PocketHomeWorldState.loadOrCreate(stateFile, ownerUuid, cfg.getPlatformSize(), cfg.getMaxBuildHeight(), cfg.getBorderRadiusChunks(), System.currentTimeMillis());
            if (!state.isInitialExtrasGenerated()) {
                for (ExtraBlockEntry entry : cfg.getExtraBlocks()) {
                    Block b = Block.getBlockFromName(entry.getBlockId());
                    if (b == null || (b == Blocks.air && !"minecraft:air".equals(entry.getBlockId()))) continue;
                    level.setBlockState(new BlockPos(entry.getRelativeX(), PocketHomeConstants.PLATFORM_Y + entry.getHeightAboveBedrock(), entry.getRelativeZ()), b.getDefaultState(), 3);
                }
                state.markExtrasGenerated().withSavedDayTime(level.getWorldTime()).save(stateFile);
            }
        } catch (IOException ignored) {}
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null) return;
        tickCounter++;
        for (Object obj : server.getConfigurationManager().playerEntityList) { EntityPlayerMP p = (EntityPlayerMP) obj;
            CancelReason moved = PENDING.checkMovement(p.getUniqueID(), p.posX, p.posY, p.posZ);
            if (moved != null) p.addChatMessage(new ChatComponentText("[PocketHome] " + moved.getDefaultEnglishMessage()));
            if (isPocketHomeWorld(p.worldObj) && PocketHomeProtectionPolicy.shouldTriggerVoidReturn(p.posY)) executeReturn(server, p, "void_fall");
        }
        for (PendingTeleport pt : PENDING.drainReady(tickCounter)) {
            EntityPlayerMP p = server.getConfigurationManager().getPlayerByUUID(pt.getPlayerUuid());
            if (p != null) {
                if (pt.getDirection() == PendingTeleport.Direction.ENTER) executeEnter(server, p, p.getUniqueID());
                else executeReturn(server, p, "warmup_complete");
            }
        }
        if (tickCounter % 20L == 0L) {
            for (Integer dimId : DIM_TO_UUID.keySet()) {
                WorldServer ws = DimensionManager.getWorld(dimId);
                if (ws != null) {
                    S03PacketTimeUpdate pkt = new S03PacketTimeUpdate(ws.getTotalWorldTime(), ws.getWorldTime(), ws.getGameRules().getGameRuleBooleanValue("doDaylightCycle"));
                    for (Object ep : ws.playerEntities) {
                        if (ep instanceof EntityPlayerMP) ((EntityPlayerMP) ep).playerNetServerHandler.sendPacket(pkt);
                    }
                }
            }
        }
    }

    @SubscribeEvent public void onLivingAttack(LivingAttackEvent e) {
        if (e.entityLiving instanceof EntityPlayer) {
            if (!e.entityLiving.worldObj.isRemote) { CancelReason c = PENDING.cancel(e.entityLiving.getUniqueID(), CancelReason.DAMAGED); if (c != null) ((EntityPlayer) e.entityLiving).addChatMessage(new ChatComponentText("[PocketHome] " + c.getDefaultEnglishMessage())); }
            if (isPocketHomeWorld(e.entityLiving.worldObj)) e.setCanceled(true);
        }
    }
    @SubscribeEvent public void onLivingHurt(LivingHurtEvent e) {
        if (e.entityLiving instanceof EntityPlayer) {
            if (!e.entityLiving.worldObj.isRemote) { CancelReason c = PENDING.cancel(e.entityLiving.getUniqueID(), CancelReason.DAMAGED); if (c != null) ((EntityPlayer) e.entityLiving).addChatMessage(new ChatComponentText("[PocketHome] " + c.getDefaultEnglishMessage())); }
            if (isPocketHomeWorld(e.entityLiving.worldObj)) e.setCanceled(true);
        }
    }
    @SubscribeEvent public void onAttackEntity(AttackEntityEvent e) { if (!e.entityPlayer.worldObj.isRemote) { CancelReason c = PENDING.cancel(e.entityPlayer.getUniqueID(), CancelReason.ATTACKED); if (c != null) e.entityPlayer.addChatMessage(new ChatComponentText("[PocketHome] " + c.getDefaultEnglishMessage())); } }
    @SubscribeEvent public void onEntityInteract(EntityInteractEvent e) { if (!e.entityPlayer.worldObj.isRemote) { CancelReason c = PENDING.cancel(e.entityPlayer.getUniqueID(), CancelReason.ENTITY_INTERACTION); if (c != null) e.entityPlayer.addChatMessage(new ChatComponentText("[PocketHome] " + c.getDefaultEnglishMessage())); } }
    @SubscribeEvent public void onExplosionDetonate(ExplosionEvent.Detonate e) { if (isPocketHomeWorld(e.world)) e.getAffectedBlocks().clear(); }
    @SubscribeEvent public void onBlockBreak(BlockEvent.BreakEvent e) {
        if (!e.world.isRemote && e.getPlayer() != null) { CancelReason c = PENDING.cancel(e.getPlayer().getUniqueID(), CancelReason.BLOCK_INTERACTION); if (c != null) e.getPlayer().addChatMessage(new ChatComponentText("[PocketHome] " + c.getDefaultEnglishMessage())); }
        if (!isPocketHomeWorld(e.world)) return;
        BlockPos pos = e.pos;
        if (PocketHomeProtectionPolicy.shouldProtectBedrockBlock(pos.getX(), pos.getY(), pos.getZ(), CONFIG_STORE.getActiveConfig())) { e.setCanceled(true); return; }
        if (e.state.getBlock() instanceof BlockCommandBlock && !PocketHomeAccessControl.isStrictOwnerOfDimension(e.getPlayer().getUniqueID(), dimIdStringFor(e.world.provider.getDimensionId()))) { e.getPlayer().addChatMessage(new ChatComponentText("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN)); e.setCanceled(true); }
    }
    @SubscribeEvent public void onBlockPlace(BlockEvent.PlaceEvent e) {
        if (!e.world.isRemote && e.player != null) { CancelReason c = PENDING.cancel(e.player.getUniqueID(), CancelReason.BLOCK_INTERACTION); if (c != null) e.player.addChatMessage(new ChatComponentText("[PocketHome] " + c.getDefaultEnglishMessage())); }
        if (!isPocketHomeWorld(e.world)) return;
        PocketHomeConfig cfg = CONFIG_STORE.getActiveConfig();
        if (PocketHomeProtectionPolicy.isAboveMaxBuildHeight(e.pos.getY(), cfg)) { e.player.addChatMessage(new ChatComponentText("[PocketHome] " + String.format(PocketHomeMessages.BUILD_HEIGHT_LIMIT_EN, cfg.getMaxBuildHeight()))); e.setCanceled(true); return; }
        if (e.placedBlock.getBlock() instanceof BlockCommandBlock && !PocketHomeAccessControl.isStrictOwnerOfDimension(e.player.getUniqueID(), dimIdStringFor(e.world.provider.getDimensionId()))) { e.player.addChatMessage(new ChatComponentText("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN)); e.setCanceled(true); }
    }
    @SubscribeEvent public void onPlayerInteract(PlayerInteractEvent e) {
        if (e.entityPlayer != null && !e.world.isRemote) {
            CancelReason r = e.action == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK ? CancelReason.ATTACKED : (e.action == PlayerInteractEvent.Action.RIGHT_CLICK_AIR ? CancelReason.ITEM_USED : CancelReason.BLOCK_INTERACTION);
            CancelReason c = PENDING.cancel(e.entityPlayer.getUniqueID(), r);
            if (c != null) e.entityPlayer.addChatMessage(new ChatComponentText("[PocketHome] " + c.getDefaultEnglishMessage()));
        }
        if (e.entityPlayer == null || !isPocketHomeWorld(e.world) || e.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK || e.pos == null) return;
        boolean isCmd = e.world.getBlockState(e.pos).getBlock() instanceof BlockCommandBlock
            || (e.entityPlayer.getHeldItem() != null && e.entityPlayer.getHeldItem().getItem() instanceof ItemBlock && ((ItemBlock) e.entityPlayer.getHeldItem().getItem()).getBlock() instanceof BlockCommandBlock);
        if (isCmd && !PocketHomeAccessControl.isStrictOwnerOfDimension(e.entityPlayer.getUniqueID(), dimIdStringFor(e.world.provider.getDimensionId()))) { e.entityPlayer.addChatMessage(new ChatComponentText("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN)); e.setCanceled(true); }
    }
    @SubscribeEvent public void onPopulate(PopulateChunkEvent.Pre e) { if (isPocketHomeWorld(e.world)) e.setResult(Event.Result.DENY); }
    @SubscribeEvent public void onPopulateSpecific(PopulateChunkEvent.Populate e) { if (isPocketHomeWorld(e.world)) e.setResult(Event.Result.DENY); }
    @SubscribeEvent public void onDecoratePre(DecorateBiomeEvent.Pre e) { if (isPocketHomeWorld(e.world)) e.setResult(Event.Result.DENY); }
    @SubscribeEvent public void onDecorate(DecorateBiomeEvent.Decorate e) { if (isPocketHomeWorld(e.world)) e.setResult(Event.Result.DENY); }
    @SubscribeEvent public void onOreGenPre(OreGenEvent.Pre e) { if (isPocketHomeWorld(e.world)) e.setResult(Event.Result.DENY); }
    @SubscribeEvent public void onOreGen(OreGenEvent.GenerateMinable e) { if (isPocketHomeWorld(e.world)) e.setResult(Event.Result.DENY); }

    private static java.lang.reflect.Field foodExhaustionField, foodLevelField, spawnChunkField, spawnForcedField;
    private static boolean fieldsInit = false;
    private static final Map<UUID, Integer> LAST_FOOD_LEVEL = new ConcurrentHashMap<UUID, Integer>();
    private static final Map<UUID, Object[]> SPAWN_SNAPSHOTS = new ConcurrentHashMap<UUID, Object[]>();

    private static java.lang.reflect.Field findField(Class<?> cls, String... names) {
        for (String n : names) { try { java.lang.reflect.Field f = cls.getDeclaredField(n); f.setAccessible(true); return f; } catch (NoSuchFieldException ignored) {} }
        return null;
    }

    private static void ensureFields() {
        if (fieldsInit) return;
        fieldsInit = true;
        foodExhaustionField = findField(net.minecraft.util.FoodStats.class, "foodExhaustionLevel", "field_75126_c");
        foodLevelField = findField(net.minecraft.util.FoodStats.class, "foodLevel", "field_75127_a");
        spawnChunkField = findField(EntityPlayer.class, "spawnChunk", "field_71077_c");
        spawnForcedField = findField(EntityPlayer.class, "spawnForced", "field_82248_d");
    }

    private static void captureSpawnSnapshot(EntityPlayer p) {
        ensureFields();
        try {
            SPAWN_SNAPSHOTS.put(p.getUniqueID(), new Object[]{
                spawnChunkField == null ? null : spawnChunkField.get(p),
                spawnForcedField != null && spawnForcedField.getBoolean(p)
            });
        } catch (Throwable ignored) {}
    }

    private static void restoreAndClearSpawnSnapshot(EntityPlayer p) {
        Object[] s = SPAWN_SNAPSHOTS.remove(p.getUniqueID());
        if (s == null) return;
        ensureFields();
        try {
            if (spawnChunkField != null) spawnChunkField.set(p, s[0]);
            if (spawnForcedField != null) spawnForcedField.setBoolean(p, Boolean.TRUE.equals(s[1]));
        } catch (Throwable ignored) {}
    }

    @SubscribeEvent
    public void onPlayerTickProtection(TickEvent.PlayerTickEvent e) {
        if (e.player == null || e.player.worldObj.isRemote) return;
        UUID uuid = e.player.getUniqueID();
        if (!isPocketHomeWorld(e.player.worldObj)) { LAST_FOOD_LEVEL.remove(uuid); SPAWN_SNAPSHOTS.remove(uuid); return; }
        Object[] snap = SPAWN_SNAPSHOTS.get(uuid);
        if (snap == null) captureSpawnSnapshot(e.player);
        else try {
            if (spawnChunkField != null) spawnChunkField.set(e.player, snap[0]);
            if (spawnForcedField != null) spawnForcedField.setBoolean(e.player, Boolean.TRUE.equals(snap[1]));
        } catch (Throwable ignored) {}
        ensureFields();
        net.minecraft.util.FoodStats stats = e.player.getFoodStats();
        if (foodExhaustionField != null) try { foodExhaustionField.setFloat(stats, 0.0F); } catch (IllegalAccessException ignored) {}
        int curFood = stats.getFoodLevel();
        Integer prev = LAST_FOOD_LEVEL.get(uuid);
        if (prev == null || curFood > prev) LAST_FOOD_LEVEL.put(uuid, curFood);
        else if (curFood < prev && foodLevelField != null) try { foodLevelField.setInt(stats, prev); } catch (IllegalAccessException ignored) {}
    }
}
