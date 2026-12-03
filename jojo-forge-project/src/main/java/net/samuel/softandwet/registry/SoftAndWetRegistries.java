package net.samuel.softandwet.registry;

import dev.architectury.registry.level.entity.EntityAttributeRegistry;
import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.EntityType.Builder;
import net.samuel.softandwet.SoftAndWetAddon;
import net.samuel.softandwet.common.attack.BubbleBeatdownMove;
import net.samuel.softandwet.common.attack.BubbleCaptureMove;
import net.samuel.softandwet.common.attack.BubbleTrapMove;
import net.samuel.softandwet.common.attack.CommandCollectBubblesMove;
import net.samuel.softandwet.common.attack.ExplosiveBubbleMove;
import net.samuel.softandwet.common.attack.FrictionSlideMove;
import net.samuel.softandwet.common.attack.GoBeyondMove;
import net.samuel.softandwet.common.attack.GuidedBubbleMove;
import net.samuel.softandwet.common.attack.PlunderMove;
import net.samuel.softandwet.common.attack.PopAllBubblesMove;
import net.samuel.softandwet.common.attack.SelectPlunderMove;
import net.samuel.softandwet.common.attack.StoreBubbleMove;
import net.samuel.softandwet.common.effect.FrictionlessEffect;
import net.samuel.softandwet.common.effect.SafeLandingEffect;
import net.samuel.softandwet.common.entity.BubbleTrapEntity;
import net.samuel.softandwet.common.entity.HeldCollectBubbleEntity;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;
import net.samuel.softandwet.common.stand.SoftAndWetStandEntity;

