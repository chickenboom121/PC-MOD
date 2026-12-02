package com.example.pcmod;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.List;

/** Persistent per-computer data: hardware tier, homepage, bookmarks. Saved with the world. */
public class ComputerBlockEntity extends BlockEntity {
    public static final int LOW_POWER = 0, STANDARD = 1, HIGH_PERFORMANCE = 2;

    public int tier = STANDARD;
    public String home = "pcmod:home";
    public List<String> bookmarks = new ArrayList<>(List.of("https://en.wikipedia.org/wiki/Main_Page", "https://minecraft.wiki"));

    public ComputerBlockEntity(BlockPos pos, BlockState state) {
        super(PcMod.COMPUTER_BE, pos, state);
    }

    public static int minSignal(int tier) { return switch (tier) { case LOW_POWER -> 1; case HIGH_PERFORMANCE -> 8; default -> 4; }; }
    public static int maxTabs(int tier)   { return switch (tier) { case LOW_POWER -> 2; case HIGH_PERFORMANCE -> 8; default -> 4; }; }
    public static int bootMillis(int tier){ return switch (tier) { case LOW_POWER -> 3500; case HIGH_PERFORMANCE -> 1000; default -> 2200; }; }
    public static String tierName(int tier){ return switch (tier) { case LOW_POWER -> "Low-power"; case HIGH_PERFORMANCE -> "High-performance"; default -> "Standard"; }; }

    @Override protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("tier", tier);
        out.putString("home", home);
        out.store("bookmarks", Codec.STRING.listOf(), bookmarks);
    }

    @Override protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        tier = in.getIntOr("tier", STANDARD);
        home = in.getStringOr("home", "pcmod:home");
        bookmarks = new ArrayList<>(in.read("bookmarks", Codec.STRING.listOf()).orElse(List.of()));
    }
}
