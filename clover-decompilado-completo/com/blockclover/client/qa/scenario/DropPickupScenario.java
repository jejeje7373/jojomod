package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.ProgressCues;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterClaim;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.Errands;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Post;

public final class DropPickupScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String TUSKS = "prelude/er_tusks";
   private static final String PELTS = "prelude/er_pelts";
   private static final String CUE = "drop_pickup";
   private UUID hunter;
   private volatile boolean hold;
   private volatile int kills;
   private final List<ItemEntity> held = new ArrayList<>();
   private final List<String> serverPickups = new ArrayList<>();
   private final List<String> notices = new ArrayList<>();
   private final List<String> engine = new ArrayList<>();
   private final List<ChunkPos> forced = new ArrayList<>();
   private int cuesBefore;
   private String savedQuests;
   private PlayerStats savedStats;
   private final List<ItemStack> savedSlots = new ArrayList<>();
   private ResourceKey<Level> dimension;
   private Vec3 home;
   private GameType mode;
   private boolean oldTime;
   private final Consumer<LivingDeathEvent> seed = event -> {
      if (event.getEntity() instanceof Mob foe && !foe.level().isClientSide()) {
         FighterClaim claim = Combat.claimOf(foe);
         if (claim.present() && this.hunter.equals(claim.owner()) && this.hunter.equals(Combat.creditOf(event.getSource().getEntity()))) {
            this.kills++;
            foe.getRandom().setSeed(4096L);
         }
      }
   };
   private final Consumer<EntityJoinLevelEvent> keep = event -> {
      if (this.hold && !event.getLevel().isClientSide() && event.getEntity() instanceof ItemEntity item && this.hunter.equals(item.getTarget())) {
         item.setNeverPickUp();
         this.held.add(item);
      }
   };
   private final Consumer<Post> picked = event -> {
      if (event.getPlayer() instanceof ServerPlayer p && p.getUUID().equals(this.hunter)) {
         this.serverPickups.add(event.getOriginalStack().getItem() + "@" + p.level().getGameTime());
      }
   };
   private final Consumer<PlaySoundEvent> heard = event -> {
      SoundInstance s = event.getOriginalSound();
      Minecraft mc = Minecraft.getInstance();
      if (s != null && s.getIdentifier().toString().equals("blockclover:ui/drop_pickup") && mc.player != null) {
         this.engine.add(s.getSource().getName() + "@" + mc.player.tickCount);
      }
   };

   @Override
   public String description() {
      return "Enemy drop pickup: real boar/wolf kills, one spoils chip per item that stacks, one cue per pickup event";
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static long cues() {
      return ProgressCues.played().stream().filter(c -> c.startsWith("drop_pickup@")).count();
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      s.action("respawn_if_dead", ANY, 0.0F, (mc, a) -> {
         if (mc.gui.screen() instanceof DeathScreen || mc.player.isDeadOrDying()) {
            mc.player.respawn();
         }
      });
      s.waitFor("no_unlock_moment", GAME, 0.3F, 40.0F, mc -> {
         if (!UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty()) {
            return true;
         } else {
            try {
               if (UnlockMoment.active()) {
                  ClientAudit.Script.tapKey(mc, 257);
               }

               return false;
            } catch (ReflectiveOperationException var2) {
               throw new IllegalStateException(var2);
            }
         }
      });
      s.action("stage", GAME, 0.2F, (mc, a) -> {
         server(mc, p -> {
            this.hunter = p.getUUID();
            this.savedQuests = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.savedStats = CloverStats.stats(p);

            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
               this.savedSlots.add(p.getInventory().getItem(i).copy());
            }

            for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
               this.savedSlots.add(p.getItemBySlot(slot).copy());
            }

            this.dimension = p.level().dimension();
            this.home = p.position();
            this.mode = p.gameMode.getGameModeForPlayer();
            ServerLevel hage = HageQa.hage(p);
            this.oldTime = (Boolean)hage.getGameRules().get(GameRules.ADVANCE_TIME);
            hage.getGameRules().set(GameRules.ADVANCE_TIME, false, hage.getServer());
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            p.getInventory().setSelectedSlot(0);
            p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
            p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
            p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
            if (((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).newer()) {
               QuestQa.load(p, "{}");
            }

            if (!QuestQa.reset(p)) {
               throw new IllegalStateException("Cannot reset the story");
            } else {
               CloverStats.setRace(p, "human", "commoner");
               CloverStats.setLevel(p, 9);
               p.setHealth(p.getMaxHealth());
               QuestQa.month(p, "june");

               for (String q : List.of("prelude/er_tusks", "prelude/er_pelts")) {
                  boolean started = QuestQa.start(p, q);
                  boolean stepped = QuestQa.step(p, q);
                  QuestData.Step now = QuestService.currentStep(p, q);
                  if (now == null || !now.id.equals("s2")) {
                     throw new IllegalStateException("Cannot open the hunt of " + q + " (start " + started + ", step " + stepped + ")\n" + QuestQa.show(p));
                  }
               }

               NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, LivingDeathEvent.class, this.seed);
               NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, this.keep);
               NeoForge.EVENT_BUS.addListener(Post.class, this.picked);
               return null;
            }
         });
         NeoForge.EVENT_BUS.addListener(PlaySoundEvent.class, this.heard);
         QuestClientModel.listen(new QuestClientModel.Listener() {
            {
               Objects.requireNonNull(DropPickupScenario.this);
            }

            @Override
            public void notice(QuestState.Notice n) {
               if (n.kind().equals("drop")) {
                  DropPickupScenario.this.notices.add(n.key() + " x" + n.amount() + "@" + mc.player.tickCount);
               }
            }

            @Override
            public void cleared() {
            }
         });
      });
      s.command("morning", GAME, 0.0F, "execute in blockclover:hage run time set 3000");
      go(s, "boars", "f_sv");
      s.action("count_before_one", GAME, 0.0F, (mc, a) -> this.cuesBefore = (int)cues());
      this.hunt(s, "one_boar", 1, true);
      s.waitFor("one_tusk_chip", GAME, 0.0F, 10.0F, mc -> QuestHud.dropChips().contains("boar_tusk x1 up"));
      s.capture("one_tusk_chip", GAME, 0.4F);
      s.action("one_tusk_checks", GAME, 1.0F, (mc, a) -> {
         HageQa.result(a, "one_server_pickup", this.serverPickups.size() == 1, this.serverPickups.toString());
         HageQa.result(a, "one_notice_tusk_x1", this.notices.size() == 1 && this.notices.get(0).startsWith("boar_tusk x1@"), this.notices.toString());
         HageQa.result(a, "one_cue", cues() - this.cuesBefore == 1L, ProgressCues.played().toString());
         HageQa.result(a, "engine_played_on_ui_bus", this.engine.size() == 1 && this.engine.get(0).startsWith("ui@"), this.engine.toString());
      });
      s.action("hold_drops", GAME, 0.0F, (mc, a) -> this.hold = true);
      this.hunt(s, "two_boars", 3, false);
      s.waitFor("two_tusks_held", GAME, 0.0F, 10.0F, mc -> server(mc, p -> this.held.size() >= 2));
      s.action("keep_tusk_chunks_loaded", GAME, 0.0F, (mc, a) -> server(mc, p -> {
         for (ItemEntity item : this.held) {
            ChunkPos chunk = item.chunkPosition();
            if (!this.forced.contains(chunk) && HageQa.hage(p).setChunkForced(chunk.x(), chunk.z(), true)) {
               this.forced.add(chunk);
            }
         }

         return null;
      }));
      go(s, "wolves", "rib_edge");
      this.hunt(s, "one_wolf", 4, false);
      s.waitFor("pelt_held", GAME, 0.0F, 10.0F, mc -> server(mc, p -> this.held.size() >= 3));
      s.action("hunt_over", GAME, 0.0F, (mc, a) -> {
         a.log("kills " + this.kills + ", held " + this.held.stream().map(i -> i.getItem().getItem().toString()).toList());
         HageQa.result(a, "nothing_picked_while_held", this.serverPickups.size() == 1, this.serverPickups.toString());
      });
      s.action("count_before_together", GAME, 0.5F, (mc, a) -> {
         this.cuesBefore = (int)cues();
         server(mc, p -> {
            ItemEntity tusk = this.held.stream().filter(i -> i.getItem().is(Errands.item("boar_tusk"))).findFirst().orElseThrow();
            ItemEntity pelt = this.held.stream().filter(i -> i.getItem().is(Errands.item("wolf_pelt"))).findFirst().orElseThrow();
            place(p, tusk, 0.9, 0.0);
            place(p, pelt, -0.9, 0.0);
            this.held.remove(tusk);
            this.held.remove(pelt);
            return null;
         });
      });
      s.waitFor("both_chips", GAME, 0.0F, 10.0F, mc -> QuestHud.dropChips().containsAll(List.of("boar_tusk x1 up", "wolf_pelt x1 up")));
      s.capture("tusk_and_pelt_one_tick", GAME, 0.3F);
      s.action("together_checks", GAME, 0.8F, (mc, a) -> {
         List<String> ticks = this.serverPickups.subList(1, this.serverPickups.size()).stream().map(e -> e.substring(e.indexOf(64))).distinct().toList();
         HageQa.result(a, "two_pickups_one_server_tick", this.serverPickups.size() == 3 && ticks.size() == 1, this.serverPickups.toString());
         HageQa.result(a, "two_notices", this.notices.size() == 3, this.notices.toString());
         HageQa.result(a, "one_cue_for_one_tick", cues() - this.cuesBefore == 1L, ProgressCues.played().toString());
         HageQa.result(a, "two_chips", QuestHud.dropChips().size() == 2, QuestHud.dropChips().toString());
         this.cuesBefore = (int)cues();
      });
      s.action("last_tusk", GAME, 0.2F, (mc, a) -> server(mc, p -> {
         ItemEntity tusk = this.held.stream().filter(i -> i.getItem().is(Errands.item("boar_tusk"))).findFirst().orElseThrow();
         place(p, tusk, 0.0, 0.9);
         this.held.remove(tusk);
         return null;
      }));
      s.waitFor("tusk_chip_two", GAME, 0.0F, 10.0F, mc -> QuestHud.dropChips().contains("boar_tusk x2 up"));
      s.capture("tusk_chip_adds_up", GAME, 0.3F);
      s.action(
         "stack_checks",
         GAME,
         1.0F,
         (mc, a) -> {
            HageQa.result(a, "own_cue_for_later_pickup", cues() - this.cuesBefore == 1L, ProgressCues.played().toString());
            HageQa.result(
               a,
               "still_two_chips",
               QuestHud.dropChips().size() == 2 && QuestHud.dropChips().containsAll(List.of("boar_tusk x2 up", "wolf_pelt x1 up")),
               QuestHud.dropChips().toString()
            );
            HageQa.result(
               a,
               "one_cue_per_pickup_event_total",
               this.engine.size() == 3 && this.serverPickups.size() == 4,
               "engine " + this.engine + " pickups " + this.serverPickups
            );
            HageQa.result(
               a,
               "inventory",
               server(mc, p -> p.getInventory().countItem(Errands.item("boar_tusk")) == 3 && p.getInventory().countItem(Errands.item("wolf_pelt")) == 1),
               ""
            );
         }
      );
      s.waitFor("chips_leave", GAME, 0.0F, 10.0F, mc -> QuestHud.dropChips().isEmpty());
      s.action("restore", ANY, 0.0F, (mc, a) -> {
         NeoForge.EVENT_BUS.unregister(this.heard);
         server(mc, p -> {
            NeoForge.EVENT_BUS.unregister(this.seed);
            NeoForge.EVENT_BUS.unregister(this.keep);
            NeoForge.EVENT_BUS.unregister(this.picked);
            ServerLevel hage = HageQa.hage(p);

            for (ChunkPos c : this.forced) {
               hage.setChunkForced(c.x(), c.z(), false);
            }

            this.held.forEach(Entity::discard);
            hage.getGameRules().set(GameRules.ADVANCE_TIME, this.oldTime, hage.getServer());
            int n = p.getInventory().getContainerSize();

            for (int i = 0; i < n; i++) {
               p.getInventory().setItem(i, this.savedSlots.get(i));
            }

            List<EquipmentSlot> armour = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

            for (int i = 0; i < armour.size(); i++) {
               p.setItemSlot(armour.get(i), this.savedSlots.get(n + i));
            }

            CloverStats.set(p, this.savedStats);
            QuestQa.load(p, this.savedQuests);
            p.setGameMode(this.mode);
            MinecraftServer srv = p.level().getServer();
            p.teleportTo(srv.getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), p.getYRot(), p.getXRot(), true);
            return null;
         });
         a.log("server pickups " + this.serverPickups + "\nnotices " + this.notices + "\nengine cues " + this.engine + "\ncues " + ProgressCues.played());
      });
      s.done(GAME, 0.2F);
   }

   private static void place(ServerPlayer p, ItemEntity item, double dx, double dz) {
      item.teleportTo(p.level(), p.getX() + dx, p.getY() + 0.1, p.getZ() + dz, Set.of(), 0.0F, 0.0F, false);
      item.setDeltaMovement(Vec3.ZERO);
      item.setNoPickUpDelay();
   }

   private static void go(ClientAudit.Script s, String phase, String place) {
      s.action(phase, GAME, 0.2F, (mc, a) -> server(mc, p -> {
         if (!QuestQa.goTo(p, place)) {
            throw new IllegalStateException("Missing site " + place);
         } else {
            return null;
         }
      }));
      s.waitFor(phase + "_on_ground", GAME, 0.5F, 20.0F, mc -> mc.player.onGround());
   }

   private void hunt(ClientAudit.Script s, String phase, int goal, boolean collect) {
      int[] ticks = new int[]{0};
      s.waitFor(
         phase,
         GAME,
         0.15F,
         150.0F,
         mc -> {
            boolean done = this.kills >= goal && (!collect || server(mc, p -> p.getInventory().countItem(Errands.item("boar_tusk")) > 0));
            if (!done && !mc.player.isDeadOrDying()) {
               List<Integer> ids = server(mc, p -> Encounters.foes(p).stream().filter(LivingEntity::isAlive).<Integer>map(Entity::getId).toList());
               Entity foe = ids.stream()
                  .<Entity>map(mc.level::getEntity)
                  .filter(e -> e != null && e.isAlive())
                  .min(Comparator.comparingDouble(mc.player::distanceToSqr))
                  .orElse(null);
               ItemEntity drop = !collect
                  ? null
                  : mc.level
                     .getEntitiesOfClass(ItemEntity.class, mc.player.getBoundingBox().inflate(20.0), itemx -> itemx.getItem().is(Errands.item("boar_tusk")))
                     .stream()
                     .min(Comparator.comparingDouble(mc.player::distanceToSqr))
                     .orElse(null);
               Entity target = (Entity)(drop != null ? drop : (this.kills < goal ? foe : null));
               if (target == null) {
                  PreludeBot.release(mc);
                  return false;
               } else {
                  PreludeBot.look(mc, target.getBoundingBox().getCenter());
                  double distance = target.distanceTo(mc.player);
                  mc.options.keyUp.setDown(distance > (drop != null ? 0.25 : 1.7));
                  mc.options.keySprint.setDown(distance > 4.0);
                  mc.options.keyJump.setDown(mc.player.horizontalCollision);
                  if (drop == null && distance < 3.1 && mc.player.hasLineOfSight(target) && mc.player.getAttackStrengthScale(0.0F) > 0.93F) {
                     mc.gameMode.attack(mc.player, target);
                     mc.player.swing(InteractionHand.MAIN_HAND);
                  }

                  if (++ticks[0] % 70 == 0 && distance > 1.4) {
                     Vec3 pos = target.position();
                     boolean item = drop != null;
                     server(mc, p -> {
                        Vec3 at = SiteGround.near(p.level(), pos.add(item ? 0.0 : 1.4, 0.0, 0.0), 2);
                        if (at != null) {
                           p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), p.getYRot(), 0.0F, true);
                        }

                        return null;
                     });
                  }

                  return false;
               }
            } else {
               PreludeBot.release(mc);
               return done;
            }
         }
      );
   }
}
