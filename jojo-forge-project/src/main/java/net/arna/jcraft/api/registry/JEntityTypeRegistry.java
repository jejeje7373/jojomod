package net.arna.jcraft.api.registry;

import dev.architectury.registry.level.entity.EntityAttributeRegistry;
import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import java.util.function.Function;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.spec.SpecUserMob;
import net.arna.jcraft.common.entity.CarbonDioxideRadarEntity;
import net.arna.jcraft.common.entity.GEButterflyEntity;
import net.arna.jcraft.common.entity.GEFrogEntity;
import net.arna.jcraft.common.entity.GERScorpionEntity;
import net.arna.jcraft.common.entity.GESnakeEntity;
import net.arna.jcraft.common.entity.PlayerCloneEntity;
import net.arna.jcraft.common.entity.PurpleHazeCloudEntity;
import net.arna.jcraft.common.entity.SheerHeartAttackEntity;
import net.arna.jcraft.common.entity.StandMeteorEntity;
import net.arna.jcraft.common.entity.TrainingDummyEntity;
import net.arna.jcraft.common.entity.npc.AyaTsujiEntity;
import net.arna.jcraft.common.entity.npc.DarbyOlderEntity;
import net.arna.jcraft.common.entity.npc.DarbyYoungerEntity;
import net.arna.jcraft.common.entity.npc.PetshopEntity;
import net.arna.jcraft.common.entity.npc.TonpettyEntity;
import net.arna.jcraft.common.entity.projectile.AerobombProjectile;
import net.arna.jcraft.common.entity.projectile.AnkhProjectile;
import net.arna.jcraft.common.entity.projectile.BisectProjectile;
import net.arna.jcraft.common.entity.projectile.BlockProjectile;
import net.arna.jcraft.common.entity.projectile.BloodProjectile;
import net.arna.jcraft.common.entity.projectile.BubbleProjectile;
import net.arna.jcraft.common.entity.projectile.BulletProjectile;
import net.arna.jcraft.common.entity.projectile.EmeraldProjectile;
import net.arna.jcraft.common.entity.projectile.GETreeEntity;
import net.arna.jcraft.common.entity.projectile.GEVinesEntity;
import net.arna.jcraft.common.entity.projectile.GasCanProjectile;
import net.arna.jcraft.common.entity.projectile.HGNetEntity;
import net.arna.jcraft.common.entity.projectile.HamonWaveEntity;
import net.arna.jcraft.common.entity.projectile.IceBranchProjectile;
import net.arna.jcraft.common.entity.projectile.IcicleProjectile;
import net.arna.jcraft.common.entity.projectile.ItemTossProjectile;
import net.arna.jcraft.common.entity.projectile.KnifeProjectile;
import net.arna.jcraft.common.entity.projectile.LargeIcicleProjectile;
import net.arna.jcraft.common.entity.projectile.LaserProjectile;
import net.arna.jcraft.common.entity.projectile.LifeDetectorEntity;
import net.arna.jcraft.common.entity.projectile.MatchProjectile;
import net.arna.jcraft.common.entity.projectile.MeteorProjectile;
import net.arna.jcraft.common.entity.projectile.PHCapsuleProjectile;
import net.arna.jcraft.common.entity.projectile.RapierProjectile;
import net.arna.jcraft.common.entity.projectile.RazorProjectile;
import net.arna.jcraft.common.entity.projectile.RedBindEntity;
import net.arna.jcraft.common.entity.projectile.SandTornadoEntity;
import net.arna.jcraft.common.entity.projectile.ScalpelProjectile;
import net.arna.jcraft.common.entity.projectile.StandArrowEntity;
import net.arna.jcraft.common.entity.projectile.SunBeamProjectile;
import net.arna.jcraft.common.entity.projectile.WSAcidProjectile;
import net.arna.jcraft.common.entity.spec.AnubisSpecUser;
import net.arna.jcraft.common.entity.spec.BrawlerSpecUser;
import net.arna.jcraft.common.entity.spec.HamonSpecUser;
import net.arna.jcraft.common.entity.spec.VampireSpecUser;
import net.arna.jcraft.common.entity.stand.AbstractPurpleHazeEntity;
import net.arna.jcraft.common.entity.stand.AerosmithEntity;
import net.arna.jcraft.common.entity.stand.AtumEntity;
import net.arna.jcraft.common.entity.stand.CMoonEntity;
import net.arna.jcraft.common.entity.stand.ChariotRequiemEntity;
import net.arna.jcraft.common.entity.stand.CinderellaEntity;
import net.arna.jcraft.common.entity.stand.CrazyDiamondEntity;
import net.arna.jcraft.common.entity.stand.CreamEntity;
import net.arna.jcraft.common.entity.stand.D4CEntity;
import net.arna.jcraft.common.entity.stand.DiverDownEntity;
import net.arna.jcraft.common.entity.stand.DragonsDreamEntity;
import net.arna.jcraft.common.entity.stand.FooFightersEntity;
import net.arna.jcraft.common.entity.stand.GEREntity;
import net.arna.jcraft.common.entity.stand.GoldExperienceEntity;
import net.arna.jcraft.common.entity.stand.GooGooDollsEntity;
import net.arna.jcraft.common.entity.stand.HGEntity;
import net.arna.jcraft.common.entity.stand.HorusEntity;
import net.arna.jcraft.common.entity.stand.KQBTDEntity;
import net.arna.jcraft.common.entity.stand.KillerQueenEntity;
import net.arna.jcraft.common.entity.stand.KingCrimsonEntity;
import net.arna.jcraft.common.entity.stand.MadeInHeavenEntity;
import net.arna.jcraft.common.entity.stand.MagiciansRedEntity;
import net.arna.jcraft.common.entity.stand.MandomEntity;
import net.arna.jcraft.common.entity.stand.MetallicaEntity;
import net.arna.jcraft.common.entity.stand.OsirisEntity;
import net.arna.jcraft.common.entity.stand.PurpleHazeDistortionEntity;
import net.arna.jcraft.common.entity.stand.PurpleHazeEntity;
import net.arna.jcraft.common.entity.stand.SPTWEntity;
import net.arna.jcraft.common.entity.stand.ShadowTheWorldEntity;
import net.arna.jcraft.common.entity.stand.SilverChariotEntity;
import net.arna.jcraft.common.entity.stand.StarPlatinumEntity;
import net.arna.jcraft.common.entity.stand.TheFoolEntity;
import net.arna.jcraft.common.entity.stand.TheHandEntity;
import net.arna.jcraft.common.entity.stand.TheSunEntity;
import net.arna.jcraft.common.entity.stand.TheWorldEntity;
import net.arna.jcraft.common.entity.stand.TheWorldOverHeavenEntity;
import net.arna.jcraft.common.entity.stand.WhiteSnakeEntity;
import net.arna.jcraft.common.entity.vehicle.RoadRollerEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.EntityType.Builder;
import net.minecraft.world.entity.EntityType.EntityFactory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

