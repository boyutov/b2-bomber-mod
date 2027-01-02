package io.github.boyutov.b2;

import io.github.boyutov.b2.entity.B2Entity;
import io.github.boyutov.b2.entity.BombEntity;
import io.github.boyutov.b2.entity.DebrisEntity;
import io.github.boyutov.b2.entity.DecoyEntity;
import io.github.boyutov.b2.entity.FighterEntity;
import io.github.boyutov.b2.entity.HeavyEntity;
import io.github.boyutov.b2.entity.JetEntity;
import io.github.boyutov.b2.entity.OutpostEntity;
import io.github.boyutov.b2.entity.ParachuteEntity;
import io.github.boyutov.b2.entity.PersonEntity;
import io.github.boyutov.b2.entity.RocketEntity;
import io.github.boyutov.b2.entity.SetEntity;
import io.github.boyutov.b2.entity.SukhoiEntity;
import io.github.boyutov.b2.entity.WingmanEntity;
import io.github.boyutov.b2.item.B2Item;
import io.github.boyutov.b2.item.OpponentItem;
import io.github.boyutov.b2.item.OrderItem;
import io.github.boyutov.b2.item.RunwayKitItem;
import io.github.boyutov.b2.story.StoryState;
import io.github.boyutov.b2.world.Parked;
import io.github.boyutov.b2.world.Runway;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageType;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

public final class B2Registry {
	public static final EntityType<B2Entity> AIRCRAFT = entity("b2", EntityType.Builder.<B2Entity>of(B2Entity::new, MobCategory.MISC)
			.sized(9.0F, 4.6F).clientTrackingRange(64).updateInterval(1).fireImmune());
	public static final EntityType<JetEntity> JET = entity("jet", EntityType.Builder.<JetEntity>of(JetEntity::new, MobCategory.MISC)
			.sized(6.0F, 4.0F).clientTrackingRange(64).updateInterval(1).fireImmune());
	public static final EntityType<SukhoiEntity> SUKHOI = entity("su57", EntityType.Builder.<SukhoiEntity>of(SukhoiEntity::new, MobCategory.MISC)
			.sized(6.0F, 3.6F).clientTrackingRange(64).updateInterval(1).fireImmune());
	public static final EntityType<FighterEntity> FIGHTER = entity("fighter", EntityType.Builder.<FighterEntity>of(FighterEntity::new, MobCategory.MISC)
			.sized(6.0F, 4.0F).clientTrackingRange(64).updateInterval(1).fireImmune().noSave());
	public static final EntityType<BombEntity> BOMB = entity("bomb", EntityType.Builder.<BombEntity>of(BombEntity::new, MobCategory.MISC)
			.sized(0.5F, 0.5F).clientTrackingRange(32).updateInterval(1).fireImmune());
	public static final EntityType<DebrisEntity> DEBRIS = entity("debris", EntityType.Builder.<DebrisEntity>of(DebrisEntity::new, MobCategory.MISC)
			.sized(1.4F, 0.5F).clientTrackingRange(24).updateInterval(1).fireImmune().noSave());
	public static final EntityType<ParachuteEntity> PARACHUTE = entity("parachute", EntityType.Builder.<ParachuteEntity>of(ParachuteEntity::new, MobCategory.MISC)
			.sized(0.6F, 0.6F).clientTrackingRange(24).updateInterval(1).fireImmune());

	public static final EntityType<RocketEntity> ROCKET = entity("rocket", EntityType.Builder.<RocketEntity>of(RocketEntity::new, MobCategory.MISC)
			.sized(0.5F, 0.5F).clientTrackingRange(32).updateInterval(1).fireImmune().noSave());
	public static final EntityType<DecoyEntity> DECOY = entity("decoy", EntityType.Builder.<DecoyEntity>of(DecoyEntity::new, MobCategory.MISC)
			.sized(0.3F, 0.3F).clientTrackingRange(32).updateInterval(1).fireImmune().noSave());
	public static final EntityType<OutpostEntity> OUTPOST = entity("outpost", EntityType.Builder.<OutpostEntity>of(OutpostEntity::new, MobCategory.MISC)
			.sized(0.3F, 0.3F).clientTrackingRange(64).updateInterval(20).fireImmune().noSave().noSummon());

