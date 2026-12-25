package io.github.ipoleksenko.pockethome.mc16.forge;

import cpw.mods.fml.client.registry.KeyBindingRegistry;
import cpw.mods.fml.common.ITickHandler;
import cpw.mods.fml.common.IWorldGenerator;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.TickType;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.network.IPacketHandler;
import cpw.mods.fml.common.network.NetworkMod;
import cpw.mods.fml.common.network.Player;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.common.registry.TickRegistry;
import cpw.mods.fml.relauncher.Side;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.ExtraBlockEntry;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigValidator;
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
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.INetworkManager;
import net.minecraft.network.packet.Packet250CustomPayload;
import net.minecraft.network.packet.Packet28EntityVelocity;
import net.minecraft.network.packet.Packet4UpdateTime;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatMessageComponent;
import net.minecraft.world.GameRules;
import net.minecraft.world.Teleporter;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.Configuration;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.Event;
import net.minecraftforge.event.ForgeSubscribe;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.EntityInteractEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.terraingen.DecorateBiomeEvent;
import net.minecraftforge.event.terraingen.OreGenEvent;
import net.minecraftforge.event.terraingen.PopulateChunkEvent;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod(modid = PocketHomeConstants.MOD_ID, name = PocketHomeConstants.MOD_NAME, version = PocketHomeConstants.MOD_VERSION)
@NetworkMod(clientSideRequired = false, serverSideRequired = false, channels = {PocketHomeMod.CHANNEL_NAME}, packetHandler = PocketHomeMod.PacketHandler.class)
public final class PocketHomeMod implements ITickHandler {
    public static final String CHANNEL_NAME = "pockethome";
    public static final int VERSION_TOP_EXCLUSIVE_Y = 256;
    private static final int PROVIDER_ID = 19999;
    private static final int DIM_ID_BASE = 20000;
    private static final int DEFAULT_BIOME_ID = 213;

    public static PocketHomeConfigStore CONFIG_STORE;
    public static BiomePocketHome POCKET_BIOME;
    private static Configuration forgeConfig;

    private static final Map<UUID, Integer> UUID_TO_DIM = new ConcurrentHashMap<UUID, Integer>();
    private static final Map<Integer, UUID> DIM_TO_UUID = new ConcurrentHashMap<Integer, UUID>();
    private static final Map<UUID, PlayerTeleportRecord> RECORDS = new ConcurrentHashMap<UUID, PlayerTeleportRecord>();
    private static final PendingTeleportManager PENDING = new PendingTeleportManager();
    private static final Map<UUID, Integer> LAST_FOOD_LEVEL = new ConcurrentHashMap<UUID, Integer>();
    private static Path savesRoot;
    private static long tickCounter = 0L;
    private static int nextDimId = DIM_ID_BASE;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        Path configDir = event.getModConfigurationDirectory().toPath();
        PocketHomeLocalization.loadOverrides(configDir.resolve(PocketHomeConstants.MOD_ID).resolve("lang"), "en_us");
        CONFIG_STORE = new PocketHomeConfigStore(configDir.resolve(PocketHomeConstants.CONFIG_FILE_NAME), VERSION_TOP_EXCLUSIVE_Y);
        forgeConfig = new Configuration(configDir.resolve("pockethome.cfg").toFile());
        forgeConfig.load();
        syncConfigFromForge();
        if (forgeConfig.hasChanged()) forgeConfig.save();

