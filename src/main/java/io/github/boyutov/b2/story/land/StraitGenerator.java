package io.github.boyutov.b2.story.land;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.boyutov.b2.B2Mod;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.EnumSet;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/** Builds the world of the story from {@link Strait} and what stands on it. There is no chance in it: the map is the same for everybody. */
public final class StraitGenerator extends ChunkGenerator {
	public static final MapCodec<StraitGenerator> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(BiomeSource.CODEC.fieldOf("biome_source").forGetter(g -> g.biomeSource)).apply(instance, instance.stable(StraitGenerator::new)));
	public static final ResourceKey<DimensionType> DIMENSION = ResourceKey.create(Registries.DIMENSION_TYPE, B2Mod.id("strait"));

	public StraitGenerator(BiomeSource biomes) {
		super(biomes);
	}

	public static void init() {
		Registry.register(BuiltInRegistries.CHUNK_GENERATOR, B2Mod.id("strait"), CODEC);
		Registry.register(BuiltInRegistries.BIOME_SOURCE, B2Mod.id("strait"), Climates.CODEC);
		Untouched.init();
	}

	/** Draws the largest places beside the game, so that nobody has to wait for them when the world is opened. */
	public static void warm() {
		Util.backgroundExecutor().execute(() -> {
			for (Site s : Sites.ALL) if ((s.x1 - s.x0) * (s.z1 - s.z0) > 30000) s.top(s.x0, s.z0);
		});
	}

	/** Whether this is the world of the story. */
	public static boolean of(Level level) {
		return level instanceof ServerLevel server ? server.getChunkSource().getGenerator() instanceof StraitGenerator : level != null && level.dimensionTypeRegistration().is(DIMENSION);
	}

	/** The climate that belongs to a kind of land. */
	public static ResourceKey<Biome> climate(Strait.Kind kind) {
		return switch (kind) {
			case SEA -> Climates.SEA;
			case NORTH -> Climates.NORTH;
			case MOUNTAIN -> Climates.HEIGHTS;
			case ISLE -> Climates.ISLES;
			case SOUTH -> Climates.SOUTH;
			case CANYON -> Climates.CANYONS;
		};
	}

	/** The dimensions of a new world for the story: only this one. */
	public static WorldDimensions dimensions(HolderLookup.Provider registries) {
		HolderLookup.RegistryLookup<Biome> biomes = registries.lookupOrThrow(Registries.BIOME);
		Climates climates = new Climates(biomes.getOrThrow(Climates.SEA), biomes.getOrThrow(Climates.NORTH), biomes.getOrThrow(Climates.HEIGHTS), biomes.getOrThrow(Climates.ISLES), biomes.getOrThrow(Climates.SOUTH), biomes.getOrThrow(Climates.CANYONS));
		return new WorldDimensions(Map.of(LevelStem.OVERWORLD, new LevelStem(registries.lookupOrThrow(Registries.DIMENSION_TYPE).getOrThrow(DIMENSION), new StraitGenerator(climates))));
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	@Override
	public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> sets, RandomState random, long seed) {
		return ChunkGeneratorStructureState.createForFlat(random, seed, biomeSource, Stream.empty());
	}

	@Override
	public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
		return CompletableFuture.supplyAsync(() -> {
			fill(chunk);
			return chunk;
		}, Util.backgroundExecutor().forName("b2_strait"));
	}

	private static void fill(ChunkAccess chunk) {
		BlockState[] blocks = Plot.make(chunk.getPos().x, chunk.getPos().z);
		for (int s = 0; s < chunk.getSectionsCount(); s++) {
			int low = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(s));
			if (low < 0 || low >= Plot.HIGH) continue;
			LevelChunkSection section = chunk.getSection(s);
			section.acquire();
			try {
				for (int i = 0; i < 4096; i++) {
					BlockState state = blocks[(low << 8) + i];
					if (state != null && !state.isAir()) section.setBlockState(i & 15, i >> 8, i >> 4 & 15, state, false);
				}
			} finally {
				section.release();
			}
		}
		Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG));
	}

	/** What is on top at a place, buildings included but no trees. */
	private static int top(int x, int z) {
		for (Site site : Sites.around(x, z)) if (site.contains(x, z, 0)) {
			int top = site.top(x, z);
			if (top > 0) return top;
		}
		return Math.max(Strait.SEA, (int) Math.floor(Strait.height(x, z)));
	}

	@Override
	public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
		return type == Heightmap.Types.OCEAN_FLOOR_WG || type == Heightmap.Types.OCEAN_FLOOR ? (int) Math.floor(Strait.height(x, z)) : top(x, z);
	}

	@Override
	public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
		BlockState[] column = new BlockState[level.getHeight()];
		Arrays.fill(column, Ground.AIR);
		Strait.Spot s = Strait.look(x, z, new Strait.Spot());
		int top = (int) Math.floor(s.height), from = level.getMinY();
		double slope = Strait.steepness(x, z);
		for (int y = 0; y < top; y++) column[y - from] = Ground.at(s, x, y, z, top - 1 - y, slope);
		for (int y = top; y < Strait.SEA; y++) column[y - from] = Ground.WATER;
		for (Site site : Sites.around(x, z)) if (site.contains(x, z, 0) && site.top(x, z) > 0) for (int y = top; y < site.top(x, z); y++) column[y - from] = site.roof(x, z);
		return new NoiseColumn(from, column);
	}

	@Override
	public int getSpawnHeight(LevelHeightAccessor level) {
		return Skala.F;
	}

	@Override
	public void applyCarvers(WorldGenRegion region, long seed, RandomState random, BiomeManager biomes, StructureManager structures, ChunkAccess chunk) {
	}

	@Override
	public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk) {
	}

	@Override
	public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
	}

	@Override
	public void spawnOriginalMobs(WorldGenRegion region) {
	}

	@Override
	public int getGenDepth() {
		return 384;
	}

	@Override
	public int getSeaLevel() {
		return Strait.SEA;
	}

	@Override
	public int getMinY() {
		return 0;
	}

	@Override
	public void addDebugScreenInfo(List<String> list, RandomState random, BlockPos at) {
	}

	/** Which weather and which colours belong to which land. */
	static final class Climates extends BiomeSource {
		static final ResourceKey<Biome> SEA = key("grey_strait"), NORTH = key("norvel"), HEIGHTS = key("norvel_heights"), ISLES = key("kromka"), SOUTH = key("meridan"), CANYONS = key("meridan_canyons");
		static final MapCodec<Climates> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(RegistryOps.retrieveElement(SEA), RegistryOps.retrieveElement(NORTH), RegistryOps.retrieveElement(HEIGHTS), RegistryOps.retrieveElement(ISLES),
				RegistryOps.retrieveElement(SOUTH), RegistryOps.retrieveElement(CANYONS)).apply(instance, instance.stable(Climates::new)));
		private final Holder<Biome> sea, north, heights, isles, south, canyons;
		private final ThreadLocal<Seen> seen = ThreadLocal.withInitial(Seen::new);

		/** What has been found out last. Here all heights of a place have the same biome, but the game asks for each of them. */
		private static final class Seen {
			final int[] x = new int[64], z = new int[64];
			@SuppressWarnings("unchecked")
			final Holder<Biome>[] biome = new Holder[64];
		}

		Climates(Holder<Biome> sea, Holder<Biome> north, Holder<Biome> heights, Holder<Biome> isles, Holder<Biome> south, Holder<Biome> canyons) {
			this.sea = sea;
			this.north = north;
			this.heights = heights;
			this.isles = isles;
			this.south = south;
			this.canyons = canyons;
		}

		private static ResourceKey<Biome> key(String name) {
			return ResourceKey.create(Registries.BIOME, B2Mod.id(name));
		}

		@Override
		protected MapCodec<? extends BiomeSource> codec() {
			return CODEC;
		}

		@Override
		protected Stream<Holder<Biome>> collectPossibleBiomes() {
			return Stream.of(sea, north, heights, isles, south, canyons);
		}

		@Override
		public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
			Seen s = seen.get();
			int i = (x & 7) << 3 | z & 7;
			if (s.biome[i] == null || s.x[i] != x || s.z[i] != z) {
				s.biome[i] = find(x, z);
				s.x[i] = x;
				s.z[i] = z;
			}
			return s.biome[i];
		}

		private Holder<Biome> find(int x, int z) {
			return switch (Strait.look(x * 4 + 2, z * 4 + 2, new Strait.Spot()).kind) {
				case SEA -> sea;
				case NORTH -> north;
				case MOUNTAIN -> heights;
				case ISLE -> isles;
				case SOUTH -> south;
				case CANYON -> canyons;
			};
		}
	}
}
