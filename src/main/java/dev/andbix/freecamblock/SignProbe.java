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
import net.minecraft.network.HandlerNames;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundOpenSignEditorPacket;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.World;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

final class SignProbe extends ChannelDuplexHandler {

    @FunctionalInterface
    interface ResponseHandler {
        void onResponse(SignProbe probe, ModSignature detectedMod);
    }

    private static final AtomicLong PROBE_IDS = new AtomicLong();

    private final Player bukkitPlayer;
    private final ServerPlayer player;
    private final ServerLevel level;
    private final BlockPos signPos;
    private final SignPayload payload;
    private final ResponseHandler responseHandler;
    private final Channel channel;
    private final String handlerName;
    private final List<Packet<?>> probePackets;

    private final AtomicBoolean finished = new AtomicBoolean();

    private boolean probeSent;

    SignProbe(Player bukkitPlayer, List<List<ModSignature>> signatureLines, ResponseHandler responseHandler) {
        this.bukkitPlayer = bukkitPlayer;
        this.player = ((CraftPlayer) bukkitPlayer).getHandle();
        this.level = player.level();
        this.signPos = selectSignPos(player);
        this.payload = SignPayload.create(signatureLines);
        this.responseHandler = responseHandler;
        this.channel = player.connection.connection.channel;
        this.handlerName = "freecamblock-" + PROBE_IDS.incrementAndGet();
        this.probePackets = buildProbePackets();
    }

    Player bukkitPlayer() {
        return bukkitPlayer;
    }

    World world() {
        return level.getWorld();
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
            channel.pipeline().addBefore(HandlerNames.PACKET_HANDLER, handlerName, this);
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
            && reply.pos().equals(signPos)
            && finished.compareAndSet(false, true)) {
            removeFromPipeline();
            ModSignature detectedMod = payload.matchResponse(reply.lines());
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
            && chunk.x() == chunkX()
            && chunk.z() == chunkZ();
    }

    private List<Packet<?>> buildProbePackets() {
        BlockState signState = Blocks.OAK_SIGN.defaultBlockState();
        SignBlockEntity sign = new SignBlockEntity(signPos, signState);
        List<Component> lines = payload.buildSignLines();
        sign.setText(new SignText(lines, lines, DyeColor.BLACK, false), SignTextSlot.FRONT);
        sign.setLevel(level);

        return List.of(
            new ClientboundBlockUpdatePacket(signPos, signState),
            sign.getUpdatePacket(),
            new ClientboundOpenSignEditorPacket(signPos, SignTextSlot.FRONT),
            new ClientboundContainerClosePacket(0)
        );
    }

    private List<Packet<?>> buildRestorePackets() {
        boolean canRestore = bukkitPlayer.isOnline()
            && player.level() == level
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

    private static BlockPos selectSignPos(ServerPlayer player) {
        BlockPos pos = player.blockPosition();
        BlockPos below = pos.below(2);
        if (!player.level().isOutsideBuildHeight(below)) {
            return below;
        }

        BlockPos above = pos.above(2);
        if (!player.level().isOutsideBuildHeight(above)) {
            return above;
        }

        int clampedY = Math.clamp(pos.getY(), player.level().getMinY(), player.level().getMaxY());
        return new BlockPos(pos.getX(), clampedY, pos.getZ());
    }
}
