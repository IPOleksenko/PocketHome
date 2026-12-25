import net.minecraft.src.*;

import forge.DimensionManager;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.geometry.BlockCoordinate;
import io.github.ipoleksenko.pockethome.core.geometry.PlatformGeometry;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.security.PocketHomePaths;
import io.github.ipoleksenko.pockethome.core.state.PocketHomeWorldState;
import io.github.ipoleksenko.pockethome.core.state.ReturnPoint;
import net.minecraft.client.Minecraft;
import org.lwjgl.input.Keyboard;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * PocketHome for pre-1.3 Forge (1.1, 1.2.3-1.2.5): ModLoader BaseMod + forge.DimensionManager.
 * Client directly owns World; each player UUID gets an isolated SaveHandler under saves/PocketHome/<UUID>/.
 */
public class mod_PocketHome extends BaseMod {
    public static final int VERSION_TOP_EXCLUSIVE_Y = 128;
    public static final int POCKET_DIM_ID = 20000;
    public static PocketHomeConfigStore CONFIG_STORE;
    public static BiomeGenBase POCKET_BIOME;
    private static final KeyBinding TOGGLE_KEY = new KeyBinding("Enter / Return PocketHome", Keyboard.KEY_H);

    private boolean insidePocket = false;
    private World savedSourceWorld = null;
    private ReturnPoint savedReturn = null;
    private int lastFood = 20;

    @Override public String getVersion() { return PocketHomeConstants.MOD_VERSION; }

    @Override
    public void load() {
        File mcDir = Minecraft.getMinecraftDir();
        Path configDir = new File(mcDir, "config").toPath();
        CONFIG_STORE = new PocketHomeConfigStore(configDir.resolve(PocketHomeConstants.CONFIG_FILE_NAME), VERSION_TOP_EXCLUSIVE_Y);
        try { CONFIG_STORE.loadFromDisk(); } catch (Exception ignored) {}
        POCKET_BIOME = new PocketHomeBiome125(120);
        try { DimensionManager.registerDimension(POCKET_DIM_ID, new WorldProviderPocketHome(), false); } catch (Throwable ignored) {}
        ModLoader.registerKey(this, TOGGLE_KEY, false);
        ModLoader.setInGameHook(this, true, false);
    }

    @Override
    public void keyboardEvent(KeyBinding keyBinding) {
        if (keyBinding != TOGGLE_KEY) return;
        Minecraft mc = ModLoader.getMinecraftInstance();
        if (mc == null || mc.thePlayer == null || mc.currentScreen != null) return;
        if (insidePocket) returnFromPocket(mc);
        else enterPocket(mc);
    }

    @Override
    public boolean onTickInGame(float partialTick, Minecraft mc) {
        if (mc.thePlayer == null || mc.theWorld == null) return true;
        if (insidePocket) {
            if (PocketHomeProtectionPolicy.shouldTriggerVoidReturn(mc.thePlayer.posY)) {
                returnFromPocket(mc);
                return true;
            }
            PocketHomeConfig cfg = CONFIG_STORE.getActiveConfig();
            double half = cfg.getBorderRadiusChunks() * 16.0;
            double cx = Math.max(-half + 0.5, Math.min(half - 0.5, mc.thePlayer.posX));
            double cz = Math.max(-half + 0.5, Math.min(half - 0.5, mc.thePlayer.posZ));
            if (cx != mc.thePlayer.posX || cz != mc.thePlayer.posZ) {
                mc.thePlayer.setLocationAndAngles(cx, mc.thePlayer.posY, cz, mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch);
            }
            mc.thePlayer.fallDistance = 0F;
            mc.thePlayer.extinguish();
            int curFood = mc.thePlayer.getFoodStats().getFoodLevel();
            if (curFood < lastFood) mc.thePlayer.getFoodStats().setFoodLevel(lastFood);
            else lastFood = curFood;
        } else {
            lastFood = mc.thePlayer.getFoodStats().getFoodLevel();
        }
        return true;
    }

