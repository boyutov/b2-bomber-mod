package io.github.boyutov.b2.client;

import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;

/** Shader packs draw real shadows, so the painted ground shadow is only wanted without them. */
public final class Compat {
	private static final boolean IRIS = FabricLoader.getInstance().isModLoaded("iris");
	private static Object api;
	private static Method inUse;
	private static boolean answer;
	private static long asked;

	private Compat() {
	}

	public static boolean shaders() {
		if (!IRIS) return false;
		long now = System.currentTimeMillis();
		if (now - asked < 1000) return answer;
		asked = now;
		try {
			if (api == null) {
				Class<?> type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
				api = type.getMethod("getInstance").invoke(null);
				inUse = type.getMethod("isShaderPackInUse");
			}
			answer = (boolean) inUse.invoke(api);
		} catch (ReflectiveOperationException | LinkageError e) {
			answer = false;
		}
		return answer;
	}
}
