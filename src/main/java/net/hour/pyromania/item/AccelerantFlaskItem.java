package net.hour.pyromania.item;

import net.hour.pyromania.entity.AccelerantFlaskEntity;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.Stats;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class AccelerantFlaskItem extends Item {
	public AccelerantFlaskItem(Settings settings) {
		super(settings);
	}

	@Override
	public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
		ItemStack stack = user.getStackInHand(hand);
		world.playSound(null, user.getX(), user.getY(), user.getZ(),
				SoundEvents.ENTITY_SPLASH_POTION_THROW, SoundCategory.PLAYERS,
				0.7f, 0.8f + world.random.nextFloat() * 0.25f);
		user.getItemCooldownManager().set(this, 12);

		if (!world.isClient) {
			AccelerantFlaskEntity flask = new AccelerantFlaskEntity(world, user);
			flask.setItem(stack);
			flask.setVelocity(user, user.getPitch(), user.getYaw(), -10.0f, 0.85f, 1.0f);
			world.spawnEntity(flask);
		}

		user.incrementStat(Stats.USED.getOrCreateStat(this));
		if (!user.getAbilities().creativeMode) {
			stack.decrement(1);
		}
		return TypedActionResult.success(stack, world.isClient);
	}

	@Override
	public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
		tooltip.add(Text.translatable("tooltip.pyromania.accelerant_flask.splash").formatted(Formatting.GOLD));
		tooltip.add(Text.translatable("tooltip.pyromania.accelerant_flask.ignite").formatted(Formatting.RED));
	}
}
