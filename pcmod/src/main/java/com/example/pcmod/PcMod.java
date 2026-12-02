package com.example.pcmod;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class PcMod implements ModInitializer {
    public static final String MOD_ID = "pcmod";
    public static final String[] COLORS = {"beige", "black", "white"};
    public static final Map<String, ComputerBlock> COMPUTERS = new LinkedHashMap<>();

    public static Item PROCESSOR, UPGRADE_PERFORMANCE, UPGRADE_LOW_POWER;
    public static BlockEntityType<ComputerBlockEntity> COMPUTER_BE;

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    private static Item simpleItem(String name) {
        Identifier id = id(name);
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        return Registry.register(BuiltInRegistries.ITEM, id, new Item(new Item.Properties().setId(key)));
    }

    @Override
    public void onInitialize() {
        List<Block> blocks = new ArrayList<>();
        for (String color : COLORS) {
            Identifier id = id("computer_" + color);
            ResourceKey<Block> bkey = ResourceKey.create(Registries.BLOCK, id);
            ComputerBlock block = Registry.register(BuiltInRegistries.BLOCK, id,
                new ComputerBlock(BlockBehaviour.Properties.of().setId(bkey)
                    .strength(1.5f, 6f).sound(SoundType.METAL).noOcclusion()
                    .lightLevel(s -> s.getValue(ComputerBlock.ON) ? 6 : 0)));
            ResourceKey<Item> ikey = ResourceKey.create(Registries.ITEM, id);
            Registry.register(BuiltInRegistries.ITEM, id,
                new BlockItem(block, new Item.Properties().setId(ikey).useBlockDescriptionPrefix()));
            COMPUTERS.put(color, block);
            blocks.add(block);
        }
        COMPUTER_BE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("computer"),
            FabricBlockEntityTypeBuilder.create(ComputerBlockEntity::new, blocks.toArray(new Block[0])).build());

        PROCESSOR = simpleItem("computer_processor");
        UPGRADE_PERFORMANCE = simpleItem("performance_upgrade");
        UPGRADE_LOW_POWER = simpleItem("low_power_upgrade");

        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(e -> {
            COMPUTERS.values().forEach(b -> e.accept(b.asItem()));
            e.accept(PROCESSOR);
            e.accept(UPGRADE_PERFORMANCE);
            e.accept(UPGRADE_LOW_POWER);
        });

        // Networking
        PayloadTypeRegistry.clientboundPlay().register(Net.OpenComputer.TYPE, Net.OpenComputer.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Net.ComputerAction.TYPE, Net.ComputerAction.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(Net.ComputerAction.TYPE, (payload, ctx) -> {
            ServerPlayer player = ctx.player();
            Level level = player.level();
            BlockPos pos = payload.pos();
            if (player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) > 64) return;
            BlockState st = level.getBlockState(pos);
            if (!(st.getBlock() instanceof ComputerBlock)) return;
            if (!(level.getBlockEntity(pos) instanceof ComputerBlockEntity be)) return;

            switch (payload.action()) {
                case Net.ComputerAction.TOGGLE_POWER -> {
                    boolean on = st.getValue(ComputerBlock.ON);
                    if (!on && !st.getValue(ComputerBlock.POWERED)) return;
                    level.setBlock(pos, st.setValue(ComputerBlock.ON, !on), 3);
                    level.playSound(null, pos, on ? SoundEvents.BEACON_DEACTIVATE : SoundEvents.BEACON_ACTIVATE,
                        SoundSource.BLOCKS, 0.6f, on ? 1.6f : 1.9f);
                }
                case Net.ComputerAction.SAVE_BOOKMARKS -> {
                    List<String> list = new ArrayList<>();
                    for (String s : payload.data().split("\n")) {
                        s = s.trim();
                        if (!s.isEmpty() && s.length() <= 300 && list.size() < 50) list.add(s);
                    }
                    be.bookmarks = list;
                    be.setChanged();
                }
                case Net.ComputerAction.SET_HOME -> {
                    String h = payload.data().trim();
                    if (h.length() <= 300) { be.home = h.isEmpty() ? "pcmod:home" : h; be.setChanged(); }
                }
                default -> { }
            }
        });
    }
}