public final class SoftAndWetRegistries {
   private static final DeferredRegister<StandType> STAND_TYPES = DeferredRegister.create("jcraft_soft_and_wet_addon", JRegistries.STAND_TYPE_REGISTRY_KEY);
   private static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create("jcraft_soft_and_wet_addon", Registries.ENTITY_TYPE);
   private static final DeferredRegister<MoveType<?>> MOVE_TYPES = DeferredRegister.create("jcraft_soft_and_wet_addon", JRegistries.MOVE_TYPE_REGISTRY_KEY);
   private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create("jcraft_soft_and_wet_addon", Registries.SOUND_EVENT);
   private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create("jcraft_soft_and_wet_addon", Registries.MOB_EFFECT);
   public static final RegistrySupplier<MobEffect> FRICTIONLESS = EFFECTS.register(SoftAndWetAddon.jcraftId("frictionless"), FrictionlessEffect::new);
   public static final RegistrySupplier<MobEffect> SAFE_LANDING = EFFECTS.register(SoftAndWetAddon.jcraftId("safe_landing"), SafeLandingEffect::new);
   public static final RegistrySupplier<EntityType<SoftAndWetStandEntity>> SOFT_AND_WET_ENTITY = ENTITY_TYPES.register(
      SoftAndWetAddon.jcraftId("soft_and_wet"),
      () -> Builder.of(
               JEntityTypeRegistry.WorldOnlyEntityFactory.from(level -> new SoftAndWetStandEntity((StandType)SoftAndWetRegistries.SOFT_AND_WET.get(), level)),
               MobCategory.CREATURE
            )
            .sized(0.6F, 1.8F)
            .build("soft_and_wet")
   );
   public static final RegistrySupplier<EntityType<SoftAndWetStandEntity>> SOFT_AND_WET_GO_BEYOND_ENTITY = ENTITY_TYPES.register(
      SoftAndWetAddon.jcraftId("soft_and_wet_go_beyond"),
      () -> Builder.of(
               JEntityTypeRegistry.WorldOnlyEntityFactory.from(
                  level -> new SoftAndWetStandEntity((StandType)SoftAndWetRegistries.SOFT_AND_WET_GO_BEYOND.get(), level)
               ),
               MobCategory.CREATURE
            )
            .sized(0.6F, 1.8F)
            .build("soft_and_wet_go_beyond")
   );
   public static final RegistrySupplier<EntityType<SoftAndWetBubbleEntity>> BUBBLE = ENTITY_TYPES.register(
      SoftAndWetAddon.jcraftId("soft_and_wet_saw_bubble"),
      () -> Builder.<SoftAndWetBubbleEntity>of(SoftAndWetBubbleEntity::new, MobCategory.MISC).sized(0.9F, 0.9F).clientTrackingRange(64).updateInterval(1).build("soft_and_wet_saw_bubble")
   );
   public static final RegistrySupplier<EntityType<BubbleTrapEntity>> BUBBLE_TRAP_ENTITY = ENTITY_TYPES.register(
      SoftAndWetAddon.jcraftId("bubble_trap"),
      () -> Builder.<BubbleTrapEntity>of(BubbleTrapEntity::new, MobCategory.MISC).sized(2.0F, 2.0F).clientTrackingRange(64).updateInterval(1).build("bubble_trap")
   );
   public static final RegistrySupplier<EntityType<HeldCollectBubbleEntity>> BUBBLE_COLLECT_HELD_ENTITY = ENTITY_TYPES.register(
      SoftAndWetAddon.jcraftId("bubble_collect_held"),
      () -> Builder.<HeldCollectBubbleEntity>of(HeldCollectBubbleEntity::new, MobCategory.MISC)
            .fireImmune()
            .sized(0.9F, 0.9F)
            .clientTrackingRange(64)
            .updateInterval(1)
            .build("bubble_collect_held")
   );
   public static final RegistrySupplier<StandType> SOFT_AND_WET = STAND_TYPES.register(
      SoftAndWetAddon.jcraftId("soft_and_wet"), () -> StandType.of(SoftAndWetAddon.jcraftId("soft_and_wet"), SOFT_AND_WET_ENTITY)
   );
   public static final RegistrySupplier<StandType> SOFT_AND_WET_GO_BEYOND = STAND_TYPES.register(
      SoftAndWetAddon.jcraftId("soft_and_wet_go_beyond"), () -> StandType.of(SoftAndWetAddon.jcraftId("soft_and_wet_go_beyond"), SOFT_AND_WET_GO_BEYOND_ENTITY)
   );
   public static final RegistrySupplier<MoveType<?>> PLUNDER = move("plunder_move", PlunderMove.Type.INSTANCE);
   public static final RegistrySupplier<MoveType<?>> PLUNDER_SELECT = move("plunder_select_move", SelectPlunderMove.Type.INSTANCE);
   public static final RegistrySupplier<MoveType<?>> COMMAND_COLLECT = move("command_collect_bubbles_move", CommandCollectBubblesMove.Type.INSTANCE);
   public static final RegistrySupplier<MoveType<?>> POP_ALL_BUBBLES = move("pop_all_bubbles_move", PopAllBubblesMove.Type.INSTANCE);
   public static final RegistrySupplier<MoveType<?>> BUBBLE_TRAP = move("saw_bubble_trap_move", BubbleTrapMove.Type.INSTANCE);
   public static final RegistrySupplier<MoveType<?>> BUBBLE_CAPTURE = move("saw_bubble_capture_move", BubbleCaptureMove.Type.INSTANCE);
   public static final RegistrySupplier<MoveType<?>> BUBBLE_BEATDOWN = move("saw_bubble_beatdown_move", BubbleBeatdownMove.Type.INSTANCE);
   public static final RegistrySupplier<MoveType<?>> EXPLOSIVE_BUBBLE = move("explosive_saw_bubble_move", ExplosiveBubbleMove.Type.INSTANCE);
   public static final RegistrySupplier<MoveType<?>> GUIDED_BUBBLE = move("guided_saw_bubble_move", GuidedBubbleMove.Type.INSTANCE);
   public static final RegistrySupplier<MoveType<?>> GO_BEYOND = move("go_beyond_move", GoBeyondMove.Type.INSTANCE);
   public static final RegistrySupplier<MoveType<?>> STORE = move("store_saw_bubble_move", StoreBubbleMove.Type.INSTANCE);
   public static final RegistrySupplier<MoveType<?>> MOISTURE_GLIDE = move("moisture_glide_move", FrictionSlideMove.Type.INSTANCE);
   public static final RegistrySupplier<SoundEvent> SUMMON = sound("soft_and_wet_summon");
   public static final RegistrySupplier<SoundEvent> GB_SUMMON = sound("soft_and_wet_go_beyond_summon");
   public static final RegistrySupplier<SoundEvent> BARRAGE = sound("soft_and_wet_barrage");
   public static final RegistrySupplier<SoundEvent> GB_BARRAGE = sound("soft_and_wet_go_beyond_barrage");
   public static final RegistrySupplier<SoundEvent> HEAVY = sound("soft_and_wet_heavy");
   public static final RegistrySupplier<SoundEvent> GB_HEAVY = sound("soft_and_wet_go_beyond_heavy");
   public static final RegistrySupplier<SoundEvent> BUBBLE_POP = sound("soft_and_wet_saw_bubble_pop");
   public static final RegistrySupplier<SoundEvent> GB_BUBBLE_POP = sound("soft_and_wet_go_beyond_bubble_pop");
   public static final RegistrySupplier<SoundEvent> PLUNDER_SOUND = sound("soft_and_wet_plunder");
   public static final RegistrySupplier<SoundEvent> PLUNDER_VISION = sound("soft_and_wet_plunder_vision");
   public static final RegistrySupplier<SoundEvent> GB_PLUNDER_VISION = sound("soft_and_wet_go_beyond_plunder_vision");
   public static final RegistrySupplier<SoundEvent> BUBBLE_BEATDOWN_WINDUP = sound("soft_and_wet_bubble_beatdown_windup");
   public static final RegistrySupplier<SoundEvent> BUBBLE_BEATDOWN_SOUND = sound("saw_bubble_beatdown");
   public static final RegistrySupplier<SoundEvent> BUBBLE_BEATDOWN_HIT1 = sound("soft_and_wet_bubble_beatdown_hit1");
   public static final RegistrySupplier<SoundEvent> BUBBLE_BEATDOWN_HIT2 = sound("soft_and_wet_bubble_beatdown_hit2");
   public static final RegistrySupplier<SoundEvent> EXPLOSIVE_BUBBLE_SOUND = sound("explosive_saw_bubble");
   public static final RegistrySupplier<SoundEvent> GUIDED_BUBBLE_SOUND = sound("guided_saw_bubble");
   public static final RegistrySupplier<SoundEvent> MOISTURE_GLIDE_SOUND = sound("soft_and_wet_moisture_glide");
   public static final RegistrySupplier<SoundEvent> REKKA1 = sound("soft_and_wet_rekka1");
   public static final RegistrySupplier<SoundEvent> REKKA2 = sound("soft_and_wet_rekka2");
   public static final RegistrySupplier<SoundEvent> REKKA3_HIT = sound("soft_and_wet_rekka3_hit");
   public static final RegistrySupplier<SoundEvent> BUBBLE_BARRICADE_SOUND = sound("soft_and_wet_go_beyond_bubble_barricade");
   public static final RegistrySupplier<SoundEvent> BUBBLE_BARRICADE_POP = sound("soft_and_wet_go_beyond_bubble_barricade_pop");
   public static final RegistrySupplier<SoundEvent> GO_BEYOND_SHOOT = sound("soft_and_wet_go_beyond_go_beyond_shoot");

   private SoftAndWetRegistries() {
   }

   public static void register() {
      ENTITY_TYPES.register();
      STAND_TYPES.register();
      MOVE_TYPES.register();
      SOUNDS.register();
      EFFECTS.register();
      SoftAndWetStandEntity.bootstrap();
      EntityAttributeRegistry.register(SOFT_AND_WET_ENTITY, Mob::createMobAttributes);
      EntityAttributeRegistry.register(SOFT_AND_WET_GO_BEYOND_ENTITY, Mob::createMobAttributes);
   }

   private static RegistrySupplier<SoundEvent> sound(String path) {
      ResourceLocation id = SoftAndWetAddon.jcraftId(path);
      SoundEvent event = SoundEvent.createVariableRangeEvent(id);
      return SOUNDS.register(id, () -> event);
   }

   private static RegistrySupplier<MoveType<?>> move(String path, MoveType<?> type) {
      return MOVE_TYPES.register(SoftAndWetAddon.jcraftId(path), () -> type);
   }
}
