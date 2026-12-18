package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.hud.CombatStatusMarks;
import com.blockclover.combat.Binds;
import com.blockclover.combat.CloverMimosaStatus;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.ai.Action;
import com.blockclover.combat.ai.KitBrain;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMimosaEventPayload;
import com.blockclover.npc.CloverBeast;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class MimosaTruthChargeScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String TRUTH = "mimosa_flower_of_truth";
   private static final int SITE = 1730;
   private static final int ROOT_AGE = 38;
   private final List<MimosaTruthChargeScenario.Frame> frames = new ArrayList<>();
   private ServerPlayer player;
   private CloverBeast boar;
   private CloverBeast wolf;
   private Vec3 origin;
   private Vec3 center;
   private Difficulty difficulty;
   private volatile long start = -1L;
   private int openings;
   private volatile boolean charging;
   private final Consumer<Post> tick = event -> this.sample();

   @Override
   public String description() {
      return "Flower of Truth roots a charging boar and a wolf in the ring; a wolf that leaves is spared";
   }

   @Override
   public long timeoutSeconds() {
      return 150L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> {
         if (mc.gui.screen() instanceof DeathScreen && mc.player != null) {
            mc.player.respawn();
         }

         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.player != null && mc.player.isAlive() && mc.gui.screen() == null;
      });
      s.action("stage_book_on_flat_ground", GAME, 0.0F, (mc, a) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            this.player = p;
            HageQa.pastChurch(p, 3);
            CloverCeremony.qaRestore(p, new CeremonyProgress(2, true, 3, true, false, "mimosa"));
            CloverStats.setLevel(p, 3);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("mimosa"));
            p.setGameMode(GameType.SURVIVAL);
            ServerLevel level = p.level().getServer().overworld();
            int y = level.getChunk(108, 108).getHeight(Types.MOTION_BLOCKING, 1730, 1730) + 1;
            p.teleportTo(level, 1730.5, y, 1730.5, Set.of(), 0.0F, 10.0F, true);
            this.origin = p.position();
            this.center = this.origin.add(0.0, 0.0, 7.5);
            this.difficulty = level.getDifficulty();
            if (this.difficulty == Difficulty.PEACEFUL) {
               level.getServer().setDifficulty(Difficulty.NORMAL, true);
            }

            return null;
         });
         NeoForge.EVENT_BUS.addListener(Post.class, this.tick);
      });
      s.command("noon", GAME, 0.0F, "time set noon");
      HageQa.putAwayReveal(s, "charge");
      s.waitFor("close_quest_history", ClientAudit.AnyScreen.class, 0.2F, 12.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.gui.screen() == null;
      });
      HageQa.drawBook(s, "charge_book", "mimosa");
      this.encounter(s, false);
      this.encounter(s, true);
      s.action("clean_arena", GAME, 0.0F, (mc, a) -> {
         NeoForge.EVENT_BUS.unregister(this.tick);
         HageQa.onServer(mc, p -> {
            this.clear();
            if (this.difficulty == Difficulty.PEACEFUL) {
               p.level().getServer().setDifficulty(this.difficulty, true);
            }

            return null;
         });
      });
      s.done(GAME, 0.2F);
   }

   private void encounter(ClientAudit.Script s, boolean dodge) {
      String name = dodge ? "dodge" : "charge";
      s.waitFor(name + "_page_ready", GAME, 0.0F, 20.0F, mc -> CloverMimosaKit.cooldownLeft(mc.player, "mimosa_flower_of_truth", 0.0F) == 0.0F);
      s.action(name + "_arrange", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.clear();
         p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 10.0F, true);
         p.setHealth(p.getMaxHealth());
         CloverMana.fill(p);
         this.frames.clear();
         this.openings = 0;
         this.charging = dodge;
         this.wolf = this.spawn("wolf", this.wolfSpot(), 180.0F);
         this.wolf.setNoAi(true);
         if (!dodge) {
            this.boar = this.spawn("boar", this.origin.add(0.0, 0.0, 11.0), 180.0F);
         }

         return null;
      }));
      int[] steady = new int[]{0};
      s.waitFor(name + "_aim", GAME, 0.0F, 10.0F, mc -> ShoulderAimScenario.aimAt(mc, this.center, steady));
      s.waitFor(name + "_boar_charge_windup", GAME, 0.0F, 20.0F, mc -> this.charging);
      s.action(name + "_press_key_two", GAME, 0.0F, (mc, a) -> HageQa.castPage(mc, 1));
      s.waitFor(name + "_cast", GAME, 0.0F, 5.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && "mimosa_flower_of_truth".equals(cast.moveId()) && cast.startTick() > this.start) {
            this.start = cast.startTick();
            return true;
         } else {
            return false;
         }
      });
      if (dodge) {
         s.waitFor("dodge_after_tell", GAME, 0.0F, 4.0F, mc -> mc.level.getGameTime() - this.start >= 32L);
         s.action(
            "dodge_step_out_before_root",
            GAME,
            0.0F,
            (mc, a) -> HageQa.onServer(
               mc,
               p -> {
                  Vec3 out = this.center.add(CloverMimosaKit.page("mimosa_flower_of_truth").radius() + this.wolf.getBbWidth() / 2.0F + 0.3, 0.0, 0.0);
                  this.wolf.snapTo(out.x, out.y, out.z, 180.0F, 0.0F);
                  HageQa.result(
                     a, "dodge_left_before_root", p.level().getGameTime() - this.start < 38L, "left at cast age " + (p.level().getGameTime() - this.start)
                  );
                  return null;
               }
            )
         );
      }

      s.waitFor(name + "_root_tick", GAME, 0.0F, 5.0F, mc -> mc.level.getGameTime() - this.start >= 41L);
      s.action(
         name + "_root_and_mark",
         GAME,
         0.0F,
         (mc, a) -> {
            ClientMimosaEffects.Events events = this.events(mc);
            List<CloverMimosaEventPayload> binds = events.all("sprout_bind");
            boolean wolfRooted = binds.stream().anyMatch(e -> e.targetId() == this.wolf.getId());
            LivingEntity clientWolf = (LivingEntity)mc.level.getEntity(this.wolf.getId());
            CloverMimosaStatus wolfStatus = CloverMimosaStatus.of(clientWolf);
            long now = mc.level.getGameTime();
            if (dodge) {
               HageQa.result(
                  a,
                  "dodged_wolf_spared",
                  !wolfRooted && events.last("miss") != null && wolfStatus.boundUntil() <= now && wolfStatus.slowUntil() <= now,
                  "binds=" + binds + " slowUntil=" + wolfStatus.slowUntil() + " now=" + now
               );
            } else {
               boolean boarRooted = binds.stream().anyMatch(e -> e.targetId() == this.boar.getId() && e.tick() - this.start == 38L);
               CloverMimosaStatus boarStatus = CloverMimosaStatus.of((LivingEntity)mc.level.getEntity(this.boar.getId()));
               HageQa.result(a, "boar_and_wolf_rooted", boarRooted && wolfRooted, "binds=" + binds + " cast=" + this.start);
               HageQa.result(
                  a,
                  "root_mark_not_boot",
                  boarStatus.boundUntil() > now
                     && boarStatus.slowUntil() <= now
                     && wolfStatus.boundUntil() > now
                     && wolfStatus.slowUntil() <= now
                     && !CombatStatusMarks.row((LivingEntity)mc.level.getEntity(this.boar.getId())).cells().isEmpty(),
                  "boar bound until "
                     + boarStatus.boundUntil()
                     + " slow "
                     + boarStatus.slowUntil()
                     + ", wolf bound until "
                     + wolfStatus.boundUntil()
                     + " slow "
                     + wolfStatus.slowUntil()
                     + " now="
                     + now
               );
               HageQa.onServer(mc, p -> {
                  this.wolf.setNoAi(false);
                  return null;
               });
            }
         }
      );
      if (!dodge) {
         s.capture("truth_charge_rooted_marks", GAME, 0.0F);
         s.waitFor("charge_hold_through_bind", GAME, 0.0F, 5.0F, mc -> mc.level.getGameTime() - this.start >= 74L);
         s.action(
            "charge_stopped",
            GAME,
            0.0F,
            (mc, a) -> HageQa.onServer(
               mc,
               p -> {
                  long root = this.start + 38L;
                  MimosaTruthChargeScenario.Frame before = this.frames.stream().filter(f -> f.tick == root - 1L).findFirst().orElse(null);
                  List<MimosaTruthChargeScenario.Frame> held = this.frames.stream().filter(f -> f.tick > root && f.tick < root + 36L).toList();
                  double travel = held.isEmpty() ? 99.0 : held.stream().mapToDouble(f -> f.pos.distanceTo(held.getFirst().pos)).max().orElse(99.0);
                  boolean midCharge = before != null && "charge".equals(before.option) && before.phase == Action.Phase.ACTIVE && before.armoured;
                  HageQa.result(a, "boar_mid_charge_at_root", midCharge, "frame before root=" + before);
                  HageQa.result(
                     a,
                     "charge_stopped_while_rooted",
                     !held.isEmpty()
                        && held.stream().allMatch(MimosaTruthChargeScenario.Frame::bound)
                        && travel < 0.15
                        && held.stream().noneMatch(f -> "charge".equals(f.option)),
                     "max travel=" + travel + " frames=" + held.size() + " wolf moved=" + this.wolf.position().distanceTo(this.wolfSpot())
                  );
                  HageQa.result(
                     a,
                     "wolf_held_with_live_ai",
                     Binds.isBound(this.wolf) && !this.wolf.isNoAi() && this.wolf.position().subtract(this.wolfSpot()).horizontalDistance() < 0.15,
                     "wolf at " + this.wolf.position()
                  );
                  return null;
               }
            )
         );
      }
   }

   private Vec3 wolfSpot() {
      return this.center.add(-1.8, 0.0, 0.6);
   }

   private CloverBeast spawn(String kit, Vec3 at, float yaw) {
      CloverBeast mob = (CloverBeast)FighterKits.spawn(this.player.level(), kit, at, yaw);
      if (mob != null && FighterKits.attach(mob, kit, 3, this.player.getUUID())) {
         mob.addTag("clover_qa_truth_charge");
         return mob;
      } else {
         throw new IllegalStateException(kit);
      }
   }

   private void clear() {
      if (this.boar != null) {
         this.boar.discard();
      }

      if (this.wolf != null) {
         this.wolf.discard();
      }

      this.boar = this.wolf = null;
   }

   private void sample() {
      if (this.boar != null && !this.boar.isRemoved() && this.boar.brain() instanceof McBrain brain) {
         KitBrain.View var5 = brain.kit().view();
         long now = this.boar.level().getGameTime();
         if (!this.charging && !var5.option().isEmpty() && !"charge".equals(var5.option()) && this.openings < 12) {
            this.boar.discard();
            this.openings++;
            this.boar = this.spawn("boar", this.origin.add(0.0, 0.0, 11.0), 180.0F);
         } else {
            if (!this.charging && "charge".equals(var5.option()) && var5.phase() == Action.Phase.WINDUP) {
               this.charging = true;
            }

            this.frames
               .add(
                  new MimosaTruthChargeScenario.Frame(
                     now, this.boar.position(), var5.option(), var5.phase(), HitStun.armoured(this.boar), Binds.isBound(this.boar)
                  )
               );
         }
      }
   }

   private ClientMimosaEffects.Events events(Minecraft mc) {
      return ClientMimosaEffects.events(mc.player.getId(), this.start, "mimosa_flower_of_truth");
   }

   private record Frame(long tick, Vec3 pos, String option, Action.Phase phase, boolean armoured, boolean bound) {
   }
}
