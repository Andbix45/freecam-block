package dev.andbix.freecamblock;

import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.World;
import org.bukkit.entity.Player;

final class SignProbe extends ChannelDuplexHandler {

    @FunctionalInterface
    interface ResponseHandler {
        void onResponse(SignProbe probe, ModSignature detectedMod);
    }

    private static final String PACKET_HANDLER = "packet_handler";
    private static final AtomicLong PROBE_IDS = new AtomicLong();

    private final Player bukkitPlayer;
    private final World world;
    private final ServerPlayer player;
    private final Level level;
    private final BlockPos signPos;
    private final SignPayload payload;
    private final SignProtocol protocol;
    private final ResponseHandler responseHandler;
    private final Channel channel;
    private final String handlerName;
    private final List<Packet<?>> probePackets;

    private final AtomicBoolean finished = new AtomicBoolean();

    private boolean probeSent;

    SignProbe(
        Player bukkitPlayer,
        List<List<ModSignature>> signatureLines,
        SignProtocol protocol,
        ResponseHandler responseHandler
    ) {
        this.bukkitPlayer = bukkitPlayer;
        this.world = bukkitPlayer.getWorld();
        this.player = protocol.handle(bukkitPlayer);
        this.level = playerLevel(player);
        this.signPos = selectSignPos(player, level);
        this.payload = SignPayload.create(signatureLines);
        this.protocol = protocol;
        this.responseHandler = responseHandler;
        this.channel = protocol.channel(player);
        this.handlerName = "freecamblock-" + PROBE_IDS.incrementAndGet();
        this.probePackets = buildProbePackets();
    }

    Player bukkitPlayer() {
        return bukkitPlayer;
    }

    World world() {
        return world;
    }

    int chunkX() {
        return SectionPos.blockToSectionCoord(signPos.getX());
    }

    int chunkZ() {
        return SectionPos.blockToSectionCoord(signPos.getZ());
    }

    boolean attach() {
        if (!channel.isActive() || finished.get()) {
            return false;
        }

        try {
            channel.pipeline().addBefore(PACKET_HANDLER, handlerName, this);
        } catch (NoSuchElementException ignored) {
            return false;
        }
        return true;
    }

    void sendIfPending() {
        channel.eventLoop().execute(() -> {
            if (!probeSent && !finished.get() && channel.isActive()) {
                probeSent = true;
                sendPackets(probePackets);
            }
        });
    }

    void stop() {
        finished.set(true);
        stopWithPackets(List.of());
    }

    void stopAndRestore() {
        finished.set(true);
        stopWithPackets(buildRestorePackets());
    }

    void stopAndScheduleRestore(Runnable restoreScheduler) {
        finished.set(true);
        channel.eventLoop().execute(() -> {
            removeFromPipeline();
            if (probeSent && channel.isActive()) {
                restoreScheduler.run();
            }
        });
    }

    void restore() {
        List<Packet<?>> restorePackets = buildRestorePackets();
        if (restorePackets.isEmpty()) {
            return;
        }

        channel.eventLoop().execute(() -> {
            if (channel.isActive()) {
                sendPackets(restorePackets);
            }
        });
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
        ctx.write(msg, promise);

        if (!probeSent && !finished.get() && isSignChunk(msg)) {
            probeSent = true;
            probePackets.forEach(packet -> ctx.write(packet, ctx.voidPromise()));
            ctx.flush();
        }
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (probeSent
            && !finished.get()
            && msg instanceof ServerboundSignUpdatePacket reply
            && protocol.signUpdatePos(reply).equals(signPos)
            && finished.compareAndSet(false, true)) {
            removeFromPipeline();
            ModSignature detectedMod = payload.matchResponse(protocol.signUpdateLines(reply));
            responseHandler.onResponse(this, detectedMod);
            return;
        }
        ctx.fireChannelRead(msg);
    }

    private void stopWithPackets(List<Packet<?>> restorePackets) {
        channel.eventLoop().execute(() -> {
            if (probeSent && channel.isActive() && !restorePackets.isEmpty()) {
                sendPackets(restorePackets);
            }
            removeFromPipeline();
        });
    }

    private void sendPackets(List<Packet<?>> packets) {
        packets.forEach(channel::write);
        channel.flush();
    }

    private void removeFromPipeline() {
        if (channel.pipeline().context(this) != null) {
            channel.pipeline().remove(this);
        }
    }

    private boolean isSignChunk(Object msg) {
        return msg instanceof ClientboundLevelChunkWithLightPacket chunk
            && protocol.chunkX(chunk) == chunkX()
            && protocol.chunkZ(chunk) == chunkZ();
    }

    private List<Packet<?>> buildProbePackets() {
        BlockState signState = Blocks.OAK_SIGN.defaultBlockState();
        SignBlockEntity sign = new SignBlockEntity(signPos, signState);
        List<Component> lines = payload.buildSignLines();
        protocol.setFrontText(sign, protocol.createSignText(lines));
        sign.setLevel(level);

        return List.of(
            new ClientboundBlockUpdatePacket(signPos, signState),
            sign.getUpdatePacket(),
            protocol.createOpenSignEditorPacket(signPos),
            new ClientboundContainerClosePacket(0)
        );
    }

    private List<Packet<?>> buildRestorePackets() {
        boolean canRestore = bukkitPlayer.isOnline()
            && playerLevel(player) == level
            && level.hasChunkAt(signPos);
        if (!canRestore) {
            return List.of();
        }

        List<Packet<?>> packets = new ArrayList<>();
        packets.add(new ClientboundBlockUpdatePacket(signPos, level.getBlockState(signPos)));

        BlockEntity realBlockEntity = level.getBlockEntity(signPos);
        if (realBlockEntity != null && realBlockEntity.getUpdatePacket() instanceof Packet<?> packet) {
            packets.add(packet);
        }
        return packets;
    }

    // Call Entity.level() rather than ServerPlayer.level(), which does not exist in 1.21.5.
    private static Level playerLevel(Entity entity) {
        return entity.level();
    }

    private static BlockPos selectSignPos(ServerPlayer player, Level level) {
        BlockPos pos = player.blockPosition();
        BlockPos below = pos.below(2);
        if (!level.isOutsideBuildHeight(below)) {
            return below;
        }

        BlockPos above = pos.above(2);
        if (!level.isOutsideBuildHeight(above)) {
            return above;
        }

        int clampedY = Math.clamp(pos.getY(), level.getMinY(), level.getMaxY());
        return new BlockPos(pos.getX(), clampedY, pos.getZ());
    }
}
