package dev.andbix.freecamblock;

import io.netty.channel.Channel;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundOpenSignEditorPacket;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import static java.lang.invoke.MethodType.methodType;



record SignProtocol(
    MethodHandle playerHandle,
    MethodHandle serverConnection,
    MethodHandle createSignText,
    MethodHandle setFrontText,
    MethodHandle createOpenSignEditorPacket,
    MethodHandle chunkX,
    MethodHandle chunkZ,
    MethodHandle signUpdatePos,
    MethodHandle signUpdateLines,
    MethodHandle chunkTrackingView,
    MethodHandle trackingViewContains,
    MethodHandle chunkSender,
    MethodHandle chunkSenderIsPending
) {

    private static final String SIGN_TEXT_SLOT_CLASS = "net.minecraft.world.level.block.entity.SignTextSlot";

    static SignProtocol resolve() {
        MethodHandles.Lookup publicLookup = MethodHandles.publicLookup();
        MethodHandles.Lookup privateLookup = MethodHandles.lookup();

        MethodHandle playerHandle = resolvePlayerHandle(publicLookup);
        MethodHandle serverConnection = resolveConnectionGetter(privateLookup);
        verifySharedNms(publicLookup);

        Class<?> signTextSlotClass = loadOptionalClass(SIGN_TEXT_SLOT_CLASS);
        Object frontSlot = resolveFrontSlot(publicLookup, signTextSlotClass);

        return new SignProtocol(
            playerHandle,
            serverConnection,
            resolveCreateSignText(publicLookup, privateLookup),
            resolveSetFrontText(publicLookup, signTextSlotClass, frontSlot),
            resolveOpenSignEditorPacket(publicLookup, signTextSlotClass, frontSlot),
            findGetterVariant(publicLookup, ClientboundLevelChunkWithLightPacket.class, int.class, "x", "getX"),
            findGetterVariant(publicLookup, ClientboundLevelChunkWithLightPacket.class, int.class, "z", "getZ"),
            findGetterVariant(publicLookup, ServerboundSignUpdatePacket.class, BlockPos.class, "pos", "getPos"),
            resolveSignUpdateLines(publicLookup, privateLookup),
            findOptionalVirtual(publicLookup, ServerPlayer.class, "getChunkTrackingView", methodType(ChunkTrackingView.class)),
            findOptionalVirtual(publicLookup, ChunkTrackingView.class, "contains", methodType(boolean.class, int.class, int.class)),
            findOptionalGetter(publicLookup, ServerGamePacketListenerImpl.class, "chunkSender", PlayerChunkSender.class),
            findOptionalVirtual(publicLookup, PlayerChunkSender.class, "isPending", methodType(boolean.class, long.class))
        );
    }

    ServerPlayer handle(Player player) {
        try {
            return (ServerPlayer) playerHandle.invokeExact(player);
        } catch (Throwable t) {
            throw propagate(t);
        }
    }

    Channel channel(ServerPlayer player) {
        try {
            Connection conn = (Connection) serverConnection.invokeExact((ServerCommonPacketListenerImpl) player.connection);
            return conn.channel;
        } catch (Throwable t) {
            throw propagate(t);
        }
    }

    boolean isChunkSent(ServerPlayer player, int chunkX, int chunkZ) {
        if (chunkTrackingView == null || trackingViewContains == null
            || chunkSender == null || chunkSenderIsPending == null) {
            return false;
        }
        try {
            ChunkTrackingView view = (ChunkTrackingView) chunkTrackingView.invokeExact(player);
            if (view == null || !(boolean) trackingViewContains.invokeExact(view, chunkX, chunkZ)) {
                return false;
            }
            PlayerChunkSender sender = (PlayerChunkSender) chunkSender.invokeExact(player.connection);
            return sender != null && !(boolean) chunkSenderIsPending.invokeExact(sender, chunkKey(chunkX, chunkZ));
        } catch (Throwable t) {
            throw propagate(t);
        }
    }

    SignText createSignText(List<Component> lines) {
        try {
            return (SignText) createSignText.invokeExact(lines, lines, DyeColor.BLACK, false);
        } catch (Throwable t) {
            throw propagate(t);
        }
    }

    void setFrontText(SignBlockEntity sign, SignText text) {
        try {
            setFrontText.invokeExact(sign, text);
        } catch (Throwable t) {
            throw propagate(t);
        }
    }

    Packet<?> createOpenSignEditorPacket(BlockPos pos) {
        try {
            return (Packet<?>) createOpenSignEditorPacket.invokeExact(pos);
        } catch (Throwable t) {
            throw propagate(t);
        }
    }

    int chunkX(ClientboundLevelChunkWithLightPacket packet) {
        try {
            return (int) chunkX.invokeExact(packet);
        } catch (Throwable t) {
            throw propagate(t);
        }
    }

    int chunkZ(ClientboundLevelChunkWithLightPacket packet) {
        try {
            return (int) chunkZ.invokeExact(packet);
        } catch (Throwable t) {
            throw propagate(t);
        }
    }

    BlockPos signUpdatePos(ServerboundSignUpdatePacket packet) {
        try {
            return (BlockPos) signUpdatePos.invokeExact(packet);
        } catch (Throwable t) {
            throw propagate(t);
        }
    }

    @SuppressWarnings("unchecked")
    List<String> signUpdateLines(ServerboundSignUpdatePacket packet) {
        try {
            return (List<String>) signUpdateLines.invokeExact(packet);
        } catch (Throwable t) {
            throw propagate(t);
        }
    }

    private static MethodHandle resolvePlayerHandle(MethodHandles.Lookup lookup) {
        String craftPackage = Bukkit.getServer().getClass().getPackageName();
        try {
            Class<?> craftPlayerClass = Class.forName(
                craftPackage + ".entity.CraftPlayer",
                false,
                Bukkit.getServer().getClass().getClassLoader()
            );
            return lookup.findVirtual(craftPlayerClass, "getHandle", methodType(ServerPlayer.class))
                .asType(methodType(ServerPlayer.class, Player.class));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unsupported CraftPlayer implementation: " + craftPackage, e);
        }
    }

    private static MethodHandle resolveConnectionGetter(MethodHandles.Lookup lookup) {
        try {
            return lookup.findGetter(ServerCommonPacketListenerImpl.class, "connection", Connection.class);
        } catch (NoSuchFieldException | IllegalAccessException ignored) {
        }

        try {
            Field field = ServerCommonPacketListenerImpl.class.getDeclaredField("connection");
            field.setAccessible(true);
            return lookup.unreflectGetter(field);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unsupported NMS internals: ServerCommonPacketListenerImpl.connection", e);
        }
    }

    private static void verifySharedNms(MethodHandles.Lookup lookup) {
        try {
            lookup.findVirtual(Entity.class, "level", methodType(Level.class));
            lookup.findVirtual(Entity.class, "blockPosition", methodType(BlockPos.class));
            lookup.findGetter(ServerPlayer.class, "connection", ServerGamePacketListenerImpl.class);
            lookup.findGetter(Connection.class, "channel", Channel.class);
            lookup.findStaticGetter(Blocks.class, "OAK_SIGN", Block.class);
            lookup.findStaticGetter(DyeColor.class, "BLACK", DyeColor.class);
            lookup.findConstructor(SignBlockEntity.class, methodType(void.class, BlockPos.class, BlockState.class));
            lookup.findVirtual(BlockEntity.class, "setLevel", methodType(void.class, Level.class));
            lookup.findVirtual(BlockEntity.class, "getUpdatePacket", methodType(Packet.class));
            lookup.findVirtual(Level.class, "hasChunkAt", methodType(boolean.class, BlockPos.class));
            lookup.findVirtual(Level.class, "getBlockState", methodType(BlockState.class, BlockPos.class));
            lookup.findVirtual(Level.class, "getBlockEntity", methodType(BlockEntity.class, BlockPos.class));
            lookup.findVirtual(Level.class, "isOutsideBuildHeight", methodType(boolean.class, BlockPos.class));
            lookup.findVirtual(Level.class, "getMinY", methodType(int.class));
            lookup.findVirtual(Level.class, "getMaxY", methodType(int.class));
            lookup.findConstructor(
                ClientboundBlockUpdatePacket.class,
                methodType(void.class, BlockPos.class, BlockState.class)
            );
            lookup.findConstructor(ClientboundContainerClosePacket.class, methodType(void.class, int.class));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unsupported NMS internals: " + e.getMessage(), e);
        }
    }

    private static Class<?> loadOptionalClass(String name) {
        try {
            return Class.forName(name, false, SignBlockEntity.class.getClassLoader());
        } catch (ClassNotFoundException ignored) {
            return null;
        }
    }

    private static Object resolveFrontSlot(MethodHandles.Lookup lookup, Class<?> signTextSlotClass) {
        if (signTextSlotClass == null) {
            return null;
        }
        try {
            return lookup.findStaticGetter(signTextSlotClass, "FRONT", signTextSlotClass).invoke();
        } catch (Throwable t) {
            throw new IllegalStateException("Failed to resolve SignTextSlot.FRONT", t);
        }
    }

    private static MethodHandle resolveCreateSignText(
        MethodHandles.Lookup publicLookup,
        MethodHandles.Lookup privateLookup
    ) {
        try {
            return publicLookup.findConstructor(
                SignText.class,
                methodType(void.class, List.class, List.class, DyeColor.class, boolean.class)
            );
        } catch (NoSuchMethodException | IllegalAccessException ignored) {
        }

        try {
            MethodHandle arrayCtor = publicLookup.findConstructor(
                SignText.class,
                methodType(void.class, Component[].class, Component[].class, DyeColor.class, boolean.class)
            );
            MethodHandle toArray = privateLookup.findStatic(
                SignProtocol.class,
                "toComponentArray",
                methodType(Component[].class, List.class)
            );
            return MethodHandles.filterArguments(arrayCtor, 0, toArray, toArray);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Incompatible SignText constructor", e);
        }
    }

    private static MethodHandle resolveSetFrontText(
        MethodHandles.Lookup lookup,
        Class<?> signTextSlotClass,
        Object frontSlot
    ) {
        if (frontSlot != null) {
            try {
                MethodHandle slotMethod = lookup.findVirtual(
                    SignBlockEntity.class,
                    "setText",
                    methodType(void.class, SignText.class, signTextSlotClass)
                );
                return MethodHandles.insertArguments(slotMethod, 2, frontSlot);
            } catch (NoSuchMethodException | IllegalAccessException ignored) {
            }
        }

        try {
            MethodHandle boolMethod = lookup.findVirtual(
                SignBlockEntity.class,
                "setText",
                methodType(boolean.class, SignText.class, boolean.class)
            );
            return MethodHandles.insertArguments(boolMethod, 2, true)
                .asType(methodType(void.class, SignBlockEntity.class, SignText.class));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Incompatible SignBlockEntity.setText", e);
        }
    }

    private static MethodHandle resolveOpenSignEditorPacket(
        MethodHandles.Lookup lookup,
        Class<?> signTextSlotClass,
        Object frontSlot
    ) {
        if (frontSlot != null) {
            try {
                MethodHandle slotCtor = lookup.findConstructor(
                    ClientboundOpenSignEditorPacket.class,
                    methodType(void.class, BlockPos.class, signTextSlotClass)
                );
                return MethodHandles.insertArguments(slotCtor, 1, frontSlot)
                    .asType(methodType(Packet.class, BlockPos.class));
            } catch (NoSuchMethodException | IllegalAccessException ignored) {
            }
        }

        try {
            MethodHandle boolCtor = lookup.findConstructor(
                ClientboundOpenSignEditorPacket.class,
                methodType(void.class, BlockPos.class, boolean.class)
            );
            return MethodHandles.insertArguments(boolCtor, 1, true)
                .asType(methodType(Packet.class, BlockPos.class));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Incompatible ClientboundOpenSignEditorPacket constructor", e);
        }
    }

    private static MethodHandle resolveSignUpdateLines(
        MethodHandles.Lookup publicLookup,
        MethodHandles.Lookup privateLookup
    ) {
        try {
            return publicLookup.findVirtual(
                ServerboundSignUpdatePacket.class,
                "lines",
                methodType(List.class)
            );
        } catch (NoSuchMethodException | IllegalAccessException ignored) {
        }

        try {
            MethodHandle arrayGetter = publicLookup.findVirtual(
                ServerboundSignUpdatePacket.class,
                "getLines",
                methodType(String[].class)
            );
            MethodHandle toList = privateLookup.findStatic(
                SignProtocol.class,
                "toLineList",
                methodType(List.class, String[].class)
            );
            return MethodHandles.filterReturnValue(arrayGetter, toList);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Incompatible ServerboundSignUpdatePacket lines accessor", e);
        }
    }

    private static MethodHandle findOptionalVirtual(
        MethodHandles.Lookup lookup,
        Class<?> targetClass,
        String name,
        MethodType type
    ) {
        try {
            return lookup.findVirtual(targetClass, name, type);
        } catch (NoSuchMethodException | IllegalAccessException ignored) {
            return null;
        }
    }

    private static MethodHandle findOptionalGetter(
        MethodHandles.Lookup lookup,
        Class<?> targetClass,
        String name,
        Class<?> fieldType
    ) {
        try {
            return lookup.findGetter(targetClass, name, fieldType);
        } catch (NoSuchFieldException | IllegalAccessException ignored) {
            return null;
        }
    }

    private static long chunkKey(int chunkX, int chunkZ) {
        return (chunkX & 0xFFFFFFFFL) | ((chunkZ & 0xFFFFFFFFL) << 32);
    }

    private static MethodHandle findGetterVariant(
        MethodHandles.Lookup lookup,
        Class<?> targetClass,
        Class<?> returnType,
        String... names
    ) {
        MethodType type = methodType(returnType);
        for (String name : names) {
            try {
                return lookup.findVirtual(targetClass, name, type);
            } catch (NoSuchMethodException | IllegalAccessException ignored) {
            }
        }
        throw new IllegalStateException(
            "Incompatible " + targetClass.getSimpleName() + ": missing " + Arrays.toString(names)
        );
    }

    @SuppressWarnings("unused")
    private static Component[] toComponentArray(List<Component> lines) {
        return lines.toArray(Component[]::new);
    }

    @SuppressWarnings("unused")
    private static List<String> toLineList(String[] lines) {
        
        // preserve nullable elements just in case
        return lines == null ? null : Arrays.asList(lines);
    }

    private static RuntimeException propagate(Throwable t) {
        if (t instanceof RuntimeException re) {
            return re;
        }
        if (t instanceof Error err) {
            throw err;
        }

        return new IllegalStateException(t);
    }
}
