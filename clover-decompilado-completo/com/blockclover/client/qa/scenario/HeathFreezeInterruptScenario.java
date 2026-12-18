package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientHeathEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverHeathStatus;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.Tells;
import com.blockclover.combat.ai.Action;
import com.blockclover.combat.ai.KitBrain;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverHeathEventPayload;
import com.blockclover.npc.CloverBeast;
import com.blockclover.stats.CloverMana;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class HeathFreezeInterruptScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 2392;
   private final List<HeathFreezeInterruptScenario.Frame> frames = new ArrayList<>();
   private final List<HeathFreezeInterruptScenario.Blow> blows = new ArrayList<>();
   private CloverBeast actor;
   private ServerPlayer player;
   private HeathFreezeInterruptScenario.Encounter encounter;
   private Vec3 origin;
   private HeathFreezeInterruptScenario.Saved saved;
   private CameraType camera;
   private boolean battle;
   private volatile boolean ready;
   private volatile long cast = -1L;
   private volatile long spawned;
   private volatile long hit;
   private volatile long freeze;
   private volatile long thaw;
   private volatile int actorId;
   private long released;
   private int openings;
   private final Consumer<Post> tick = event -> this.sample();
   private final Consumer<net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post> damage = event -> {
      if (this.actor != null && event.getEntity() == this.player && event.getSource().getEntity() == this.actor) {
         this.blows.add(new HeathFreezeInterruptScenario.Blow(this.player.level().getGameTime(), event.getInflictedDamage()));
      }
   };

   @Override
   public String description() {
      return "Ground Freeze contacts on natural boar attacks and wolf bite, thaw and miss";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.0F, 60.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.player != null && mc.level != null && mc.gui.screen() == null;
      });
      s.action(
         "save",
         GAME,
         0.0F,
         (mc, audit) -> {
            this.camera = mc.options.getCameraType();
            this.battle = BattleMode.on();
            this.saved = HageQa.onServer(
               mc,
               p -> new HeathFreezeInterruptScenario.Saved(
                  p.level().dimension(),
                  p.position(),
                  p.getYRot(),
                  p.getXRot(),
                  p.gameMode(),
                  p.getInventory().getSelectedSlot(),
                  p.getInventory().getItem(0).copy(),
                  p.getHealth(),
                  p.getFoodData().getFoodLevel(),
                  CloverMana.current(p)
               )
            );
         }
      );
      s.command("site", GAME, 0.0F, "execute in minecraft:overworld run tp @a[limit=1] 2392.5 -60 2392.5");
      s.action("equip", GAME, 0.3F, (mc, audit) -> {
         this.origin = HageQa.onServer(mc, p -> {
            this.player = p;
            int y = p.level().getChunk(149, 149).getHeight(Types.MOTION_BLOCKING, 2392, 2392) + 1;
            Vec3 at = new Vec3(2392.5, y, 2392.5);
            p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), 0.0F, 0.0F, true);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().setSelectedSlot(0);
            p.getInventory().setItem(0, new ItemStack((ItemLike)BuiltInRegistries.ITEM.getValue(BlockClover.id("heath_grimoire"))));
            return at;
         });
         mc.player.getInventory().setSelectedSlot(0);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         NeoForge.EVENT_BUS.addListener(Post.class, this.tick);
         NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, this.damage);
      });
      HageQa.drawBook(s, "heath", "heath");

      for (HeathFreezeInterruptScenario.Encounter e : HeathFreezeInterruptScenario.Encounter.values()) {
         this.run(s, e);
      }

      s.action(
         "restore",
         GAME,
         0.0F,
         (mc, audit) -> {
            NeoForge.EVENT_BUS.unregister(this.tick);
            NeoForge.EVENT_BUS.unregister(this.damage);
            HageQa.onServer(
               mc,
               p -> {
                  p.getInventory().setItem(0, this.saved.bookSlot());
                  p.getInventory().setSelectedSlot(this.saved.slot());
                  p.setGameMode(this.saved.mode());
                  p.setHealth(this.saved.health());
                  p.getFoodData().setFoodLevel(this.saved.food());
                  CloverMana.set(p, this.saved.mana());
                  return p.teleportTo(
                     p.level().getServer().getLevel(this.saved.level()),
                     this.saved.at().x,
                     this.saved.at().y,
                     this.saved.at().z,
                     Set.of(),
                     this.saved.yaw(),
                     this.saved.pitch(),
                     true
                  );
               }
            );
            if (this.battle != BattleMode.on()) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }

            mc.options.setCameraType(this.camera);
         }
      );
      s.done(GAME, 0.1F);
   }

   private void run(ClientAudit.Script s, HeathFreezeInterruptScenario.Encounter e) {
      String name = e.name().toLowerCase(Locale.ROOT);
      s.waitFor(name + "_page_ready", GAME, 0.0F, 45.0F, mc -> CloverHeathKit.cooldownLeft(mc.player, "heath_ground_freeze", 0.0F) == 0.0F);
      s.action(name + "_mark", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         p.setHealth(p.getMaxHealth());
         p.getFoodData().setFoodLevel(20);
         p.invulnerableTime = 0;
         CloverMana.fill(p);
         return null;
      }));
      int[] steady = new int[]{0};
      s.waitFor(name + "_aim", GAME, 0.1F, 8.0F, mc -> ShoulderAimScenario.aimAt(mc, this.origin.add(0.0, 0.1, 9.0), steady));
      s.action(name + "_encounter", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.frames.clear();
         this.blows.clear();
         this.encounter = e;
         this.cast = this.hit = this.freeze = this.thaw = this.released = -1L;
         this.ready = false;
         this.spawned = p.level().getGameTime();
         this.openings = 0;
         this.spawnActor();
         return null;
      }));
      s.waitFor(name + "_battle_key", GAME, 0.0F, 14.0F, mc -> {
         if (!this.ready && mc.level.getGameTime() - this.spawned < 200L) {
            return false;
         } else {
            HageQa.castPage(mc, "heath_ground_freeze");
            return true;
         }
      });
      s.waitFor(name + "_cast", GAME, 0.0F, 5.0F, mc -> {
         CastStartPayload active = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (active != null && active.startTick() >= this.spawned && "heath_ground_freeze".equals(active.moveId())) {
            this.cast = active.startTick();
            return true;
         } else {
            return false;
         }
      });
      s.waitFor(name + "_trace", GAME, 0.0F, 15.0F, mc -> {
         for (CloverHeathEventPayload event : ClientHeathEffects.events(mc.player.getId(), this.cast)) {
            if (event.targetId() == this.actorId) {
               String s0$ = event.event();
               switch (s0$) {
                  case "hit":
                     this.hit = event.tick();
                     break;
                  case "freeze":
                     this.freeze = event.tick();
                     break;
                  case "thaw":
                     this.thaw = event.tick();
               }
            }
         }

         return mc.level.getGameTime() >= (this.cast < 0L ? this.spawned + 210L : this.cast + 143L);
      });
      s.action(name + "_evidence", GAME, 0.0F, (mc, audit) -> {
         String trace = HageQa.onServer(mc, p -> {
            String var4x;
            try {
               this.report(audit, e);
               var4x = this.trace();
            } finally {
               if (this.actor != null) {
                  this.actor.discard();
               }

               this.actor = null;
            }

            return var4x;
         });
         Files.writeString(audit.output().resolve(name + ".csv"), trace);
      });
   }

   private void spawnActor() {
      this.actor = (CloverBeast)FighterKits.spawn(
         this.player.level(), this.encounter.kit, this.origin.add(0.0, 0.0, this.encounter.range), this.encounter.range > 0.0 ? 180.0F : 0.0F
      );
      if (this.actor != null && FighterKits.attach(this.actor, this.encounter.kit, 3, this.player.getUUID())) {
         this.actorId = this.actor.getId();
         this.openings++;
      } else {
         throw new IllegalStateException(this.encounter.kit);
      }
   }

   private void sample() {
      if (this.actor != null && this.actor.brain() instanceof McBrain brain) {
         long var6 = this.player.level().getGameTime();
         KitBrain.View v = brain.kit().view();
         if (this.encounter.melee() && !this.ready && !v.option().isEmpty() && !v.option().equals(this.encounter.option) && this.openings < 16) {
            this.actor.setBrain(null);
            this.actor.discard();
            this.frames.clear();
            this.spawnActor();
         } else {
            if (this.encounter == HeathFreezeInterruptScenario.Encounter.ARMOURED_GORE && v.target() != null) {
               this.ready = true;
            } else if (!this.ready
               && this.encounter.option.equals(v.option())
               && v.phase() == Action.Phase.WINDUP
               && v.phaseTick() >= (this.encounter == HeathFreezeInterruptScenario.Encounter.MOVING ? 17 : 0)) {
               this.ready = true;
               if (this.encounter.melee()) {
                  this.actor.setNoAi(true);
               }
            }

            if (this.encounter.melee() && this.actor.isNoAi() && this.cast >= 0L && var6 >= this.cast + 15L) {
               this.actor.setNoAi(false);
               this.released = var6;
            }

            CloverHeathStatus status = CloverHeathStatus.of(this.actor);
            this.frames
               .add(
                  new HeathFreezeInterruptScenario.Frame(
                     var6,
                     this.actor.position(),
                     this.player.position(),
                     this.actor.getDeltaMovement(),
                     v.option(),
                     v.phase(),
                     v.phaseTick(),
                     v.why() == null ? -1L : v.why().tick(),
                     Tells.active(this.actor) != null,
                     v.attackToken(),
                     v.tellToken(),
                     HitStun.armoured(this.actor),
                     this.actor.action(),
                     this.actor.isNoAi(),
                     status.frost(),
                     status.frozenEnd(),
                     this.player.getHealth(),
                     this.actor.getHealth()
                  )
               );
         }
      }
   }

   private String trace() {
      StringBuilder csv = new StringBuilder(
         "tick,cast_age,actor_id,mob_x,mob_y,mob_z,player_x,player_y,player_z,vx,vy,vz,option,phase,phase_tick,decision_tick,tell,attack_token,tell_token,armoured,clip,no_ai,frost,frozen_until,mob_hp,player_hp,actor_damage_to_player,hit,freeze,thaw\n"
      );

      for (HeathFreezeInterruptScenario.Frame f : this.frames) {
         double hurt = this.blows.stream().filter(b -> b.tick == f.tick).mapToDouble(HeathFreezeInterruptScenario.Blow::damage).sum();
         csv.append(f.tick).append(',').append(f.tick - this.cast).append(',').append(this.actorId).append(',');

         for (Vec3 point : List.of(f.pos, f.playerPos, f.velocity)) {
            csv.append(point.x).append(',').append(point.y).append(',').append(point.z).append(',');
         }

         csv.append(f.option)
            .append(',')
            .append(f.phase)
            .append(',')
            .append(f.age)
            .append(',')
            .append(f.decision)
            .append(',')
            .append(f.tell)
            .append(',')
            .append(f.attackToken)
            .append(',')
            .append(f.tellToken)
            .append(',')
            .append(f.armoured)
            .append(',')
            .append(f.clip)
            .append(',')
            .append(f.noAi)
            .append(',')
            .append(f.frost)
            .append(',')
            .append(f.frozenEnd)
            .append(',')
            .append(f.mobHp)
            .append(',')
            .append(f.playerHp)
            .append(',')
            .append(hurt)
            .append(',')
            .append(f.tick == this.hit)
            .append(',')
            .append(f.tick == this.freeze)
            .append(',')
            .append(f.tick == this.thaw)
            .append('\n');
      }

      return csv.toString();
   }

   private void report(ClientAudit.Script audit, HeathFreezeInterruptScenario.Encounter e) {
      HeathFreezeInterruptScenario.Frame first = this.frames.stream().filter(fx -> fx.tick >= this.cast).findFirst().orElseThrow();
      HeathFreezeInterruptScenario.Frame last = this.frames.getLast();
      audit.log(
         e
            + " page=heath_ground_freeze cast="
            + this.cast
            + " actor="
            + this.actorId
            + " hit="
            + this.hit
            + " freeze="
            + this.freeze
            + " thaw="
            + this.thaw
            + " HP "
            + first.mobHp
            + "->"
            + last.mobHp
            + " player HP "
            + first.playerHp
            + "->"
            + last.playerHp
            + " incoming="
            + this.blows
      );
      boolean reached = this.ready && this.cast >= this.spawned;
      HageQa.result(audit, e + "_real_page_and_attack", reached, "started " + this.spawned + " to " + last.tick + " openings=" + this.openings);
      if (e == HeathFreezeInterruptScenario.Encounter.MISS) {
         HeathFreezeInterruptScenario.Frame windup = this.frames
            .stream()
            .filter(fx -> "charge".equals(fx.option) && fx.phase == Action.Phase.WINDUP)
            .findFirst()
            .orElse(null);
         boolean charged = windup != null
            && this.frames
               .stream()
               .anyMatch(fx -> fx.decision == windup.decision && fx.phase == Action.Phase.ACTIVE && fx.pos.subtract(windup.pos).horizontalDistance() > 4.0);
         boolean finished = windup != null && this.frames.stream().anyMatch(fx -> fx.decision == windup.decision && fx.phase == Action.Phase.RECOVERY);
         HageQa.result(
            audit,
            "rear_miss",
            this.hit < 0L
               && this.freeze < 0L
               && first.mobHp == last.mobHp
               && this.frames.stream().noneMatch(fx -> fx.frozenEnd > fx.tick)
               && charged
               && finished,
            "target behind caster; continuous original rush=" + charged + " recovered=" + finished + " hits=" + this.blows
         );
      } else {
         HeathFreezeInterruptScenario.Frame pre = this.frames.stream().filter(fx -> fx.tick == this.hit - 1L).findFirst().orElse(null);
         HeathFreezeInterruptScenario.Frame pre2 = this.frames.stream().filter(fx -> fx.tick == this.hit - 2L).findFirst().orElse(null);
         if (pre != null && pre2 != null) {
            double step = pre.pos.distanceTo(pre2.pos);
            boolean expected = pre.phase == (e == HeathFreezeInterruptScenario.Encounter.MOVING ? Action.Phase.ACTIVE : Action.Phase.WINDUP)
               && e.option.equals(pre.option)
               && !pre.noAi
               && !pre2.noAi
               && pre.decision == pre2.decision;
            if (e == HeathFreezeInterruptScenario.Encounter.MOVING) {
               expected &= step > 0.1;
            }

            if (e == HeathFreezeInterruptScenario.Encounter.TELL) {
               expected &= pre.tell;
            }

            if (e == HeathFreezeInterruptScenario.Encounter.ARMOURED_GORE) {
               expected &= pre.armoured && "hit".equals(pre.clip) && this.frames.stream().noneMatch(fx -> fx.noAi);
            }

            if (e.melee()) {
               expected &= this.hit - this.released >= 3L && !pre.clip.isEmpty();
            }

            HageQa.result(
               audit,
               e + "_contact_window",
               expected && last.mobHp < first.mobHp,
               pre.attack()
                  + " clip="
                  + pre.clip
                  + " tell="
                  + pre.tell
                  + " armoured="
                  + pre.armoured
                  + " previous displacement="
                  + step
                  + " release@"
                  + this.released
            );
         } else {
            HageQa.result(audit, e + "_contact_window", false, "missing real hit or previous frames");
         }

         List<HeathFreezeInterruptScenario.Frame> frozen = this.frames.stream().filter(fx -> fx.frozenEnd > fx.tick).toList();
         int duration = CloverHeathKit.DATA.freeze().ticks();
         HageQa.result(
            audit,
            e + "_duration",
            this.hit >= 0L && this.freeze == this.hit && this.thaw == this.hit + duration && frozen.size() == duration,
            "server frozen ticks=" + frozen.size() + "/" + duration + " client events " + this.freeze + ".." + this.thaw
         );
         if (!frozen.isEmpty() && pre != null) {
            Vec3 plant = frozen.getFirst().pos;
            double travel = frozen.stream().mapToDouble(fx -> fx.pos.distanceTo(plant)).max().orElseThrow();
            boolean inactive = frozen.stream().noneMatch(fx -> !fx.option.isEmpty() || fx.tell || fx.attackToken || fx.tellToken);
            boolean noBlow = this.blows.stream().noneMatch(b -> b.tick >= this.hit && b.tick < this.thaw);
            HageQa.result(
               audit,
               e + "_held",
               travel < 0.025 && inactive && noBlow,
               "max displacement=" + travel + " old option/tell cleared=" + inactive + " damage free=" + noBlow
            );
            List<HeathFreezeInterruptScenario.Frame> after = this.frames.stream().filter(fx -> fx.tick >= this.thaw).toList();
            boolean replayed = after.stream().anyMatch(fx -> fx.decision == pre.decision && e.option.equals(fx.option));
            Set<String> offensive = Set.of("charge", "gore", "gore_end", "bite", "bite_in", "pounce", "lunge");
            HeathFreezeInterruptScenario.Frame fresh = after.stream()
               .filter(fx -> fx.phase == Action.Phase.WINDUP && fx.decision >= this.thaw && (fx.tell || !fx.clip.isEmpty()) && offensive.contains(fx.option))
               .findFirst()
               .orElse(null);
            HeathFreezeInterruptScenario.Frame freshActive = fresh == null
               ? null
               : after.stream()
                  .filter(fx -> fx.decision == fresh.decision && (fx.phase == Action.Phase.ACTIVE || fx.phase == Action.Phase.RECOVERY))
                  .findFirst()
                  .orElse(null);
            long safeUntil = freshActive == null ? last.tick + 1L : freshActive.tick;
            boolean delayed = this.blows.stream().anyMatch(b -> b.tick >= this.thaw && b.tick < safeUntil);
            HageQa.result(
               audit,
               e + "_fresh_attack",
               !replayed && !delayed && freshActive != null,
               "previous decision@"
                  + pre.decision
                  + " replay="
                  + replayed
                  + " stale damage="
                  + delayed
                  + " new tell="
                  + (fresh == null ? "-" : fresh.tick + " " + fresh.attack() + " clip=" + fresh.clip)
                  + " active@"
                  + (freshActive == null ? "-" : freshActive.tick)
            );
            if (e == HeathFreezeInterruptScenario.Encounter.MOVING && freshActive != null && pre2 != null) {
               double priorRushStep = pre.pos.subtract(pre2.pos).horizontalDistance();
               double largestStep = 0.0;
               boolean oldClip = false;
               HeathFreezeInterruptScenario.Frame previous = frozen.getLast();

               for (HeathFreezeInterruptScenario.Frame f : after) {
                  if (f.tick >= freshActive.tick) {
                     break;
                  }

                  largestStep = Math.max(largestStep, f.pos.subtract(previous.pos).horizontalDistance());
                  oldClip |= f.clip.equals("charge") && (!f.option.equals("charge") || f.decision < this.thaw);
                  previous = f;
               }

               HageQa.result(
                  audit,
                  "no_resumed_dash",
                  largestStep < priorRushStep * 0.8 && !oldClip,
                  "fastest pre-launch displacement=" + largestStep + " vs incoming rush=" + priorRushStep + " stale clip=" + oldClip
               );
            }

            if (e == HeathFreezeInterruptScenario.Encounter.GORE && freshActive != null) {
               boolean actual = this.blows
                  .stream()
                  .anyMatch(
                     b -> b.tick >= freshActive.tick
                        && b.damage > 0.0F
                        && after.stream().anyMatch(fx -> fx.tick == b.tick && fx.decision == fresh.decision && fx.playerHp < fresh.playerHp)
                  );
               HageQa.result(audit, "fresh_melee_dealt_damage", actual, "incoming=" + this.blows);
            }
         }
      }
   }

   private record Blow(long tick, float damage) {
   }

   private static enum Encounter {
      ARMOURED_GORE("boar", "gore", 2.35),
      GORE("boar", "gore", 2.35),
      TELL("boar", "charge", 8.0),
      MOVING("boar", "charge", 9.5),
      BITE("wolf", "bite", 2.1),
      MISS("boar", "charge", -8.0);

      final String kit;
      final String option;
      final double range;

      private Encounter(String kit, String option, double range) {
         this.kit = kit;
         this.option = option;
         this.range = range;
      }

      boolean melee() {
         return this == GORE || this == BITE;
      }
   }

   private record Frame(
      long tick,
      Vec3 pos,
      Vec3 playerPos,
      Vec3 velocity,
      String option,
      Action.Phase phase,
      int age,
      long decision,
      boolean tell,
      boolean attackToken,
      boolean tellToken,
      boolean armoured,
      String clip,
      boolean noAi,
      int frost,
      long frozenEnd,
      float playerHp,
      float mobHp
   ) {
      String attack() {
         return this.option + "/" + this.phase + "+" + this.age + " decided@" + this.decision;
      }
   }

   private record Saved(
      ResourceKey<Level> level, Vec3 at, float yaw, float pitch, GameType mode, int slot, ItemStack bookSlot, float health, int food, double mana
   ) {
   }
}