public interface JEntityTypeRegistry {
   DeferredRegister<EntityType<?>> ENTITY_TYPE_REGISTRY = DeferredRegister.create("jcraft", Registries.ENTITY_TYPE);
   RegistrySupplier<EntityType<StarPlatinumEntity>> STAR_PLATINUM = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("starplatinum"),
      () -> Builder.<StarPlatinumEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(StarPlatinumEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("starplatinum")
   );
   RegistrySupplier<EntityType<SPTWEntity>> SPTW = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("sptw"),
      () -> Builder.<SPTWEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(SPTWEntity::new), MobCategory.CREATURE).sized(0.6F, 1.8F).build("sptw")
   );
   RegistrySupplier<EntityType<KingCrimsonEntity>> KING_CRIMSON = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("kingcrimson"),
      () -> Builder.<KingCrimsonEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(KingCrimsonEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("kingcrimson")
   );
   RegistrySupplier<EntityType<ShadowTheWorldEntity>> SHADOW_THE_WORLD = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("shadow_the_world"),
      () -> Builder.<ShadowTheWorldEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(ShadowTheWorldEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("shadow_the_world")
   );
   RegistrySupplier<EntityType<TheWorldEntity>> THE_WORLD = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("theworld"),
      () -> Builder.<TheWorldEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(TheWorldEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("theworld")
   );
   RegistrySupplier<EntityType<D4CEntity>> D4C = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("d4c"),
      () -> Builder.<D4CEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(D4CEntity::new), MobCategory.CREATURE).sized(0.6F, 1.8F).build("d4c")
   );
   RegistrySupplier<EntityType<CreamEntity>> CREAM = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("cream"),
      () -> Builder.<CreamEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(CreamEntity::new), MobCategory.CREATURE).sized(0.6F, 1.8F).build("cream")
   );
   RegistrySupplier<EntityType<KillerQueenEntity>> KILLER_QUEEN = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("killerqueen"),
      () -> Builder.<KillerQueenEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(KillerQueenEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("killerqueen")
   );
   RegistrySupplier<EntityType<KQBTDEntity>> KILLER_QUEEN_BITES_THE_DUST = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("kqbtd"),
      () -> Builder.<KQBTDEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(KQBTDEntity::new), MobCategory.CREATURE).sized(0.6F, 1.8F).build("kqbtd")
   );
   RegistrySupplier<EntityType<SheerHeartAttackEntity>> SHEER_HEART_ATTACK = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("sha"),
      () -> Builder.<SheerHeartAttackEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(SheerHeartAttackEntity::new), MobCategory.CREATURE)
            .sized(0.5F, 0.5F)
            .build("sha")
   );
   RegistrySupplier<EntityType<StandMeteorEntity>> STAND_METEOR = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("stand_meteor"),
      () -> Builder.<StandMeteorEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(StandMeteorEntity::new), MobCategory.MISC).sized(4.0F, 4.0F).build("sha")
   );
   RegistrySupplier<EntityType<WhiteSnakeEntity>> WHITE_SNAKE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("whitesnake"),
      () -> Builder.<WhiteSnakeEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(WhiteSnakeEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("whitesnake")
   );
   RegistrySupplier<EntityType<CMoonEntity>> C_MOON = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("cmoon"),
      () -> Builder.<CMoonEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(CMoonEntity::new), MobCategory.CREATURE).sized(0.6F, 1.8F).build("cmoon")
   );
   RegistrySupplier<EntityType<MadeInHeavenEntity>> MADE_IN_HEAVEN = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("mih"),
      () -> Builder.<MadeInHeavenEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(MadeInHeavenEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 2.1F)
            .build("mih")
   );
   RegistrySupplier<EntityType<TheWorldOverHeavenEntity>> THE_WORLD_OVER_HEAVEN = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("twoh"),
      () -> Builder.<TheWorldOverHeavenEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(TheWorldOverHeavenEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("twoh")
   );
   RegistrySupplier<EntityType<SilverChariotEntity>> SILVER_CHARIOT = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("silverchariot"),
      () -> Builder.<SilverChariotEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(SilverChariotEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("silverchariot")
   );
   RegistrySupplier<EntityType<MagiciansRedEntity>> MAGICIANS_RED = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("mr"),
      () -> Builder.<MagiciansRedEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(MagiciansRedEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("mr")
   );
   RegistrySupplier<EntityType<TheFoolEntity>> THE_FOOL = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("thefool"),
      () -> Builder.<TheFoolEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(TheFoolEntity::new), MobCategory.CREATURE)
            .sized(2.0F, 2.0F)
            .fireImmune()
            .build("thefool")
   );
   RegistrySupplier<EntityType<GoldExperienceEntity>> GOLD_EXPERIENCE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("goldexperience"),
      () -> Builder.<GoldExperienceEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(GoldExperienceEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("goldexperience")
   );
   RegistrySupplier<EntityType<GETreeEntity>> GE_TREE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("getree"),
      () -> Builder.<GETreeEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(GETreeEntity::new), MobCategory.MISC).sized(0.6F, 0.8F).build("getree")
   );
   RegistrySupplier<EntityType<GEVinesEntity>> GE_VINES = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("gevines"),
      () -> Builder.<GEVinesEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(GEVinesEntity::new), MobCategory.MISC).sized(0.6F, 0.6F).build("gevines")
   );
   RegistrySupplier<EntityType<GESnakeEntity>> GE_SNAKE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("gesnake"), () -> Builder.<GESnakeEntity>of(GESnakeEntity::new, MobCategory.CREATURE).sized(1.0F, 0.3F).build("gesnake")
   );
   RegistrySupplier<EntityType<GEFrogEntity>> GE_FROG = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("gefrog"), () -> Builder.<GEFrogEntity>of(GEFrogEntity::new, MobCategory.CREATURE).sized(0.3F, 0.3F).build("gefrog")
   );
   RegistrySupplier<EntityType<GEButterflyEntity>> GE_BUTTERFLY = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("gebutterfly"), () -> Builder.<GEButterflyEntity>of(GEButterflyEntity::new, MobCategory.CREATURE).sized(0.3F, 0.3F).build("gebutterfly")
   );
   RegistrySupplier<EntityType<HGEntity>> HIEROPHANT_GREEN = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("hierophant_green"),
      () -> Builder.<HGEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(HGEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("hierophant_green")
   );
   RegistrySupplier<EntityType<TheSunEntity>> THE_SUN = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("the_sun"),
      () -> Builder.<TheSunEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(TheSunEntity::new), MobCategory.CREATURE)
            .sized(2.0F, 2.0F)
            .noSave()
            .build("the_sun")
   );
   RegistrySupplier<EntityType<PurpleHazeEntity>> PURPLE_HAZE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("purple_haze"),
      () -> Builder.<PurpleHazeEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(PurpleHazeEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("purple_haze")
   );
   RegistrySupplier<EntityType<PurpleHazeDistortionEntity>> PURPLE_HAZE_DISTORTION = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("purple_haze_distortion"),
      () -> Builder.<PurpleHazeDistortionEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(PurpleHazeDistortionEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("purple_haze_distortion")
   );
   RegistrySupplier<EntityType<HorusEntity>> HORUS = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("horus"),
      () -> Builder.<HorusEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(HorusEntity::new), MobCategory.CREATURE).sized(0.8F, 2.2F).build("horus")
   );
   RegistrySupplier<EntityType<CrazyDiamondEntity>> CRAZY_DIAMOND = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("crazy_diamond"),
      () -> Builder.<CrazyDiamondEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(CrazyDiamondEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("crazy_diamond")
   );
   RegistrySupplier<EntityType<AerosmithEntity>> AEROSMITH = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("aerosmith"),
      () -> Builder.<AerosmithEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(AerosmithEntity::new), MobCategory.CREATURE)
            .sized(1.2F, 0.9F)
            .clientTrackingRange(12)
            .build("aerosmith")
   );
   RegistrySupplier<EntityType<GEREntity>> GER = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("ger"),
      () -> Builder.<GEREntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(GEREntity::new), MobCategory.CREATURE).sized(0.6F, 1.8F).build("ger")
   );
   RegistrySupplier<EntityType<GERScorpionEntity>> GER_SCORPION = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("gerscorpion"), () -> Builder.<GERScorpionEntity>of(GERScorpionEntity::new, MobCategory.CREATURE).sized(0.4F, 0.4F).build("gerscorpion")
   );
   RegistrySupplier<EntityType<PlayerCloneEntity>> PLAYER_CLONE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("playerclone"),
      () -> Builder.<PlayerCloneEntity>of((entityType, world) -> new PlayerCloneEntity(world), MobCategory.CREATURE).sized(0.6F, 1.8F).build("playerclone")
   );
   RegistrySupplier<EntityType<RoadRollerEntity>> ROAD_ROLLER = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("roadroller"),
      () -> Builder.<RoadRollerEntity>of((entityType, world) -> new RoadRollerEntity(world), MobCategory.MISC).sized(3.5F, 2.0F).build("roadroller")
   );
   RegistrySupplier<EntityType<KnifeProjectile>> KNIFE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("knife"),
      () -> Builder.<KnifeProjectile>of((entityType, world) -> new KnifeProjectile(world), MobCategory.MISC)
            .sized(0.5F, 0.5F)
            .clientTrackingRange(6)
            .updateInterval(20)
            .build("knife")
   );
   RegistrySupplier<EntityType<ScalpelProjectile>> SCALPEL = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("scalpel"),
      () -> Builder.<ScalpelProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(ScalpelProjectile::new), MobCategory.MISC)
            .sized(0.5F, 0.5F)
            .clientTrackingRange(6)
            .updateInterval(20)
            .build("scalpel")
   );
   RegistrySupplier<EntityType<RazorProjectile>> RAZOR = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("razor"),
      () -> Builder.<RazorProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(RazorProjectile::new), MobCategory.MISC)
            .sized(0.25F, 0.25F)
            .clientTrackingRange(6)
            .updateInterval(10)
            .build("razor")
   );
   RegistrySupplier<EntityType<BisectProjectile>> BISECT = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("bisect"),
      () -> Builder.<BisectProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(BisectProjectile::new), MobCategory.MISC)
            .sized(1.0F, 1.0F)
            .clientTrackingRange(6)
            .updateInterval(20)
            .build("bisect")
   );
   RegistrySupplier<EntityType<EmeraldProjectile>> EMERALD = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("emerald"),
      () -> Builder.<EmeraldProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(EmeraldProjectile::new), MobCategory.MISC)
            .sized(0.5F, 0.5F)
            .clientTrackingRange(6)
            .updateInterval(3)
            .build("emerald")
   );
   RegistrySupplier<EntityType<IcicleProjectile>> ICICLE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("icicle"),
      () -> Builder.<IcicleProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(IcicleProjectile::new), MobCategory.MISC)
            .sized(0.5F, 0.5F)
            .clientTrackingRange(6)
            .updateInterval(3)
            .build("icicle")
   );
   RegistrySupplier<EntityType<LargeIcicleProjectile>> LARGE_ICICLE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("large_icicle"),
      () -> Builder.<LargeIcicleProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(LargeIcicleProjectile::new), MobCategory.MISC)
            .sized(1.0F, 1.0F)
            .clientTrackingRange(6)
            .updateInterval(20)
            .build("large_icicle")
   );
   RegistrySupplier<EntityType<IceBranchProjectile>> ICE_BRANCH = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("ice_branch"),
      () -> Builder.<IceBranchProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(IceBranchProjectile::new), MobCategory.MISC)
            .sized(1.0F, 1.0F)
            .clientTrackingRange(6)
            .updateInterval(20)
            .build("ice_branch")
   );
   RegistrySupplier<EntityType<BulletProjectile>> BULLET = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("bullet"),
      () -> Builder.<BulletProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(BulletProjectile::new), MobCategory.MISC)
            .sized(0.1F, 0.1F)
            .clientTrackingRange(6)
            .updateInterval(10)
            .build("bullet")
   );
   RegistrySupplier<EntityType<RapierProjectile>> RAPIER = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("rapier"),
      () -> Builder.<RapierProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(RapierProjectile::new), MobCategory.MISC)
            .sized(0.5F, 0.5F)
            .clientTrackingRange(6)
            .updateInterval(3)
            .build("rapier")
   );
   RegistrySupplier<EntityType<AnkhProjectile>> ANKH = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("ankh"),
      () -> Builder.<AnkhProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(AnkhProjectile::new), MobCategory.MISC)
            .sized(0.75F, 0.75F)
            .clientTrackingRange(6)
            .updateInterval(20)
            .build("ankh")
   );
   RegistrySupplier<EntityType<MeteorProjectile>> METEOR = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("meteor"),
      () -> Builder.<MeteorProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(MeteorProjectile::new), MobCategory.MISC)
            .sized(1.0F, 1.0F)
            .clientTrackingRange(6)
            .updateInterval(20)
            .build("meteor")
   );
   RegistrySupplier<EntityType<BubbleProjectile>> BUBBLE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("bubble"),
      () -> Builder.<BubbleProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(BubbleProjectile::new), MobCategory.MISC)
            .sized(0.5F, 0.5F)
            .clientTrackingRange(8)
            .updateInterval(3)
            .build("bubble")
   );
   RegistrySupplier<EntityType<BloodProjectile>> BLOOD_PROJECTILE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("bloodprojectile"),
      () -> Builder.<BloodProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(BloodProjectile::new), MobCategory.MISC)
            .sized(0.5F, 0.5F)
            .clientTrackingRange(4)
            .updateInterval(20)
            .build("bloodprojectile")
   );
   RegistrySupplier<EntityType<LaserProjectile>> LASER_PROJECTILE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("laserprojectile"),
      () -> Builder.<LaserProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(LaserProjectile::new), MobCategory.MISC)
            .sized(0.5F, 0.5F)
            .clientTrackingRange(4)
            .updateInterval(20)
            .build("laserprojectile")
   );
   RegistrySupplier<EntityType<PHCapsuleProjectile>> PH_CAPSULE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("ph_capsule"),
      () -> Builder.<PHCapsuleProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(PHCapsuleProjectile::new), MobCategory.MISC)
            .sized(0.75F, 0.75F)
            .clientTrackingRange(6)
            .updateInterval(20)
            .build("ph_capsule")
   );
   RegistrySupplier<EntityType<GasCanProjectile>> GAS_CAN_PROJECTILE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("gas_can"),
      () -> Builder.<GasCanProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(GasCanProjectile::new), MobCategory.MISC)
            .sized(0.5F, 0.5F)
            .clientTrackingRange(4)
            .updateInterval(20)
            .build("gas_can")
   );
   RegistrySupplier<EntityType<MatchProjectile>> MATCH_PROJECTILE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("match"),
      () -> Builder.<MatchProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(MatchProjectile::new), MobCategory.MISC)
            .sized(0.2F, 0.2F)
            .clientTrackingRange(4)
            .updateInterval(20)
            .build("match")
   );
   RegistrySupplier<EntityType<LifeDetectorEntity>> LIFE_DETECTOR = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("lifedetector"),
      () -> Builder.<LifeDetectorEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(LifeDetectorEntity::new), MobCategory.MISC)
            .sized(1.0F, 1.0F)
            .build("lifedetector")
   );
   RegistrySupplier<EntityType<HGNetEntity>> HG_NET = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("hg_net"),
      () -> Builder.<HGNetEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(HGNetEntity::new), MobCategory.MISC).sized(2.0F, 4.0F).build("hg_net")
   );
   RegistrySupplier<EntityType<RedBindEntity>> RED_BIND = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("redbind"),
      () -> Builder.<RedBindEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(RedBindEntity::new), MobCategory.MISC).sized(1.0F, 2.0F).build("redbind")
   );
   RegistrySupplier<EntityType<BlockProjectile>> BLOCK_PROJECTILE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("blockprojectile"),
      () -> Builder.<BlockProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(BlockProjectile::new), MobCategory.MISC)
            .sized(0.5F, 0.5F)
            .build("blockprojectile")
   );
   RegistrySupplier<EntityType<SandTornadoEntity>> SAND_TORNADO = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("sandtornado"),
      () -> Builder.<SandTornadoEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(SandTornadoEntity::new), MobCategory.MISC)
            .sized(1.0F, 2.0F)
            .build("sandtornado")
   );
   RegistrySupplier<EntityType<WSAcidProjectile>> WS_ACID_PROJECTILE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("wsacidprojectile"),
      () -> Builder.<WSAcidProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(WSAcidProjectile::new), MobCategory.MISC)
            .sized(0.5F, 0.5F)
            .clientTrackingRange(4)
            .updateInterval(10)
            .build("wsacidprojectile")
   );
   RegistrySupplier<EntityType<StandArrowEntity>> STAND_ARROW_PROJECTILE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("standarrowprojectile"),
      () -> Builder.<StandArrowEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(StandArrowEntity::new), MobCategory.MISC)
            .sized(0.5F, 0.5F)
            .clientTrackingRange(4)
            .updateInterval(10)
            .build("standarrowprojectile")
   );
   RegistrySupplier<EntityType<ItemTossProjectile>> ITEM_TOSS_PROJECTILE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("item_toss_projectile"),
      () -> Builder.<ItemTossProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(ItemTossProjectile::new), MobCategory.MISC)
            .sized(0.5F, 0.5F)
            .clientTrackingRange(4)
            .updateInterval(10)
            .build("item_toss_projectile")
   );
   RegistrySupplier<EntityType<SunBeamProjectile>> SUN_BEAM = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("sunbeam"),
      () -> Builder.<SunBeamProjectile>of((entityType, world) -> new SunBeamProjectile(world, null, null), MobCategory.MISC).sized(1.0F, 2.0F).build("sunbeam")
   );
   RegistrySupplier<EntityType<PurpleHazeCloudEntity>> PURPLE_HAZE_CLOUD = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("purple_haze_cloud"),
      () -> Builder.<PurpleHazeCloudEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(PurpleHazeCloudEntity::new), MobCategory.MISC)
            .sized(1.0F, 1.0F)
            .build("purple_haze_cloud")
   );
   RegistrySupplier<EntityType<AerobombProjectile>> AEROBOMB = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("aerobomb"),
      () -> Builder.<AerobombProjectile>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(AerobombProjectile::new), MobCategory.MISC)
            .sized(0.25F, 0.125F)
            .build("aerobomb")
   );
   RegistrySupplier<EntityType<HamonWaveEntity>> HAMON_WAVE = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("hamon_wave"),
      () -> Builder.<HamonWaveEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(HamonWaveEntity::new), MobCategory.MISC)
            .sized(2.0F, 0.2F)
            .fireImmune()
            .build("hamon_wave")
   );
   RegistrySupplier<EntityType<PetshopEntity>> PETSHOP = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("petshop"),
      () -> Builder.<PetshopEntity>of((entityType, world) -> new PetshopEntity(world), MobCategory.CREATURE).sized(0.4F, 0.75F).build("petshop")
   );
   RegistrySupplier<EntityType<AyaTsujiEntity>> AYA_TSUJI = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("aya_tsuji"),
      () -> Builder.<AyaTsujiEntity>of((entityType, world) -> new AyaTsujiEntity(world), MobCategory.CREATURE).sized(0.6F, 2.0F).build("aya_tsuji")
   );
   RegistrySupplier<EntityType<CinderellaEntity>> CINDERELLA = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("cinderella"),
      () -> Builder.<CinderellaEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(CinderellaEntity::new), MobCategory.CREATURE)
            .sized(0.65F, 1.7F)
            .build("cinderella")
   );
   RegistrySupplier<EntityType<DarbyOlderEntity>> DARBY_OLDER = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("darby_older"),
      () -> Builder.<DarbyOlderEntity>of((entityType, world) -> new DarbyOlderEntity(world), MobCategory.CREATURE).sized(1.0F, 2.0F).build("darby_older")
   );
   RegistrySupplier<EntityType<OsirisEntity>> OSIRIS = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("osiris"),
      () -> Builder.<OsirisEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(OsirisEntity::new), MobCategory.CREATURE).sized(0.6F, 1.8F).build("osiris")
   );
   RegistrySupplier<EntityType<DarbyYoungerEntity>> DARBY_YOUNGER = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("darby_younger"),
      () -> Builder.<DarbyYoungerEntity>of((entityType, world) -> new DarbyYoungerEntity(world), MobCategory.CREATURE).sized(1.0F, 2.0F).build("darby_younger")
   );
   RegistrySupplier<EntityType<AtumEntity>> ATUM = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("atum"),
      () -> Builder.<AtumEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(AtumEntity::new), MobCategory.CREATURE).sized(0.6F, 1.8F).build("atum")
   );
   RegistrySupplier<EntityType<TonpettyEntity>> TONPETTY = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("tonpetty"),
      () -> Builder.<TonpettyEntity>of((entityType, world) -> new TonpettyEntity(world), MobCategory.CREATURE).sized(0.6F, 2.0F).build("tonpetty")
   );
   RegistrySupplier<EntityType<ChariotRequiemEntity>> CHARIOT_REQUIEM = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("chariot_requiem"),
      () -> Builder.<ChariotRequiemEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(ChariotRequiemEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("chariot_requiem")
   );
   RegistrySupplier<EntityType<DiverDownEntity>> DIVER_DOWN = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("diver_down"),
      () -> Builder.<DiverDownEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(DiverDownEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("diver_down")
   );
   RegistrySupplier<EntityType<DragonsDreamEntity>> DRAGONS_DREAM = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("dragons_dream"),
      () -> Builder.<DragonsDreamEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(DragonsDreamEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("dragons_dream")
   );
   RegistrySupplier<EntityType<FooFightersEntity>> FOO_FIGHTERS = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("foo_fighters"),
      () -> Builder.<FooFightersEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(FooFightersEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("foo_fighters")
   );
   RegistrySupplier<EntityType<GooGooDollsEntity>> GOO_GOO_DOLLS = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("goo_goo_dolls"),
      () -> Builder.<GooGooDollsEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(GooGooDollsEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("goo_goo_dolls")
   );
   RegistrySupplier<EntityType<MetallicaEntity>> METALLICA = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("metallica"),
      () -> Builder.<MetallicaEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(MetallicaEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("metallica")
   );
   RegistrySupplier<EntityType<TheHandEntity>> THE_HAND = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("the_hand"),
      () -> Builder.<TheHandEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(TheHandEntity::new), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("the_hand")
   );
   RegistrySupplier<EntityType<MandomEntity>> MANDOM = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("mandom"),
      () -> Builder.<MandomEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(MandomEntity::new), MobCategory.CREATURE).sized(0.3F, 0.9F).build("mandom")
   );
   RegistrySupplier<EntityType<CarbonDioxideRadarEntity>> CO2_RADAR = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("co2_radar"),
      () -> Builder.<CarbonDioxideRadarEntity>of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(CarbonDioxideRadarEntity::new), MobCategory.MISC)
            .sized(0.0F, 0.0F)
            .noSummon()
            .build("co2_radar")
   );
   RegistrySupplier<EntityType<TrainingDummyEntity>> TRAINING_DUMMY = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("training_dummy"),
      () -> Builder.<TrainingDummyEntity>of((entityType, world) -> new TrainingDummyEntity(entityType, world), MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .build("training_dummy")
   );
   RegistrySupplier<EntityType<BrawlerSpecUser>> BRAWLER_SPEC_USER = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("brawler_spec_user"), () -> createSpecUser(BrawlerSpecUser::new, "brawler_spec_user")
   );
   RegistrySupplier<EntityType<HamonSpecUser>> HAMON_SPEC_USER = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("hamon_spec_user"), () -> createSpecUser(HamonSpecUser::new, "hamon_spec_user")
   );
   RegistrySupplier<EntityType<VampireSpecUser>> VAMPIRE_SPEC_USER = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("vampire_spec_user"), () -> createSpecUser(VampireSpecUser::new, "vampire_spec_user")
   );
   RegistrySupplier<EntityType<AnubisSpecUser>> ANUBIS_SPEC_USER = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("anubis_spec_user"), () -> createSpecUser(AnubisSpecUser::new, "anubis_spec_user")
   );
   RegistrySupplier<EntityType<LivingEntity>> RANDOM_SPEC_USER = ENTITY_TYPE_REGISTRY.register(
      JCraft.id("random_spec_user"), () -> Builder.<LivingEntity>of((type, world) -> {
            return (LivingEntity)(switch (world.getRandom().nextInt(2)) {
               case 0 -> new BrawlerSpecUser(world);
               case 1 -> new VampireSpecUser(world);
               case 2 -> new AnubisSpecUser(world);
               default -> throw new IllegalStateException("Unexpected value");
            });
         }, MobCategory.CREATURE).sized(0.6F, 1.8F).build("random_spec_user")
   );

   @NotNull
   private static <T extends SpecUserMob> EntityType<T> createSpecUser(Function<Level, T> ctor, String id) {
      return Builder.of(JEntityTypeRegistry.WorldOnlyEntityFactory.from(ctor), MobCategory.CREATURE).sized(0.6F, 1.8F).build(id);
   }

   static void registerAttributes() {
      EntityAttributeRegistry.register(STAR_PLATINUM, Mob::createMobAttributes);
      EntityAttributeRegistry.register(SPTW, Mob::createMobAttributes);
      EntityAttributeRegistry.register(KING_CRIMSON, Mob::createMobAttributes);
      EntityAttributeRegistry.register(CREAM, Mob::createMobAttributes);
      EntityAttributeRegistry.register(KILLER_QUEEN, Mob::createMobAttributes);
      EntityAttributeRegistry.register(KILLER_QUEEN_BITES_THE_DUST, Mob::createMobAttributes);
      EntityAttributeRegistry.register(
         SHEER_HEART_ATTACK,
         () -> SheerHeartAttackEntity.createMobAttributes().add(Attributes.ARMOR, 20.0).add(Attributes.ARMOR_TOUGHNESS, 12.0).add(Attributes.MOVEMENT_SPEED, 0.15)
      );
      EntityAttributeRegistry.register(WHITE_SNAKE, Mob::createMobAttributes);
      EntityAttributeRegistry.register(C_MOON, Mob::createMobAttributes);
      EntityAttributeRegistry.register(MANDOM, Mob::createMobAttributes);
      EntityAttributeRegistry.register(MADE_IN_HEAVEN, Mob::createMobAttributes);
      EntityAttributeRegistry.register(SHADOW_THE_WORLD, Mob::createMobAttributes);
      EntityAttributeRegistry.register(THE_WORLD, Mob::createMobAttributes);
      EntityAttributeRegistry.register(THE_WORLD_OVER_HEAVEN, Mob::createMobAttributes);
      EntityAttributeRegistry.register(SILVER_CHARIOT, Mob::createMobAttributes);
      EntityAttributeRegistry.register(MAGICIANS_RED, Mob::createMobAttributes);
      EntityAttributeRegistry.register(THE_FOOL, Mob::createMobAttributes);
      EntityAttributeRegistry.register(HIEROPHANT_GREEN, Mob::createMobAttributes);
      EntityAttributeRegistry.register(THE_SUN, Mob::createMobAttributes);
      EntityAttributeRegistry.register(HORUS, Mob::createMobAttributes);
      EntityAttributeRegistry.register(CRAZY_DIAMOND, Mob::createMobAttributes);
      EntityAttributeRegistry.register(AEROSMITH, Mob::createMobAttributes);
      EntityAttributeRegistry.register(CINDERELLA, Mob::createMobAttributes);
      EntityAttributeRegistry.register(OSIRIS, Mob::createMobAttributes);
      EntityAttributeRegistry.register(ATUM, Mob::createMobAttributes);
      EntityAttributeRegistry.register(DIVER_DOWN, Mob::createMobAttributes);
      EntityAttributeRegistry.register(CHARIOT_REQUIEM, Mob::createMobAttributes);
      EntityAttributeRegistry.register(DRAGONS_DREAM, Mob::createMobAttributes);
      EntityAttributeRegistry.register(FOO_FIGHTERS, Mob::createMobAttributes);
      EntityAttributeRegistry.register(GOO_GOO_DOLLS, Mob::createMobAttributes);
      EntityAttributeRegistry.register(PURPLE_HAZE, () -> AbstractPurpleHazeEntity.createMobAttributes().add(Attributes.MOVEMENT_SPEED, 0.55));
      EntityAttributeRegistry.register(PURPLE_HAZE_DISTORTION, Mob::createMobAttributes);
      EntityAttributeRegistry.register(GOLD_EXPERIENCE, Mob::createMobAttributes);
      EntityAttributeRegistry.register(GER, Mob::createMobAttributes);
      EntityAttributeRegistry.register(GE_FROG, Frog::createAttributes);
      EntityAttributeRegistry.register(GE_BUTTERFLY, GEButterflyEntity::createButterflyAttributes);
      EntityAttributeRegistry.register(
         GE_SNAKE,
         () -> GESnakeEntity.createMobAttributes()
               .add(Attributes.MOVEMENT_SPEED, 0.3)
               .add(Attributes.MAX_HEALTH, 10.0)
               .add(Attributes.ATTACK_DAMAGE, 4.0)
               .add(Attributes.ATTACK_KNOCKBACK, 0.0)
      );
      EntityAttributeRegistry.register(TRAINING_DUMMY, TrainingDummyEntity::createLivingAttributes);
      EntityAttributeRegistry.register(
         GER_SCORPION,
         () -> GERScorpionEntity.createMobAttributes()
               .add(Attributes.MOVEMENT_SPEED, 0.3)
               .add(Attributes.MAX_HEALTH, 10.0)
               .add(Attributes.ATTACK_DAMAGE, 0.0)
               .add(Attributes.ATTACK_KNOCKBACK, 0.0)
      );
      EntityAttributeRegistry.register(D4C, Mob::createMobAttributes);
      EntityAttributeRegistry.register(PLAYER_CLONE, PlayerCloneEntity::createCloneAttributes);
      EntityAttributeRegistry.register(HG_NET, HGNetEntity::createNetAttributes);
      EntityAttributeRegistry.register(LIFE_DETECTOR, LifeDetectorEntity::createDetectorAttributes);
      EntityAttributeRegistry.register(RED_BIND, LivingEntity::createLivingAttributes);
      EntityAttributeRegistry.register(BLOCK_PROJECTILE, BlockProjectile::createBlockAttributes);
      EntityAttributeRegistry.register(SAND_TORNADO, SandTornadoEntity::createTornadoAttributes);
      EntityAttributeRegistry.register(HAMON_WAVE, LivingEntity::createLivingAttributes);
      EntityAttributeRegistry.register(PETSHOP, PetshopEntity::createPetshopAttributes);
      EntityAttributeRegistry.register(AYA_TSUJI, AyaTsujiEntity::createAyaTsujiAttributes);
      EntityAttributeRegistry.register(DARBY_OLDER, DarbyOlderEntity::createDarbyOlderAttributes);
      EntityAttributeRegistry.register(DARBY_YOUNGER, DarbyYoungerEntity::createDarbyYoungerAttributes);
      EntityAttributeRegistry.register(TONPETTY, TonpettyEntity::createTonpettyAttributes);
      EntityAttributeRegistry.register(METALLICA, Mob::createMobAttributes);
      EntityAttributeRegistry.register(THE_HAND, Mob::createMobAttributes);
      EntityAttributeRegistry.register(STAND_METEOR, Mob::createMobAttributes);
      EntityAttributeRegistry.register(
         ROAD_ROLLER,
         () -> RoadRollerEntity.createLivingAttributes().add(Attributes.MAX_HEALTH, 40.0).add(Attributes.ARMOR, 2.0).add(Attributes.KNOCKBACK_RESISTANCE, 0.9)
      );
      EntityAttributeRegistry.register(BRAWLER_SPEC_USER, BrawlerSpecUser::createUserAttributes);
      EntityAttributeRegistry.register(HAMON_SPEC_USER, HamonSpecUser::createUserAttributes);
      EntityAttributeRegistry.register(VAMPIRE_SPEC_USER, VampireSpecUser::createUserAttributes);
      EntityAttributeRegistry.register(ANUBIS_SPEC_USER, AnubisSpecUser::createUserAttributes);
      EntityAttributeRegistry.register(RANDOM_SPEC_USER, Mob::createMobAttributes);
   }

   static void init() {
   }

   public static class WorldOnlyEntityFactory<T extends Entity> implements EntityFactory<T> {
      private final Function<Level, T> ctor;

      @NonNull
      public T create(@NonNull EntityType<T> type, @NotNull Level world) {
         if (type == null) {
            throw new NullPointerException("type is marked non-null but is null");
         } else {
            return this.ctor.apply(world);
         }
      }

      private WorldOnlyEntityFactory(Function<Level, T> ctor) {
         this.ctor = ctor;
      }

      public static <T extends Entity> JEntityTypeRegistry.WorldOnlyEntityFactory<T> from(Function<Level, T> ctor) {
         return new JEntityTypeRegistry.WorldOnlyEntityFactory<>(ctor);
      }
   }
}
