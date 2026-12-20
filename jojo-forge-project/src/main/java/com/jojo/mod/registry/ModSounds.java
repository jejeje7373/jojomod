package com.jojo.mod.registry;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModSounds {
   public static final DeferredRegister<SoundEvent> SOUND_EVENTS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, "jojo");
   public static final RegistryObject<SoundEvent> STONE_MASK_USE = register("stone_mask_use");
   public static final RegistryObject<SoundEvent> STAND_ARROW_USE = register("stand_arrow_use");
   public static final RegistryObject<SoundEvent> TUSK_BARRAGE = register("barrage");
   public static final RegistryObject<SoundEvent> TUSK_HERBAL_TEA = register("herbal_tea");
   public static final RegistryObject<SoundEvent> TUSK_ORA = register("ora");
   public static final RegistryObject<SoundEvent> TUSK_GOLDEN_NAIL_SHOT = register("golden_nail_shot");
   public static final RegistryObject<SoundEvent> TUSK_NAIL_HIT = register("nail_hit");
   public static final RegistryObject<SoundEvent> TUSK_NAIL_SHOT = register("nail_shot");
   public static final RegistryObject<SoundEvent> TUSK_SUMMON = register("summon");
   public static final RegistryObject<SoundEvent> TUSK_ACT1 = register("tusk_act1");
   public static final RegistryObject<SoundEvent> TUSK_ACT2 = register("tusk_act2");
   public static final RegistryObject<SoundEvent> TUSK_ACT2_NAIL = register("tusk_act2_nail");
   public static final RegistryObject<SoundEvent> TUSK_ACT3 = register("tusk_act3");
   public static final RegistryObject<SoundEvent> TUSK_ACT4 = register("tusk_act4");
   public static final RegistryObject<SoundEvent> TUSK_ACT4_V_AIM = register("tusk_act4_v_aim");
   public static final RegistryObject<SoundEvent> TUSK_ACT4_V_HIT = register("tusk_act4_v_hit");
   public static final RegistryObject<SoundEvent> TUSK_ACT4_V_READY = register("tusk_act4_v_ready");
   public static final RegistryObject<SoundEvent> TUSK_ACT4_V_SHOOT = register("tusk_act4_v_shoot");
   public static final RegistryObject<SoundEvent> TUSK_WORMHOLE_OPEN = register("wormhole_open");
   public static final RegistryObject<SoundEvent> THE_WORLD_SUMMON = register("the_world_summon");
   public static final RegistryObject<SoundEvent> THE_WORLD_BASIC_ATTACK_1 = register("the_world_basic_attack_1");
   public static final RegistryObject<SoundEvent> THE_WORLD_BASIC_ATTACK_2 = register("the_world_basic_attack_2");
   public static final RegistryObject<SoundEvent> THE_WORLD_BASIC_ATTACK_3 = register("the_world_basic_attack_3");
   public static final RegistryObject<SoundEvent> THE_WORLD_BASIC_ATTACK_4 = register("the_world_basic_attack_4");
   public static final RegistryObject<SoundEvent> THE_WORLD_BASIC_ATTACK_5 = register("the_world_basic_attack_5");
   public static final RegistryObject<SoundEvent> THE_WORLD_TELEPORT = register("the_world_teleport");
   public static final RegistryObject<SoundEvent> THE_WORLD_CHECKMATE_READY = register("the_world_checkmate_ready");
   public static final RegistryObject<SoundEvent> THE_WORLD_CHECKMATE_TIME_STOP = register("the_world_checkmate_time_stop");
   public static final RegistryObject<SoundEvent> THE_WORLD_CHECKMATE_KNIVES = register("the_world_checkmate_knives");
   public static final RegistryObject<SoundEvent> THE_WORLD_PUNCH_RUSH = register("the_world_punch_rush");
   public static final RegistryObject<SoundEvent> THE_WORLD_KICK_RUSH = register("the_world_kick_rush");
   public static final RegistryObject<SoundEvent> THE_WORLD_TIME_STOP_PRESS = register("the_world_time_stop_press");
   public static final RegistryObject<SoundEvent> THE_WORLD_TIME_STOP_HOLD = register("the_world_time_stop_hold");
   public static final RegistryObject<SoundEvent> THE_WORLD_TIME_STOP = register("the_world_time_stop");
   public static final RegistryObject<SoundEvent> THE_WORLD_TIME_STOP_CLOCK = register("the_world_time_stop_clock");
   public static final RegistryObject<SoundEvent> THE_WORLD_TIME_RESUME = register("the_world_time_resume");
   public static final RegistryObject<SoundEvent> THE_WORLD_STRONG_ATTACK = register("the_world_strong_attack");
   public static final RegistryObject<SoundEvent> THE_WORLD_TIME_STOP_KNIVES = register("the_world_time_stop_knives");
   public static final RegistryObject<SoundEvent> THE_WORLD_ROAD_ROLLER = register("the_world_road_roller");
   public static final RegistryObject<SoundEvent> TUSK_ACT_4_POKE = register("tusk_act_4_poke");
   public static final RegistryObject<SoundEvent> TUSK_ACT_4_LIGHT_FOLLOWUP = register("tusk_act_4_light_followup");
   public static final RegistryObject<SoundEvent> SBR_FINAL_STRETCH = register("sbr_final_stretch");

   private static RegistryObject<SoundEvent> register(String name) {
      ResourceLocation id = new ResourceLocation("jojo", name);
      return SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(id));
   }

   public static void register(IEventBus eventBus) {
      SOUND_EVENTS.register(eventBus);
   }
}
