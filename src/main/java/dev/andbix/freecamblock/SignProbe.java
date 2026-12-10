package dev.andbix.freecamblock;

import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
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

final class SignProbe extends ChannelDuplexHandler {

    @FunctionalInterface
    interface ResponseHandler {
        void onResponse(SignProbe probe, boolean modDetected);
    }

    private static final String HANDLER_NAME = "freecamblock";
    private static final BlockState SIGN = Blocks.OAK_SIGN.defaultBlockState();

    private final ServerPlayer player;
    private final ServerLevel level;
    private final BlockPos signPos;
    private final ModSignature signature;
    private final ResponseHandler responseHandler;
    private final Channel channel;

    private final String fallback = randomText();
    private final String marker = randomText();
    private final List<Packet<?>> probePackets;

    private boolean probeSent;
    private boolean finished;

    SignProbe(ServerPlayer player, BlockPos signPos, ModSignature signature, ResponseHandler responseHandler) {
        this.player = player;
        this.level = player.level();
        this.signPos = signPos;
        this.signature = signature;
        this.responseHandler = responseHandler;
        this.channel = player.connection.connection.channel;
        this.probePackets = buildProbePackets();
    }

    ServerPlayer player() {
        return player;
    }

    void attach() {
        channel.pipeline().addBefore(HandlerNames.PACKET_HANDLER, HANDLER_NAME, this);
    }

    void stop() {

        List<Packet<?>> restorePackets = buildRestorePackets();

        channel.eventLoop().execute(() -> {
            finished = true;
            if (probeSent && channel.isActive()) {
                restorePackets.forEach(channel::write);
                channel.flush();
            }
            if (channel.pipeline().context(this) != null) {
                channel.pipeline().remove(this);
            }
        });
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
        ctx.write(msg, promise);

        if (!probeSent && !finished && isSignChunk(msg)) {
            probeSent = true;
            probePackets.forEach(packet -> ctx.write(packet, ctx.voidPromise()));
            ctx.flush();
        }
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (probeSent && !finished && msg instanceof ServerboundSignUpdatePacket reply && reply.pos().equals(signPos)) {
            finished = true;
            responseHandler.onResponse(this, containsModTranslation(reply));
            return;
        }
        ctx.fireChannelRead(msg);
    }

    private boolean isSignChunk(Object msg) {
        return msg instanceof ClientboundLevelChunkWithLightPacket chunk
            && chunk.x() == SectionPos.blockToSectionCoord(signPos.getX())
            && chunk.z() == SectionPos.blockToSectionCoord(signPos.getZ());
    }

    private boolean containsModTranslation(ServerboundSignUpdatePacket reply) {
        List<String> lines = reply.lines();
        return lines.get(1).equals(marker) && signature.isTranslation(lines.get(0));
    }

    private List<Packet<?>> buildProbePackets() {
        SignBlockEntity sign = new SignBlockEntity(signPos, SIGN);
        sign.setLevel(level); // serialize the sign text
        sign.setText(buildSignText(), SignTextSlot.FRONT);

        return List.of(
            new ClientboundBlockUpdatePacket(signPos, SIGN),
            sign.getUpdatePacket(),
            new ClientboundOpenSignEditorPacket(signPos, SignTextSlot.FRONT),
            new ClientboundContainerClosePacket(0)
        );
    }

    private SignText buildSignText() {
        List<Component> lines = List.of(
            Component.translatableWithFallback(signature.translationKey(), fallback),
            Component.literal(marker),
            Component.empty(),
            Component.empty()
        );
        return new SignText(lines, lines, DyeColor.BLACK, false);
    }

    private List<Packet<?>> buildRestorePackets() {
        boolean canRestore = player.getBukkitEntity().isOnline()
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

    private static String randomText() {
        return Long.toHexString(ThreadLocalRandom.current().nextLong());
    }
}
