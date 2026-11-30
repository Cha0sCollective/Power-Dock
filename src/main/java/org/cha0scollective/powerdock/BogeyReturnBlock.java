package org.cha0scollective.powerdock;

import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.patryk3211.powergrid.electricity.base.ElectricBlock;
import org.patryk3211.powergrid.electricity.base.IDecoratedTerminal;
import org.patryk3211.powergrid.electricity.base.ITerminalPlacement;
import org.patryk3211.powergrid.electricity.base.TerminalBoundingBox;
import org.patryk3211.powergrid.electricity.base.terminals.RotatedTerminalCollection;

final class BogeyReturnBlock extends ElectricBlock implements IBE<BogeyReturnContact> {
    private static final RotatedTerminalCollection POST = RotatedTerminalCollection.builder(RotatedTerminalCollection::rotateNorthToFacing)
            .with(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST)
            .add(new TerminalBoundingBox(IDecoratedTerminal.NEGATIVE, 6, 6, 7, 10, 10, 10).withColor(IDecoratedTerminal.BLUE)).build();

    BogeyReturnBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var facing = context.getClickedFace();
        if (!facing.getAxis().isHorizontal()) return null;
        var behind = context.getClickedPos().relative(facing.getOpposite());
        return context.getLevel().getBlockState(behind).getBlock() instanceof AbstractBogeyBlock
                ? defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing) : null;
    }

    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(BlockStateProperties.HORIZONTAL_FACING)) {
            case EAST -> Block.box(0,3,2,9,13,14);
            case WEST -> Block.box(7,3,2,16,13,14);
            case SOUTH -> Block.box(2,3,0,14,13,9);
            default -> Block.box(2,3,7,14,13,16);
        };
    }

    @Override public BlockState rotate(BlockState state, Rotation rotation) {
        var facing = BlockStateProperties.HORIZONTAL_FACING;
        return state.setValue(facing,rotation.rotate(state.getValue(facing)));
    }

    @Override public BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }

    @Override public int terminalCount() { return 1; }
    @Override public ITerminalPlacement terminal(BlockState state, int index) {
        return index == 0 ? POST.get(state.getValue(BlockStateProperties.HORIZONTAL_FACING),0) : null;
    }
    @Override public Class<BogeyReturnContact> getBlockEntityClass() { return BogeyReturnContact.class; }
    @Override public BlockEntityType<BogeyReturnContact> getBlockEntityType() { return PowerDock.BOGEY_RETURN_ENTITY.get(); }
}
