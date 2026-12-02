package com.example.pcmod;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

public final class Net {
    private Net() {}

    /** Server -> client: open the computer GUI with this computer's saved data. */
    public record OpenComputer(BlockPos pos, int tier, String home, List<String> bookmarks) implements CustomPacketPayload {
        public static final Type<OpenComputer> TYPE = new Type<>(PcMod.id("open_computer"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenComputer> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, OpenComputer::pos,
            ByteBufCodecs.VAR_INT, OpenComputer::tier,
            ByteBufCodecs.STRING_UTF8, OpenComputer::home,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), OpenComputer::bookmarks,
            OpenComputer::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Client -> server: power toggle, bookmark save, set homepage. */
    public record ComputerAction(BlockPos pos, int action, String data) implements CustomPacketPayload {
        public static final int TOGGLE_POWER = 0, SAVE_BOOKMARKS = 1, SET_HOME = 2;
        public static final Type<ComputerAction> TYPE = new Type<>(PcMod.id("computer_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ComputerAction> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ComputerAction::pos,
            ByteBufCodecs.VAR_INT, ComputerAction::action,
            ByteBufCodecs.stringUtf8(8192), ComputerAction::data,
            ComputerAction::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
