package com.meli.armarios;

import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;

@Mod("armarios")
public class Armarios {
    static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, "armarios");
    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, "armarios");
    static final RegistryObject<Block> ARMARIO = BLOCKS.register("armario", ArmarioBlock::new);
    static final RegistryObject<Item> ITEM = ITEMS.register("armario", () -> new BlockItem(ARMARIO.get(), new Item.Properties()));

    public Armarios() {
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        BLOCKS.register(bus);
        ITEMS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) e.accept(ITEM);
        });
        MinecraftForge.EVENT_BUS.addListener(this::commands);
    }

    private void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("armarios")
            .requires(s -> s.hasPermission(2))
            .then(Commands.literal("interact")
                .then(Commands.literal("enable").executes(c -> interact(c, true)))
                .then(Commands.literal("disable").executes(c -> interact(c, false))))
            .then(Commands.literal("prender").executes(Armarios::prender))
            .then(Commands.literal("reset").executes(Armarios::reset)));
    }

    private static int interact(CommandContext<CommandSourceStack> c, boolean on) {
        ArmarioData data = ArmarioData.get(c.getSource().getLevel());
        data.interact = on;
        data.setDirty();
        return 1;
    }

    // Enciende UN armario al azar que esté apagado y no haya sido usado
    private static int prender(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        ArmarioData data = ArmarioData.get(level);
        List<BlockPos> libres = new ArrayList<>();
        for (long l : data.all) if (!data.used.contains(l)) libres.add(BlockPos.of(l));
        while (!libres.isEmpty()) {
            BlockPos pos = libres.remove(level.random.nextInt(libres.size()));
            BlockState state = level.getBlockState(pos);
            if (!state.is(ARMARIO.get()) || state.getValue(ArmarioBlock.LIT)) continue;
            ArmarioBlock.setLit(level, pos, state, true);
            double x = pos.getX() + .5, y = pos.getY() + 1, z = pos.getZ() + .5;
            for (ServerPlayer p : level.players())
                level.sendParticles(p, ParticleTypes.WAX_OFF, true, x, y, z, 60, .8, 1, .8, .1);
            return 1;
        }
        return 0;
    }

    // Apaga todos y libera los ya usados (para la siguiente ronda)
    private static int reset(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        ArmarioData data = ArmarioData.get(level);
        for (long l : data.all) {
            BlockPos pos = BlockPos.of(l);
            BlockState state = level.getBlockState(pos);
            if (state.is(ARMARIO.get()) && state.getValue(ArmarioBlock.LIT))
                ArmarioBlock.setLit(level, pos, state, false);
        }
        data.used.clear();
        data.setDirty();
        return 1;
    }
}
