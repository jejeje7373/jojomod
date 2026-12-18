package com.blockclover.magic;

import com.blockclover.magic.motion.AstaSwordMotion;
import com.blockclover.magic.motion.BanditEarthMotion;
import com.blockclover.magic.motion.BanditFlameRopeMotion;
import com.blockclover.magic.motion.BanditIceMotion;
import com.blockclover.magic.motion.BanditLightningMotion;
import com.blockclover.magic.motion.BanditManaLashMotion;
import com.blockclover.magic.motion.BanditRockWallMotion;
import com.blockclover.magic.motion.BanditStepMotion;
import com.blockclover.magic.motion.BanditWaterBulletMotion;
import com.blockclover.magic.motion.BanditWaterFistMotion;
import com.blockclover.magic.motion.BanditWindCutterMotion;
import com.blockclover.magic.motion.HageManaBoltMotion;
import com.blockclover.magic.motion.HeathIceMotion;
import com.blockclover.magic.motion.HedgeMagicMotion;
import com.blockclover.magic.motion.HedgeWaterLashMotion;
import com.blockclover.magic.motion.KnightLightMotion;
import com.blockclover.magic.motion.LilyHolyFistMotion;
import com.blockclover.magic.motion.LotusSmokeMotion;
import com.blockclover.magic.motion.LuckBlitzMotion;
import com.blockclover.magic.motion.LuckBootsMotion;
import com.blockclover.magic.motion.LuckFlickerMotion;
import com.blockclover.magic.motion.LuckGlovesMotion;
import com.blockclover.magic.motion.LuckThunderOrbMotion;
import com.blockclover.magic.motion.MagnaBuckshotMotion;
import com.blockclover.magic.motion.MagnaCinderStepFxMotion;
import com.blockclover.magic.motion.MagnaFireballMotion;
import com.blockclover.magic.motion.MagnaGrandSlamMotion;
import com.blockclover.magic.motion.MagnaPrisonMotion;
import com.blockclover.magic.motion.MagnaRopeMotion;
import com.blockclover.magic.motion.MimosaFlowerfieldVisualMotion;
import com.blockclover.magic.motion.MimosaPlantMotion;
import com.blockclover.magic.motion.NoelleNestMotion;
import com.blockclover.magic.motion.NoelleWaterShieldMotion;
import com.blockclover.magic.motion.NoelleWaterballMotion;
import com.blockclover.magic.motion.RevchiIronChainMotion;
import com.blockclover.magic.motion.RevchiLooseEndMotion;
import com.blockclover.magic.motion.RevchiPitlessViperMotion;
import com.blockclover.magic.motion.ScrollAbyssalWhirlpoolMotion;
import com.blockclover.magic.motion.ScrollCrimsonBloodthornMotion;
import com.blockclover.magic.motion.ScrollCrimsonMeteorMotion;
import com.blockclover.magic.motion.ScrollDesertCoffinMotion;
import com.blockclover.magic.motion.ScrollEarthshakerSpiresMotion;
import com.blockclover.magic.motion.ScrollEmberAshStormMotion;
import com.blockclover.magic.motion.ScrollFallingBellMotion;
import com.blockclover.magic.motion.ScrollGlacierBreathMotion;
import com.blockclover.magic.motion.ScrollGreatTreeSanctuaryMotion;
import com.blockclover.magic.motion.ScrollJudgmentPillarsMotion;
import com.blockclover.magic.motion.ScrollLullabyOfDreamsMotion;
import com.blockclover.magic.motion.ScrollMirrorMasqueradeMotion;
import com.blockclover.magic.motion.ScrollMurmurationMotion;
import com.blockclover.magic.motion.ScrollRequiemOfEchoesMotion;
import com.blockclover.magic.motion.ScrollSkySpearThunderfallMotion;
import com.blockclover.magic.motion.ScrollSkywardGaleMotion;
import com.blockclover.magic.motion.ScrollSteelBulwarkMotion;
import com.blockclover.magic.motion.ScrollVeilOfNightMotion;
import com.blockclover.magic.motion.SekkeSkillMotion;
import com.blockclover.magic.motion.TomeBindingMotion;
import com.blockclover.magic.motion.TomeConfinementMotion;
import com.blockclover.magic.motion.TomeReversalMotion;
import com.blockclover.magic.motion.WitchSpellsMotion;
import com.blockclover.magic.motion.YunoCrescentKamaitachiMotion;
import com.blockclover.magic.motion.YunoSpiritDiveMotion;
import com.blockclover.magic.motion.YunoSwiftWhiteHawkMotion;
import com.blockclover.magic.motion.YunoToweringTornadoMotion;
import com.blockclover.magic.motion.YunoWindBladesMotion;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCueState;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public interface CloverMoveMotion {
   CloverMoveMotion HEDGE = new HedgeMagicMotion();
   CloverMoveMotion KNIGHT = new KnightLightMotion();
   Map<String, CloverMoveMotion> BY_MOVE = Map.ofEntries(
      Map.entry("knight_arrows_of_judgment", KNIGHT),
      Map.entry("knight_awakening", KNIGHT),
      Map.entry("knight_divine_punishment", KNIGHT),
      Map.entry("knight_flash_step", KNIGHT),
      Map.entry("knight_heaven_splitting_flash", KNIGHT),
      Map.entry("knight_judgment_swords_early", KNIGHT),
      Map.entry("knight_judgment_swords_late", KNIGHT),
      Map.entry("knight_judgment_whip", KNIGHT),
      Map.entry("knight_judgment_whip_reverse", KNIGHT),
      Map.entry("knight_piercing_ray", KNIGHT),
      Map.entry("knight_radiant_burst", KNIGHT),
      Map.entry("knight_sentencing_ring", KNIGHT),
      Map.entry("mage_ember_bolt", HEDGE),
      Map.entry("mage_flame_ring", HEDGE),
      Map.entry("mage_blaze_lance", HEDGE),
      Map.entry("mage_cinder_burst", HEDGE),
      Map.entry("mage_inferno_wave", HEDGE),
      Map.entry("mage_gale_fan", HEDGE),
      Map.entry("mage_gust_push", HEDGE),
      Map.entry("mage_water_lash", new HedgeWaterLashMotion()),
      Map.entry("noelle_sea_dragons_waterball", new NoelleWaterballMotion()),
      Map.entry("noelle_sea_dragons_nest", new NoelleNestMotion()),
      Map.entry("noelle_water_shield", new NoelleWaterShieldMotion()),
      Map.entry("mimosa_healing_flower_touch", new MimosaPlantMotion()),
      Map.entry("mimosa_flowerbud_shot", new MimosaFlowerfieldVisualMotion()),
      Map.entry("mimosa_flower_of_truth", new MimosaPlantMotion()),
      Map.entry("mimosa_magic_flower_guidepost", new MimosaPlantMotion()),
      Map.entry("lotus_smoke_garden", new LotusSmokeMotion()),
      Map.entry("lotus_smoke_binding_cross_prison", new LotusSmokeMotion()),
      Map.entry("lotus_hermits_thick_smoke", new LotusSmokeMotion()),
      Map.entry("lotus_bustling_lazy_vehicle", new LotusSmokeMotion()),
      Map.entry("magna_exploding_fireball", new MagnaFireballMotion()),
      Map.entry("magna_exploding_buckshot", new MagnaBuckshotMotion()),
      Map.entry("magna_flame_rope_binding", new MagnaRopeMotion()),
      Map.entry("magna_grand_slam", new MagnaGrandSlamMotion()),
      Map.entry("magna_prison_kill_buckshot", new MagnaPrisonMotion()),
      Map.entry("magna_cinder_step_fx", new MagnaCinderStepFxMotion()),
      Map.entry("yuno_wind_blades_shower", new YunoWindBladesMotion()),
      Map.entry("yuno_crescent_kamaitachi", new YunoCrescentKamaitachiMotion()),
      Map.entry("luck_thunderclap_crumbling_orb", new LuckThunderOrbMotion()),
      Map.entry("luck_thunder_god_boots", new LuckBootsMotion()),
      Map.entry("luck_thunder_god_gloves", new LuckGlovesMotion()),
      Map.entry("luck_lightning_blitz", new LuckBlitzMotion()),
      Map.entry("luck_mana_sense_flicker", new LuckFlickerMotion()),
      Map.entry("yuno_spirit_dive", new YunoSpiritDiveMotion()),
      Map.entry("hage_three_leaf_mana_bolt", new HageManaBoltMotion()),
      Map.entry("yuno_towering_tornado", new YunoToweringTornadoMotion()),
      Map.entry("yuno_swift_white_hawk", new YunoSwiftWhiteHawkMotion()),
      Map.entry("revchi_iron_chain_binding", new RevchiIronChainMotion()),
      Map.entry("revchi_pitless_viper", new RevchiPitlessViperMotion()),
      Map.entry("revchi_loose_end", new RevchiLooseEndMotion()),
      Map.entry("lily_holy_fist_of_love", new LilyHolyFistMotion()),
      Map.entry("asta_demon_slayer_sword", new AstaSwordMotion()),
      Map.entry("asta_demon_slayer_flank_lunge", new AstaSwordMotion()),
      Map.entry("asta_demon_slayer_leap_slam", new AstaSwordMotion()),
      Map.entry("asta_hilt_check", new AstaSwordMotion()),
      Map.entry("asta_skill_feedback_combo", new AstaSwordMotion()),
      Map.entry("asta_skill_feedback_guard", new AstaSwordMotion()),
      Map.entry("asta_skill_feedback_marks", new AstaSwordMotion()),
      Map.entry("bandit_stone_shot", new BanditEarthMotion()),
      Map.entry("bandit_earth_spikes", new BanditEarthMotion()),
      Map.entry("bandit_wind_cutter", new BanditWindCutterMotion()),
      Map.entry("bandit_water_fist", new BanditWaterFistMotion()),
      Map.entry("bandit_flame_rope", new BanditFlameRopeMotion()),
      Map.entry("bandit_ice_shard", new BanditIceMotion()),
      Map.entry("bandit_frost_patch", new BanditIceMotion()),
      Map.entry("bandit_icicle_rise", new BanditIceMotion()),
      Map.entry("bandit_wind_step", new BanditStepMotion()),
      Map.entry("bandit_lightning_step", new BanditStepMotion()),
      Map.entry("bandit_thunder_ball", new BanditLightningMotion()),
      Map.entry("bandit_static_stomp", new BanditLightningMotion()),
      Map.entry("bandit_spark_bolt", new BanditLightningMotion()),
      Map.entry("bandit_water_bullet", new BanditWaterBulletMotion()),
      Map.entry("bandit_rock_wall", new BanditRockWallMotion()),
      Map.entry("scroll_crimson_meteor", new ScrollCrimsonMeteorMotion()),
      Map.entry("scroll_desert_coffin", new ScrollDesertCoffinMotion()),
      Map.entry("scroll_ember_ash_storm", new ScrollEmberAshStormMotion()),
      Map.entry("scroll_steel_bulwark", new ScrollSteelBulwarkMotion()),
      Map.entry("scroll_earthshaker_spires", new ScrollEarthshakerSpiresMotion()),
      Map.entry("scroll_judgment_pillars", new ScrollJudgmentPillarsMotion()),
      Map.entry("scroll_skyward_gale", new ScrollSkywardGaleMotion()),
      Map.entry("scroll_sky_spear_thunderfall", new ScrollSkySpearThunderfallMotion()),
      Map.entry("scroll_mirror_masquerade", new ScrollMirrorMasqueradeMotion()),
      Map.entry("scroll_glacier_breath", new ScrollGlacierBreathMotion()),
      Map.entry("scroll_requiem_of_echoes", new ScrollRequiemOfEchoesMotion()),
      Map.entry("scroll_murmuration", new ScrollMurmurationMotion()),
      Map.entry("tome_confinement", new TomeConfinementMotion()),
      Map.entry("tome_binding", new TomeBindingMotion()),
      Map.entry("tome_reversal", new TomeReversalMotion()),
      Map.entry("scroll_falling_bell", new ScrollFallingBellMotion()),
      Map.entry("scroll_veil_of_night", new ScrollVeilOfNightMotion()),
      Map.entry("scroll_great_tree_sanctuary", new ScrollGreatTreeSanctuaryMotion()),
      Map.entry("scroll_lullaby_of_dreams", new ScrollLullabyOfDreamsMotion()),
      Map.entry("scroll_abyssal_whirlpool", new ScrollAbyssalWhirlpoolMotion()),
      Map.entry("scroll_crimson_bloodthorn", new ScrollCrimsonBloodthornMotion()),
      Map.entry("bandit_mana_lash", new BanditManaLashMotion())
   );
   CloverMoveMotion NONE = (fn, t, ctx) -> {
      throw new IllegalArgumentException("no motion function " + fn);
   };

   static CloverMoveMotion forMove(CloverMoveDef def) {
      if (def.id().startsWith("heath_")) {
         return new HeathIceMotion();
      } else if (def.id().startsWith("sekke_")) {
         return SekkeSkillMotion.MOTION;
      } else if (def.id().startsWith("mars_")) {
         return CloverSampledPaths.MOTION;
      } else if (def.id().startsWith("witch_")) {
         return WitchSpellsMotion.MOTION;
      } else {
         String source = def.json().has("motionSource") ? def.json().get("motionSource").getAsString() : def.id();
         return BY_MOVE.getOrDefault(source, NONE);
      }
   }

   double[] path(String var1, double var2, CloverMoveMotion.Context var4);

   default CloverMoveMotion.Span span(String fn, double t, CloverMoveMotion.Context ctx) {
      throw new IllegalArgumentException("no span function " + fn);
   }

   default double scale(String fn, double t, CloverMoveMotion.Context ctx) {
      throw new IllegalArgumentException("no scale function " + fn);
   }

   default CloverMoveMotion.Look look(String fn, double t, CloverMoveMotion.Context ctx) {
      throw new IllegalArgumentException("no lookPath function " + fn);
   }

   default double bonePitch(String fn, double relDeg) {
      throw new IllegalArgumentException("no bonePitch function " + fn);
   }

   public record Context(double start, double end, CloverMoveDef def, CloverMoveDef.Params params, CloverMoveCore.Env env, int layer) {
      public Context(double start, double end, CloverMoveDef def, CloverMoveDef.Params params, CloverMoveCore.Env env) {
         this(start, end, def, params, env, -1);
      }

      public double beat(String name) {
         return this.def.beat(name);
      }

      public double targetDistance() {
         return this.env.targetDistance(this.def.targetDistance());
      }

      public int tps() {
         return 20;
      }

      public long castSeed() {
         return this.env.castSeed();
      }

      public double[] anchor(String name, double tick) {
         return (double[])this.env.anchor(CloverMoveCore.rigName(name), tick).clone();
      }

      public CloverMoveCore.Frame frame(String name, double tick) {
         return this.env.frame(CloverMoveCore.rigName(name), tick).copy();
      }

      @Nullable
      public SkillCueState kitInstance() {
         return this.env.kitInstance();
      }

      @Nullable
      public CloverMoveCore.Frame recipientFrame(String name, double tick) {
         CloverMoveCore.Frame f = this.env.recipientFrame(name, tick);
         return f == null ? null : f.copy();
      }

      public boolean isRecipientEyes() {
         return this.env.isRecipientEyes();
      }

      public SkillBuild skills() {
         return this.env.skills();
      }
   }

   public record Look(@Nullable Integer frame, @Nullable Double dissolve) {
   }

   public record Span(double[] tail, double[] tip, double revealed) {
   }
}
