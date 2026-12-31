package io.github.boyutov.b2.net;

import io.github.boyutov.b2.B2Registry;
import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.world.Mission;
import io.github.boyutov.b2.world.Watch;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class Net {
	/** Explosions are heard, and small ones seen, up to here. */
	private static final double NEAR = 640;

	private Net() {
	}

	public static void init() {
		PayloadTypeRegistry.playC2S().register(ControlPayload.TYPE, ControlPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(ActionPayload.TYPE, ActionPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(ViewPayload.TYPE, ViewPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(BlastPayload.TYPE, BlastPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(RadarPayload.TYPE, RadarPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(VoicePayload.TYPE, VoicePayload.CODEC);
		PayloadTypeRegistry.playS2C().register(MissionPayload.TYPE, MissionPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(ShotPayload.TYPE, ShotPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(CoursePayload.TYPE, CoursePayload.CODEC);
		PayloadTypeRegistry.playS2C().register(FleetPayload.TYPE, FleetPayload.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(ViewPayload.TYPE, (payload, context) -> Watch.told(context.player(), payload.blocks()));
		ServerPlayNetworking.registerGlobalReceiver(ControlPayload.TYPE, (payload, context) -> {
			if (context.player().getVehicle() instanceof B2Entity aircraft && aircraft.getId() == payload.entity() && aircraft.isPilot(context.player())) {
				aircraft.receive(payload);
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(ActionPayload.TYPE, (payload, context) -> {
			if (payload.action() == ActionPayload.ORDER || payload.action() == ActionPayload.CANCEL_ORDER || payload.action() == ActionPayload.HAND_IN) {
				if (!context.player().isHolding(B2Registry.ORDER) || context.player().isSpectator()) return;
				if (payload.action() == ActionPayload.ORDER) Mission.begin(context.player(), payload.target());
				else if (payload.action() == ActionPayload.HAND_IN) Mission.handIn(context.player());
				else Mission.cancel(context.player());
			} else if (payload.action() == ActionPayload.BOARD) {
				if (context.player().level().getEntity(payload.target()) instanceof B2Entity aircraft && aircraft.reach(context.player().getEyePosition()) < 7) {
					aircraft.board(context.player());
				}
			} else if (context.player().getVehicle() instanceof B2Entity aircraft && aircraft.isPilot(context.player())) {
				switch (payload.action()) {
					case ActionPayload.ROCKET, ActionPayload.ROCKET_AT_POINT -> aircraft.shoot(context.player(), payload);
					case ActionPayload.DECOYS -> aircraft.throwDecoys();
					case ActionPayload.AIMED -> {
						if (context.player().level().getEntity(payload.target()) instanceof B2Entity other && other != aircraft && other.getFirstPassenger() instanceof ServerPlayer pilot) ServerPlayNetworking.send(pilot, new VoicePayload("aimed", 0));
					}
					case ActionPayload.SIGN -> aircraft.sign(context.player(), payload.target());
					default -> aircraft.release(context.player(), payload);
				}
			}
		});
	}

	/** Shows an explosion to everyone near enough to see or hear it. The mark of a round on an aircraft is too small for the others. */
	public static void blast(ServerLevel level, BlastPayload payload) {
		for (ServerPlayer player : level.players()) {
			double far = Math.max(NEAR, payload.kind() == BlastPayload.STRIKE ? 0 : Watch.reach(player));
			if (player.distanceToSqr(payload.x(), payload.y(), payload.z()) < far * far) ServerPlayNetworking.send(player, payload);
		}
	}
}
