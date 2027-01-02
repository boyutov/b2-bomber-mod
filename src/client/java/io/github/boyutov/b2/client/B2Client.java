package io.github.boyutov.b2.client;

import io.github.boyutov.b2.B2Mod;
import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.client.audio.Air;
import io.github.boyutov.b2.client.audio.Audio;
import io.github.boyutov.b2.client.audio.Voice;
import io.github.boyutov.b2.client.fx.Effects;
import io.github.boyutov.b2.client.fx.Puff;
import io.github.boyutov.b2.client.fx.PuffGroup;
import io.github.boyutov.b2.client.fx.Shots;
import io.github.boyutov.b2.client.fx.Rain;
import io.github.boyutov.b2.client.fx.Trails;
import io.github.boyutov.b2.client.hud.Hud;
import io.github.boyutov.b2.client.hud.OrderScreen;
import io.github.boyutov.b2.client.land.FarLand;
import io.github.boyutov.b2.client.model.B2Model;
import io.github.boyutov.b2.client.model.HeavyModel;
import io.github.boyutov.b2.client.model.JetModel;
import io.github.boyutov.b2.client.model.OutpostModel;
import io.github.boyutov.b2.client.render.B2Renderer;
import io.github.boyutov.b2.client.render.BombRenderer;
import io.github.boyutov.b2.client.render.DebrisRenderer;
import io.github.boyutov.b2.client.render.FighterRenderer;
import io.github.boyutov.b2.client.render.HeavyRenderer;
import io.github.boyutov.b2.client.render.Haze;
import io.github.boyutov.b2.client.render.OutpostRenderer;
import io.github.boyutov.b2.client.render.ParachuteRenderer;
import io.github.boyutov.b2.client.render.RocketRenderer;
import io.github.boyutov.b2.client.render.SetRenderer;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.flight.Unseen;
import io.github.boyutov.b2.item.OrderItem;
import io.github.boyutov.b2.net.ActionPayload;
import io.github.boyutov.b2.net.BlastPayload;
import io.github.boyutov.b2.net.CoursePayload;
import io.github.boyutov.b2.net.FleetPayload;
import io.github.boyutov.b2.net.MissionPayload;
import io.github.boyutov.b2.net.RadarPayload;
import io.github.boyutov.b2.net.ShotPayload;
import io.github.boyutov.b2.net.VoicePayload;
import io.github.boyutov.b2.client.hud.StoryMenu;
import io.github.boyutov.b2.client.render.PersonRenderer;
import io.github.boyutov.b2.client.story.Lamps;
import io.github.boyutov.b2.client.story.RingsView;
import io.github.boyutov.b2.client.story.Television;
import io.github.boyutov.b2.client.story.Thunder;
import io.github.boyutov.b2.client.story.Breath;
import io.github.boyutov.b2.client.story.Stage;
import io.github.boyutov.b2.entity.HeavyEntity;
import io.github.boyutov.b2.net.CuePayload;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.entity.EntityType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class B2Client implements ClientModInitializer {
	private static boolean usePressed;

	@Override
	public void onInitializeClient() {
		Keys.init();
		Settings.load();
		Haze.init();
		FarLand.init();
		B2Entity.localPilot = PilotController::fly;

		EntityRenderers.register(B2Registry.AIRCRAFT, B2Renderer::new);
		EntityRenderers.register(B2Registry.JET, FighterRenderer::new);
		EntityRenderers.register(B2Registry.SUKHOI, FighterRenderer::new);
		EntityRenderers.register(B2Registry.FIGHTER, FighterRenderer::new);
		EntityRenderers.register(B2Registry.WINGMAN, FighterRenderer::new);
		EntityRenderers.register(B2Registry.PERSON, PersonRenderer::new);
		EntityRenderers.register(B2Registry.SET, SetRenderer::new);
		for (EntityType<HeavyEntity> heavy : List.of(B2Registry.LINER, B2Registry.NEMO, B2Registry.RAIDER)) EntityRenderers.register(heavy, HeavyRenderer::new);
		EntityRenderers.register(B2Registry.BOMB, BombRenderer::new);
		EntityRenderers.register(B2Registry.DEBRIS, DebrisRenderer::new);
		EntityRenderers.register(B2Registry.PARACHUTE, ParachuteRenderer::new);
		EntityRenderers.register(B2Registry.ROCKET, RocketRenderer::new);
		EntityRenderers.register(B2Registry.OUTPOST, OutpostRenderer::new);
		// nothing but light and smoke, see Effects
		EntityRenderers.register(B2Registry.DECOY, NoopRenderer::new);
		PuffGroup.init();
		WorldRenderEvents.BEFORE_ENTITIES.register(Trails::render);
		WorldRenderEvents.BEFORE_ENTITIES.register(RingsView::render);
		WorldRenderEvents.BEFORE_ENTITIES.register(Rain::render);
		WorldRenderEvents.BEFORE_ENTITIES.register(Thunder::render);
		WorldRenderEvents.BEFORE_ENTITIES.register(Lamps::render);
		WorldRenderEvents.BEFORE_ENTITIES.register(Television::render);
		WorldRenderEvents.BEFORE_ENTITIES.register(context -> Stage.drawn());
		WorldRenderEvents.BEFORE_ENTITIES.register(context -> Air.look(Minecraft.getInstance().gameRenderer.getMainCamera(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true)));

		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, B2Mod.id("cockpit"), Hud::render);
		for (Identifier id : List.of(VanillaHudElements.HOTBAR, VanillaHudElements.CROSSHAIR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.FOOD_BAR, VanillaHudElements.AIR_BAR,
				VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.HELD_ITEM_TOOLTIP)) {
			HudElementRegistry.replaceElement(id, original -> (graphics, delta) -> {
				if (Hud.aircraft() == null && !Stage.scene() && (!Stage.here() || id.equals(VanillaHudElements.CROSSHAIR))) original.render(graphics, delta);
			});
		}

		HudElementRegistry.replaceElement(VanillaHudElements.OVERLAY_MESSAGE, original -> (graphics, delta) -> {
			if (!Hud.note(graphics, delta.getGameTimeDeltaPartialTick(false))) original.render(graphics, delta);
		});
		HudElementRegistry.replaceElement(VanillaHudElements.CHAT, original -> (graphics, delta) -> {
			if (!Hud.chat(graphics, delta.getGameTimeDeltaPartialTick(false))) original.render(graphics, delta);
		});

		ClientPlayNetworking.registerGlobalReceiver(BlastPayload.TYPE, (payload, context) -> {
			if (context.client().level != null) Effects.blast(context.client().level, payload);
		});
		ClientPlayNetworking.registerGlobalReceiver(RadarPayload.TYPE, (payload, context) -> Sight.receive(payload));
		ClientPlayNetworking.registerGlobalReceiver(MissionPayload.TYPE, (payload, context) -> Briefing.receive(payload));
		ClientPlayNetworking.registerGlobalReceiver(CoursePayload.TYPE, (payload, context) -> {
			if (context.client().level != null) Unseen.learn(context.client().level, payload.chunks(), payload.heights());
		});
		ClientPlayNetworking.registerGlobalReceiver(CuePayload.TYPE, (payload, context) -> Stage.receive(payload));
		ClientPlayNetworking.registerGlobalReceiver(FleetPayload.TYPE, (payload, context) -> Fleet.receive(payload));
		OrderItem.reader = () -> Minecraft.getInstance().setScreen(new OrderScreen());
		ClientPlayNetworking.registerGlobalReceiver(VoicePayload.TYPE, (payload, context) -> {
			if (payload.line().equals(VoicePayload.STRIKE)) Gun.struck(payload.count() > 0);
			else Voice.say(payload.line(), 24, payload.count());
		});
		ClientPlayNetworking.registerGlobalReceiver(ShotPayload.TYPE, (payload, context) -> Shots.add(new Vec3(payload.x(), payload.y(), payload.z()), new Vec3(payload.dx(), payload.dy(), payload.dz()), false));

		ClientTickEvents.START_CLIENT_TICK.register(B2Client::climbAboard);
		// the same button looks back in an aircraft, so it must not pick blocks there
		ClientTickEvents.START_CLIENT_TICK.register(game -> {
			while (Hud.aircraft() != null && game.options.keyPickItem.consumeClick()) { }
		});
		ClientTickEvents.END_CLIENT_TICK.register(game -> {
			boolean menu = false;
			while (Keys.MENU.consumeClick()) menu = true;
			if (menu && game.screen == null && game.level != null) game.setScreen(new SettingsScreen(null));
			if (game.level != null) {
				Far.tick();
				Levelled.tick(game.level);
			}
			if (game.level == null || game.isPaused()) return;
			Effects.tick(game.level);
			Audio.tick(game.level);
			Voice.tick();
			Stage.tick(game);
			Breath.tick(game);
			Hud.tick();
			CameraRig.tick(Hud.aircraft());
			Head.tick(Hud.aircraft());
			Briefing.tick(game);
			if (Hud.aircraft() == null) Threats.clear();
			else Threats.tick(game.level, game.player, Hud.aircraft());
			if (Hud.aircraft() == null) {
				PilotController.reset();
				if (Sight.active()) Sight.reset();
			} else if (!Hud.aircraft().isLocalPilot()) {
				Stunts.ride(Hud.aircraft(), game.player);
			}
		});
		// read the model behind the loading screen instead of at the first sight of an aircraft; a changed resource pack counts from here on
		ClientPlayConnectionEvents.JOIN.register((handler, sender, game) -> game.execute(() -> {
			Far.reset();
			Stage.enter();
			B2Model.forget();
			HeavyModel.forget();
			B2Model.get(game.getResourceManager());
			JetModel.reload();
			OutpostModel.forget();
			Puff.load();
		}));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, game) -> game.execute(() -> {
			Effects.clear();
			Audio.clear();
			Voice.clear();
			Stage.clear();
			Sight.reset();
			PilotController.reset();
			Briefing.clear();
			Unseen.clear();
			Fleet.clear();
			Levelled.clear();
			Far.reset();
		}));
		ScreenEvents.AFTER_INIT.register((game, screen, width, height) -> {
			if (screen instanceof TitleScreen) Screens.getButtons(screen).add(Button.builder(Component.translatable("b2.menu.open"), button -> game.setScreen(new StoryMenu(screen))).bounds(width / 2 - 100, height / 4 + 24, 200, 20).build());
			if (screen instanceof PauseScreen pause && pause.showsPauseMenu() && Stage.here()) {
				// only who runs the world can choose what is played in it
				boolean own = game.hasSingleplayerServer();
				Screens.getButtons(screen).add(Button.builder(Component.translatable(Stage.free() ? "b2.menu.anew" : own ? "b2.menu.restart" : "b2.menu.back"), button -> {
					Stage.again();
					game.setScreen(null);
				}).bounds(width / 2 - 102, height / 4 + 128, own ? 133 : 204, 20).build());
				if (own) Screens.getButtons(screen).add(Button.builder(Component.translatable(Stage.free() ? "b2.menu.change" : "b2.menu.episodes"), button -> game.setScreen(new StoryMenu(screen))).bounds(width / 2 + 35, height / 4 + 128, 67, 20).build());
			}
			if (screen instanceof OptionsScreen) Screens.getButtons(screen).add(Button.builder(Component.translatable("b2.settings.open"), button -> game.setScreen(new SettingsScreen(screen))).bounds(6, 6, 100, 20).build());
		});
		// the attack button drops bombs or fires the cannon, so it must not hit anything
		ClientPreAttackCallback.EVENT.register((game, player, clicks) -> player.getVehicle() instanceof B2Entity);
		B2Mod.LOG.info("B-2 is ready");
	}

	/** The vanilla hit box only covers the middle of the aircraft; this lets the player board from anywhere along the hull. */
	private static void climbAboard(Minecraft game) {
		LocalPlayer player = game.player;
		boolean pressed = player != null && game.screen == null && game.options.keyUse.isDown();
		if (pressed && !usePressed && !player.isPassenger() && !player.isSecondaryUseActive() && player.getMainHandItem().isEmpty() && !(game.hitResult != null && game.hitResult.getType() == HitResult.Type.ENTITY)) {
			Vec3 eye = player.getEyePosition(), look = player.getViewVector(1);
			double block = game.hitResult == null || game.hitResult.getType() == HitResult.Type.MISS ? 6 : game.hitResult.getLocation().distanceTo(eye) + 0.8;
			for (Entity e : game.level.entitiesForRendering()) {
				if (!(e instanceof B2Entity aircraft) || aircraft.distanceToSqr(player) > 50 * 50) continue;
				double at = aircraft.pick(eye, look, Math.min(6, block));
				if (at >= 0) {
					ClientPlayNetworking.send(new ActionPayload(ActionPayload.BOARD, aircraft.getId(), 0, 0, 0));
					break;
				}
			}
		}
		usePressed = pressed;
	}
}
