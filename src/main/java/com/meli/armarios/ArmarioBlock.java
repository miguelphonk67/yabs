package com.meli.armarios;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.registries.ForgeRegistries;

public class ArmarioBlock extends HorizontalDirectionalBlock {
    static final BooleanProperty LIT = BlockStateProperties.LIT;
    static final IntegerProperty PART = IntegerProperty.create("part", 0, 2);
    private static final VoxelShape[][] SHAPES = new VoxelShape[3][4];

    static {
        // x1,y1,z1,x2,y2,z2 mirando al norte, altura total 42
        double[][] boxes = {{0,0,0,15,2,14}, {14,2,0,15,40,14}, {0,2,0,1,40,14}, {1,2,13,14,40,14},
                            {1,2,0,14,40,2}, {0,40,0,15,42,14}};
        for (int part = 0; part < 3; part++)
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                VoxelShape shape = Shapes.empty();
                for (double[] b : boxes) {
                    double y1 = Math.max(0, b[1] - part * 16), y2 = Math.min(16, b[4] - part * 16);
                    if (y2 <= y1) continue;
                    double[] a = turn(dir, b[0], b[2]), c = turn(dir, b[3], b[5]);
                    shape = Shapes.or(shape, Block.box(Math.min(a[0], c[0]), y1, Math.min(a[1], c[1]),
                                                       Math.max(a[0], c[0]), y2, Math.max(a[1], c[1])));
                }
                SHAPES[part][dir.get2DDataValue()] = shape;
            }
    }

    private static double[] turn(Direction d, double x, double z) {
        return switch (d) {
            case EAST -> new double[]{16 - z, x};
            case SOUTH -> new double[]{16 - x, 16 - z};
            case WEST -> new double[]{z, 16 - x};
            default -> new double[]{x, z};
        };
    }

    public ArmarioBlock() {
        super(BlockBehaviour.Properties.of().strength(-1F, 3600000F).noOcclusion().noLootTable()
            .sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK)
            .lightLevel(s -> s.getValue(LIT) && s.getValue(PART) > 0 ? 7 : 0));
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false).setValue(PART, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, LIT, PART);
    }

    @Override
    public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return SHAPES[s.getValue(PART)][s.getValue(FACING).get2DDataValue()];
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockPos p = c.getClickedPos();
        for (int i = 1; i < 3; i++)
            if (p.getY() + i >= c.getLevel().getMaxBuildHeight() || !c.getLevel().getBlockState(p.above(i)).canBeReplaced(c))
                return null;
        return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity by, ItemStack stack) {
        for (int i = 1; i < 3; i++) level.setBlock(pos.above(i), state.setValue(PART, i), 3);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (level instanceof ServerLevel s && state.getValue(PART) == 0 && !old.is(this)) {
            ArmarioData data = ArmarioData.get(s);
            data.all.add(pos.asLong());
            data.setDirty();
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
        if (level instanceof ServerLevel s && !now.is(this)) {
            BlockPos base = pos.below(state.getValue(PART));
            ArmarioData data = ArmarioData.get(s);
            data.all.remove(base.asLong());
            data.used.remove(base.asLong());
            data.setDirty();
            for (int i = 0; i < 3; i++)
                if (level.getBlockState(base.above(i)).is(this)) level.setBlock(base.above(i), Blocks.AIR.defaultBlockState(), 35);
        }
        super.onRemove(state, level, pos, now, moving);
    }

    static void setLit(Level level, BlockPos base, BlockState state, boolean lit) {
        for (int i = 0; i < 3; i++)
            level.setBlock(base.above(i), state.setValue(PART, i).setValue(LIT, lit), 18);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!state.getValue(LIT) || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!(level instanceof ServerLevel s) || !(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        ArmarioData data = ArmarioData.get(s);
        if (!data.interact || p.isSpectator()) return InteractionResult.CONSUME;

        BlockPos base = pos.below(state.getValue(PART));
        Direction dir = state.getValue(FACING);
        data.used.add(base.asLong());
        data.setDirty();
        setLit(level, base, state, false);

        double[] c = turn(dir, 7, 7.5);
        p.stopRiding();
        p.teleportTo(s, base.getX() + c[0] / 16, base.getY() + 2 / 16D, base.getZ() + c[1] / 16, dir.toYRot(), 0);
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, -1, 255, false, false, false));
        MobEffect inmovil = ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation("event_utils", "immobilized"));
        if (inmovil != null) p.addEffect(new MobEffectInstance(inmovil, -1, 1, false, false, false));
        p.addTag("exit_" + dir.getName());

        var team = s.getScoreboard().getPlayerTeam("pass");
        if (team != null) s.getScoreboard().addPlayerToTeam(p.getScoreboardName(), team);

        var sound = Holder.direct(SoundEvent.createVariableRangeEvent(new ResourceLocation("sfx.pass.deletrealo")));
        p.connection.send(new ClientboundSoundPacket(sound, SoundSource.MASTER, p.getX(), p.getY(), p.getZ(), 10F, 1F, s.random.nextLong()));

        String name = p.getGameProfile().getName();
        run(s.getServer(), "weirdcommands perspective " + name + " FIRST_PERSON_BACK");
        run(s.getServer(), "eutilities Overlay " + name + " verde.png 3");
        return InteractionResult.CONSUME;
    }

    // Comandos de otros mods, sin ninguna salida en chat ni consola de ops
    private static void run(MinecraftServer server, String cmd) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), cmd);
    }
}
