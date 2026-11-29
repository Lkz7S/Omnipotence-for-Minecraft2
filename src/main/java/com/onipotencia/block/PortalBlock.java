package com.onipotencia.block;

import com.mojang.serialization.MapCodec;
import com.onipotencia.Portais;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

/** A superfície do portal onipotente: fina, brilhante, animada; quem entra é levado ao destino. */
public class PortalBlock extends Block {
    public static final MapCodec<PortalBlock> CODEC = simpleCodec(PortalBlock::new);
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    public static final EnumProperty<CorPortal> COR = EnumProperty.create("cor", CorPortal.class);

    private static final VoxelShape FORMA_X = Block.box(0.0, 0.0, 6.0, 16.0, 16.0, 10.0);
    private static final VoxelShape FORMA_Z = Block.box(6.0, 0.0, 0.0, 10.0, 16.0, 16.0);

    public PortalBlock(Properties propriedades) {
        super(propriedades);
        this.registerDefaultState(this.stateDefinition.any().setValue(AXIS, Direction.Axis.X).setValue(COR, CorPortal.ROXO));
    }

    @Override
    public MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    public void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> construtor) {
        construtor.add(AXIS, COR);
    }

    @Override
    public VoxelShape getShape(BlockState estado, BlockGetter nivel, BlockPos pos, CollisionContext contexto) {
        return estado.getValue(AXIS) == Direction.Axis.Z ? FORMA_Z : FORMA_X;
    }

    @Override
    public void entityInside(BlockState estado, Level nivel, BlockPos pos, Entity entidade) {
        if (nivel instanceof ServerLevel servidor) Portais.tocar(entidade, servidor, pos);
    }

    @Override
    public void animateTick(BlockState estado, Level nivel, BlockPos pos, RandomSource sorte) {
        int rgb = estado.getValue(COR).rgb();
        Vector3f cor = new Vector3f(((rgb >> 16) & 255) / 255.0F, ((rgb >> 8) & 255) / 255.0F, (rgb & 255) / 255.0F);
        for (int i = 0; i < 2; i++) {
            double x = pos.getX() + sorte.nextDouble();
            double y = pos.getY() + sorte.nextDouble();
            double z = pos.getZ() + sorte.nextDouble();
            nivel.addParticle(new DustParticleOptions(cor, 1.2F), x, y, z, 0.0, 0.0, 0.0);
        }
        if (sorte.nextInt(3) == 0) {
            nivel.addParticle(ParticleTypes.PORTAL, pos.getX() + sorte.nextDouble(), pos.getY() + sorte.nextDouble(),
                    pos.getZ() + sorte.nextDouble(), (sorte.nextDouble() - 0.5) * 0.5, -sorte.nextDouble(), (sorte.nextDouble() - 0.5) * 0.5);
        }
    }
}
