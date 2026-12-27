package net.hour.pyromania.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.hour.pyromania.item.FlamethrowerItem;
import net.hour.pyromania.network.FlamethrowerNetworking;
import net.hour.pyromania.registry.ModSounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundCategory;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

@Environment(EnvType.CLIENT)
public final class FlamethrowerSoundManager {
	private static final Set<Integer> REMOTE_FIRING_PLAYERS = new HashSet<>();
	private static final Map<Integer, FlamethrowerLoopSound> ACTIVE_SOUNDS = new HashMap<>();

	private FlamethrowerSoundManager() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(FlamethrowerNetworking.FIRING_AUDIO_ID, (client, handler, buf, responseSender) -> {
			int entityId = buf.readVarInt();
			boolean firing = buf.readBoolean();
			client.execute(() -> {
				if (firing) {
					REMOTE_FIRING_PLAYERS.add(entityId);
				} else {
					REMOTE_FIRING_PLAYERS.remove(entityId);
				}
			});
		});

		ClientTickEvents.END_CLIENT_TICK.register(FlamethrowerSoundManager::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			REMOTE_FIRING_PLAYERS.clear();
			ACTIVE_SOUNDS.clear();
		});
	}

	public static void setLocalPlayerSoundActive(MinecraftClient client, boolean active) {
		if (client.player == null) {
			return;
		}
		int id = client.player.getId();
		if (active) {
			REMOTE_FIRING_PLAYERS.add(id);
			ensurePlaying(client, client.player);
		} else {
			REMOTE_FIRING_PLAYERS.remove(id);
			FlamethrowerLoopSound sound = ACTIVE_SOUNDS.get(id);
			if (sound != null) {
				sound.requestStop();
			}
		}
	}

	private static void tick(MinecraftClient client) {
		if (client.world == null) {
			REMOTE_FIRING_PLAYERS.clear();
			ACTIVE_SOUNDS.clear();
			return;
		}

		Iterator<Map.Entry<Integer, FlamethrowerLoopSound>> activeIt = ACTIVE_SOUNDS.entrySet().iterator();
		while (activeIt.hasNext()) {
			Map.Entry<Integer, FlamethrowerLoopSound> entry = activeIt.next();
			FlamethrowerLoopSound sound = entry.getValue();
			if (sound.isDone()) {
				activeIt.remove();
			} else if (!REMOTE_FIRING_PLAYERS.contains(entry.getKey())) {
				sound.requestStop();
			}
		}

		Iterator<Integer> firingIt = REMOTE_FIRING_PLAYERS.iterator();
		while (firingIt.hasNext()) {
			int id = firingIt.next();
			Entity entity = client.world.getEntityById(id);
			if (!(entity instanceof PlayerEntity player) || !isValidFiringPlayer(player)) {
				firingIt.remove();
				FlamethrowerLoopSound sound = ACTIVE_SOUNDS.get(id);
				if (sound != null) {
					sound.requestStop();
				}
				continue;
			}
			ensurePlaying(client, player);
		}
	}

	private static boolean isValidFiringPlayer(PlayerEntity player) {
		return player.isAlive()
				&& !player.isSpectator()
				&& !player.isSubmergedInWater()
				&& player.getMainHandStack().getItem() instanceof FlamethrowerItem
				&& FlamethrowerItem.hasFuel(player, player.getMainHandStack(), 1);
	}

	private static void ensurePlaying(MinecraftClient client, PlayerEntity player) {
		int id = player.getId();
		FlamethrowerLoopSound existing = ACTIVE_SOUNDS.get(id);
		if (existing != null && !existing.isDone()) {
			existing.resume();
			return;
		}
		FlamethrowerLoopSound sound = new FlamethrowerLoopSound(player);
		ACTIVE_SOUNDS.put(id, sound);
		client.getSoundManager().play(sound);
	}

	private static final class FlamethrowerLoopSound extends MovingSoundInstance {
		private final PlayerEntity player;
		private boolean stopping;

		FlamethrowerLoopSound(PlayerEntity player) {
			super(ModSounds.FLAMETHROWER_LOOP, SoundCategory.PLAYERS, SoundInstance.createRandom());
			this.player = player;
			this.repeat = true;
			this.repeatDelay = 0;
			this.volume = 0.1f;
			this.pitch = 1.0f;
			this.x = player.getX();
			this.y = player.getEyeY();
			this.z = player.getZ();
		}

		void requestStop() {
			this.stopping = true;
		}

		void resume() {
			this.stopping = false;
		}

		@Override
		public boolean canPlay() {
			return !this.player.isSilent();
		}

		@Override
		public boolean shouldAlwaysPlay() {
			return true;
		}

		@Override
		public void tick() {
			if (this.player.isRemoved() || !this.player.isAlive() || !isValidFiringPlayer(this.player)) {
				this.stopping = true;
			}

			this.x = this.player.getX();
			this.y = this.player.getEyeY();
			this.z = this.player.getZ();

			if (this.stopping) {
				this.volume -= 0.11f;
				if (this.volume <= 0.01f) {
					this.volume = 0.0f;
					this.setDone();
				}
			} else if (this.volume < 0.42f) {
				this.volume = Math.min(0.42f, this.volume + 0.12f);
			}
		}
	}
}
