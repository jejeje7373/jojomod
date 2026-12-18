package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.magic.vfx.CloverReturnedSpellEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.combat.Combat;
import com.blockclover.magic.CloverAntiMagicRules;
import com.blockclover.magic.CloverAntiMagicStrain;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverDemonSlayerRpg;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.CloverSpellReturnPayload;
import com.blockclover.registry.CloverAttachments;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;

public final class AstaAntiMagicScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String BOLT = "hage_three_leaf_mana_bolt";
   private ClientAudit.Script script;
   private UnrealSwordScenario.SavedPlayer saved;
   private CloverAntiMagicRules.Meter previous;
   private CloverAntiMagicRules.Meter beforeBolt;
   private CameraType camera;
   private boolean hidden;
   private Vec3 arena;
   private final List<Mob> actors = new ArrayList<>();
   private Mob caster;
   private Mob bystander;
   private volatile long castStart;
   private volatile long deadline;
   private volatile int epoch;
   private volatile float spellDamageTaken;
   private final Consumer<Post> damage = event -> {
      if (this.caster != null && event.getEntity() instanceof ServerPlayer && event.getSource().getEntity() == this.caster) {
         this.spellDamageTaken = this.spellDamageTaken + event.getInflictedDamage();
      }
   };
   private long inputTick = -1L;
   private Runnable input;
   private final Consumer<net.neoforged.neoforge.event.tick.ServerTickEvent.Post> timing = event -> {
      if (this.input != null && event.getServer().overworld().getGameTime() >= this.inputTick) {
         Runnable action = this.input;
         this.input = null;
         action.run();
      }
   };

   @Override
   public String description() {
      return "Demon-Slayer timed returns, edge cuts, Burnout and HUD";
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.script = s;
      HageQa.allPages(s);
      s.action("equip_sword", GAME, 0.0F, (mc, audit) -> {
         this.camera = mc.options.getCameraType();
         this.hidden = mc.gui.hud.isHidden();
         if (this.hidden) {
            mc.gui.hud.toggle();
         }

         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, this.timing);
         NeoForge.EVENT_BUS.addListener(Post.class, this.damage);
         UnrealSwordScenario.equipAtQaSite(mc, value -> this.saved = value);
      });
      s.waitFor("drawn", GAME, 0.0F, 15.0F, mc -> CloverUnrealSword.held(mc.player) && mc.player.onGround());
      s.action("equipment_epoch", GAME, 0.0F, (mc, audit) -> this.epoch = ClientComboOne.equipmentEpoch(mc.player));
      this.server("prepare_lane", p -> {
         this.previous = CloverAntiMagicStrain.state(p);
         p.setData(CloverAttachments.ANTI_MAGIC_STRAIN, CloverAntiMagicRules.Meter.EMPTY);
         ServerLevel level = p.level();
         level.getServer().setDifficulty(Difficulty.NORMAL, true);
         int x = 944;
         int z = 960;
         int y = level.getChunk(x >> 4, z >> 4).getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1;
         this.arena = new Vec3(x + 0.5, y, z + 0.5);
         p.teleportTo(level, this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 0.0F, true);
         p.getFoodData().setFoodLevel(12);
         p.setHealth(p.getMaxHealth());
      });
      s.waitFor("grounded_in_lane", GAME, 0.0F, 8.0F, mc -> mc.player.onGround() && mc.player.position().distanceToSqr(this.arena) < 2.0);
      s.command("daylight", GAME, 0.0F, "time set noon");
      s.command("clear_weather", GAME, 0.0F, "weather clear");
      this.server("magna_and_bystander", p -> {
         this.caster = this.spawn(p, 0.0, 8.0);
         this.bystander = this.spawn(p, 1.6, 8.0);
      });
      this.aim("center_crosshair", 0.0);
      this.server("magna_fires", p -> this.cast(p, "magna_exploding_fireball", 11, () -> this.guard(p, true)));
      s.waitFor(
         "return_left_the_flat",
         GAME,
         0.0F,
         5.0F,
         mc -> {
            CloverSpellReturnPayload shot = CloverReturnedSpellEffects.lastLaunch();
            return shot != null
               && shot.incoming().start() == this.castStart
               && shot.incoming().move().equals("magna_exploding_fireball")
               && shot.velocity().z > 0.0
               && CloverHudLayers.antiMagicGauge().heat() == 35;
         }
      );
      s.capture("fireball_return_and_strain", GAME, 0.0F);
      s.waitFor("return_reached_target", GAME, 0.0F, 3.0F, mc -> {
         CloverSpellReturnPayload end = CloverReturnedSpellEffects.lastEnd();
         return end != null && end.incoming().start() == this.castStart && end.outcome().name().equals("HIT");
      });
      s.action(
         "return_trajectory",
         GAME,
         0.0F,
         (mc, audit) -> audit.log("launch " + CloverReturnedSpellEffects.lastLaunch() + ", end " + CloverReturnedSpellEffects.lastEnd())
      );
      this.server("verify_direct_only", p -> {
         this.guard(p, false);
         this.check("return does half direct damage", Math.abs(this.caster.getHealth() - 94.0F) < 0.01, "caster HP " + this.caster.getHealth());
         this.check("no area damage", this.bystander.getHealth() == 100.0F, "bystander HP " + this.bystander.getHealth());
         this.check("deflection protects wielder", p.getHealth() == p.getMaxHealth(), "wielder HP " + p.getHealth());
         this.check("return earns no Fracture", CloverDemonSlayerRpg.fractures(p, this.caster) == 0, "marks " + CloverDemonSlayerRpg.fractures(p, this.caster));
         this.clearActors();
      });
      s.waitFor("guard_released", GAME, 0.0F, 5.0F, mc -> !CloverSwordGuard.blocksAttack(mc.player));
      this.server("second_caster", p -> this.caster = this.spawn(p, 0.0, 8.0));
      this.aim("crosshair_wide", 4.0);
      this.server("aim_return_off_target", p -> this.cast(p, "magna_exploding_fireball", 11, () -> this.guard(p, true)));
      s.waitFor("aimed_return_misses", GAME, 0.0F, 6.0F, mc -> {
         CloverSpellReturnPayload end = CloverReturnedSpellEffects.lastEnd();
         return end != null && end.incoming().start() == this.castStart && end.outcome().name().equals("MISS");
      });
      s.action(
         "miss_trajectory",
         GAME,
         0.0F,
         (mc, audit) -> audit.log("launch " + CloverReturnedSpellEffects.lastLaunch() + ", end " + CloverReturnedSpellEffects.lastEnd())
      );
      this.server(
         "miss_keeps_both_players_safe",
         p -> {
            this.guard(p, false);
            this.check(
               "return follows aim",
               this.caster.getHealth() == 100.0F && p.getHealth() == p.getMaxHealth(),
               "caster HP " + this.caster.getHealth() + ", wielder HP " + p.getHealth()
            );
            this.clearActors();
            this.resetPosition(p);
         }
      );
      s.waitFor("off_target_guard_released", GAME, 0.0F, 5.0F, mc -> !CloverSwordGuard.blocksAttack(mc.player));
      this.server("incoming_mana_bolt", p -> {
         this.beforeBolt = CloverAntiMagicStrain.state(p);
         this.caster = this.spawn(p, 0.0, 8.0);
         this.cast(p, "hage_three_leaf_mana_bolt", 8, () -> this.swing(p));
      });
      s.waitFor(
         "normal_edge_cut",
         GAME,
         0.0F,
         6.0F,
         mc -> mc.level.getEntity(this.caster.getId()) instanceof Mob m && CloverDemonSlayerRpg.fractures(mc.player, m) == 1
      );
      this.server(
         "edge_cut_spent_strain",
         p -> {
            CloverAntiMagicRules.Meter meter = CloverAntiMagicStrain.state(p);
            this.check(
               "ordinary cut charges and protects",
               meter.lastContact() >= this.castStart && this.beforeBolt.spend(meter.lastContact(), 20).equals(meter) && p.getHealth() == p.getMaxHealth(),
               "meter " + meter + ", HP " + p.getHealth()
            );
            this.clearActors();
         }
      );
      s.waitFor("swing_recovered", GAME, 0.0F, 6.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
      this.server("buckshot_volley", p -> {
         this.resetPosition(p);
         p.setData(CloverAttachments.ANTI_MAGIC_STRAIN, CloverAntiMagicRules.Meter.EMPTY);
         this.caster = this.spawn(p, 0.0, 5.5);
         this.cast(p, "magna_exploding_buckshot", 9, () -> this.swing(p));
      });
      s.waitFor("multiple_distinct_pellets_cut", GAME, 0.0F, 6.0F, mc -> CloverAntiMagicStrain.state(mc.player).heat() >= 25.0);
      this.server(
         "one_mark_for_volley",
         p -> {
            double heat = CloverAntiMagicStrain.state(p).heat();
            int marks = CloverDemonSlayerRpg.fractures(p, this.caster);
            this.check(
               "one cast charged twenty plus five per extra piece",
               heat >= 25.0 && heat <= 60.0 && (heat - 20.0) % 5.0 == 0.0 && marks == 1,
               "cost " + heat + ", marks " + marks
            );
         }
      );
      s.waitFor("volley_finished", GAME, 0.0F, 8.0F, mc -> mc.level.getGameTime() > this.castStart + 80L && CloverUnrealSword.start(mc.player).strike() < 0);
      this.server("grand_slam_at_85", p -> {
         this.clearActors();
         this.arena = this.arena.add(16.0, 0.0, 0.0);
         this.resetPosition(p);
         p.setHealth(p.getMaxHealth());
         p.setData(CloverAttachments.ANTI_MAGIC_STRAIN, new CloverAntiMagicRules.Meter(85.0, p.level().getGameTime(), -1L));
         this.caster = this.spawn(p, 0.0, 8.0);
         this.cast(p, "magna_grand_slam", 8, () -> this.swing(p));
      });
      s.waitFor("near_burnout_notch", GAME, 0.0F, 2.0F, mc -> CloverHudLayers.antiMagicGauge().warning());
      s.capture("near_burnout", GAME, 0.0F);
      s.waitFor(
         "burnout_hud",
         GAME,
         0.0F,
         5.0F,
         mc -> CloverHudLayers.antiMagicGauge().visible()
            && CloverHudLayers.antiMagicGauge().heat() == 100
            && CloverHudLayers.antiMagicGauge().burnoutTenths() > 0
      );
      s.capture("burnout", GAME, 0.0F);
      this.server(
         "last_cut_succeeded",
         p -> {
            CloverAntiMagicRules.Meter meter = CloverAntiMagicStrain.state(p);
            this.deadline = meter.burnoutUntil();
            this.check("six seconds from last cut", this.deadline - meter.lastContact() == 120L, meter.toString());
            this.check(
               "heavy cut earned mark and prevented damage",
               CloverDemonSlayerRpg.fractures(p, this.caster) == 1 && this.spellDamageTaken == 0.0F,
               "marks " + CloverDemonSlayerRpg.fractures(p, this.caster) + ", damage from heavy caster " + this.spellDamageTaken
            );
            this.clearActors();
         }
      );
      s.waitFor("second_swing_ready", GAME, 0.0F, 5.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
      this.server("second_spell_during_burnout", p -> {
         this.caster = this.spawn(p, 0.0, 8.0);
         this.cast(p, "hage_three_leaf_mana_bolt", 8, () -> this.swing(p));
      });
      s.waitFor("bolt_hit_instead_of_splitting", GAME, 0.0F, 5.0F, mc -> this.spellDamageTaken > 0.0F);
      this.server(
         "verify_burnout_pass",
         p -> {
            CloverAntiMagicRules.Meter meter = CloverAntiMagicStrain.state(p);
            this.check(
               "next spell passed the active swing",
               meter.burnoutTicks(p.level().getGameTime()) > 0L && CloverDemonSlayerRpg.fractures(p, this.caster) == 0 && this.spellDamageTaken > 0.0F,
               "bolt damage " + this.spellDamageTaken + ", meter " + meter
            );
            this.clearActors();
         }
      );
      s.waitFor("recovery_from_threshold", GAME, 0.0F, 10.0F, mc -> {
         double now = mc.level.getGameTime();
         return this.deadline > 0L && now >= this.deadline && CloverHudLayers.antiMagicGauge().heat() > 0 && CloverHudLayers.antiMagicGauge().heat() <= 40;
      });
      this.server("recovered_reserve", p -> {
         CloverAntiMagicRules.Meter meter = CloverAntiMagicStrain.state(p);
         this.check("recovered at forty", meter.heatAt(this.deadline) == 40.0 && meter.burnoutTicks(this.deadline) == 0L, meter.toString());
         CloverModeService.keyToggle(p);
         p.setData(CloverAttachments.ANTI_MAGIC_STRAIN, this.previous);
         p.setHealth(p.getMaxHealth());
      });
      s.action("restore_view", GAME, 0.0F, (mc, audit) -> {
         if (this.hidden != mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         mc.options.setCameraType(this.camera);
         NeoForge.EVENT_BUS.unregister(this.timing);
         NeoForge.EVENT_BUS.unregister(this.damage);
      });
      UnrealSwordScenario.restoreHand(s, () -> this.saved);
      s.done(GAME, 0.0F);
   }

   private Mob spawn(ServerPlayer p, double x, double z) {
      Husk m = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
      m.setNoAi(true);
      m.setPersistenceRequired();
      m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
      m.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
      m.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
      m.setHealth(100.0F);
      m.snapTo(this.arena.x + x, this.arena.y, this.arena.z + z, 180.0F, 0.0F);
      p.level().addFreshEntity(m);
      Combat.claim(m, "road_mage_fire", 11, null);
      this.actors.add(m);
      return m;
   }

   private void cast(ServerPlayer p, String move, int lead, Runnable strike) {
      this.spellDamageTaken = 0.0F;
      boolean accepted = CloverCastService.tryCastNpc(this.caster, move, () -> this.arena.add(0.0, 1.0, 0.0));
      this.check("hostile cast " + move, accepted, "caster " + this.caster.getId());
      if (accepted) {
         CloverCastService.Running casting = CloverCastService.casting(this.caster);
         this.castStart = casting.startTick();
         this.inputTick = casting.impactTick() - lead;
         this.input = strike;
         this.script.log(move + " at " + this.castStart + ", input " + this.inputTick + ", impact " + casting.impactTick());
      }
   }

   private void guard(ServerPlayer p, boolean down) {
      CloverSwordGuard.input(p, down, p.getInventory().getSelectedSlot(), this.epoch);
   }

   private void aim(String name, double side) {
      int[] streak = new int[]{0};
      this.script.waitFor(name, GAME, 0.0F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, this.arena.add(side, 1.0, 8.0), streak));
      this.script.action(name + "_confirmed", GAME, 0.0F, (mc, audit) -> {
         CloverShoulderAim.resend(mc.player);
         audit.log(name + " crosshair " + CloverShoulderAim.target(mc.player, 1.0F));
      });
   }

   private void resetPosition(ServerPlayer p) {
      p.teleportTo(p.level(), this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 0.0F, true);
      p.setDeltaMovement(Vec3.ZERO);
   }

   private void swing(ServerPlayer p) {
      this.check("M1 accepted", CloverUnrealSword.swing(p, 0.0F, this.epoch), "tick " + p.level().getGameTime());
   }

   private void clearActors() {
      this.actors.forEach(Entity::discard);
      this.actors.clear();
   }

   private void check(String name, boolean ok, String detail) {
      HageQa.result(this.script, name, ok, detail);
   }

   private void server(String name, Consumer<ServerPlayer> work) {
      this.script.action(name, GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         work.accept(p);
         return true;
      }));
   }
}
