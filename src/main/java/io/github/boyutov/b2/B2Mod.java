package io.github.boyutov.b2;

import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.Cannon;
import io.github.boyutov.b2.net.Net;
import io.github.boyutov.b2.story.Story;
import io.github.boyutov.b2.story.land.StraitGenerator;
import io.github.boyutov.b2.world.Blasts;
import io.github.boyutov.b2.world.Course;
import io.github.boyutov.b2.world.Grace;
import io.github.boyutov.b2.world.Land;
import io.github.boyutov.b2.world.Mission;
import io.github.boyutov.b2.world.Parked;
import io.github.boyutov.b2.world.RunwayBuilder;
import io.github.boyutov.b2.world.Watch;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.DamageTypeTags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class B2Mod implements ModInitializer {
	public static final String ID = "b2";
	public static final Logger LOG = LoggerFactory.getLogger("B-2");

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(ID, path);
	}

	@Override
	public void onInitialize() {
		B2Registry.init();
		Net.init();
		StraitGenerator.init();
		Story.init();
		Course.init();
		Land.init();
		Watch.init();
		Parked.init();
		Grace.init();
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			Blasts.tick();
			Cannon.tick();
			RunwayBuilder.tick();
			Mission.tick(server);
			Parked.tick(server);
		});
		ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> Mission.save());
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			Blasts.clear();
			Cannon.clear();
			Land.clear();
			RunwayBuilder.clear();
			Mission.clear();
			Watch.clear();
			Parked.clear();
			Grace.clear();
		});
		// the crew sits inside the hull: whatever hits the aircraft does not reach them until it blows up
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
				!(entity.getVehicle() instanceof B2Entity) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY));
	}
}
