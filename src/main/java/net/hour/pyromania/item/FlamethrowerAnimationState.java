package net.hour.pyromania.item;

public final class FlamethrowerAnimationState {
	private static float prevRecoil = 0.0f;
	private static float recoil = 0.0f;

	private FlamethrowerAnimationState() {
	}

	public static void triggerRecoil(float strength) {
		recoil = Math.min(1.35f, Math.max(recoil, strength));
	}

	public static void tickClient() {
		prevRecoil = recoil;
		recoil *= 0.66f;
		if (recoil < 0.01f) {
			recoil = 0.0f;
		}
	}

	public static float getRecoil(float tickDelta) {
		return prevRecoil + (recoil - prevRecoil) * tickDelta;
	}
}
