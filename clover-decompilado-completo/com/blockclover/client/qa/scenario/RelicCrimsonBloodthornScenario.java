package com.blockclover.client.qa.scenario;

import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.RelicKeys;
import com.blockclover.combat.Combat;
import com.blockclover.magic.CloverCastService;
import com.blockclover.registry.CloverSounds;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.Slot;
import com.blockclover.relic.spell.CrimsonBloodthornRules;
import com.blockclover.relic.spell.CrimsonBloodthornSpell;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

public final class RelicCrimsonBloodthornScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String SCROLL = "scroll_crimson_bloodthorn";
   private static final int HOME_X = 1380;
   private static final int HOME_Z = -1288;
   private static final String ALLY_TEAM = "qa_bloodthorn_ally";
   private static final String[] SOUNDS = new String[]{
      "scroll_bloodthorn_seep",
      "scroll_bloodthorn_drone",
      "scroll_bloodthorn_slam",
      "scroll_bloodthorn_veins",
      "scroll_bloodthorn_beat",
      "scroll_bloodthorn_crack",
      "scroll_bloodthorn_burst",
      "scroll_bloodthorn_ground",
      "scroll_bloodthorn_second",
      "scroll_bloodthorn_third",
      "scroll_bloodthorn_hit",
      "scroll_bloodthorn_spatter",
      "scroll_bloodthorn_heal",
      "scroll_bloodthorn_drip",
      "scroll_bloodthorn_drips",
      "scroll_bloodthorn_sink"
   };
   private final List<Mob> spawned = new ArrayList<>();
   private final int[] aimStreak = new int[]{0};
   private int floorY;
   private long castStart = Long.MIN_VALUE;
   private Mob foe1;
   private Mob foe2;
   private Mob foe3;
   private Mob farFoe;
   private Mob ally;
   private Mob guardedFoe;
   private Mob npcCaster;
   private float hpBeforeErupt;
   private int scrollsBeforeInterrupt;

   @Override
   public String description() {
      return "Crimson Bloodthorn: 3-foe uneven real ground, 12 HP + 40% real-damage heal, ally safe, ground cast, interrupt/NPC/death cleanup, captures";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static void run(ServerPlayer p, String command) {
      MinecraftServer server = p.level().getServer();
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
   }

   private static CrimsonBloodthornSpell.QaView qa(Minecraft mc) {
      return server(mc, CrimsonBloodthornSpell::qa);
   }

   private long age(Minecraft mc) {
      return mc.level.getGameTime() - this.castStart;
   }

   private void resetArena(ServerLevel level) {
      for (int x = 1368; x <= 1394; x++) {
         for (int z = -1292; z <= -1270; z++) {
            level.setBlockAndUpdate(new BlockPos(x, this.floorY - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());

            for (int h = 0; h < 8; h++) {
               level.setBlockAndUpdate(new BlockPos(x, this.floorY + h, z), Blocks.AIR.defaultBlockState());
            }
         }
      }
   }

   private void buildPlatform(ServerLevel level, int cx, int cz, int height) {
      for (int x = cx - 1; x <= cx + 1; x++) {
         for (int z = cz - 1; z <= cz + 1; z++) {
            for (int h = 0; h < height; h++) {
               level.setBlockAndUpdate(new BlockPos(x, this.floorY + h, z), Blocks.STONE_BRICKS.defaultBlockState());
            }
         }
      }
   }

   private void discardArenaMobs(ServerLevel level) {
      for (Mob m : this.spawned) {
         if (m != null && !m.isRemoved()) {
            m.discard();
         }
      }

      this.spawned.clear();
      AABB box = new AABB(1362.0, this.floorY - 6, -1296.0, 1400.0, this.floorY + 12, -1264.0);

      for (Mob mx : level.getEntitiesOfClass(Mob.class, box)) {
         if (!mx.isRemoved()) {
            mx.discard();
         }
      }
   }

   private Mob spawnHusk(ServerPlayer p, double x, double y, double z, boolean isAlly) {
      Husk m = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
      m.setNoAi(true);
      m.setPersistenceRequired();
      m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
      m.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
      m.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
      m.setHealth(100.0F);
      m.snapTo(x, y, z, 180.0F, 0.0F);
      p.level().addFreshEntity(m);
      if (isAlly) {
         Scoreboard sb = p.level().getServer().getScoreboard();
         PlayerTeam team = sb.getPlayerTeam("qa_bloodthorn_ally");
         if (team == null) {
            team = sb.addPlayerTeam("qa_bloodthorn_ally");
            team.setAllowFriendlyFire(false);
         }

         sb.addPlayerToTeam(p.getScoreboardName(), team);
         sb.addPlayerToTeam(m.getStringUUID(), team);
      } else {
         Combat.claim(m, "road_mage_fire", 11, null);
      }

      this.spawned.add(m);
      return m;
   }

   private void startCast(ClientAudit.Script s, String name, Supplier<Vec3> aimPos) {
      s.action(
         name + "_ready",
         GAME,
         0.1F,
         (mc, a) -> server(
            mc,
            p -> {
               RelicService.set(
                  p,
                  RelicService.get(p)
                     .equip(Slot.SCROLL, "scroll_crimson_bloodthorn")
                     .startCooldown(Slot.SCROLL, p.level().getServer().overworld().getGameTime(), 0)
               );
               return null;
            }
         )
      );
      s.waitFor(
         name + "_idle",
         GAME,
         0.1F,
         20.0F,
         mc -> server(
            mc, p -> CloverCastService.casting(p) == null && RelicService.get(p).isReady(Slot.SCROLL, p.level().getServer().overworld().getGameTime())
         )
      );
      s.waitFor(name + "_aim", GAME, 0.0F, 8.0F, mc -> ShoulderAimScenario.aimAt(mc, aimPos.get(), this.aimStreak));
      s.action(name + "_press", GAME, 0.1F, (mc, a) -> ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL));
      s.waitForTicks(name + "_started", GAME, 0.0F, 20, 5.0F, mc -> server(mc, p -> {
         CloverCastService.Running running = CloverCastService.casting(p);
         if (running != null && running.slot() == Slot.SCROLL) {
            this.castStart = running.startTick();
            return true;
         } else {
            return false;
         }
      }));
   }

   private void stepTo(ClientAudit.Script s, String name, int targetAge) {
      s.action("step_" + name, GAME, 0.0F, (mc, a) -> server(mc, p -> {
         long left = this.castStart + targetAge - p.level().getServer().overworld().getGameTime();
         if (left > 0L) {
            run(p, "tick step " + left);
         }

         return null;
      }));
      s.waitForTicks("at_" + name, GAME, 0.0F, 40, 8.0F, mc -> this.age(mc) >= targetAge);
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ClientAudit.AnyScreen.class, 0.5F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_if_dead", ClientAudit.AnyScreen.class, 0.5F, (mc, a) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.waitFor("alive", GAME, 0.3F, 20.0F, mc -> mc.player.isAlive() && mc.gui.screen() == null);
      int[] cmd = new int[]{0};

      for (String c : new String[]{"tick unfreeze", "time set noon", "weather clear", "gamerule advance_time false", "gamemode adventure @p", "clear @p"}) {
         s.command("stage_" + cmd[0]++, GAME, 0.2F, c);
      }

      s.check("sounds_registered", GAME, 0.0F, mc -> {
         ArrayList<String> missing = new ArrayList<>();

         for (String sound : SOUNDS) {
            if (CloverSounds.move("road/" + sound) == null) {
               missing.add(sound);
            }
         }

         s.log("unregistered bloodthorn sounds: " + missing);
         return missing.isEmpty();
      });
      s.action("arena_teleport", GAME, 0.4F, (mc, a) -> server(mc, p -> {
         RelicSwitch.qaForceOff(false);
         ServerLevel level = p.level().getServer().overworld();
         this.floorY = level.getChunk(86, -81).getHeight(Types.MOTION_BLOCKING, 1380, -1288) + 1;
         this.resetArena(level);
         this.buildPlatform(level, 1383, -1278, 2);
         this.buildPlatform(level, 1377, -1277, 1);
         p.teleportTo(level, 1380.5, this.floorY, -1287.5, Set.of(), 0.0F, 8.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         p.resetFallDistance();
         p.getFoodData().setFoodLevel(6);
         p.setHealth(Math.min(25.0F, Math.max(4.0F, p.getMaxHealth() - 20.0F)));
         RelicService.set(p, RelicState.EMPTY.grant("scroll_crimson_bloodthorn", 6).equip(Slot.SCROLL, "scroll_crimson_bloodthorn"));
         return null;
      }));
      s.waitForTicks("arena_entities_loaded", GAME, 0.2F, 40, 10.0F, mc -> server(mc, p -> {
         ServerLevel level = p.level().getServer().overworld();

         for (int cx = 85; cx <= 87; cx++) {
            for (int cz = -81; cz <= -80; cz++) {
               if (!level.isPositionEntityTicking(new BlockPos((cx << 4) + 8, this.floorY, (cz << 4) + 8))) {
                  return false;
               }
            }
         }

         return true;
      }));
      s.action("arena_phase1", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         ServerLevel level = p.level().getServer().overworld();
         this.discardArenaMobs(level);
         this.foe1 = this.spawnHusk(p, 1380.5, this.floorY, -1278.5, false);
         this.foe2 = this.spawnHusk(p, 1383.5, this.floorY + 2, -1277.5, false);
         this.foe3 = this.spawnHusk(p, 1377.5, this.floorY + 1, -1276.5, false);
         this.farFoe = this.spawnHusk(p, 1387.5, this.floorY, -1278.5, false);
         this.ally = this.spawnHusk(p, 1381.1, this.floorY, -1278.5, true);
         return null;
      }));
      s.action("shoulder_cam", GAME, 0.0F, (mc, a) -> {
         CloverClientConfig.clearFramingPreview();
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      s.waitFor(
         "client_ready",
         GAME,
         0.3F,
         10.0F,
         mc -> RelicClientState.scrollCount("scroll_crimson_bloodthorn") == 6
            && "scroll_crimson_bloodthorn".equals(RelicClientState.equippedScroll())
            && mc.player.onGround()
      );
      s.action("switch_off", GAME, 0.0F, (mc, a) -> server(mc, p -> {
         RelicSwitch.qaForceOff(true);
         return null;
      }));
      s.action("switch_off_press", GAME, 0.1F, (mc, a) -> ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL));
      s.check("switch_off_refused", GAME, 0.3F, mc -> server(mc, p -> {
         boolean npcDenied = !CloverCastService.tryCastNpc(this.foe1, "scroll_crimson_bloodthorn", p::position);
         boolean playerIdle = CloverCastService.casting(p) == null && CrimsonBloodthornSpell.qa(p) == null;
         RelicSwitch.qaForceOff(false);
         return npcDenied && playerIdle;
      }));
      this.startCast(s, "cast1", () -> new Vec3(1380.5, this.floorY + 1.0, -1278.5));
      s.command("freeze1", GAME, 0.0F, "tick freeze");
      this.stepTo(s, "t14", 14);
      s.capture("bloodthorn_t014_veins_start", GAME, 0.05F);
      s.check("three_rings_real_ground", GAME, 0.0F, mc -> {
         CrimsonBloodthornSpell.QaView q = qa(mc);
         s.log("t14 qa=" + q);
         if (q != null && q.count() == 3 && !q.locked()) {
            boolean has0 = q.rings().stream().anyMatch(v -> Math.abs(v.y - this.floorY) < 0.05);
            boolean has2 = q.rings().stream().anyMatch(v -> Math.abs(v.y - (this.floorY + 2)) < 0.05);
            boolean has1 = q.rings().stream().anyMatch(v -> Math.abs(v.y - (this.floorY + 1)) < 0.05);
            return has0 && has1 && has2;
         } else {
            return false;
         }
      });
      this.stepTo(s, "t18", 18);
      s.capture("bloodthorn_t018_veins_full", GAME, 0.05F);
      this.stepTo(s, "t20", 20);
      s.capture("bloodthorn_t020_locked", GAME, 0.05F);
      s.check("locked_and_spent_at_20", GAME, 0.0F, mc -> {
         CrimsonBloodthornSpell.QaView q = qa(mc);
         int count = RelicClientState.scrollCount("scroll_crimson_bloodthorn");
         boolean onCd = server(mc, p -> !RelicService.get(p).isReady(Slot.SCROLL, p.level().getServer().overworld().getGameTime()));
         s.log("t20 qa=" + q + " scrolls=" + count + " onCd=" + onCd);
         return q != null && q.locked() && q.released() && !q.erupted() && count == 5 && onCd;
      });
      this.stepTo(s, "t31", 31);
      s.action("record_hp_before_erupt", GAME, 0.0F, (mc, a) -> this.hpBeforeErupt = server(mc, p -> p.getHealth()));
      this.stepTo(s, "t32", 32);
      s.capture("bloodthorn_t032_erupt_shoulder", GAME, 0.05F);
      s.check(
         "erupt_damage_and_heal",
         GAME,
         0.0F,
         mc -> server(
            mc,
            p -> {
               CrimsonBloodthornSpell.QaView q = CrimsonBloodthornSpell.qa(p);
               float casterNow = p.getHealth();
               float hp1 = this.foe1.getHealth();
               float hp2 = this.foe2.getHealth();
               float hp3 = this.foe3.getHealth();
               float hpFar = this.farFoe.getHealth();
               float hpAlly = this.ally.getHealth();
               double healed = casterNow - this.hpBeforeErupt;
               s.log(
                  String.format(
                     Locale.ROOT,
                     "t32 qa=%s foes=(%.1f,%.1f,%.1f) far=%.1f ally=%.1f caster=%.2f->%.2f (healed=%.2f)",
                     q,
                     hp1,
                     hp2,
                     hp3,
                     hpFar,
                     hpAlly,
                     this.hpBeforeErupt,
                     casterNow,
                     healed
                  )
               );
               return q != null
                  && q.erupted()
                  && q.hitMask() == 7
                  && Math.abs(hp1 - 88.0F) < 0.1F
                  && Math.abs(hp2 - 88.0F) < 0.1F
                  && Math.abs(hp3 - 88.0F) < 0.1F
                  && Math.abs(hpFar - 100.0F) < 0.01F
                  && Math.abs(hpAlly - 100.0F) < 0.01F
                  && Math.abs(q.totalDealt() - 36.0) < 0.1
                  && Math.abs(healed - 14.4) < 0.15;
            }
         )
      );
      this.stepTo(s, "t36", 36);
      s.capture("bloodthorn_t036_thorns_and_globs", GAME, 0.05F);
      this.stepTo(s, "t44", 44);
      s.capture("bloodthorn_t044_heal_stream", GAME, 0.05F);
      this.stepTo(s, "t76", 76);
      s.capture("bloodthorn_t076_melt", GAME, 0.05F);
      s.command("unfreeze1", GAME, 0.0F, "tick unfreeze");
      s.waitForTicks("cast1_over", GAME, 0.0F, 80, 10.0F, mc -> server(mc, p -> CloverCastService.casting(p) == null && CrimsonBloodthornSpell.qa(p) == null));
      s.action("setup_guarded", GAME, 0.2F, (mc, a) -> server(mc, p -> {
         ServerLevel level = p.level().getServer().overworld();
         this.discardArenaMobs(level);
         this.resetArena(level);
         p.setHealth(Math.min(25.0F, Math.max(5.0F, p.getMaxHealth() - 15.0F)));
         this.guardedFoe = this.spawnHusk(p, 1380.5, this.floorY, -1279.5, false);
         this.guardedFoe.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 600, 1, false, false));
         return null;
      }));
      this.startCast(s, "cast_guarded", () -> new Vec3(1380.5, this.floorY + 1.0, -1279.5));
      s.waitForTicks("guarded_erupted", GAME, 0.0F, 60, 10.0F, mc -> {
         CrimsonBloodthornSpell.QaView q = qa(mc);
         return q != null && q.erupted();
      });
      s.check("heal_scales_with_real_damage_dealt", GAME, 0.1F, mc -> {
         CrimsonBloodthornSpell.QaView q = qa(mc);
         double expectedHeal = CrimsonBloodthornRules.healFor(q != null ? q.totalDealt() : 0.0);
         s.log(String.format(Locale.ROOT, "guarded qa=%s expectedHeal=%.3f", q, expectedHeal));
         return q != null && q.count() == 1 && q.totalDealt() > 0.5 && q.totalDealt() < 11.0 && Math.abs(q.actualHeal() - expectedHeal) < 0.1;
      });
      s.waitForTicks(
         "guarded_over", GAME, 0.0F, 120, 10.0F, mc -> server(mc, p -> CloverCastService.casting(p) == null && CrimsonBloodthornSpell.qa(p) == null)
      );
      s.action("setup_ground", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         this.discardArenaMobs(p.level().getServer().overworld());
         p.setHealth(Math.min(25.0F, Math.max(10.0F, p.getMaxHealth() - 15.0F)));
         return null;
      }));
      this.startCast(s, "cast_ground", () -> new Vec3(1380.5, this.floorY, -1278.5));
      s.waitForTicks("ground_erupted", GAME, 0.0F, 60, 10.0F, mc -> {
         CrimsonBloodthornSpell.QaView q = qa(mc);
         return q != null && q.erupted();
      });
      s.check(
         "ground_cast_one_cluster_no_heal",
         GAME,
         0.1F,
         mc -> {
            CrimsonBloodthornSpell.QaView q = qa(mc);
            s.log("ground qa=" + q);
            return q != null
               && q.count() == 1
               && q.hitMask() == 0
               && q.totalDealt() == 0.0
               && q.actualHeal() == 0.0
               && Math.abs(q.rings().getFirst().y - this.floorY) < 0.05;
         }
      );
      s.capture("bloodthorn_ground_single", GAME, 0.05F);
      s.waitForTicks("ground_over", GAME, 0.0F, 120, 10.0F, mc -> server(mc, p -> CloverCastService.casting(p) == null && CrimsonBloodthornSpell.qa(p) == null));
      s.action("record_before_interrupt", GAME, 0.1F, (mc, a) -> this.scrollsBeforeInterrupt = RelicClientState.scrollCount("scroll_crimson_bloodthorn"));
      this.startCast(s, "cast_interrupt", () -> new Vec3(1380.5, this.floorY, -1278.5));
      s.waitForTicks("interrupt_at_10", GAME, 0.0F, 25, 4.0F, mc -> this.age(mc) >= 10L);
      s.check("pre_release_interrupt_clean", GAME, 0.1F, mc -> server(mc, p -> {
         boolean cancelled = CloverCastService.cancel(p);
         boolean gone = CrimsonBloodthornSpell.qa(p) == null;
         boolean ready = RelicService.get(p).isReady(Slot.SCROLL, p.level().getServer().overworld().getGameTime());
         int after = RelicService.get(p).count("scroll_crimson_bloodthorn");
         s.log("interrupt cancelled=" + cancelled + " gone=" + gone + " ready=" + ready + " scrolls=" + after + "/" + this.scrollsBeforeInterrupt);
         return cancelled && gone && ready && after == this.scrollsBeforeInterrupt;
      }));
      s.action("spawn_npc", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         p.setHealth(p.getMaxHealth());
         this.npcCaster = this.spawnHusk(p, 1380.5, this.floorY, -1277.5, false);
         return null;
      }));
      s.waitForTicks("npc_settled", GAME, 0.1F, 8, 3.0F, mc -> true);
      s.waitFor("npc_view_aim", GAME, 0.0F, 8.0F, mc -> ShoulderAimScenario.aimAt(mc, new Vec3(1380.5, this.floorY + 0.3, -1282.5), this.aimStreak));
      s.check("npc_cast_started", GAME, 0.0F, mc -> server(mc, p -> CloverCastService.tryCastNpc(this.npcCaster, "scroll_crimson_bloodthorn", p::position)));
      s.waitForTicks("npc_locked", GAME, 0.0F, 40, 6.0F, mc -> server(mc, p -> {
         CrimsonBloodthornSpell.QaView q = CrimsonBloodthornSpell.qa(this.npcCaster);
         return q != null && q.locked() && q.released();
      }));
      s.capture("bloodthorn_npc_tell_target", GAME, 0.05F);
      s.action("npc_removed", GAME, 0.0F, (mc, a) -> server(mc, p -> {
         this.npcCaster.discard();
         return null;
      }));
      s.waitForTicks("npc_cleaned_up", GAME, 0.0F, 12, 3.0F, mc -> server(mc, p -> CrimsonBloodthornSpell.qa(this.npcCaster) == null));
      this.startCast(s, "cast_death", () -> new Vec3(1380.5, this.floorY, -1278.5));
      s.waitForTicks("death_wait_locked", GAME, 0.0F, 40, 6.0F, mc -> {
         CrimsonBloodthornSpell.QaView q = qa(mc);
         return q != null && q.locked();
      });
      s.command("die", GAME, 0.0F, "kill @p");
      s.waitForTicks("death_cleaned_up", GAME, 0.2F, 15, 4.0F, mc -> qa(mc) == null);
      s.action("respawn", ClientAudit.AnyScreen.class, 0.5F, (mc, a) -> {
         if (mc.player != null && !mc.player.isAlive()) {
            mc.player.respawn();
         }
      });
      s.waitFor("alive_again", GAME, 0.3F, 20.0F, mc -> mc.player.isAlive() && mc.gui.screen() == null);
      s.action("cleanup", GAME, 0.2F, (mc, a) -> this.cleanup(mc));
      s.done(GAME, 0.2F);
   }

   @Override
   public void cleanup(Minecraft mc) {
      IntegratedServer server = mc.getSingleplayerServer();
      if (server != null) {
         server.execute(() -> {
            RelicSwitch.qaForceOff(false);
            this.discardArenaMobs(server.overworld());
            Scoreboard sb = server.getScoreboard();
            PlayerTeam team = sb.getPlayerTeam("qa_bloodthorn_ally");
            if (team != null) {
               sb.removePlayerTeam(team);
            }

            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "tick unfreeze");
         });
      }
   }
}
