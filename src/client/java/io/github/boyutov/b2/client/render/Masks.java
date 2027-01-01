package io.github.boyutov.b2.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.client.model.Mask;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.jspecify.annotations.Nullable;

/** Looks for the eyes in the picture of a player, once for every picture. */
final class Masks {
	private record Seen(AbstractTexture texture, @Nullable Mask mask) {
	}

	private static final Map<Identifier, Seen> SEEN = new HashMap<>();

	private Masks() {
	}

	static @Nullable Mask of(Identifier skin) {
		Minecraft game = Minecraft.getInstance();
		AbstractTexture texture = game.getTextureManager().getTexture(skin);
		Seen seen = SEEN.get(skin);
		if (seen != null && seen.texture == texture) return seen.mask;
		Mask mask = null;
		try {
			Resource file = game.getResourceManager().getResource(skin).orElse(null);
			if (file != null) try (InputStream in = file.open(); NativeImage image = NativeImage.read(in)) {
				mask = find(image);
			} else {
				NativeImage image = pixels(texture);
				if (image != null) mask = find(image);
			}
		} catch (IOException | RuntimeException | ReflectiveOperationException e) {
			B2Mod.LOG.debug("No eyes in {}", skin, e);
		}
		SEEN.put(skin, new Seen(texture, mask));
		return mask;
	}

	private static @Nullable Mask find(NativeImage image) {
		return Mask.find(image.getPixels(), image.getWidth());
	}

	/** Mods that bring skins of their own have their own kinds of textures, and most of them keep the picture somewhere. */
	private static @Nullable NativeImage pixels(AbstractTexture texture) throws ReflectiveOperationException {
		if (texture instanceof DynamicTexture d) return d.getPixels();
		for (Class<?> c = texture.getClass(); c != null && c != AbstractTexture.class; c = c.getSuperclass()) for (Field f : c.getDeclaredFields()) {
			if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
			f.setAccessible(true);
			Object o = f.get(texture);
			if (o instanceof NativeImage image) return image;
			if (o != null) for (Method m : o.getClass().getMethods()) if (m.getParameterCount() == 0 && m.getReturnType() == NativeImage.class && !Modifier.isStatic(m.getModifiers())) return (NativeImage) m.invoke(o);
		}
		return null;
	}
}
