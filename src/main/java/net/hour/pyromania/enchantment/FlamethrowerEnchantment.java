package net.hour.pyromania.enchantment;

import net.hour.pyromania.item.FlamethrowerItem;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentTarget;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;

public class FlamethrowerEnchantment extends Enchantment {
	public FlamethrowerEnchantment(Rarity rarity) {
		super(rarity, EnchantmentTarget.BREAKABLE, new EquipmentSlot[]{EquipmentSlot.MAINHAND});
	}

	@Override
	public int getMinPower(int level) {
		return 15;
	}

	@Override
	public int getMaxPower(int level) {
		return 50;
	}

	@Override
	public int getMaxLevel() {
		return 1;
	}

	@Override
	public boolean isAcceptableItem(ItemStack stack) {
		return stack.getItem() instanceof FlamethrowerItem;
	}

	@Override
	protected boolean canAccept(Enchantment other) {
		return super.canAccept(other) && !(other instanceof FlamethrowerEnchantment);
	}
}
