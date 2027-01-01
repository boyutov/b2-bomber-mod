package io.github.boyutov.b2.story;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import io.github.boyutov.b2.B2Mod;

/** The people of the story. */
public enum Who {
	/** The player himself; he has no voice. */
	YOU(0xFFF6FFFA, false),
	MAREK(0xFFFFB25A, false), VERA(0xFF8FD4FF, true), IDA(0xFFFFD98A, true), YUNA(0xFF9CF0B4, true), HOLT(0xFFC9D3DE, false),
	/** Other pilots of the base. */
	OSKAR(0xFFB9C7A0, false), NORA(0xFFF0A9C4, true),
	/** Only voices: the staff, the captain of the airliner, the news of the two countries. */
	STAFF(0xFFC9D3DE, false), CAPTAIN(0xFFE6E0C8, false), NEWS(0xFFDDE6F0, true), SOUTH_NEWS(0xFFF2D3B0, false),
	/** The owner of the corporation, and the one who calls him. */
	VEIL(0xFFE0C9F2, false), VOICE(0xFFB8C6D8, false),
	/** Nobody in particular: a technician, a guard, a cook. */
	GUARD(0xFFC9D3DE, false), FLYER(0xFFF2D3B0, false), COOK(0xFFE6E0C8, true), TECH(0xFFB9C7A0, false),
	/** The old man who has written the treaty, and a pilot of the other side. */
	TEO(0xFFE0D2B0, false), SOUTH(0xFFFF9C86, false),
	/** Everybody at once. */
	ALL(0xFFF6FFFA, false);

	/** Colour of the name in the subtitles. */
	public final int colour;
	/** Narrow shoulders and arms. */
	public final boolean slim;
	/** There is a picture of him after the bombs have fallen. */
	private final boolean suffers;

	Who(int colour, boolean slim) {
		this.colour = colour;
		this.slim = slim;
		suffers = switch (name()) {
			case "YOU", "YUNA", "HOLT", "VERA", "NORA", "GUARD", "COOK", "TECH", "OSKAR" -> true;
			default -> false;
		};
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	/** The name, or the call sign on the radio. */
	public Component name(boolean radio) {
		return Component.translatable("b2.who." + id() + (radio ? ".radio" : ""));
	}

	/** @param hurt after the bombs have fallen; only some have such a picture */
	public Identifier skin(boolean hurt) {
		return B2Mod.id("textures/entity/person/" + file(hurt) + ".png");
	}

	/** Name of his picture and of his look. */
	public String file(boolean hurt) {
		return id() + (hurt && suffers ? "_hurt" : "");
	}

	public static Who of(String id) {
		return valueOf(id.toUpperCase(Locale.ROOT));
	}
}
