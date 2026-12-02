package com.example.pcmod;

import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.core.Direction;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.jspecify.annotations.Nullable;

public class ComputerBlock extends BaseEntityBlock {
    public static final MapCodec<ComputerBlock> CODEC = simpleCodec(ComputerBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** Player pressed the power button. */
    public static final BooleanProperty ON = BooleanProperty.create("on");
    /** Enough redstone power for this computer's hardware tier. */
    public static final BooleanProperty POWERED = BooleanProperty.create("powered");
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 14, 16);

    public ComputerBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
            .setValue(ON, false).setValue(POWERED, false));
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, ON, POWERED); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter g, BlockPos p, CollisionContext c) { return SHAPE; }

    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ComputerBlockEntity(pos, state);
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState st, @Nullable LivingEntity by, ItemStack stack) {
        updatePower(level, pos, st);
    }

    @Override protected void neighborChanged(BlockState st, Level level, BlockPos pos, Block block, @Nullable Orientation o, boolean moved) {
        updatePower(level, pos, st);
    }

    static void updatePower(Level level, BlockPos pos, BlockState st) {
        if (level.isClientSide()) return;
        int tier = level.getBlockEntity(pos) instanceof ComputerBlockEntity be ? be.tier : 1;
        boolean powered = level.getBestNeighborSignal(pos) >= ComputerBlockEntity.minSignal(tier);
        if (powered != st.getValue(POWERED)) {
            boolean wasOn = st.getValue(ON);
            BlockState next = st.setValue(POWERED, powered);
            if (!powered) next = next.setValue(ON, false);
            level.setBlock(pos, next, 3);
            if (!powered && wasOn)
                level.playSound(null, pos, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 0.6f, 1.6f);
        }
    }

    /** Hardware upgrades: right-click the computer with an upgrade item. */
    @Override protected InteractionResult useItemOn(ItemStack stack, BlockState st, Level level, BlockPos pos,
                                                    Player player, InteractionHand hand, BlockHitResult hit) {
        int newTier = stack.is(PcMod.UPGRADE_PERFORMANCE) ? 2 : stack.is(PcMod.UPGRADE_LOW_POWER) ? 0 : -1;
        if (newTier < 0) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof ComputerBlockEntity be) {
            if (be.tier == newTier) {
                player.displayClientMessage(Component.literal("Already installed."), true);
                return InteractionResult.SUCCESS;
            }
            be.tier = newTier;
            be.setChanged();
            if (!player.isCreative()) stack.shrink(1);
            updatePower(level, pos, st);
            player.displayClientMessage(Component.literal("Hardware: " + ComputerBlockEntity.tierName(newTier)
                + " (needs redstone signal " + ComputerBlockEntity.minSignal(newTier) + "+)"), true);
            level.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.4f, 1.8f);
        }
        return InteractionResult.SUCCESS;
    }

    @Override protected InteractionResult useWithoutItem(BlockState st, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && player instanceof ServerPlayer sp
                && level.getBlockEntity(pos) instanceof ComputerBlockEntity be) {
            ServerPlayNetworking.send(sp, new Net.OpenComputer(pos, be.tier, be.home, be.bookmarks));
        }
        return InteractionResult.SUCCESS;
    }
}
