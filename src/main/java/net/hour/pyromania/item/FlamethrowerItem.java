package net.hour.pyromania.item;

import net.hour.pyromania.combat.FlamethrowerAbilities;
import net.hour.pyromania.registry.ModEnchantments;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.enchantment.UnbreakingEnchantment;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class FlamethrowerItem extends Item {
	public static final int MAX_FUEL = 200;

	public FlamethrowerItem(Settings settings) {
		super(settings);
	}

	public static int getFuel(ItemStack stack) {
		return Math.max(0, MAX_FUEL - stack.getDamage());
	}

	public static boolean hasFuel(PlayerEntity player, ItemStack stack, int cost) {
		return player.getAbilities().creativeMode || getFuel(stack) >= cost;
	}

	public static void consumeFuel(PlayerEntity player, ItemStack stack, int cost) {
		if (player.getAbilities().creativeMode || cost <= 0) {
			return;
		}
		int unbreaking = EnchantmentHelper.getLevel(Enchantments.UNBREAKING, stack);
		int actualCost = 0;
		for (int i = 0; i < cost; i++) {
			if (unbreaking > 0 && UnbreakingEnchantment.shouldPreventDamage(stack, unbreaking, player.getRandom())) {
				continue;
			}
			actualCost++;
		}
		if (actualCost > 0) {
			stack.setDamage(Math.min(MAX_FUEL, stack.getDamage() + actualCost));
		}
	}

	public static void addFuel(ItemStack stack, int amount) {
		if (amount <= 0) {
			return;
		}
		stack.setDamage(Math.max(0, stack.getDamage() - amount));
	}

	public static int getRefuelValue(ItemStack fuelStack) {
		if (fuelStack.isOf(Items.BLAZE_POWDER)) {
			return 50;
		}
		if (fuelStack.isOf(Items.COAL) || fuelStack.isOf(Items.CHARCOAL)) {
			return 25;
		}
		return 0;
	}

	@Override
	public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
		ItemStack stack = user.getStackInHand(hand);
		if (hand != Hand.MAIN_HAND) {
			return TypedActionResult.pass(stack);
		}

		if (user.isSneaking() && getFuel(stack) < MAX_FUEL) {
			ItemStack offhand = user.getOffHandStack();
			int refuelValue = getRefuelValue(offhand);
			if (refuelValue > 0) {
				if (!world.isClient) {
					addFuel(stack, refuelValue);
					if (!user.getAbilities().creativeMode) {
						offhand.decrement(1);
					}
					world.playSound(null, user.getX(), user.getY(), user.getZ(),
							SoundEvents.BLOCK_FURNACE_FIRE_CRACKLE, SoundCategory.PLAYERS, 0.9f, 1.2f);
					world.playSound(null, user.getX(), user.getY(), user.getZ(),
							SoundEvents.ITEM_ARMOR_EQUIP_IRON, SoundCategory.PLAYERS, 0.6f, 1.4f);
				}
				return TypedActionResult.consume(stack);
			}
		}

		boolean hasDegreaser = EnchantmentHelper.getLevel(ModEnchantments.DEGREASER, stack) > 0;
		boolean hasBackburner = EnchantmentHelper.getLevel(ModEnchantments.BACKBURNER, stack) > 0;
		boolean hasDragonsFury = EnchantmentHelper.getLevel(ModEnchantments.DRAGONS_FURY, stack) > 0;
		boolean hasPhlog = EnchantmentHelper.getLevel(ModEnchantments.PHLOGISTINATOR, stack) > 0;

		if (!hasDegreaser && !hasBackburner && !hasDragonsFury && !hasPhlog) {
			return TypedActionResult.pass(stack);
		}

		if (user.getItemCooldownManager().isCoolingDown(this)) {
			return TypedActionResult.fail(stack);
		}

		if (world instanceof ServerWorld serverWorld) {
			boolean fired = false;
			if (hasDegreaser) {
				fired = FlamethrowerAbilities.performAirblast(serverWorld, user, stack);
			} else if (hasBackburner) {
				fired = FlamethrowerAbilities.performFlameLunge(serverWorld, user, stack);
			} else if (hasDragonsFury) {
				fired = FlamethrowerAbilities.performDragonsFury(serverWorld, user, stack);
			} else if (hasPhlog) {
				fired = FlamethrowerAbilities.performPlasmaNova(serverWorld, user, stack);
			}
			return fired ? TypedActionResult.consume(stack) : TypedActionResult.fail(stack);
		}

		int fuelCost = hasDegreaser ? FlamethrowerAbilities.DEGREASER_FUEL_COST
				: (hasBackburner ? FlamethrowerAbilities.BACKBURNER_FUEL_COST
				: (hasDragonsFury ? FlamethrowerAbilities.DRAGONS_FURY_FUEL_COST
				: FlamethrowerAbilities.PHLOGISTINATOR_FUEL_COST));
		boolean blockedWater = (hasDragonsFury || hasPhlog) && user.isSubmergedInWater();
		if (!blockedWater && hasFuel(user, stack, fuelCost)) {
			float strength = hasPhlog ? 1.2f : (hasDragonsFury ? 1.0f : (hasBackburner ? 0.95f : 0.85f));
			FlamethrowerAnimationState.triggerRecoil(strength);
		}

		return TypedActionResult.consume(stack);
	}

	@Override
	public int getEnchantability() {
		return 15;
	}

	@Override
	public boolean canRepair(ItemStack stack, ItemStack ingredient) {
		return getRefuelValue(ingredient) > 0;
	}

	@Override
	public int getItemBarColor(ItemStack stack) {
		float ratio = getFuel(stack) / (float) MAX_FUEL;
		return ratio <= 0.25f ? 0xE52521 : 0xFF7B1C;
	}

	@Override
	public boolean allowNbtUpdateAnimation(PlayerEntity player, Hand hand, ItemStack oldStack, ItemStack newStack) {
		return !(oldStack.getItem() instanceof FlamethrowerItem && newStack.getItem() instanceof FlamethrowerItem);
	}

	@Override
	public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
		int fuel = getFuel(stack);
		Formatting fuelColor = fuel <= 40 ? Formatting.RED : Formatting.GOLD;
		tooltip.add(Text.translatable("tooltip.pyromania.flamethrower.fuel", fuel, MAX_FUEL).formatted(fuelColor));

		if (EnchantmentHelper.getLevel(ModEnchantments.DEGREASER, stack) > 0) {
			tooltip.add(Text.translatable("tooltip.pyromania.flamethrower.rmb.degreaser").formatted(Formatting.AQUA));
		} else if (EnchantmentHelper.getLevel(ModEnchantments.BACKBURNER, stack) > 0) {
			tooltip.add(Text.translatable("tooltip.pyromania.flamethrower.rmb.backburner").formatted(Formatting.GOLD));
		} else if (EnchantmentHelper.getLevel(ModEnchantments.DRAGONS_FURY, stack) > 0) {
			tooltip.add(Text.translatable("tooltip.pyromania.flamethrower.rmb.dragons_fury").formatted(Formatting.RED));
		} else if (EnchantmentHelper.getLevel(ModEnchantments.PHLOGISTINATOR, stack) > 0) {
			tooltip.add(Text.translatable("tooltip.pyromania.flamethrower.rmb.phlogistinator").formatted(Formatting.LIGHT_PURPLE));
		}

		tooltip.add(Text.translatable("tooltip.pyromania.flamethrower.refuel").formatted(Formatting.DARK_GRAY));
	}
}