    private void enterPocket(Minecraft mc) {
        UUID owner = UUID.nameUUIDFromBytes(("OfflinePlayer:" + mc.session.username).getBytes(StandardCharsets.UTF_8));
        savedSourceWorld = mc.theWorld;
        savedReturn = new ReturnPoint("overworld", String.valueOf(mc.theWorld.worldProvider.worldType),
            mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ, mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch, System.currentTimeMillis());

        File savesDir = new File(Minecraft.getMinecraftDir(), "saves");
        String worldDirName = mc.theWorld.getSaveHandler() != null ? mc.theWorld.getSaveHandler().getSaveDirectoryName() : null;
        File activeWorldDir = (worldDirName != null && !worldDirName.trim().isEmpty()) ? new File(savesDir, worldDirName) : savesDir;
        File phDir = new File(activeWorldDir, "PocketHome");
        phDir.mkdirs();
        WorldProviderPocketHome provider = new WorldProviderPocketHome();
        SaveHandler handler = new SaveHandler(phDir, owner.toString().toLowerCase(), false);
        WorldSettings ws = new WorldSettings(0L, 0, false, false, WorldType.DEFAULT);
        World pocket = new World(handler, owner.toString().toLowerCase(), provider, ws);

        PocketHomeConfig cfg = CONFIG_STORE.getActiveConfig();
        PlatformGeometry geom = cfg.getPlatformGeometry();
        for (BlockCoordinate c : geom.allPlatformBlocks()) {
            if (pocket.getBlockId(c.getX(), c.getY(), c.getZ()) != Block.bedrock.blockID) {
                pocket.setBlockWithNotify(c.getX(), c.getY(), c.getZ(), Block.bedrock.blockID);
            }
        }
        try {
            Path stateFile = PocketHomePaths.worldStateFile(activeWorldDir.toPath(), owner);
            PocketHomeWorldState state = PocketHomeWorldState.loadOrCreate(stateFile, owner, cfg.getPlatformSize(), cfg.getMaxBuildHeight(), cfg.getBorderRadiusChunks(), System.currentTimeMillis());
            if (!state.isInitialExtrasGenerated()) state.markExtrasGenerated().save(stateFile);
        } catch (IOException ignored) {}

        insidePocket = true;
        mc.changeWorld(pocket, "Entering PocketHome", mc.thePlayer);
        mc.thePlayer.setLocationAndAngles(geom.getCenterEntityX(), cfg.getSpawnY(), geom.getCenterEntityZ(), 0F, 0F);
        mc.thePlayer.fallDistance = 0F;
        mc.thePlayer.motionY = 0;
    }

    private void returnFromPocket(Minecraft mc) {
        World dest = savedSourceWorld;
        ReturnPoint rp = savedReturn;
        insidePocket = false;
        savedSourceWorld = null;
        savedReturn = null;
        if (dest == null || rp == null) return;
        mc.thePlayer.fallDistance = 0F;
        mc.changeWorld(dest, "Returning from PocketHome", mc.thePlayer);
        mc.thePlayer.setLocationAndAngles(rp.getX(), rp.getY(), rp.getZ(), rp.getYaw(), rp.getPitch());
        mc.thePlayer.fallDistance = 0F;
        mc.thePlayer.motionY = 0;
    }

    static final class WorldProviderPocketHome extends WorldProvider {
        @Override protected void registerWorldChunkManager() {
            this.worldChunkMgr = new WorldChunkManagerHell(POCKET_BIOME, 0.0F, 0.0F);
            this.hasNoSky = false;
            this.worldType = POCKET_DIM_ID;
        }
        @Override public IChunkProvider getChunkProvider() { return new ChunkProviderPocketHome(this.worldObj); }
        @Override public String getSaveFolder() { return "PocketHome"; }
        @Override public String getWelcomeMessage() { return "Entering PocketHome"; }
        @Override public String getDepartMessage() { return "Leaving PocketHome"; }
        @Override public boolean canRespawnHere() { return true; }
    }

    static final class ChunkProviderPocketHome implements IChunkProvider {
        private final World world;
        ChunkProviderPocketHome(World w) { this.world = w; }
        @Override public boolean chunkExists(int x, int z) { return true; }
        @Override public Chunk provideChunk(int x, int z) {
            byte[] blocks = new byte[32768];
            if (CONFIG_STORE != null) {
                PlatformGeometry geom = CONFIG_STORE.getActiveConfig().getPlatformGeometry();
                int bx = x * 16, bz = z * 16;
                for (int lx = 0; lx < 16; lx++) {
                    for (int lz = 0; lz < 16; lz++) {
                        if (geom.isPlatformBlock(bx + lx, PocketHomeConstants.PLATFORM_Y, bz + lz)) {
                            blocks[(lx << 11) | (lz << 7)] = (byte) Block.bedrock.blockID;
                        }
                    }
                }
            }
            Chunk c = new Chunk(this.world, blocks, x, z);
            Arrays.fill(c.getBiomeArray(), (byte) POCKET_BIOME.biomeID);
            c.generateSkylightMap();
            c.isTerrainPopulated = true;
            return c;
        }
        @Override public Chunk loadChunk(int x, int z) { return provideChunk(x, z); }
        @Override public void populate(IChunkProvider p, int x, int z) {}
        @Override public boolean saveChunks(boolean b, IProgressUpdate u) { return true; }
        @Override public boolean unload100OldestChunks() { return false; }
        @Override public boolean canSave() { return true; }
        @Override public String makeString() { return "PocketHomeVoid"; }
        @Override public List getPossibleCreatures(EnumCreatureType t, int x, int y, int z) { return Collections.emptyList(); }
        @Override public ChunkPosition findClosestStructure(World w, String s, int x, int y, int z) { return null; }
    }
}
