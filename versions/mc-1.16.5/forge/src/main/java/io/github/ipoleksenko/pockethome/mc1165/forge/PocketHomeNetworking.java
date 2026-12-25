package io.github.ipoleksenko.pockethome.mc1165.forge;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.mc1165.forge.client.PocketHomeClient;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.network.NetworkEvent;
import net.minecraftforge.fml.network.NetworkRegistry;
import net.minecraftforge.fml.network.PacketDistributor;
import net.minecraftforge.fml.network.simple.SimpleChannel;

public final class PocketHomeNetworking {
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(PocketHomeConstants.MOD_ID, "main"),
        () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals
    );
    private static boolean registered = false;

    public static void register() {
        if (registered) return;
        registered = true;
        int id = 0;
        CHANNEL.registerMessage(id++, TogglePacket.class, (p, buf) -> {}, buf -> new TogglePacket(), (p, ctxSup) -> {
            NetworkEvent.Context ctx = ctxSup.get();
            ctx.enqueueWork(() -> {
                ServerPlayerEntity sp = ctx.getSender();
                if (sp != null && PocketHomeMod.getActiveLevelManager() != null) {
                    PocketHomeMod.getActiveLevelManager().requestToggle(sp);
                }
            });
            ctx.setPacketHandled(true);
        });
        CHANNEL.registerMessage(id++, RegisterDimPacket.class, (p, buf) -> buf.writeResourceLocation(p.dimId),
            buf -> new RegisterDimPacket(buf.readResourceLocation()), (p, ctxSup) -> {
                NetworkEvent.Context ctx = ctxSup.get();
                ctx.enqueueWork(() -> PocketHomeClient.onRegisterDimension(p.dimId));
                ctx.setPacketHandled(true);
            });
    }

    public static void sendRegisterDimension(ServerPlayerEntity player, ResourceLocation dimId) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new RegisterDimPacket(dimId));
    }

    public static final class TogglePacket {}
    public static final class RegisterDimPacket {
        public final ResourceLocation dimId;
        public RegisterDimPacket(ResourceLocation dimId) { this.dimId = dimId; }
    }
}
