package net.hour.pyromania.block;

import net.hour.pyromania.combat.OilManager;
import net.hour.pyromania.registry.ModGameRules;
import net.minecraft.block.AbstractFireBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CampfireBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.WorldView;

@SuppressWarnings("deprecation")
public class OilLayerBlock extends Block {
	public static final int MAX_AGE = 3;
	public static final IntProperty AGE = IntProperty.of("age", 0, MAX_AGE);
	public static final BooleanProperty DOWN = Properties.DOWN;
	public static final BooleanProperty UP = Properties.UP;
	public static final BooleanProperty NORTH = Properties.NORTH;
	public static final BooleanProperty SOUTH = Properties.SOUTH;
	public static final BooleanProperty WEST = Properties.WEST;
	public static final BooleanProperty EAST = Properties.EAST;

	private static final VoxelShape[] THICK_FACE_SHAPES = new VoxelShape[]{
			Block.createCuboidShape(0.0, 0.0, 0.0, 16.0, 2.0, 16.0),
			Block.createCuboidShape(0.0, 14.0, 0.0, 16.0, 16.0, 16.0),
			Block.createCuboidShape(0.0, 0.0, 0.0, 16.0, 16.0, 2.0),
			Block.createCuboidShape(0.0, 0.0, 14.0, 16.0, 16.0, 16.0),
			Block.createCuboidShape(0.0, 0.0, 0.0, 2.0, 16.0, 16.0),
			Block.createCuboidShape(14.0, 0.0, 0.0, 16.0, 16.0, 16.0)
	};

	private static final VoxelShape[] THIN_FACE_SHAPES = new VoxelShape[]{
			Block.createCuboidShape(0.0, 0.0, 0.0, 16.0, 1.0, 16.0),
			Block.createCuboidShape(0.0, 15.0, 0.0, 16.0, 16.0, 16.0),
			Block.createCuboidShape(0.0, 0.0, 0.0, 16.0, 16.0, 1.0),
			Block.createCuboidShape(0.0, 0.0, 15.0, 16.0, 16.0, 16.0),
			Block.createCuboidShape(0.0, 0.0, 0.0, 1.0, 16.0, 16.0),
			Block.createCuboidShape(15.0, 0.0, 0.0, 16.0, 16.0, 16.0)
	};

	private static final VoxelShape[] SHAPE_CACHE = buildShapeCache();

	public OilLayerBlock(Settings settings) {
		super(settings);
		this.setDefaultState(this.stateManager.getDefaultState()
				.with(AGE, 0)
				.with(DOWN, false)
				.with(UP, false)
				.with(NORTH, false)
				.with(SOUTH, false)
				.with(WEST, false)
				.with(EAST, false));
	}

	private static VoxelShape[] buildShapeCache() {
		VoxelShape[] cache = new VoxelShape[128];
		for (int mask = 0; mask < 64; mask++) {
			VoxelShape thick = VoxelShapes.empty();
			VoxelShape thin = VoxelShapes.empty();
			for (int i = 0; i < 6; i++) {
				if ((mask & (1 << i)) != 0) {
					thick = VoxelShapes.union(thick, THICK_FACE_SHAPES[i]);
					thin = VoxelShapes.union(thin, THIN_FACE_SHAPES[i]);
				}
			}
			cache[mask] = thick;
			cache[mask + 64] = thin;
		}
		return cache;
	}

	public static BooleanProperty getProperty(Direction dir) {
		return switch (dir) {
			case DOWN -> DOWN;
			case UP -> UP;
			case NORTH -> NORTH;
			case SOUTH -> SOUTH;
			case WEST -> WEST;
			case EAST -> EAST;
		};
	}

	public static boolean hasAnyFace(BlockState state) {
		return state.get(DOWN) || state.get(UP) || state.get(NORTH)
				|| state.get(SOUTH) || state.get(WEST) || state.get(EAST);
	}

	public static boolean canAttachTo(BlockView world, BlockPos pos, Direction dir) {
		BlockPos neighborPos = pos.offset(dir);
		BlockState neighborState = world.getBlockState(neighborPos);
		if (neighborState.getBlock() instanceof OilLayerBlock) {
			return false;
		}
		return Block.isFaceFullSquare(neighborState.getCollisionShape(world, neighborPos), dir.getOpposite());
	}

