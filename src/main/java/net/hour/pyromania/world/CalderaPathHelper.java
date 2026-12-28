package net.hour.pyromania.world;

public final class CalderaPathHelper {
	public static final double PATH_CORE_THRESHOLD = 0.085;
	public static final double PATH_RIM_THRESHOLD = 0.135;
	public static final double PATH_CLEARANCE_THRESHOLD = 0.165;

	private CalderaPathHelper() {
	}

	public static double getChannelDistance(int x, int z) {
		double wx = x * 0.022;
		double wz = z * 0.022;
		double warpX = valueNoise(wx * 1.35 + 13.7, wz * 1.35 - 9.2) * 2.2 - 1.1;
		double warpZ = valueNoise(wx * 1.35 - 21.3, wz * 1.35 + 17.5) * 2.2 - 1.1;
		double main = valueNoise(wx + warpX, wz + warpZ) * 2.0 - 1.0;
		return Math.abs(main);
	}

	public static boolean isNearLavaPath(int x, int z) {
		return getChannelDistance(x, z) < PATH_CLEARANCE_THRESHOLD;
	}

	private static double valueNoise(double x, double z) {
		int ix = (int) Math.floor(x);
		int iz = (int) Math.floor(z);
		double fx = x - ix;
		double fz = z - iz;
		double ux = fx * fx * (3.0 - 2.0 * fx);
		double uz = fz * fz * (3.0 - 2.0 * fz);

		double a = hash(ix, iz);
		double b = hash(ix + 1, iz);
		double c = hash(ix, iz + 1);
		double d = hash(ix + 1, iz + 1);

		double ab = a + (b - a) * ux;
		double cd = c + (d - c) * ux;
		return ab + (cd - ab) * uz;
	}

	private static double hash(int x, int z) {
		int h = x * 374761393 + z * 668265263;
		h = (h ^ (h >>> 13)) * 1274126177;
		h = h ^ (h >>> 16);
		return (h & 0x00FFFFFF) / 16777216.0;
	}
}
