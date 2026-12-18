package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverHeathStatus;
import com.blockclover.combat.Combat;
import com.blockclover.combat.ai.KitBrain;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.MovePicks;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.npc.CloverBeast;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerMana;
import com.blockclover.stats.PlayerStats;
import com.google.gson.Gson;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class WolfFreezeStrideScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String QUEST = "prelude/er_pelts";
   private final List<WolfFreezeStrideScenario.ServerFrame> frames = new ArrayList<>();
   private final List<WolfFreezeStrideScenario.ClientFrame> clientFrames = new ArrayList<>();
   private final List<WolfFreezeStrideScenario.Release> releases = new ArrayList<>();
   private final Consumer<Post> serverTick = e -> this.sampleServer();
   private final Consumer<net.neoforged.neoforge.client.event.ClientTickEvent.Post> clientTick = e -> this.sampleClient(Minecraft.getInstance());
   private ServerPlayer player;
   private WolfFreezeStrideScenario.Saved saved;
   private volatile List<CloverBeast> pack = List.of();
   private volatile boolean running;
   private volatile long began;
   private volatile long frozen;
   private volatile long frozenUntil;
   private volatile int retreat;
   private int casts;
   private int freezes;
   private boolean battle;

   @Override
   public String description() {
      return "Owned Two Pelts wolves pursue an ordinary Heath player after Ground Freeze";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ANY, 0.0F, 65.0F, mc -> mc.level != null && mc.player != null && mc.getSingleplayerServer() != null);
      s.action(
         "level_eight_heath",
         ANY,
         0.0F,
         (mc, audit) -> {
            this.battle = BattleMode.on();
            HageQa.onServer(
               mc,
               p -> {
                  this.player = p;
                  this.saved = new WolfFreezeStrideScenario.Saved(
                     p.level(),
                     p.position(),
                     p.getYRot(),
                     p.getXRot(),
                     p.gameMode(),
                     p.getMainHandItem().copy(),
                     p.getOffhandItem().copy(),
                     CloverPlayerGrimoire.of(p),
                     (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS),
                     (MovePicks)p.getData(CloverAttachments.MOVE_PICKS),
                     CloverStats.stats(p),
                     (PlayerMana)p.getData(CloverAttachments.PLAYER_MANA),
                     (QuestSave)p.getData(CloverQuests.QUEST_SAVE),
                     p.getHealth(),
                     p.getFoodData().getFoodLevel()
                  );
                  p.setData(CloverQuests.QUEST_SAVE, QuestSave.EMPTY);
                  QuestQa.load(p, null);
                  p.setGameMode(GameType.SURVIVAL);
                  p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                  p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                  p.setData(CloverAttachments.BOUND_GRIMOIRES, CloverPlayerGrimoire.NONE);
                  CloverPlayerGrimoire.bind(p, CloverGrimoires.book("heath"));
                  CloverStats.setLevel(p, 8);
                  CloverPages.qaOpenAll(p);
                  return null;
               }
            );
            NeoForge.EVENT_BUS.addListener(Post.class, this.serverTick);
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class, this.clientTick);
         }
      );
      s.waitFor(
         "heath_book_equipped",
         ANY,
         0.0F,
         15.0F,
         mc -> mc.player != null && CloverPlayerGrimoire.equipped(mc.player) != null && "heath".equals(CloverPlayerGrimoire.equipped(mc.player).id())
      );
      s.action("enter_battle_mode", ANY, 0.0F, (mc, audit) -> {
         if (!BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });

      for (int i = 0; i < 4; i++) {
         this.encounter(s, i);
      }

      s.action("save_and_restore", ANY, 0.0F, (mc, audit) -> {
         NeoForge.EVENT_BUS.unregister(this.serverTick);
         NeoForge.EVENT_BUS.unregister(this.clientTick);
         walk(mc, false);
         if (this.casts < 4 || this.freezes == 0) {
            audit.fail("Four casts with at least one actual freeze required: " + this.casts + "/" + this.freezes);
         }

         if (this.releases.stream().noneMatch(r -> r.playerDistance >= 7.0 && r.distanceRun > 0.2)) {
            audit.fail("No frozen quest wolf resumed chasing at seven or more blocks");
         }

         for (WolfFreezeStrideScenario.Release release : this.releases) {
            if (release.maxFirstSteps > 1.6) {
               audit.fail("Horizontal jump after thaw: " + release);
            }
         }

         Files.writeString(audit.output().resolve("thaw-releases.json"), new Gson().toJson(this.releases));
         HageQa.onServer(mc, p -> {
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.saved.books);
            p.setData(CloverAttachments.UNLOCK_MARKS, this.saved.marks);
            p.setData(CloverAttachments.MOVE_PICKS, this.saved.picks);
            CloverStats.set(p, this.saved.stats);
            p.setData(CloverAttachments.PLAYER_MANA, this.saved.mana);
            p.setData(CloverQuests.QUEST_SAVE, this.saved.quest);
            QuestQa.load(p, null);
            CloverPages.refresh(p);
            p.setItemInHand(InteractionHand.MAIN_HAND, this.saved.main);
            p.setItemInHand(InteractionHand.OFF_HAND, this.saved.off);
            p.setGameMode(this.saved.mode);
            p.setHealth(this.saved.hp);
            p.getFoodData().setFoodLevel(this.saved.food);
            return p.teleportTo(this.saved.level, this.saved.at.x, this.saved.at.y, this.saved.at.z, Set.of(), this.saved.yaw, this.saved.pitch, true);
         });
         if (this.battle != BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      s.done(ANY, 0.0F);
   }

   private void encounter(ClientAudit.Script s, int index) {
      String name = "hunt_" + (index + 1);
      s.waitFor(name + "_ready", ANY, 0.0F, 45.0F, mc -> mc.player != null && CloverHeathKit.cooldownLeft(mc.player, "heath_ground_freeze", 0.0F) == 0.0F);
      s.action(name + "_enter", ANY, 0.0F, (mc, audit) -> {
         this.clientFrames.clear();
         HageQa.onServer(mc, p -> {
            this.frames.clear();
            this.pack = List.of();
            this.frozen = this.frozenUntil = -1L;
            this.retreat = 0;
            QuestQa.reset(p);
            QuestQa.start(p, "prelude/er_pelts");
            QuestQa.step(p, "prelude/er_pelts");
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            CloverMana.fill(p);
            if (!QuestQa.goTo(p, "rib_edge")) {
               throw new IllegalStateException("Missing Rib Forest");
            } else {
               this.began = p.level().getGameTime();
               this.running = true;
               return null;
            }
         });
      });
      int[] aim = new int[]{0};
      s.waitFor(
         name + "_ground_freeze_key",
         ANY,
         0.0F,
         18.0F,
         mc -> {
            if (mc.player != null && mc.level != null && !this.pack.isEmpty()) {
               CloverBeast nearest = this.pack
                  .stream()
                  .map(b -> mc.level.getEntity(b.getId()))
                  .filter(CloverBeast.class::isInstance)
                  .map(CloverBeast.class::cast)
                  .min(Comparator.comparingDouble(mc.player::distanceToSqr))
                  .orElse(null);
               if (nearest == null) {
                  return false;
               } else {
                  mc.player.lookAt(Anchor.EYES, nearest.position().add(0.0, 0.22, 0.0));
                  if (++aim[0] < 3) {
                     return false;
                  } else {
                     HageQa.castPage(mc, "heath_ground_freeze");
                     this.casts++;
                     return true;
                  }
               }
            } else {
               return false;
            }
         }
      );
      s.waitFor(name + "_run_and_reengage", ANY, 0.0F, 16.0F, mc -> {
         if (mc.player != null && mc.level != null) {
            long now = mc.level.getGameTime();
            if (this.frozen > 0L && now <= this.frozenUntil + (index % 2 == 0 ? 12 : 21)) {
               if (this.retreat == 0) {
                  mc.player.setYRot(mc.player.getYRot() + 180.0F);
                  mc.player.setXRot(0.0F);
               }

               this.retreat++;
               walk(mc, true);
            } else {
               walk(mc, false);
            }

            return now >= (this.frozen > 0L ? this.frozenUntil + 55L : this.began + 150L);
         } else {
            return false;
         }
      });
      s.action(name + "_evidence", ANY, 0.0F, (mc, audit) -> {
         walk(mc, false);
         List<WolfFreezeStrideScenario.ServerFrame> sf = HageQa.onServer(mc, p -> {
            this.running = false;
            if (this.frozen > 0L) {
               this.freezes++;
            }

            QuestQa.reset(p);
            return List.copyOf(this.frames);
         });
         Files.writeString(audit.output().resolve(name + ".json"), new Gson().toJson(new WolfFreezeStrideScenario.Trial(sf, List.copyOf(this.clientFrames))));

         for (UUID id : sf.stream().map(WolfFreezeStrideScenario.ServerFrame::uuid).distinct().toList()) {
            List<WolfFreezeStrideScenario.ServerFrame> track = sf.stream().filter(fx -> id.equals(fx.uuid)).toList();
            long end = track.stream().mapToLong(WolfFreezeStrideScenario.ServerFrame::frozenEnd).max().orElse(0L);
            if (end > 0L) {
               WolfFreezeStrideScenario.ServerFrame previous = null;
               double gap = 0.0;
               double max = 0.0;
               double total = 0.0;

               for (WolfFreezeStrideScenario.ServerFrame f : track) {
                  if (f.tick == end) {
                     gap = f.gap;
                  }

                  if (previous != null && f.tick >= end && f.tick < end + 16L && f.tick == previous.tick + 1L) {
                     double movement = previous.position.subtract(f.position).horizontalDistance();
                     max = Math.max(max, movement);
                     total += movement;
                  }

                  previous = f;
               }

               this.releases.add(new WolfFreezeStrideScenario.Release(id, end, gap, max, total));
            }
         }
      });
   }

   private void sampleServer() {
      if (this.running && this.player != null) {
         if (this.pack.isEmpty()) {
            this.pack = List.copyOf(
               this.player
                  .level()
                  .getEntitiesOfClass(
                     CloverBeast.class,
                     this.player.getBoundingBox().inflate(30.0),
                     bx -> Combat.claimOf(bx).kit().equals("wolf") && this.player.getUUID().equals(Combat.claimOf(bx).owner())
                  )
            );
         }

         long now = this.player.level().getGameTime();

         for (CloverBeast b : this.pack) {
            if (!b.isRemoved() && b.brain() instanceof McBrain brain) {
               KitBrain.View v = brain.kit().view();
               long end = CloverHeathStatus.of(b).frozenEnd();
               if (end > now) {
                  if (this.frozen < 0L) {
                     this.frozen = now;
                  }

                  this.frozenUntil = Math.max(this.frozenUntil, end);
               }

               this.frames
                  .add(
                     new WolfFreezeStrideScenario.ServerFrame(
                        now,
                        b.getUUID(),
                        b.position(),
                        b.getDeltaMovement(),
                        this.player.position(),
                        b.onGround(),
                        v.option(),
                        String.valueOf(v.phase()),
                        b.action(),
                        end,
                        b.getAttributeValue(Attributes.MOVEMENT_SPEED),
                        b.getMoveControl().getSpeedModifier(),
                        !b.getNavigation().isDone(),
                        b.getSpeed(),
                        (double)b.distanceTo(this.player)
                     )
                  );
            }
         }
      }
   }

   private void sampleClient(Minecraft mc) {
      if (mc.gui.screen() instanceof QuestMonthScreen month) {
         month.onClose();
      }

      if (this.running && mc.level != null) {
         for (CloverBeast actor : this.pack) {
            if (mc.level.getEntity(actor.getId()) instanceof CloverBeast b) {
               this.clientFrames
                  .add(
                     new WolfFreezeStrideScenario.ClientFrame(
                        mc.level.getGameTime(), b.getUUID(), b.position(), new Vec3(b.xo, b.yo, b.zo), b.yBodyRot, b.action()
                     )
                  );
            }
         }
      }
   }

   private static void walk(Minecraft mc, boolean on) {
      mc.options.keyUp.setDown(on);
      mc.options.keySprint.setDown(on);
      if (on && mc.player != null) {
         mc.player.setSprinting(true);
      }
   }

   private record ClientFrame(long tick, UUID uuid, Vec3 position, Vec3 previous, float yaw, String clip) {
   }

   private record Release(UUID wolf, long tick, double playerDistance, double maxFirstSteps, double distanceRun) {
   }

   private record Saved(
      ServerLevel level,
      Vec3 at,
      float yaw,
      float pitch,
      GameType mode,
      ItemStack main,
      ItemStack off,
      CloverPlayerGrimoire books,
      UnlockMarks marks,
      MovePicks picks,
      PlayerStats stats,
      PlayerMana mana,
      QuestSave quest,
      float hp,
      int food
   ) {
   }

   private record ServerFrame(
      long tick,
      UUID uuid,
      Vec3 position,
      Vec3 velocity,
      Vec3 player,
      boolean grounded,
      String option,
      String phase,
      String clip,
      long frozenEnd,
      double speedAttribute,
      double steer,
      boolean path,
      float moveSpeed,
      double gap
   ) {
   }

   private record Trial(List<WolfFreezeStrideScenario.ServerFrame> server, List<WolfFreezeStrideScenario.ClientFrame> client) {
   }
}