	@Override
	protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
		builder.add(AGE, DOWN, UP, NORTH, SOUTH, WEST, EAST);
	}

	@Override
	public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
		int mask = 0;
		if (state.get(DOWN)) mask |= 1;
		if (state.get(UP)) mask |= 2;
		if (state.get(NORTH)) mask |= 4;
		if (state.get(SOUTH)) mask |= 8;
		if (state.get(WEST)) mask |= 16;
		if (state.get(EAST)) mask |= 32;
		return SHAPE_CACHE[state.get(AGE) >= 2 ? mask + 64 : mask];
	}

	@Override
	public boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
		for (Direction dir : Direction.values()) {
			if (state.get(getProperty(dir)) && canAttachTo(world, pos, dir)) {
				return true;
			}
		}
		return false;
	}

	@Override
	public BlockState getStateForNeighborUpdate(
			BlockState state,
			Direction direction,
			BlockState neighborState,
			WorldAccess world,
			BlockPos pos,
			BlockPos neighborPos
	) {
		BooleanProperty prop = getProperty(direction);
		if (state.get(prop) && !canAttachTo(world, pos, direction)) {
			state = state.with(prop, false);
		}
		if (!hasAnyFace(state)) {
			return Blocks.AIR.getDefaultState();
		}
		return state;
	}

	@Override
	public void onBlockAdded(BlockState state, World world, BlockPos pos, BlockState oldState, boolean notify) {
		if (!world.isClient && !oldState.isOf(this)) {
			if (world instanceof ServerWorld serverWorld && hasAdjacentFire(serverWorld, pos)) {
				OilManager.queueOilIgnition(serverWorld, pos, null, 2);
				return;
			}
			world.scheduleBlockTick(pos, this, 60 + world.random.nextInt(40));
		}
	}

	@Override
	public void neighborUpdate(BlockState state, World world, BlockPos pos, Block sourceBlock, BlockPos sourcePos, boolean notify) {
		super.neighborUpdate(state, world, pos, sourceBlock, sourcePos, notify);
		if (world instanceof ServerWorld serverWorld && hasAdjacentFire(serverWorld, pos)) {
			OilManager.queueOilIgnition(serverWorld, pos, null, 2);
		}
	}

	@Override
	public void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
		BlockState updated = state;
		for (Direction dir : Direction.values()) {
			BooleanProperty prop = getProperty(dir);
			if (updated.get(prop) && !canAttachTo(world, pos, dir)) {
				updated = updated.with(prop, false);
			}
		}
		if (!hasAnyFace(updated)) {
			world.removeBlock(pos, false);
			OilManager.clearBlockOwner(world, pos);
			return;
		}
		if (hasAdjacentFire(world, pos)) {
			OilManager.queueOilIgnition(world, pos, null, 2);
			return;
		}
		if (!world.getGameRules().getBoolean(ModGameRules.OIL_DECAY)) {
			if (updated != state) {
				world.setBlockState(pos, updated, Block.NOTIFY_LISTENERS);
			}
			world.scheduleBlockTick(pos, this, 60 + random.nextInt(40));
			return;
		}

		int age = updated.get(AGE);
		if (age >= MAX_AGE) {
			world.removeBlock(pos, false);
			OilManager.clearBlockOwner(world, pos);
		} else {
			world.setBlockState(pos, updated.with(AGE, age + 1), Block.NOTIFY_LISTENERS);
			world.scheduleBlockTick(pos, this, 60 + random.nextInt(40));
		}
	}

	@Override
	public void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState newState, boolean moved) {
		super.onStateReplaced(state, world, pos, newState, moved);
		if (world instanceof ServerWorld serverWorld && !newState.isOf(this)) {
			OilManager.clearBlockOwner(serverWorld, pos);
		}
	}

	@Override
	public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
		ItemStack stack = player.getStackInHand(hand);
		if (stack.isOf(Items.FLINT_AND_STEEL)) {
			if (world instanceof ServerWorld serverWorld) {
				if (!player.getAbilities().creativeMode) {
					stack.damage(1, player, p -> p.sendToolBreakStatus(hand));
				}
				world.playSound(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
						SoundEvents.ITEM_FLINTANDSTEEL_USE, SoundCategory.BLOCKS, 1.0f,
						world.getRandom().nextFloat() * 0.4f + 0.8f);
				OilManager.igniteOilBlocks(serverWorld, pos, player);
			}
			return ActionResult.success(world.isClient);
		}
		return super.onUse(state, world, pos, player, hand, hit);
	}

	@Override
	public void onEntityCollision(BlockState state, World world, BlockPos pos, Entity entity) {
		if (!isWearingLeatherBoots(entity)) {
			entity.slowMovement(state, new Vec3d(0.62, 1.0, 0.62));
		}
		if (world instanceof ServerWorld serverWorld && entity instanceof LivingEntity living && !living.isSpectator()) {
			if (living.isOnFire() || living.getFireTicks() > 0) {
				OilManager.igniteOilBlocks(serverWorld, pos, living.getAttacker());
			} else {
				OilManager.applyOilFromBlock(serverWorld, pos, living);
			}
		}
	}

	private static boolean isWearingLeatherBoots(Entity entity) {
		return entity instanceof LivingEntity living
				&& living.getEquippedStack(EquipmentSlot.FEET).isOf(Items.LEATHER_BOOTS);
	}

	private static boolean hasAdjacentFire(ServerWorld world, BlockPos pos) {
		for (Direction dir : Direction.values()) {
			BlockState neighbor = world.getBlockState(pos.offset(dir));
			if (isFireSource(neighbor)) {
				return true;
			}
		}
		return false;
	}

	public static boolean isFireSource(BlockState state) {
		return state.getBlock() instanceof AbstractFireBlock
				|| state.getFluidState().isIn(FluidTags.LAVA)
				|| (state.isOf(Blocks.CAMPFIRE) && state.get(CampfireBlock.LIT))
				|| (state.isOf(Blocks.SOUL_CAMPFIRE) && state.get(CampfireBlock.LIT));
	}
}
