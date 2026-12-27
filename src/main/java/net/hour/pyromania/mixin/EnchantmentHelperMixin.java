package net.hour.pyromania.mixin;

import net.hour.pyromania.enchantment.BackdraftEnchantment;
import net.hour.pyromania.enchantment.FlamethrowerEnchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.EnchantmentLevelEntry;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(EnchantmentHelper.class)
public class EnchantmentHelperMixin {
	@Inject(method = "getPossibleEntries", at = @At("RETURN"))
	private static void pyromania$filterFlamethrowerEnchantments(
			int power,
			ItemStack stack,
			boolean treasureAllowed,
			CallbackInfoReturnable<List<EnchantmentLevelEntry>> cir
	) {
		if (stack.isOf(Items.BOOK)) {
			return;
		}
		List<EnchantmentLevelEntry> entries = cir.getReturnValue();
		entries.removeIf(entry ->
				(entry.enchantment instanceof FlamethrowerEnchantment || entry.enchantment instanceof BackdraftEnchantment)
						&& !entry.enchantment.isAcceptableItem(stack)
		);
	}
}
