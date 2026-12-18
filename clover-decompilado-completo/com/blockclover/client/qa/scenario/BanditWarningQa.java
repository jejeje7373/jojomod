package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.combat.ClientTells;
import com.blockclover.client.magic.book.NpcBooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.BanditMagic;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.TellPayload;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.combat.ai.FighterDef;
import com.blockclover.combat.ai.FighterDefs;
import com.blockclover.combat.ai.FootworkRules;
import com.blockclover.combat.ai.MagicPool;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.combat.magic.BanditRoll;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboDef;
import com.blockclover.npc.CloverFighter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class BanditWarningQa implements ClientQaScenario {
   private static final Class<?> WORLD = ClientAudit.AnyScreen.class;
   private static BanditWarningQa active;
   private List<Mob> pack = List.of();
   private final Set<Integer> photographed = new HashSet<>();
   private final List<String> changes = new ArrayList<>();
   private final HashMap<Integer, String> lockDetails = new HashMap<>();
   private final Consumer<Post> listener = this::sample;
   private long first = -1L;
   private long last = -1L;
   private int samples;
   private int maximum;
   private int quiet;
   private String previous;
   private volatile BanditWarningQa.Frame frame;
   private CameraType camera;
   private GameType mode;
   private int fov;
   private boolean hidden;
   private Vec3 site;
   private MobEffectInstance previousResistance;
   private ServerPlayer defender;
   private Mob replay;
   private final List<TellPayload> locks = new ArrayList<>();
   private final List<String> angles = new ArrayList<>();
   private final List<Long> hits = new ArrayList<>();
   private int captureSwing;
   private boolean interrupt;
   private Vec3 defenderMark;
   private long dodgeStart = -1L;
   private int heldSamples;
   private boolean reserved;
   private boolean continuous;
   private boolean aimedAtLock;
   private final Consumer<net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post> damage = e -> {
      if (this.replay != null && e.getEntity() == this.defender && e.getSource().getEntity() == this.replay && e.getInflictedDamage() > 0.0F) {
         this.hits.add(this.defender.level().getGameTime());
      }
   };

   @Override
   public String description() {
      return "Four rolled bandits, native cone lock and chained warning/cancellation";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("warning_world", WORLD, 0.0F, 60.0F, mc -> mc.player != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null);
      this.plates(s);
      s.done(WORLD, 0.0F);
   }

   @Override
   public void cleanup(Minecraft mc) {
      try {
         cleanupActive(mc);
      } catch (Exception var3) {
         throw new IllegalStateException("Warning fixture cleanup", var3);
      }
   }

   static void checkCovers(ClientAudit.Script s, String name, List<Mob> members) {
      List<String> covers = members.stream().map(m -> BanditMagic.roll(m).cover()).toList();
      HageQa.result(
         s,
         name,
         MagicPool.released().covers().containsAll(covers) && new HashSet<>(covers).size() == covers.size(),
         members.stream().map(m -> m.getUUID() + "=" + BanditMagic.roll(m)).toList().toString()
      );
   }

   static void append(ClientAudit.Script script) {
      new BanditWarningQa().plates(script);
   }

   private void plates(ClientAudit.Script s) {
      s.action("four_warning_field", WORLD, 0.0F, (mc, audit) -> {
         active = this;
         this.camera = mc.options.getCameraType();
         this.fov = (Integer)mc.options.fov().get();
         this.hidden = mc.gui.hud.isHidden();
         HageQa.onServer(mc, p -> {
            ServerLevel level = p.level().getServer().overworld();
            int x = 944;
            int z = 1008;
            level.getChunk(x >> 4, z >> 4);
            this.site = new Vec3(x + 0.5, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5);
            this.mode = p.gameMode.getGameModeForPlayer();
            p.setGameMode(GameType.SURVIVAL);
            p.teleportTo(level, this.site.x, this.site.y, this.site.z, Set.of(), 180.0F, 0.0F, true);
            MobEffectInstance resistance = p.getEffect(MobEffects.RESISTANCE);
            if (resistance != null) {
               this.previousResistance = new MobEffectInstance(resistance);
            }

            p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 7200, 4, false, false));
            p.setHealth(p.getMaxHealth());
            level.getServer().tickRateManager().setFrozen(false);
            return null;
         });
      });
      s.waitFor(
         "four_warning_field_loaded",
         WORLD,
         0.2F,
         25.0F,
         mc -> mc.player != null
            && mc.gui.screen() == null
            && mc.player.position().distanceTo(this.site) < 1.0
            && mc.level.hasChunkAt(mc.player.blockPosition())
      );
      s.action(
         "four_warning_pack",
         WORLD,
         0.0F,
         (mc, audit) -> {
            CloverTaskCamera.setQaAllowFirstPerson(true);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.fov().set(53);
            if (!mc.gui.hud.isHidden()) {
               mc.gui.hud.toggle();
            }

            NeoForge.EVENT_BUS.addListener(Post.class, this.listener);
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, this.damage);
            HageQa.onServer(
               mc,
               p -> {
                  this.defender = p;
                  String shared = "qa_bandit_warning_" + p.getUUID();
                  this.pack = FighterKits.spawnGroup(p.level(), "bandit", 4, 5, this.site.add(0.0, 0.0, 6.5), 180.0F, p.getUUID(), shared, false, p, 40.0);
                  List<BanditRoll> rolls = this.pack.stream().map(BanditMagic::roll).toList();
                  HageQa.result(
                     audit,
                     "four_warning_members",
                     this.pack.size() == 4
                        && this.pack.stream().allMatch(m -> Combat.claimOf(m).groupId().equals(shared) && p.getUUID().equals(FighterKits.targetId(m)))
                        && rolls.stream().allMatch(r -> r.present())
                        && rolls.stream().map(r -> r.element()).distinct().count() == 4L,
                     "group=" + shared + " members=" + this.pack.stream().map(m -> m.getId() + "=" + BanditMagic.roll(m)).toList()
                  );
                  checkCovers(audit, "four_warning_distinct_common_covers", this.pack);
                  return null;
               }
            );
         }
      );

      for (int i = 1; i <= 3; i++) {
         String name = "bandit_four_warning_" + i;
         s.waitFor(
            name + "_unique",
            WORLD,
            0.0F,
            100.0F,
            mc -> this.frame != null && this.pack.size() == 4 && this.pack.stream().allMatch(m -> mc.level.getEntity(m.getId()) != null)
         );
         s.action(name + "_lens", WORLD, 0.0F, (mc, audit) -> this.compose(mc));
         s.waitFor(name + "_client", WORLD, 0.15F, 6.0F, mc -> this.visible(mc));
         s.action(
            name + "_witness",
            WORLD,
            0.0F,
            (mc, audit) -> {
               BanditWarningQa.Frame f = this.frame;
               HageQa.result(
                  audit,
                  name,
                  this.visible(mc),
                  "tick="
                     + f.tick
                     + " caster="
                     + f.caster
                     + " element="
                     + f.element
                     + " move="
                     + f.move
                     + " shape="
                     + f.tell.shape().kind()
                     + " age="
                     + (f.tick - f.tell.startTick())
                     + "/"
                     + f.tell.ticks()
                     + " hold="
                     + f.tell.holdTicks()
                     + " clientTick="
                     + mc.level.getGameTime()
                     + " "
                     + this.lockDetails.get(f.caster)
                     + " defenderAtCapture="
                     + this.defender.position()
                     + " projected="
                     + this.pack
                        .stream()
                        .map(m -> m.getId() + "=" + mc.gameRenderer.projectPointToScreen(mc.level.getEntity(m.getId()).getEyePosition()))
                        .toList()
               );
            }
         );
         s.capture(name, WORLD, 0.0F);
         if (i < 3) {
            s.action(name + "_resume", WORLD, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
               this.frame = null;
               p.level().getServer().tickRateManager().setFrozen(false);
               return null;
            }));
         }
      }

      s.action(
         "four_warning_interval",
         WORLD,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               HageQa.result(
                  audit,
                  "four_warning_every_tick",
                  this.samples == this.last - this.first + 1L && this.maximum == 1 && this.photographed.size() == 3,
                  "ticks="
                     + this.first
                     + ".."
                     + this.last
                     + " sampled="
                     + this.samples
                     + " quiet="
                     + this.quiet
                     + " peak="
                     + this.maximum
                     + " changes (tick=active caster ids, until next change)="
                     + this.changes
               );
               return null;
            }
         )
      );

      for (int ix = 0; ix < 4; ix++) {
         this.cover(s, ix);
      }

      this.replay(s);
      s.action("four_warning_restore", WORLD, 0.0F, (mc, audit) -> cleanupActive(mc));
   }

   private void sample(Post event) {
      if (this.pack.size() == 4 && this.frame == null) {
         long now = this.pack.getFirst().level().getGameTime();
         if (now != this.last) {
            if (this.replay != null) {
               this.last = now;
               this.sampleReplay(event, now);
            } else {
               if (this.first < 0L) {
                  this.first = now;
               }

               this.last = now;
               this.samples++;
               List<Integer> owners = new ArrayList<>(4);
               BanditWarningQa.Frame candidate = null;

               for (Mob m : this.pack) {
                  TellPayload tell = Tells.active(m);
                  if (tell != null) {
                     owners.add(m.getId());
                     long age = now - tell.startTick();
                     if (age == 0L) {
                        TellShape shape = tell.shape();
                        this.lockDetails
                           .put(
                              m.getId(),
                              "target="
                                 + FighterKits.targetId(m)
                                 + " defenderAtLock="
                                 + this.defender.position()
                                 + " origin="
                                 + shape.origin()
                                 + " lockedYaw="
                                 + shape.yaw()
                                 + " playerYawAtLock="
                                 + FootworkRules.yaw(shape.origin(), this.defender.position())
                           );
                     }

                     if (!this.photographed.contains(m.getId()) && age >= Math.max(2, tell.ticks() / 2) && Tells.left(m) >= 2) {
                        String move = tell.authored() != null ? tell.authored().moveId() : brain(m).kit().option();
                        candidate = new BanditWarningQa.Frame(now, m.getId(), BanditMagic.roll(m).element(), move, tell);
                     }
                  }
               }

               String ids = owners.toString();
               if (!ids.equals(this.previous)) {
                  this.changes.add(now + "=" + ids);
               }

               this.previous = ids;
               if (owners.isEmpty()) {
                  this.quiet++;
               }

               this.maximum = Math.max(this.maximum, owners.size());
               if (candidate != null && owners.size() == 1) {
                  this.photographed.add(candidate.caster);
                  event.getServer().tickRateManager().setFrozen(true);
                  this.frame = candidate;
               }
            }
         }
      }
   }

   private static McBrain brain(Mob mob) {
      return (McBrain)((CloverFighter)mob).brain();
   }

   private void cover(ClientAudit.Script s, int index) {
      String name = "four_bandit_cover_" + (index + 1);
      s.action(name + "_wide", WORLD, 0.0F, (mc, a) -> {
         mc.options.fov().set(53);
         this.compose(mc);
      });
      s.waitFor(name + "_board", WORLD, 0.15F, 8.0F, mc -> NpcBooks.coverFrame(this.pack.get(index).getId()) != null);
      s.action(
         name + "_front",
         WORLD,
         0.0F,
         (mc, a) -> {
            Mob mob = this.pack.get(index);
            NpcBooks.CoverFrame board = NpcBooks.coverFrame(mob.getId());
            NpcBooks.Sample sample = NpcBooks.sample(mob.getId());
            BanditRoll roll = BanditMagic.roll(mob);
            HageQa.result(
               a,
               name + "_same_mage",
               sample != null && roll.cover().equals(sample.edition()),
               "uuid="
                  + mob.getUUID()
                  + " entity="
                  + mob.getId()
                  + " element="
                  + roll.element()
                  + " cover="
                  + roll.cover()
                  + " tick="
                  + this.frame.tick
                  + " front="
                  + board.center()
            );
            mc.options.fov().set(35);
            place(mc, board.center().add(board.normal().scale(1.13)).add(0.0, 0.16, 0.0), board.center());
         }
      );
      s.capture(name, WORLD, 0.25F);
      s.action(name + "_reset_fov", WORLD, 0.0F, (mc, a) -> mc.options.fov().set(53));
   }

   private void replay(ClientAudit.Script s) {
      for (String trial : List.of("ice_contact", "ice_dodge", "fire_string", "fire_flinch")) {
         String element = trial.startsWith("ice") ? "ice" : "fire";
         s.action(trial + "_native_string", WORLD, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
            this.prepareReplay(p, element);
            this.captureSwing = trial.equals("fire_string") ? 2 : (trial.equals("ice_contact") ? 1 : -1);
            return null;
         }));
         if (trial.equals("fire_string")) {
            this.photograph(s, "fire_combo_second_warning");
            s.action("fire_resume_second", WORLD, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
               this.captureSwing = 3;
               this.resume(p);
               return null;
            }));
            this.photograph(s, "fire_combo_third_before_interrupt");
         } else {
            this.photograph(s, trial + "_warning");
         }

         s.action(
            trial + "_release",
            WORLD,
            0.0F,
            (mc, audit) -> HageQa.onServer(
               mc,
               p -> {
                  this.captureSwing = 0;
                  if (trial.equals("ice_dodge")) {
                     this.dodgeStart = p.level().getGameTime();
                     this.captureSwing = -2;
                  }

                  if (trial.startsWith("fire")) {
                     this.interrupt = true;
                     FighterKits.interruptAttack(this.replay);
                     this.replay.setNoAi(true);
                     HageQa.result(
                        audit,
                        trial + "_interrupt_drops_authority",
                        Tells.active(this.replay) == null,
                        "at=" + p.level().getGameTime() + " cancelled=" + this.locks.getFirst()
                     );
                  }

                  this.resume(p);
                  return null;
               }
            )
         );
         if (trial.equals("ice_dodge")) {
            s.waitFor("walking_outside_locked_cone", WORLD, 0.0F, 8.0F, mc -> this.frame != null && this.visible(mc));
            s.action(
               "ice_dodge_measured_strafe",
               WORLD,
               0.0F,
               (mc, audit) -> HageQa.onServer(
                  mc,
                  p -> {
                     HageQa.result(
                        audit,
                        "ice_dodge_outside",
                        !this.locks.getFirst().shape().hits(p.getBoundingBox()),
                        "tick="
                           + this.frame.tick
                           + " walkingTicks="
                           + (this.frame.tick - this.dodgeStart)
                           + " origin="
                           + this.site
                           + " defender="
                           + p.position()
                           + " blocks="
                           + p.position().distanceTo(this.site)
                     );
                     return null;
                  }
               )
            );
            s.capture("ice_walking_dodge_before_contact", WORLD, 0.12F);
            s.action("ice_dodge_resume", WORLD, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
               this.captureSwing = 0;
               this.resume(p);
               return null;
            }));
         }

         s.waitFor(trial + "_through_impact", WORLD, 0.0F, 15.0F, mc -> server(mc, p -> {
            TellPayload lock = this.locks.getFirst();
            return p.level().getGameTime() >= (trial.equals("ice_contact") ? this.strikeTick(0) : lock.startTick() + lock.duration() + 2L);
         }));
         s.action(
            trial + "_damage",
            WORLD,
            0.0F,
            (mc, audit) -> HageQa.onServer(
               mc,
               p -> {
                  boolean damageMatches = switch (trial) {
                     case "ice_contact" -> this.correctHit(0);
                     case "fire_string" -> this.hits.size() == 2 && this.correctHit(0) && this.correctHit(1);
                     default -> this.hits.isEmpty();
                  };
                  HageQa.result(
                     audit,
                     trial + "_resolved",
                     this.locks.size() == 1 && this.reserved && this.continuous && this.aimedAtLock && damageMatches,
                     "lock="
                        + this.angles.getFirst()
                        + " samplesWithTell="
                        + this.heldSamples
                        + " firstExpected="
                        + this.strikeTick(0)
                        + " secondExpected="
                        + this.strikeTick(1)
                        + " thirdExpected="
                        + this.strikeTick(2)
                        + " positiveDamageTicks="
                        + this.hits
                        + " reserved="
                        + this.reserved
                        + " fixedShape="
                        + this.continuous
                  );
                  return null;
               }
            )
         );
         if (!trial.equals("ice_contact")) {
            s.waitFor(trial + "_client_clear", WORLD, 0.0F, 5.0F, mc -> !ClientTells.auditWarning(this.replay.getId(), mc.level.getGameTime()));
            s.capture(trial + "_cleared", WORLD, 0.0F);
         }
      }
   }

   private long strikeTick(int step) {
      CloverComboDef combo = CloverComboDef.get("fighter_brawl");
      TellPayload lock = this.locks.getFirst();
      long clip = lock.startTick() + lock.ticks() - combo.steps().getFirst().hits()[0];

      for (int i = 0; i < step; i++) {
         clip += combo.steps().get(i).chain();
      }

      return clip + combo.steps().get(step).hits()[0];
   }

   private static boolean server(Minecraft mc, Predicate<ServerPlayer> check) {
      try {
         return HageQa.onServer(mc, check::test);
      } catch (Exception var3) {
         throw new IllegalStateException("Reading live cone replay", var3);
      }
   }

   private boolean correctHit(int i) {
      return this.hits.size() > i && this.hits.get(i) == this.strikeTick(i);
   }

   private void resume(ServerPlayer p) {
      this.frame = null;
      p.level().getServer().tickRateManager().setFrozen(false);
   }

   private void photograph(ClientAudit.Script s, String id) {
      s.waitFor(id + "_locked", WORLD, 0.0F, 30.0F, mc -> this.frame != null && this.pack.stream().allMatch(m -> mc.level.getEntity(m.getId()) != null));
      s.action(id + "_compose", WORLD, 0.0F, (mc, audit) -> this.compose(mc));
      s.waitFor(id + "_one_visible", WORLD, 0.2F, 8.0F, this::visible);
      s.action(
         id + "_aim",
         WORLD,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               BanditWarningQa.Frame f = this.frame;
               HageQa.result(
                  audit,
                  id,
                  this.aimedAtLock && f.tell.ticks() >= 13 && f.tell.shape().hits(p.getBoundingBox()) && p.getUUID().equals(FighterKits.targetId(this.replay)),
                  "caster="
                     + f.caster
                     + " target="
                     + p.getUUID()
                     + " tick="
                     + f.tick
                     + " age="
                     + (f.tick - f.tell.startTick())
                     + "/"
                     + f.tell.ticks()
                     + " locks="
                     + this.angles
               );
               return null;
            }
         )
      );
      s.capture(id, WORLD, 0.0F);
   }

   private void prepareReplay(ServerPlayer p, String element) {
      ServerLevel level = p.level();
      level.getServer().tickRateManager().setFrozen(true);

      for (Mob m : this.pack) {
         CloverCastService.cancel(m);
         FighterKits.interruptAttack(m);
         Tells.drop(m);
         brain(m).kit().stop();
         m.setNoAi(true);
         m.getNavigation().stop();
         m.setDeltaMovement(Vec3.ZERO);
      }

      this.replay = this.pack.stream().filter(mx -> BanditMagic.roll(mx).element().equals(element)).findFirst().orElse(null);
      if (this.replay == null) {
         for (int i = 0; i < 12; i++) {
            Mob m = FighterKits.spawnEncounter(level, "bandit", 5, this.site, 0.0F, p.getUUID(), "", null, false, null);
            if (m == null) {
               throw new IllegalStateException("Could not spawn a native bandit");
            }

            if (BanditMagic.roll(m).element().equals(element)) {
               this.replay = m;
               break;
            }

            m.discard();
         }

         if (this.replay == null) {
            throw new IllegalStateException("Missing replay roll " + element);
         }

         ArrayList<Mob> members = new ArrayList<>(this.pack);
         members.set(0, this.replay).discard();
         this.pack = List.copyOf(members);
      }

      int n = 0;

      for (Mob mx : this.pack) {
         if (mx != this.replay) {
            mx.snapTo(this.site.x - 2.4 + 2.8 * n++, this.site.y, this.site.z + 3.5, 165.0F, 0.0F);
         }
      }

      this.replay.snapTo(this.site.x + 1.4, this.site.y, this.site.z, -90.0F, 0.0F);
      this.replay.setYBodyRot(-90.0F);
      this.replay.setYHeadRot(-90.0F);
      p.teleportTo(level, this.site.x, this.site.y, this.site.z, Set.of(), -90.0F, 0.0F, true);
      p.setDeltaMovement(Vec3.ZERO);
      p.removeEffect(MobEffects.RESISTANCE);
      p.setHealth(p.getMaxHealth());
      FighterDef def = FighterDefs.get().kit("bandit");
      brain(this.replay).kit().reload(def.withOptions(List.of(def.option("string"))));
      this.replay.setNoAi(false);
      if (!FighterKits.engage(this.replay, p)) {
         throw new IllegalStateException("Replay target rejected");
      } else {
         this.defenderMark = this.site;
         this.dodgeStart = -1L;
         this.reserved = this.continuous = this.aimedAtLock = true;
         this.heldSamples = 0;
         this.locks.clear();
         this.angles.clear();
         this.hits.clear();
         this.interrupt = false;
         this.captureSwing = 0;
         this.resume(p);
      }
   }

   private void sampleReplay(Post event, long now) {
      if (!this.interrupt) {
         if (this.dodgeStart >= 0L) {
            this.defenderMark = this.site.add(0.0, 0.0, Math.min(2.2, 0.2159 * (now - this.dodgeStart)));
         }

         if (this.defender.position().distanceToSqr(this.defenderMark) > 1.0E-4) {
            this.defender.teleportTo(this.defenderMark.x, this.defenderMark.y, this.defenderMark.z);
         }

         this.defender.setDeltaMovement(Vec3.ZERO);
         TellPayload tell = Tells.active(this.replay);
         if (tell == null) {
            if (!this.locks.isEmpty() && (now <= this.strikeTick(0) || this.captureSwing == 2 || this.captureSwing == 3)) {
               this.continuous = false;
            }

            if (this.captureSwing == 0 && !this.locks.isEmpty() && now > this.strikeTick(0) && !brain(this.replay).kit().attacking()) {
               this.replay.setNoAi(true);
            }
         } else {
            this.heldSamples++;
            this.continuous = this.continuous & this.heldSamples == now - tell.startTick() + 1L;
            this.reserved = this.reserved & brain(this.replay).kit().view().tellToken();
            if (!this.locks.isEmpty()) {
               this.continuous = this.continuous & tell.equals(this.locks.getFirst());
            }

            if (this.locks.isEmpty() || this.locks.getLast().startTick() != tell.startTick()) {
               this.locks.add(tell);
               TellShape shape = tell.shape();
               float targetYaw = FootworkRules.yaw(shape.origin(), this.defender.position());
               this.aimedAtLock = this.aimedAtLock & Math.abs(Mth.wrapDegrees(shape.yaw() - targetYaw)) <= 0.5;
               this.angles
                  .add(
                     "start="
                        + tell.startTick()
                        + " ticks="
                        + tell.ticks()
                        + " coneYaw="
                        + shape.yaw()
                        + " targetYaw="
                        + targetYaw
                        + " inShape="
                        + shape.hits(this.defender.getBoundingBox())
                        + " yawError="
                        + Mth.wrapDegrees(shape.yaw() - targetYaw)
                        + " casterBodyYaw="
                        + this.replay.getYRot()
                        + " origin="
                        + shape.origin()
                        + " targetPos="
                        + this.defender.position()
                  );
            }
            long captureTick = switch (this.captureSwing) {
               case -2 -> this.strikeTick(0) - 1L;
               case -1 -> tell.startTick() + 3L;
               default -> Long.MIN_VALUE;
               case 1 -> tell.startTick() + tell.ticks() / 2;
               case 2 -> this.strikeTick(1) - 2L;
               case 3 -> this.strikeTick(2) - 1L;
            };
            if (now == captureTick) {
               event.getServer().tickRateManager().setFrozen(true);
               this.frame = new BanditWarningQa.Frame(
                  now, this.replay.getId(), BanditMagic.roll(this.replay).element(), brain(this.replay).kit().option(), tell
               );
            }
         }
      }
   }

   private void compose(Minecraft mc) {
      ArrayList<Vec3> points = new ArrayList<>();

      for (Mob m : this.pack) {
         points.add(mc.level.getEntity(m.getId()).getEyePosition());
      }

      points.add(mc.player.getEyePosition());
      Vec3 focus = points.stream().reduce(Vec3.ZERO, Vec3::add).scale(1.0 / points.size()).add(0.0, -0.55, 0.0);
      double radius = points.stream().mapToDouble(p -> p.distanceTo(focus)).max().orElse(4.0);
      double best = -1.0;
      Vec3 eye = focus;

      for (int angle = 0; angle < 360; angle += 10) {
         double radians = Math.toRadians(angle);
         Vec3 back = new Vec3(Math.cos(radians), 0.72, Math.sin(radians)).normalize();
         Vec3 right = back.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
         Vec3 up = right.cross(back);
         double min = Double.MAX_VALUE;

         for (int a = 0; a < points.size(); a++) {
            for (int b = 0; b < a; b++) {
               Vec3 delta = points.get(a).subtract(points.get(b));
               min = Math.min(min, Math.hypot(delta.dot(right), delta.dot(up) * 0.65));
            }
         }

         if (min > best) {
            best = min;
            eye = focus.add(back.scale(Math.max(7.0, radius * 2.35)));
         }
      }

      place(mc, eye, focus);
   }

   private static void place(Minecraft mc, Vec3 eye, Vec3 focus) {
      ArmorStand lens = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
      float[] look = CloverAimMath.rotation(focus.subtract(eye));
      lens.snapTo(eye.x, eye.y - lens.getEyeHeight(), eye.z, look[0], look[1]);
      lens.setYHeadRot(look[0]);
      mc.setCameraEntity(lens);
   }

   private boolean visible(Minecraft mc) {
      if (this.frame != null && mc.level != null && mc.getCameraEntity() != mc.player) {
         long now = mc.level.getGameTime();

         for (Mob m : this.pack) {
            Entity actor = mc.level.getEntity(m.getId());
            if (actor == null || ClientTells.auditWarning(m.getId(), now) != (m.getId() == this.frame.caster)) {
               return false;
            }

            for (Vec3 point : List.of(actor.getEyePosition(), actor.position())) {
               Vec3 screen = mc.gameRenderer.projectPointToScreen(point);
               if (Math.abs(screen.x) >= 0.95 || Math.abs(screen.y) >= 0.95) {
                  return false;
               }
            }
         }

         return true;
      } else {
         return false;
      }
   }

   static void cleanupActive(Minecraft mc) throws Exception {
      BanditWarningQa scene = active;
      if (scene != null) {
         active = null;
         NeoForge.EVENT_BUS.unregister(scene.listener);
         NeoForge.EVENT_BUS.unregister(scene.damage);
         HageQa.onServer(mc, p -> {
            p.level().getServer().tickRateManager().setFrozen(false);

            for (Mob m : scene.pack) {
               m.discard();
            }

            if (scene.mode != null) {
               p.setGameMode(scene.mode);
            }

            p.removeEffect(MobEffects.RESISTANCE);
            if (scene.previousResistance != null) {
               p.addEffect(scene.previousResistance);
            }

            return null;
         });
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(scene.camera);
         mc.options.fov().set(scene.fov);
         if (mc.gui.hud.isHidden() != scene.hidden) {
            mc.gui.hud.toggle();
         }

         CloverTaskCamera.setQaAllowFirstPerson(false);
      }
   }

   private record Frame(long tick, int caster, String element, String move, TellPayload tell) {
   }
}
