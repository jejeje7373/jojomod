package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ClientTells;
import com.blockclover.client.magic.ClientMagnaDash;
import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.combat.CloverMagnaStatus;
import com.blockclover.combat.TellPayload;
import com.blockclover.combat.Tells;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.skill.CloverSkills;
import com.blockclover.stats.CloverMana;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class MagnaDashQaCases {
   static final List<Integer> CAPTURES = List.of(6, 7, 8, 10, 13, 30, 73, 75, 78, 81, 84, 100, 325);
   private static final double TRAVEL = 5.0;
   private static final double TOL = 0.15;
   private final List<String> issues = Collections.synchronizedList(new ArrayList<>());
   private final List<String> notes = Collections.synchronizedList(new ArrayList<>());
   private final Map<BlockPos, BlockState> saved = new HashMap<>();
   private final List<LivingEntity> mobs = new ArrayList<>();
   private Vec3 start = Vec3.ZERO;
   private Vec3 targetPos0 = Vec3.ZERO;
   private double targetHp0;
   private double crashLost = -1.0;
   private double mana0;
   private double airY;
   private double airDrift;
   private double airClientDrift;
   private int airClientSamples;
   private long crashBurnAt = -1L;
   private boolean crashSeen;
   private boolean blastSeen;
   private volatile boolean ringCheck;
   @Nullable
   private LivingEntity trail;
   @Nullable
   private LivingEntity near;
   @Nullable
   private LivingEntity far;
   @Nullable
   private double[] border;

   void begin(ServerPlayer player, LivingEntity target) {
      this.issues.clear();
      this.notes.clear();
      this.start = player.position();
      this.targetHp0 = target.getHealth();
      this.targetPos0 = target.position();
      this.crashLost = -1.0;
      this.crashBurnAt = -1L;
      this.crashSeen = this.blastSeen = this.ringCheck = false;
      this.trail = this.near = this.far = null;
   }

   List<String> issues() {
      return this.issues;
   }

   String notes() {
      return String.join(" ", this.notes);
   }

   void tick(ServerPlayer player, LivingEntity target, long t) {
      CloverMagnaCombat.QaMetrics m = CloverMagnaCombat.qaMetrics(player);
      ServerLevel level = player.level();
      if (t <= 20L && !this.crashSeen && m.crashAge() >= 0) {
         this.crashSeen = true;
         this.crashLost = this.targetHp0 - target.getHealth();
         double gap = flat(player.position(), target.position());
         double contact = target.getBbWidth() * 0.5 + CloverMagnaKit.crashReach() - CloverMagnaKit.bodyRadius();
         this.expect("crash".equals(m.dashEndReason()), "crash reason=" + m.dashEndReason());
         this.expect(near(this.crashLost, 3.0, 0.15), "crash dmg=" + f(this.crashLost));
         this.expect(Math.abs(gap - contact) <= 0.05, "crash stop gap=" + f(gap) + " contact=" + f(contact));
         this.crashBurnAt = t + 1L;
         this.notes.add("crash t" + m.crashAge() + " dmg=" + f(this.crashLost) + " gap=" + f(gap) + ";");
      }

      if (t == this.crashBurnAt) {
         this.expect(burn(target) == 1, "crash burn=" + burn(target));
      }

      if (t <= 20L && !this.blastSeen && m.blastAge() >= 0) {
         this.blastSeen = true;
         double lost = this.targetHp0 - target.getHealth() - Math.max(0.0, this.crashLost);
         Vec3 b = m.blastPos();
         double push = flat(target.position(), this.targetPos0);
         this.expect(m.blastAge() == 13, "blast age=" + m.blastAge());
         this.expect(b != null && Math.abs(b.y - this.start.y) < 0.02 && flat(b, player.position()) < 0.05, "blast at " + b + " player=" + player.position());
         this.expect(near(lost, 2.5, 0.15), "blast dmg on crashed target=" + f(lost));
         this.expect(burn(target) == 2, "blast burn=" + burn(target));
         this.expect(push < 0.05, "crash/blast push=" + f(push));
         this.notes.add("blast t" + m.blastAge() + " dmg=" + f(lost) + " push=" + f(push) + ";");
      }

      if (t == 6L) {
         TellPayload tell = Tells.active(player);
         this.expect(tell != null && near(tell.shape().radius(), 2.0, 0.01), "server ring at t6=" + (tell == null ? "none" : f(tell.shape().radius())));
         this.ringCheck = true;
      }

      if (t == 7L) {
         this.ringCheck = false;
      }

      if (t == 15L) {
         this.trail = this.dummy(level, this.start.add(0.0, 0.0, 1.5), 1.0);
      }

      if (this.trail != null && (t == 17L || t == 33L || t == 40L || t == 62L)) {
         int want = t < 36L ? 1 : 2;
         this.expect(burn(this.trail) == want, "trail burn t" + t + "=" + burn(this.trail) + " want " + want);
         if (t == 62L) {
            this.notes.add("trail burn t17/40/62 ok=" + (burn(this.trail) == 2) + ";");
         }
      }

      if (t == 64L) {
         if (!this.crashSeen) {
            this.expect(false, "no crash");
         }

         if (!this.blastSeen) {
            this.expect(false, "no blast");
         }
      }

      if (t == 70L) {
         this.reset(player, target);
         this.near = this.dummy(level, this.start.add(0.0, 0.0, 6.8), 1.0);
         this.far = this.dummy(level, this.start.add(0.0, 0.0, 7.7), 1.0);
         target.snapTo(this.start.x - 3.6, this.start.y, this.start.z + 9.0, 180.0F, 0.0F);
         this.mana0 = CloverMana.current(player);
         this.expect(MagnaSkillQaDriver.castStep(player), "open dash refused");
      }

      if (t == 71L) {
         double spent = this.mana0 - CloverMana.current(player);
         this.expect(near(spent, 8.0, 0.1), "mana spent=" + f(spent));
         this.notes.add("mana=" + f(spent));
      }

      if (t == 75L) {
         int cd = CloverSkills.cooldownLeft(player, "magna_cinder_step");
         this.expect(cd >= 230 && cd <= 240, "cooldown at t5=" + cd);
         this.notes.add("cd@t5=" + cd);
      }

      if (t == 85L && this.near != null && this.far != null) {
         Vec3 b = m.blastPos();
         double in = 200.0 - this.near.getHealth();
         double out = 200.0 - this.far.getHealth();
         this.expect(
            m.blastAge() == 13 && b != null && Math.abs(b.y - this.start.y) < 0.02 && flat(b, player.position()) < 0.05,
            "open blast t" + m.blastAge() + " at " + b
         );
         this.expect(near(in, 2.5, 0.15) && burn(this.near) == 1, "blast r1.8 dmg=" + f(in) + " burn=" + burn(this.near));
         this.expect(out < 0.01 && burn(this.far) == 0, "blast r2.7 dmg=" + f(out));
         this.notes.add("blast r1.8=" + f(in) + " r2.7=" + f(out) + ";");
      }

      if (t == 88L) {
         this.expect("done".equals(m.dashEndReason()) && near(m.dashMoved(), 5.0, 0.15), "open dash " + m.dashEndReason() + " moved=" + f(m.dashMoved()));
         this.notes.add("moved=" + f(m.dashMoved()) + ";");
      }

      if (t == 105L) {
         this.reset(player, target);
         this.expect(MagnaSkillQaDriver.castStep(player), "aim dash refused");
      }

      if (t == 106L) {
         look(player, 40.0F);
      }

      if (t == 111L) {
         look(player, -40.0F);
      }

      if (t == 123L) {
         double heading = yaw(m.dashDirX(), m.dashDirZ());
         Vec3 from = m.dashStart() != null ? m.dashStart() : this.start;
         double went = yaw(player.getX() - from.x, player.getZ() - from.z);
         this.expect(
            Math.abs(heading - 40.0) <= 8.0 && Math.abs(went - heading) <= 3.0,
            "aim heading=" + f(heading) + " went=" + f(went) + " (look 40 at t1, -40 at t6)"
         );
         this.notes.add("aim heading=" + f(heading) + ";");
         look(player, 0.0F);
      }

      if (t == 130L) {
         this.reset(player, target);
         player.teleportTo(level, this.start.x, this.start.y + 6.0, this.start.z, Set.of(), 0.0F, 0.0F, true);
         player.setOnGround(false);
         this.expect(CloverSkills.tryCastSkillMove(player, "magna_cinder_step"), "air dash refused");
      }

      if (t == 131L) {
         this.expect(m.airDashUsed(), "air dash not marked as used");
      }

      if (t == 134L) {
         this.airY = player.getY();
         this.airDrift = this.airClientDrift = 0.0;
         this.airClientSamples = 0;
      }

      if (t > 134L && t <= 142L) {
         this.airDrift = Math.max(this.airDrift, Math.abs(player.getY() - this.airY));
         LocalPlayer own = Minecraft.getInstance().player;
         long clientNow = own == null ? 0L : own.level().getGameTime();
         ClientMagnaDash.Run run = own == null ? null : ClientMagnaDash.active(own.getId(), clientNow);
         long clientAge = run == null ? -1L : clientNow - run.startTick;
         if (clientAge >= 5L && clientAge <= 12L) {
            this.airClientDrift = Math.max(this.airClientDrift, Math.abs(own.getY() - this.airY));
            this.airClientSamples++;
         }
      }

      if (t == 142L) {
         this.expect(
            this.airDrift < 0.02 && this.airClientDrift < 0.05 && this.airClientSamples >= 4,
            "air flight height drift t5-t12 server="
               + f(this.airDrift)
               + " client="
               + f(this.airClientDrift)
               + " ("
               + this.airClientSamples
               + " client samples)"
         );
         this.notes
            .add(
               "air hold server="
                  + String.format(Locale.ROOT, "%.3f", this.airDrift)
                  + " client="
                  + String.format(Locale.ROOT, "%.3f", this.airClientDrift)
                  + ";"
            );
      }

      if (t == 150L) {
         this.expect(!player.onGround() && m.airDashUsed(), "second air try: onGround=" + player.onGround() + " airDashUsed=" + m.airDashUsed());
         MagnaSkillQaDriver.clearCooldowns(player);
         CloverMana.fill(player);
         this.expect(!CloverSkills.tryCastSkillMove(player, "magna_cinder_step"), "second air dash accepted");
      }

      if (t == 175L) {
         this.expect(player.onGround(), "not landed at t45 of the air case");
         MagnaSkillQaDriver.clearCooldowns(player);
         CloverMana.fill(player);
         this.expect(MagnaSkillQaDriver.castStep(player), "dash after landing refused");
         this.notes.add("air once ok;");
      }

      if (t == 200L) {
         this.reset(player, target);
         BlockPos feet = BlockPos.containing(this.start);

         for (int dx = -1; dx <= 1; dx++) {
            for (int dz = 2; dz <= 8; dz++) {
               this.set(level, feet.offset(dx, 0, dz), Blocks.STONE.defaultBlockState());
            }
         }

         this.expect(MagnaSkillQaDriver.castStep(player), "step dash refused");
      }

      if (t == 218L) {
         double dy = player.getY() - this.start.y;
         this.expect(
            near(dy, 1.0, 0.05) && m.dashMoved() >= 4.5 && "done".equals(m.dashEndReason()),
            "step dy=" + f(dy) + " moved=" + f(m.dashMoved()) + " " + m.dashEndReason()
         );
         this.notes.add("step dy=" + f(dy) + " moved=" + f(m.dashMoved()) + ";");
      }

      if (t == 225L) {
         this.reset(player, target);
         BlockPos feet = BlockPos.containing(this.start);

         for (int dx = -1; dx <= 1; dx++) {
            for (int dz = 2; dz <= 3; dz++) {
               for (int dy = 1; dy <= 3; dy++) {
                  this.set(level, feet.offset(dx, -dy, dz), Blocks.AIR.defaultBlockState());
               }
            }
         }

         this.expect(MagnaSkillQaDriver.castStep(player), "gap dash refused");
      }

      if (t == 243L) {
         double dy = player.getY() - this.start.y;
         this.expect(
            "done".equals(m.dashEndReason()) && near(m.dashMoved(), 5.0, 0.15) && Math.abs(dy) < 0.05,
            "gap " + m.dashEndReason() + " moved=" + f(m.dashMoved()) + " dy=" + f(dy)
         );
         this.notes.add("gap moved=" + f(m.dashMoved()) + ";");
      }

      if (t == 250L) {
         this.reset(player, target);
         BlockPos feet = BlockPos.containing(this.start);

         for (int dx = -2; dx <= 2; dx++) {
            for (int dy = 0; dy <= 2; dy++) {
               this.set(level, feet.offset(dx, dy, 3), Blocks.STONE.defaultBlockState());
            }
         }

         this.expect(MagnaSkillQaDriver.castStep(player), "wall dash refused");
      }

      if (t == 268L) {
         this.stopCase(player, m, "wall", BlockPos.containing(this.start).getZ() + 3);
      }

      if (t == 275L) {
         this.reset(player, target);
         WorldBorder wb = level.getWorldBorder();
         this.border = new double[]{wb.getCenterX(), wb.getCenterZ(), wb.getSize()};
         wb.setCenter(this.start.x, this.start.z);
         wb.setSize(6.0);
         this.expect(MagnaSkillQaDriver.castStep(player), "edge dash refused");
      }

      if (t == 293L) {
         this.stopCase(player, m, "wall".equals(m.dashEndReason()) ? "wall" : "edge", this.start.z + 3.0);
         this.restoreBorder(level);
      }

      if (t == 300L) {
         this.reset(player, target);
         BlockPos feet = BlockPos.containing(this.start);

         for (int dx = -1; dx <= 1; dx++) {
            this.set(level, feet.offset(dx, 0, 3), Blocks.LAVA.defaultBlockState());
         }

         this.expect(MagnaSkillQaDriver.castStep(player), "lava dash refused");
      }

      if (t == 318L) {
         this.stopCase(player, m, "lava", BlockPos.containing(this.start).getZ() + 3);
         this.cleanup(level);
      }
   }

   void onCaptureFrame(Minecraft mc) {
      if (this.ringCheck && mc.player != null && mc.level != null && ClientTells.auditWarning(mc.player.getId(), mc.level.getGameTime())) {
         this.expect(false, "caster client shows his own blast ring");
      }
   }

   void cleanup(ServerLevel level) {
      this.saved.forEach(level::setBlockAndUpdate);
      this.saved.clear();
      this.mobs.forEach(e -> {
         if (e.isAlive()) {
            e.discard();
         }
      });
      this.mobs.clear();
      this.restoreBorder(level);
   }

   private void stopCase(ServerPlayer player, CloverMagnaCombat.QaMetrics m, String reason, double faceZ) {
      this.expect(
         reason.equals(m.dashEndReason()) && m.dashMoved() < 3.0 && player.getZ() + 0.3 <= faceZ + 0.01,
         reason + " stop " + m.dashEndReason() + " moved=" + f(m.dashMoved()) + " z=" + f(player.getZ() - this.start.z)
      );
      this.notes.add(reason + " stop " + f(m.dashMoved()) + ";");
   }

   private void restoreBorder(ServerLevel level) {
      if (this.border != null) {
         WorldBorder wb = level.getWorldBorder();
         wb.setCenter(this.border[0], this.border[1]);
         wb.setSize(this.border[2]);
         this.border = null;
      }
   }

   private void reset(ServerPlayer player, LivingEntity target) {
      ServerLevel level = player.level();
      this.cleanup(level);
      CloverCastService.cancel(player);
      CloverMagnaCombat.resetForQa(player);
      CloverMagnaCombat.resetForQa(target);
      MagnaSkillQaDriver.clearCooldowns(player);
      CloverMana.fill(player);
      player.clearFire();
      player.setSprinting(false);
      player.setDeltaMovement(Vec3.ZERO);
      player.setLastClientInput(Input.EMPTY);
      player.teleportTo(level, this.start.x, this.start.y, this.start.z, Set.of(), 0.0F, 0.0F, true);
      player.setOnGround(true);
      look(player, 0.0F);
      target.snapTo(this.start.x + 8.0, this.start.y, this.start.z - 6.0, 180.0F, 0.0F);
   }

   private static void look(ServerPlayer player, float yaw) {
      player.setYRot(yaw);
      player.setYHeadRot(yaw);
      player.setXRot(0.0F);
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> {
         if (mc.player != null) {
            mc.player.setYRot(yaw);
            mc.player.setYHeadRot(yaw);
            mc.player.setXRot(0.0F);
         }
      });
   }

   private LivingEntity dummy(ServerLevel level, Vec3 at, double kbResist) {
      Husk mob = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
      if (mob == null) {
         throw new IllegalStateException("husk");
      } else {
         mob.setNoAi(true);
         mob.setPersistenceRequired();
         AttributeInstance maxHp = mob.getAttribute(Attributes.MAX_HEALTH);
         if (maxHp != null) {
            maxHp.setBaseValue(200.0);
         }

         AttributeInstance kb = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
         if (kb != null) {
            kb.setBaseValue(kbResist);
         }

         mob.setHealth(200.0F);
         mob.snapTo(at.x, at.y, at.z, 180.0F, 0.0F);
         level.addFreshEntity(mob);
         this.mobs.add(mob);
         return mob;
      }
   }

   private void set(ServerLevel level, BlockPos pos, BlockState state) {
      this.saved.putIfAbsent(pos.immutable(), level.getBlockState(pos));
      level.setBlockAndUpdate(pos, state);
   }

   private void expect(boolean ok, String what) {
      if (!ok) {
         this.issues.add(what);
      }
   }

   private static int burn(LivingEntity e) {
      return CloverMagnaStatus.of(e).burnStacks();
   }

   private static double yaw(double x, double z) {
      return Math.toDegrees(Math.atan2(-x, z));
   }

   private static double flat(Vec3 a, Vec3 b) {
      return Math.hypot(a.x - b.x, a.z - b.z);
   }

   private static boolean near(double v, double want, double tol) {
      return Math.abs(v - want) <= tol;
   }

   private static String f(double v) {
      return String.format(Locale.ROOT, "%.2f", v);
   }
}
