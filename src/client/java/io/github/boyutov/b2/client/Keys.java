package io.github.boyutov.b2.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.entity.B2Entity;
import java.util.Set;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import org.lwjgl.glfw.GLFW;

public final class Keys {
	private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(B2Mod.id("aircraft"));
	public static final KeyMapping GEAR = key("gear", GLFW.GLFW_KEY_G);
	public static final KeyMapping BAY = key("bay", GLFW.GLFW_KEY_B);
	public static final KeyMapping LOCK = key("lock", GLFW.GLFW_KEY_X);
	public static final KeyMapping ROCKET = key("rocket", GLFW.GLFW_KEY_R);
	public static final KeyMapping DECOYS = key("decoys", GLFW.GLFW_KEY_C);
	public static final KeyMapping SIGHT = key("sight", GLFW.GLFW_KEY_V);
	public static final KeyMapping LOOK = key("look", GLFW.GLFW_KEY_LEFT_ALT);
	public static final KeyMapping BACK = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.b2.back", InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_MIDDLE, CATEGORY));
	public static final KeyMapping HELP = key("help", GLFW.GLFW_KEY_H);
	public static final KeyMapping MENU = key("menu", GLFW.GLFW_KEY_F10);
	private static final Set<KeyMapping> OWN = Set.of(GEAR, BAY, LOCK, ROCKET, DECOYS, SIGHT, LOOK, BACK, HELP, MENU);

	private Keys() {
	}

	static void init() {
	}

	/** In an aircraft its own keys come first: whatever another mod does with the same key has to wait until the pilot is out. */
	public static boolean first(InputConstants.Key key) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || !(player.getVehicle() instanceof B2Entity)) return false;
		for (KeyMapping k : OWN) if (KeyBindingHelper.getBoundKeyOf(k).equals(key)) return true;
		return false;
	}

	/** One of its own keys, or one of those with which the game itself moves the aircraft. */
	public static boolean flies(KeyMapping k) {
		Options o = Minecraft.getInstance().options;
		return OWN.contains(k) || k == o.keyUp || k == o.keyDown || k == o.keyLeft || k == o.keyRight || k == o.keyJump || k == o.keyShift || k == o.keyAttack || k == o.keyUse || k == o.keyTogglePerspective;
	}

	private static KeyMapping key(String name, int code) {
		return KeyBindingHelper.registerKeyBinding(new KeyMapping("key.b2." + name, InputConstants.Type.KEYSYM, code, CATEGORY));
	}
}