        POCKET_BIOME = new BiomePocketHome(DEFAULT_BIOME_ID);
        DimensionManager.registerProviderType(PROVIDER_ID, WorldProviderPocketHome.class, false);
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.TERRAIN_GEN_BUS.register(this);
        MinecraftForge.ORE_GEN_BUS.register(this);
        TickRegistry.registerTickHandler(this, Side.SERVER);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (event.getSide().isClient()) {
            PocketHomeClientHandler handler = new PocketHomeClientHandler();
            KeyBindingRegistry.registerKeyBinding(handler);
            TickRegistry.registerTickHandler(new PocketHomeClientHandler.SprintTickHandler(), Side.CLIENT);
        }
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        installWorldGeneratorIsolation();
    }

    private static void syncConfigFromForge() {
        int maxBuild = forgeConfig.get("general", "maxBuildHeight", 249).getInt(249);
        int platform = forgeConfig.get("general", "platformSize", PocketHomeConstants.DEFAULT_PLATFORM_SIZE).getInt(PocketHomeConstants.DEFAULT_PLATFORM_SIZE);
        int border = forgeConfig.get("general", "borderRadiusChunks", PocketHomeConstants.DEFAULT_BORDER_RADIUS_CHUNKS).getInt(PocketHomeConstants.DEFAULT_BORDER_RADIUS_CHUNKS);
        int delay = forgeConfig.get("general", "teleportDelaySeconds", PocketHomeConstants.DEFAULT_TELEPORT_DELAY_SECONDS).getInt(PocketHomeConstants.DEFAULT_TELEPORT_DELAY_SECONDS);
        PocketHomeConfig raw = new PocketHomeConfig(maxBuild, platform, border, delay, new ArrayList<ExtraBlockEntry>());
        PocketHomeConfig validated = PocketHomeConfigValidator.sanitizeForStartup(raw, VERSION_TOP_EXCLUSIVE_Y).getSanitizedConfig();
        try { CONFIG_STORE.saveCandidate(validated); } catch (IOException ignored) {}
    }

    @SuppressWarnings("unchecked")
    private static synchronized void installWorldGeneratorIsolation() {
        try {
            java.lang.reflect.Field gensField = GameRegistry.class.getDeclaredField("worldGenerators");
            gensField.setAccessible(true);
            java.util.Set<IWorldGenerator> gens = (java.util.Set<IWorldGenerator>) gensField.get(null);
            List<IWorldGenerator> snap = new ArrayList<IWorldGenerator>(gens);
            for (IWorldGenerator g : snap) {
                if (g instanceof PocketHomeWorldGenFilter) continue;
                gens.remove(g);
                gens.add(new PocketHomeWorldGenFilter(g));
            }
        } catch (Throwable ignored) {}
    }

    private static final class PocketHomeWorldGenFilter implements IWorldGenerator {
        private final IWorldGenerator delegate;
        PocketHomeWorldGenFilter(IWorldGenerator d) { this.delegate = d; }
        @Override public void generate(java.util.Random r, int cx, int cz, World w, net.minecraft.world.chunk.IChunkProvider cg, net.minecraft.world.chunk.IChunkProvider cp) {
            if (isPocketHomeWorld(w)) return;
            delegate.generate(r, cx, cz, w, cg, cp);
        }
    }

    public static final class PacketHandler implements IPacketHandler {
        @Override
        public void onPacketData(INetworkManager manager, Packet250CustomPayload packet, Player player) {
            if (CHANNEL_NAME.equals(packet.channel) && player instanceof EntityPlayerMP) {
                MinecraftServer server = MinecraftServer.getServer();
                if (server != null) requestToggle(server, (EntityPlayerMP) player);
            }
        }
    }

    @Mod.EventHandler
    public void onServerStarting(FMLServerStartingEvent event) {
        installWorldGeneratorIsolation();
        if (forgeConfig != null) { forgeConfig.load(); syncConfigFromForge(); }
        CONFIG_STORE.lockForActiveWorld();
        File saveDir = event.getServer().worldServers[0].getSaveHandler().getWorldDirectoryName() == null ? new File(".") : new File(event.getServer().getFile("saves"), event.getServer().getFolderName());
        Path worldDir = saveDir.toPath().toAbsolutePath().normalize();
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
        UUID_TO_DIM.clear(); DIM_TO_UUID.clear(); RECORDS.clear(); PENDING.clear(); LAST_FOOD_LEVEL.clear();
        CONFIG_STORE.unlockAfterWorldStopped();
    }

    public static UUID getOwnerUuidForDimId(int dimId) { return DIM_TO_UUID.get(dimId); }
    public static boolean isPocketHomeWorld(World world) { return world != null && world.provider != null && DIM_TO_UUID.containsKey(world.provider.dimensionId); }
    public static int getLoadedCount() { return UUID_TO_DIM.size(); }

    private static UUID playerUuid(EntityPlayer p) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + p.getCommandSenderName()).getBytes(StandardCharsets.UTF_8));
    }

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
        } catch (Exception ignored) {}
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
        UUID u = playerUuid(player);
        PlayerTeleportRecord rec = RECORDS.getOrDefault(u, PlayerTeleportRecord.initial(u, System.currentTimeMillis()));
        TeleportRequestHandler.Action act = TeleportRequestHandler.resolveToggleAction(rec, dimIdStringFor(player.dimension));
        if (act == TeleportRequestHandler.Action.RETURN_TO_SOURCE) {
            executeReturn(server, player, "hotkey");
        } else if (act == TeleportRequestHandler.Action.ENTER_OWN) {
            int delay = CONFIG_STORE.getActiveConfig().getTeleportDelaySeconds();
            PendingTeleportManager.ScheduleResult res = PENDING.scheduleOrCheck(u, PendingTeleport.Direction.ENTER, player.posX, player.posY, player.posZ, delay, tickCounter);
            if (res.getStatus() == PendingTeleportManager.ScheduleStatus.EXECUTE_NOW) executeEnter(server, player, u);
            else if (res.getStatus() == PendingTeleportManager.ScheduleStatus.SCHEDULED) player.sendChatToPlayer(ChatMessageComponent.createFromText("[PocketHome] Teleporting in " + delay + " second(s)..."));
        }
    }

    private static final class ExactTeleporter extends Teleporter {
        private final double x, y, z; private final float yaw, pitch;
        ExactTeleporter(WorldServer world, double x, double y, double z, float yaw, float pitch) {
            super(world); this.x = x; this.y = y; this.z = z; this.yaw = yaw; this.pitch = pitch;
        }
        @Override public void placeInPortal(Entity e, double px, double py, double pz, float pyaw) { e.setLocationAndAngles(x, y, z, yaw, pitch); e.motionX = 0; e.motionY = 0; e.motionZ = 0; }
        @Override public boolean placeInExistingPortal(Entity e, double px, double py, double pz, float pyaw) { return false; }
        @Override public boolean makePortal(Entity e) { return false; }
        @Override public void removeStalePortalLocations(long time) {}
    }

    public static void executeEnter(MinecraftServer server, EntityPlayerMP player, UUID ownerUuid) {
        UUID actor = playerUuid(player);
        if (!PocketHomeAccessControl.canAccessWorld(actor, ownerUuid, player.canCommandSenderUseCommand(2, "pockethome"))) {
            player.sendChatToPlayer(ChatMessageComponent.createFromText("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN));
            return;
        }
        if (isPocketHomeWorld(player.worldObj)) { executeReturn(server, player, "reenter_guard"); return; }
        int dimId = getOrRegisterDimId(ownerUuid);
        DimensionManager.initDimension(dimId);
        WorldServer target = DimensionManager.getWorld(dimId);
        if (target == null) return;
        PocketHomeConfig cfg = CONFIG_STORE.getActiveConfig();
        ReturnPoint rp = new ReturnPoint(server.getFolderName(), String.valueOf(player.dimension), player.posX, player.posY, player.posZ, player.rotationYaw, player.rotationPitch, System.currentTimeMillis());
        PlayerTeleportRecord rec = RECORDS.getOrDefault(actor, PlayerTeleportRecord.initial(actor, System.currentTimeMillis()));
        TeleportStateMachine.TransitionResult begin = TeleportStateMachine.beginEnter(rec, dimIdStringFor(player.dimension), dimIdStringFor(dimId), rp, System.currentTimeMillis());
        if (!begin.isAccepted()) return;
        PlatformGeometry geom = cfg.getPlatformGeometry();
        server.getConfigurationManager().transferPlayerToDimension(player, dimId, new ExactTeleporter(target, geom.getCenterEntityX(), cfg.getSpawnY(), geom.getCenterEntityZ(), 0F, 0F));
        configureWorld(target, ownerUuid, cfg);
        player.fallDistance = 0F; player.motionY = 0;
        player.playerNetServerHandler.sendPacketToPlayer(new Packet28EntityVelocity(player));
        RECORDS.put(actor, TeleportStateMachine.completeEnter(begin.getRecord(), System.currentTimeMillis()).getRecord());
    }

    public static void executeReturn(MinecraftServer server, EntityPlayerMP player, String reason) {
        UUID actor = playerUuid(player);
        PlayerTeleportRecord rec = RECORDS.getOrDefault(actor, PlayerTeleportRecord.initial(actor, System.currentTimeMillis()));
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
        double dx = fallback ? destWorld.getSpawnPoint().posX + 0.5 : rp.getX();
        double dy = fallback ? destWorld.getSpawnPoint().posY + 1.0 : rp.getY();
        double dz = fallback ? destWorld.getSpawnPoint().posZ + 0.5 : rp.getZ();
        float yaw = fallback ? 0F : rp.getYaw();
        float pitch = fallback ? 0F : rp.getPitch();
        player.fallDistance = 0F;
        server.getConfigurationManager().transferPlayerToDimension(player, destDim, new ExactTeleporter(destWorld, dx, dy, dz, yaw, pitch));
        player.fallDistance = 0F; player.motionY = 0;
        player.playerNetServerHandler.sendPacketToPlayer(new Packet28EntityVelocity(player));
        player.hurtResistantTime = 0;
        RECORDS.put(actor, TeleportStateMachine.completeReturn(begin.getRecord(), System.currentTimeMillis()).getRecord());
        if (fallback) player.sendChatToPlayer(ChatMessageComponent.createFromText("[PocketHome] " + String.format(PocketHomeMessages.FALLBACK_DIMENSION_MISSING_EN, rp == null ? "<missing>" : rp.getSourceDimensionId())));
    }

    private static void configureWorld(WorldServer level, UUID ownerUuid, PocketHomeConfig cfg) {
        GameRules rules = level.getGameRules();
        rules.setOrCreateGameRule("doMobSpawning", "false");
        rules.setOrCreateGameRule("mobGriefing", "false");
        rules.setOrCreateGameRule("doFireTick", "false");
        rules.setOrCreateGameRule("doDaylightCycle", "true");
        rules.setOrCreateGameRule("keepInventory", "true");
        PlatformGeometry geom = cfg.getPlatformGeometry();
        for (BlockCoordinate c : geom.allPlatformBlocks()) {
            if (level.getBlockId(c.getX(), c.getY(), c.getZ()) != Block.bedrock.blockID) {
                level.setBlock(c.getX(), c.getY(), c.getZ(), Block.bedrock.blockID, 0, 3);
            }
        }
        try {
            Path stateFile = PocketHomePaths.worldStateFile(savesRoot, ownerUuid);
            PocketHomeWorldState state = PocketHomeWorldState.loadOrCreate(stateFile, ownerUuid, cfg.getPlatformSize(), cfg.getMaxBuildHeight(), cfg.getBorderRadiusChunks(), System.currentTimeMillis());
            if (!state.isInitialExtrasGenerated()) {
                state.markExtrasGenerated().withSavedDayTime(level.getWorldTime()).save(stateFile);
            }
        } catch (IOException ignored) {}
    }

    @Override public EnumSet<TickType> ticks() { return EnumSet.of(TickType.SERVER); }
    @Override public String getLabel() { return "PocketHomeServerTick"; }
    @Override public void tickStart(EnumSet<TickType> type, Object... tickData) {}

    @Override
    public void tickEnd(EnumSet<TickType> type, Object... tickData) {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null) return;
        tickCounter++;
        for (Object obj : server.getConfigurationManager().playerEntityList) {
            EntityPlayerMP p = (EntityPlayerMP) obj;
            UUID u = playerUuid(p);
            CancelReason moved = PENDING.checkMovement(u, p.posX, p.posY, p.posZ);
            if (moved != null) p.sendChatToPlayer(ChatMessageComponent.createFromText("[PocketHome] " + moved.getDefaultEnglishMessage()));
            if (isPocketHomeWorld(p.worldObj)) {
                if (PocketHomeProtectionPolicy.shouldTriggerVoidReturn(p.posY)) { executeReturn(server, p, "void_fall"); continue; }
                double half = CONFIG_STORE.getActiveConfig().getBorderRadiusChunks() * 16.0;
                double cx = Math.max(-half + 0.5, Math.min(half - 0.5, p.posX));
                double cz = Math.max(-half + 0.5, Math.min(half - 0.5, p.posZ));
                if (cx != p.posX || cz != p.posZ) p.playerNetServerHandler.setPlayerLocation(cx, p.posY, cz, p.rotationYaw, p.rotationPitch);
                p.getFoodStats().setFoodSaturationLevel(20.0F);
                int cur = p.getFoodStats().getFoodLevel();
                Integer prev = LAST_FOOD_LEVEL.get(u);
                if (prev == null || cur > prev) LAST_FOOD_LEVEL.put(u, cur);
                else if (cur < prev) p.getFoodStats().setFoodLevel(prev);
            } else {
                LAST_FOOD_LEVEL.remove(u);
            }
        }
        for (PendingTeleport pt : PENDING.drainReady(tickCounter)) {
            for (Object obj : server.getConfigurationManager().playerEntityList) {
                EntityPlayerMP p = (EntityPlayerMP) obj;
                if (playerUuid(p).equals(pt.getPlayerUuid())) {
                    if (pt.getDirection() == PendingTeleport.Direction.ENTER) executeEnter(server, p, pt.getPlayerUuid());
                    else executeReturn(server, p, "warmup_complete");
                }
            }
        }
        if (tickCounter % 20L == 0L) {
            for (Integer dimId : DIM_TO_UUID.keySet()) {
                WorldServer ws = DimensionManager.getWorld(dimId);
                if (ws != null) {
                    Packet4UpdateTime pkt = new Packet4UpdateTime(ws.getTotalWorldTime(), ws.getWorldTime(), ws.getGameRules().getGameRuleBooleanValue("doDaylightCycle"));
                    for (Object ep : ws.playerEntities) if (ep instanceof EntityPlayerMP) ((EntityPlayerMP) ep).playerNetServerHandler.sendPacketToPlayer(pkt);
                }
            }
        }
    }

    @ForgeSubscribe public void onLivingAttack(LivingAttackEvent e) {
        if (e.entityLiving instanceof EntityPlayer) {
            if (!e.entityLiving.worldObj.isRemote) { CancelReason c = PENDING.cancel(playerUuid((EntityPlayer) e.entityLiving), CancelReason.DAMAGED); if (c != null) ((EntityPlayer) e.entityLiving).sendChatToPlayer(ChatMessageComponent.createFromText("[PocketHome] " + c.getDefaultEnglishMessage())); }
            if (isPocketHomeWorld(e.entityLiving.worldObj)) e.setCanceled(true);
        }
    }
    @ForgeSubscribe public void onLivingHurt(LivingHurtEvent e) {
        if (e.entityLiving instanceof EntityPlayer && isPocketHomeWorld(e.entityLiving.worldObj)) e.setCanceled(true);
    }
    @ForgeSubscribe public void onAttackEntity(AttackEntityEvent e) {
        if (!e.entityPlayer.worldObj.isRemote) { CancelReason c = PENDING.cancel(playerUuid(e.entityPlayer), CancelReason.ATTACKED); if (c != null) e.entityPlayer.sendChatToPlayer(ChatMessageComponent.createFromText("[PocketHome] " + c.getDefaultEnglishMessage())); }
    }
    @ForgeSubscribe public void onEntityInteract(EntityInteractEvent e) {
        if (!e.entityPlayer.worldObj.isRemote) { CancelReason c = PENDING.cancel(playerUuid(e.entityPlayer), CancelReason.ENTITY_INTERACTION); if (c != null) e.entityPlayer.sendChatToPlayer(ChatMessageComponent.createFromText("[PocketHome] " + c.getDefaultEnglishMessage())); }
    }
    @ForgeSubscribe public void onPlayerInteract(PlayerInteractEvent e) {
        if (e.entityPlayer == null || e.entityPlayer.worldObj.isRemote) return;
        CancelReason r = e.action == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK ? CancelReason.ATTACKED : (e.action == PlayerInteractEvent.Action.RIGHT_CLICK_AIR ? CancelReason.ITEM_USED : CancelReason.BLOCK_INTERACTION);
        CancelReason c = PENDING.cancel(playerUuid(e.entityPlayer), r);
        if (c != null) e.entityPlayer.sendChatToPlayer(ChatMessageComponent.createFromText("[PocketHome] " + c.getDefaultEnglishMessage()));
        if (!isPocketHomeWorld(e.entityPlayer.worldObj)) return;
        if (e.action == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK && PocketHomeProtectionPolicy.shouldProtectBedrockBlock(e.x, e.y, e.z, CONFIG_STORE.getActiveConfig())) {
            e.setCanceled(true);
        }
        if (e.action == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK && PocketHomeProtectionPolicy.isAboveMaxBuildHeight(e.y + 1, CONFIG_STORE.getActiveConfig())) {
            e.setCanceled(true);
        }
    }
    @ForgeSubscribe public void onPopulate(PopulateChunkEvent.Pre e) { if (isPocketHomeWorld(e.world)) e.setResult(Event.Result.DENY); }
    @ForgeSubscribe public void onPopulateSpecific(PopulateChunkEvent.Populate e) { if (isPocketHomeWorld(e.world)) e.setResult(Event.Result.DENY); }
    @ForgeSubscribe public void onDecoratePre(DecorateBiomeEvent.Pre e) { if (isPocketHomeWorld(e.world)) e.setResult(Event.Result.DENY); }
    @ForgeSubscribe public void onDecorate(DecorateBiomeEvent.Decorate e) { if (isPocketHomeWorld(e.world)) e.setResult(Event.Result.DENY); }
    @ForgeSubscribe public void onOreGenPre(OreGenEvent.Pre e) { if (isPocketHomeWorld(e.world)) e.setResult(Event.Result.DENY); }
    @ForgeSubscribe public void onOreGen(OreGenEvent.GenerateMinable e) { if (isPocketHomeWorld(e.world)) e.setResult(Event.Result.DENY); }
}