	/** People and aircraft of the story. */
	public static final EntityType<PersonEntity> PERSON = entity("person", EntityType.Builder.<PersonEntity>of(PersonEntity::new, MobCategory.MISC)
			.sized(0.6F, 1.8F).eyeHeight(1.62F).clientTrackingRange(10).updateInterval(1).fireImmune().noSave());
	public static final EntityType<SetEntity> SET = entity("set", EntityType.Builder.<SetEntity>of(SetEntity::new, MobCategory.MISC)
			.sized(6.0F, 3.0F).clientTrackingRange(32).updateInterval(1).fireImmune().noSave().noSummon());
	public static final EntityType<WingmanEntity> WINGMAN = entity("wingman", EntityType.Builder.<WingmanEntity>of(WingmanEntity::new, MobCategory.MISC)
			.sized(6.0F, 4.0F).clientTrackingRange(64).updateInterval(1).fireImmune().noSave());
	public static final EntityType<HeavyEntity> LINER = heavy("liner", HeavyEntity.Kind.LINER, 8, 6), NEMO = heavy("nemo", HeavyEntity.Kind.NEMO, 6, 2.6F), RAIDER = heavy("raider", HeavyEntity.Kind.RAIDER, 7, 5);

	public static final Item AIRCRAFT_ITEM = item("b2", p -> new B2Item(p, level -> new B2Entity(B2Registry.AIRCRAFT, level), "b2.message.no_room"), new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
	public static final Item JET_ITEM = item("jet", p -> new B2Item(p, level -> new JetEntity(JET, level), "b2.message.no_room_jet"), new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
	public static final Item SUKHOI_ITEM = item("su57", p -> new B2Item(p, level -> new SukhoiEntity(SUKHOI, level), "b2.message.no_room_jet"), new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
	public static final Item BOMB_ITEM = item("bomb", Item::new, new Item.Properties().stacksTo(16));
	public static final Item RUNWAY_KIT = item("runway_kit", RunwayKitItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.RARE));
	public static final Item ORDER = item("order", OrderItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.RARE));
	public static final Item OPPONENT = item("opponent", OpponentItem::new, new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));

	/** Folded from a draft of the treaty. */
	public static final Item PAPER_PLANE = item("paper_plane", Item::new, new Item.Properties().stacksTo(1));

	/** What kills the crew of a crashed aircraft. An explosion of the game does no harm on peaceful, but nobody walks away from a crash there either. */
	public static final ResourceKey<DamageType> CRASH = ResourceKey.create(Registries.DAMAGE_TYPE, B2Mod.id("crash"));

	/** Runways of a world: saved with it and sent to every player, so that the cockpit can guide the landing. */
	public static final AttachmentType<List<Runway>> RUNWAYS = AttachmentRegistry.create(B2Mod.id("runways"), builder -> builder
			.persistent(Runway.CODEC.listOf())
			.syncWith(Runway.STREAM_CODEC.apply(ByteBufCodecs.list()), AttachmentSyncPredicate.all()));

	/** A mission that goes on as soon as somebody of its crew is there again. */
	public static final AttachmentType<CompoundTag> MISSION = AttachmentRegistry.create(B2Mod.id("mission"), builder -> builder.persistent(CompoundTag.CODEC));

	/** Where aircraft stand, also in chunks that are not loaded. */
	public static final AttachmentType<List<Parked>> PARKED = AttachmentRegistry.create(B2Mod.id("parked"), builder -> builder.persistent(Parked.CODEC.listOf()));

	/** Where the players are in the story of a world. */
	public static final AttachmentType<StoryState> STORY = AttachmentRegistry.create(B2Mod.id("story"), builder -> builder.persistent(StoryState.CODEC));

	private B2Registry() {
	}

	private static EntityType<HeavyEntity> heavy(String name, HeavyEntity.Kind kind, float width, float height) {
		return entity(name, EntityType.Builder.<HeavyEntity>of((type, level) -> new HeavyEntity(type, level, kind), MobCategory.MISC).sized(width, height).clientTrackingRange(64).updateInterval(1).fireImmune().noSave());
	}

	static void init() {
		FabricDefaultAttributeRegistry.register(PERSON, LivingEntity.createLivingAttributes());
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, B2Mod.id("main"), FabricItemGroup.builder()
				.title(Component.translatable("itemGroup.b2"))
				.icon(() -> new ItemStack(AIRCRAFT_ITEM))
				.displayItems((parameters, output) -> {
					output.accept(AIRCRAFT_ITEM);
					output.accept(JET_ITEM);
					output.accept(SUKHOI_ITEM);
					output.accept(BOMB_ITEM);
					output.accept(RUNWAY_KIT);
					output.accept(ORDER);
					output.accept(OPPONENT);
				}).build());
	}

	public static SoundEvent sound(String name) {
		return SoundEvent.createVariableRangeEvent(B2Mod.id(name));
	}

	private static <T extends Entity> EntityType<T> entity(String name, EntityType.Builder<T> builder) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, B2Mod.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
	}

	private static Item item(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, B2Mod.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}
}
