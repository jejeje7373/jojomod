package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestJournalScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterClaim;
import com.blockclover.farming.FarmBasket;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.Errands;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract;

public final class TuskHandInScenario implements ClientQaScenario {
   private static final String QUEST = "prelude/er_tusks";
   private static final String TROPHY = "boar_tusk";
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private final List<ItemStack> originalInventory = new ArrayList<>();
   private UUID hunter;
   private CameraType originalCamera;
   private volatile int kills;
   private volatile int uses;
   private int beforeClick;
   private int originalSlot;
   private int originalFood;
   private int trustAtReady;
   private float originalHealth;
   private long paidXp;
   private String originalSave;
   private PlayerStats originalStats;
   private FarmBasket originalBasket;
   private GameType originalMode;
   private Difficulty originalDifficulty;
   private ResourceKey<Level> originalLevel;
   private Vec3 originalPos;
   private float yaw;
   private float pitch;
   private boolean oldTime;
   private long originalTime;
   private final Consumer<LivingDeathEvent> lootSample = event -> {
      if (event.getEntity() instanceof Mob foe && !foe.level().isClientSide()) {
         FighterClaim claim = Combat.claimOf(foe);
         if (claim.kit() != null
            && claim.kit().endsWith("boar")
            && claim.present()
            && this.hunter.equals(claim.owner())
            && this.hunter.equals(Combat.creditOf(event.getSource().getEntity()))) {
            this.kills++;
         }
      }
   };
   private final Consumer<EntityInteract> farmerUse = event -> {
      if (!event.getEntity().level().isClientSide()
         && event.getEntity().getUUID().equals(this.hunter)
         && event.getTarget() instanceof CloverPerson person
         && "farmer".equals(person.npcId())) {
         this.uses++;
      }
   };

   @Override
   public String description() {
      return "Every boar kill drops a tusk, farmer refusal at two, third drop, saved progress and exact payment";
   }

   @Override
   public long timeoutSeconds() {
      return 620L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("first_person_survival_camera", GAME, 0.0F, (mc, log) -> {
         this.originalCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
      });
      s.action("stage_released_survival_daily_offer", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.hunter = p.getUUID();
         this.originalSave = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
         this.originalStats = CloverStats.stats(p);
         this.originalBasket = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
         this.originalLevel = p.level().dimension();
         this.originalPos = p.position();
         this.yaw = p.getYRot();
         this.pitch = p.getXRot();
         this.originalMode = p.gameMode.getGameModeForPlayer();
         this.originalDifficulty = p.level().getServer().getWorldData().getDifficulty();
         p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
         this.originalHealth = p.getHealth();
         this.originalFood = p.getFoodData().getFoodLevel();
         this.originalSlot = p.getInventory().getSelectedSlot();

         for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            this.originalInventory.add(p.getInventory().getItem(i).copy());
         }

         ServerLevel hage = HageQa.hage(p);
         this.originalTime = hage.getDefaultClockTime();
         this.oldTime = (Boolean)hage.getGameRules().get(GameRules.ADVANCE_TIME);
         hage.getGameRules().set(GameRules.ADVANCE_TIME, false, hage.getServer());
         QuestQa.goTo(p, "farmstead");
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
            throw new IllegalStateException("Cannot stage the released hunt");
         } else {
            CloverStats.setRace(p, "human", "commoner");
            CloverStats.setLevel(p, 7);
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            QuestQa.month(p, "june");
            QuestQa.start(p, "prelude/er_tusks");
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, LivingDeathEvent.class, this.lootSample);
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, EntityInteract.class, this.farmerUse);
            return null;
         }
      }));
      s.action("morning_farmer_at_home", GAME, 0.0F, (mc, log) -> HageQa.personalHour(mc, 9));
      s.action("track_the_daily_offer", GAME, 0.2F, (mc, log) -> QuestClientModel.track("prelude/er_tusks"));
      this.farmer(s, "accept", "er_tusks_take");
      tally(s, "start_at_zero", 0, false);
      s.capture("three_tusks_zero", GAME, 0.2F);
      go(s, "first_hunt", "f_sv");
      this.hunt(s, "every_kill_drops_two", 2, 2);
      tally(s, "two_dead_two_collected", 2, true);
      go(s, "return_short", "farmstead");
      this.farmer(s, "short_hand_in", null);
      s.check(
         "two_remain_with_player_and_no_completion",
         GAME,
         0.2F,
         mc -> server(mc, p -> this.kills == 2 && owned(p) == 2 && active(p, "s2") && completions(p) == 0)
      );
      s.action("load_older_save_already_on_farmer_step", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         JsonObject old = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().deepCopy();
         JsonObject progress = old.getAsJsonObject("quests").getAsJsonObject("prelude/er_tusks");
         progress.addProperty("step", 2);
         progress.addProperty("count", 0);
         QuestQa.load(p, old.toString());
         return null;
      }));
      tally(s, "existing_short_save_recovers_hunting_direction", 2, false);
      go(s, "return_for_replacement", "f_sv");
      this.hunt(s, "third_kill_drops_third_tusk", 3, 3);
      s.action(
         "drop_rate_matches_restored_chance",
         GAME,
         0.0F,
         (mc, log) -> HageQa.result(
            log,
            "tusk_per_kill",
            this.kills == 3 && server(mc, TuskHandInScenario::owned) == 3,
            "kills " + this.kills + ", tusks " + server(mc, TuskHandInScenario::owned) + " (dropChance 1.0)"
         )
      );
      tally(s, "three_owned_return_to_farmer", 3, true);
      go(s, "after_collecting", "farmstead");
      s.action("close_survival_save_with_actual_tusks", GAME, 0.2F, (mc, log) -> mc.disconnectFromWorld(Component.empty()));
      s.waitFor("world_closed", ClientAudit.AnyScreen.class, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      s.action(
         "reopen_saved_hunt",
         ClientAudit.AnyScreen.class,
         0.0F,
         (mc, log) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      tally(s, "three_after_actual_reopen", 3, false);
      this.farmerContact(s, "open_before_loss", "er_tusks_give");
      int[] chestSlot = new int[]{-1};
      ItemStack[] priorChestStack = new ItemStack[]{ItemStack.EMPTY};
      s.action("store_one_tusk_before_hand_in", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (p.getInventory().getItem(i).is(Errands.item("boar_tusk"))) {
               PlayerEnderChestContainer chest = p.getEnderChestInventory();
               chestSlot[0] = chest.getContainerSize() - 1;
               priorChestStack[0] = chest.removeItemNoUpdate(chestSlot[0]);
               chest.setItem(chestSlot[0], p.getInventory().removeItem(i, 1));
               break;
            }
         }

         if (chestSlot[0] < 0) {
            throw new IllegalStateException("Missing carried tusk");
         } else {
            return null;
         }
      }));
      s.action("submit_previously_open_hand_in", GAME, 0.0F, (mc, log) -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         if (box != null && !box.replies().isEmpty()) {
            QuestClientModel.reply(box.replies().getFirst().index());
         }
      });
      s.waitFor("unpaid_dialogue_cannot_commit", GAME, 0.2F, 12.0F, mc -> server(mc, p -> completions(p) == 0 && owned(p) == 2 && active(p, "s2")));
      s.action("dismiss_expired_dialogue_if_visible", GAME, 0.0F, (mc, log) -> {
         if (QuestClientModel.dialogue() != null) {
            QuestClientModel.closeDialogue();
         }
      });
      tally(s, "item_loss_restores_hunt", 2, false);
      this.farmer(s, "refused_again_after_item_loss", null);
      s.action("retrieve_the_same_physical_tusk", GAME, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         PlayerEnderChestContainer chest = p.getEnderChestInventory();
         ItemStack stored = chest.removeItemNoUpdate(chestSlot[0]);
         if (stored.is(Errands.item("boar_tusk")) && p.getInventory().add(stored)) {
            chest.setItem(chestSlot[0], priorChestStack[0]);
            this.trustAtReady = QuestService.state(p).trust.getOrDefault("farmer", 0);
            return null;
         } else {
            throw new IllegalStateException("Failed to retrieve the stored tusk");
         }
      }));
      tally(s, "three_reacquired", 3, false);
      this.farmer(s, "pay_three_once", "er_tusks_give");
      s.waitFor(
         "farmer_takes_exactly_three",
         GAME,
         0.0F,
         10.0F,
         mc -> server(mc, p -> owned(p) == 0 && completions(p) == 1 && QuestService.state(p).trust.getOrDefault("farmer", 0) == this.trustAtReady + 1)
      );
      s.capture("three_tusks_paid_and_completed", GAME, 0.3F);
      s.action("record_completed_payment", GAME, 0.0F, (mc, log) -> this.paidXp = server(mc, p -> QuestService.state(p).xpEarned));
      this.farmer(s, "visit_again_after_payment", null);
      s.check(
         "no_duplicate_reward_or_payment",
         GAME,
         0.3F,
         mc -> server(
            mc,
            p -> completions(p) == 1
               && owned(p) == 0
               && QuestService.state(p).xpEarned == this.paidXp
               && QuestService.state(p).trust.getOrDefault("farmer", 0) == this.trustAtReady + 1
         )
      );
      s.action(
         "restore_previous_hage_clock",
         GAME,
         0.0F,
         (mc, log) -> {
            IntegratedServer srv = mc.getSingleplayerServer();
            srv.executeBlocking(
               () -> srv.getCommands()
                  .performPrefixedCommand(srv.createCommandSourceStack(), "execute in blockclover:hage run time set " + Math.floorMod(this.originalTime, 24000))
            );
         }
      );
      s.action("restore_fixture", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         NeoForge.EVENT_BUS.unregister(this.farmerUse);
         NeoForge.EVENT_BUS.unregister(this.lootSample);
         MinecraftServer srv = p.level().getServer();
         HageQa.hage(p).getGameRules().set(GameRules.ADVANCE_TIME, this.oldTime, srv);
         p.teleportTo(srv.getLevel(this.originalLevel), this.originalPos.x, this.originalPos.y, this.originalPos.z, Set.of(), this.yaw, this.pitch, true);

         for (int i = 0; i < this.originalInventory.size(); i++) {
            p.getInventory().setItem(i, this.originalInventory.get(i));
         }

         p.getInventory().setSelectedSlot(this.originalSlot);
         p.setData(CloverAttachments.FARM_BASKET, this.originalBasket);
         CloverStats.set(p, this.originalStats);
         p.setHealth(this.originalHealth);
         p.getFoodData().setFoodLevel(this.originalFood);
         if (this.originalDifficulty != null) {
            srv.setDifficulty(this.originalDifficulty, true);
         }

         QuestQa.load(p, this.originalSave);
         p.setGameMode(this.originalMode);
         return null;
      }));
      s.action("restore_camera", GAME, 0.0F, (mc, log) -> mc.options.setCameraType(this.originalCamera));
      s.done(GAME, 0.2F);
   }

   private static int owned(ServerPlayer p) {
      return p.getInventory().countItem(Errands.item("boar_tusk"));
   }

   private static boolean active(ServerPlayer p, String step) {
      QuestData.Step current = QuestService.currentStep(p, "prelude/er_tusks");
      return current != null && current.id.equals(step);
   }

   private static int completions(ServerPlayer p) {
      return QuestService.state(p).quests.get("prelude/er_tusks").completions;
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static void go(ClientAudit.Script s, String phase, String place) {
      s.action(phase, GAME, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         if (!QuestQa.goTo(p, place)) {
            throw new IllegalStateException("Missing site " + place);
         } else {
            return null;
         }
      }));
   }

   private static boolean shows(String value, int count) {
      return value.toLowerCase(Locale.ROOT).contains("tusk") && value.replaceAll("\\s+", "").contains(count + "/3");
   }

   private static void tally(ClientAudit.Script s, String phase, int count, boolean journal) {
      s.waitFor(
         phase + "_tracker",
         GAME,
         0.1F,
         60.0F,
         mc -> {
            QuestView.TrackerView t = QuestClientModel.view().tracker();
            return t != null
               && "prelude/er_tusks".equals(t.quest())
               && shows(String.join(" ", QuestUiQa.trackerLines()), count)
               && server(mc, p -> owned(p) == count && active(p, count == 3 ? "s3" : "s2"));
         }
      );
      if (journal) {
         s.capture(phase + "_hud", GAME, 0.3F);
         s.action(phase + "_open_journal", GAME, 0.1F, (mc, log) -> ClientAudit.Script.tapKey(mc, 74));
         s.waitFor(
            phase + "_journal_owned_required",
            QuestJournalScreen.class,
            0.25F,
            6.0F,
            mc -> shows(
               ((QuestJournalScreen)mc.gui.screen()).displayedObjective() + " " + ((QuestJournalScreen)mc.gui.screen()).displayedObjectiveCount(), count
            )
         );
         s.capture(phase + "_journal", QuestJournalScreen.class, 0.3F);
         s.key(phase + "_close_journal", QuestJournalScreen.class, 0.2F, 74);
      }
   }

   private void farmer(ClientAudit.Script s, String phase, String dialogue) {
      this.farmerContact(s, phase, dialogue);
      if (dialogue == null) {
         s.action(phase + "_inspect_refusal", GAME, 0.3F, (mc, log) -> {
            boolean paid = server(mc, p -> {
               QuestState.Session box = QuestService.state(p).session;
               return box != null && "er_tusks_give".equals(box.dialogue);
            });
            HageQa.result(log, phase + "_no_hand_in_box", !paid, "Farmer use received; current carried tusks " + server(mc, TuskHandInScenario::owned));
            if (QuestClientModel.dialogue() != null) {
               QuestClientModel.closeDialogue();
            }
         });
      } else {
         s.waitFor(phase + "_finish_dialogue", GAME, 0.25F, 12.0F, mc -> {
            QuestDialoguePayload box = QuestClientModel.dialogue();
            if (box == null) {
               return server(mc, p -> dialogue.endsWith("take") ? active(p, "s2") : completions(p) == 1);
            } else {
               if (mc.level.getGameTime() % 5L == 0L && !box.replies().isEmpty()) {
                  QuestClientModel.reply(box.replies().getFirst().index());
               }

               return false;
            }
         });
      }
   }

   private void farmerContact(ClientAudit.Script s, String phase, String dialogue) {
      s.action(phase + "_before_use", GAME, 0.0F, (mc, log) -> this.beforeClick = server(mc, p -> this.uses));
      Vec3[] at = new Vec3[]{null};
      s.waitFor(phase + "_find_farmer", ClientAudit.AnyScreen.class, 0.0F, 18.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         if (mc.level == null) {
            return false;
         } else {
            for (Entity entity : mc.level.entitiesForRendering()) {
               if (entity instanceof CloverPerson person && "farmer".equals(person.npcId()) && !person.faded()) {
                  at[0] = person.position();
                  return true;
               }
            }

            return false;
         }
      });
      s.action(
         phase + "_approach_farmer",
         GAME,
         0.0F,
         (mc, log) -> {
            if (at[0] == null) {
               throw new IllegalStateException(
                  "No visible farmer at "
                     + mc.player.position()
                     + "; tracker "
                     + QuestUiQa.trackerLines()
                     + "; state "
                     + server(mc, p -> QuestService.state(p).place)
               );
            } else {
               Vec3 pos = at[0];
               HageQa.teleport(mc, pos.x - 1.6, pos.y, pos.z, -90.0F, 0.0F, GameType.SURVIVAL);
               log.log("Farmer at " + pos + ", tracker " + QuestUiQa.trackerLines());
            }
         }
      );
      long[] retry = new long[]{0L};
      s.waitFor(
         phase + "_use_farmer",
         GAME,
         0.3F,
         15.0F,
         mc -> {
            QuestDialoguePayload box = QuestClientModel.dialogue();
            if (this.uses <= this.beforeClick
               || dialogue != null
                  && (box == null || !server(mc, p -> QuestService.state(p).session != null && dialogue.equals(QuestService.state(p).session.dialogue)))) {
               for (Entity entity : mc.level.entitiesForRendering()) {
                  if (entity instanceof CloverPerson person && "farmer".equals(person.npcId()) && !person.faded() && !(person.distanceToSqr(mc.player) > 12.0)) {
                     PreludeBot.look(mc, person.getEyePosition().add(0.0, -0.3, 0.0));
                     if (mc.level.getGameTime() >= retry[0] && mc.player.hasLineOfSight(person)) {
                        mc.gameMode
                           .interact(mc.player, person, new EntityHitResult(person, person.getEyePosition().add(0.0, -0.3, 0.0)), InteractionHand.MAIN_HAND);
                        retry[0] = mc.level.getGameTime() + 8L;
                     }
                  }
               }

               return false;
            } else {
               return true;
            }
         }
      );
      s.action(phase + "_actual_server_interaction", GAME, 0.0F, (mc, log) -> {
         if (this.uses <= this.beforeClick) {
            throw new IllegalStateException("Farmer use never reached the server at " + mc.player.position());
         } else {
            QuestDialoguePayload box = QuestClientModel.dialogue();
            log.log("Farmer received use, box " + (box == null ? "none" : box.text()) + "; " + QuestUiQa.trackerLines());
         }
      });
   }

   private void hunt(ClientAudit.Script s, String phase, int goalKills, int goalOwned) {
      int[] ticks = new int[]{0};
      s.waitFor(
         phase,
         GAME,
         0.15F,
         150.0F,
         mc -> {
            if (server(mc, p -> this.kills == goalKills && owned(p) == goalOwned)) {
               PreludeBot.release(mc);
               return true;
            } else {
               List<Integer> ids = server(mc, p -> Encounters.foes(p).stream().filter(LivingEntity::isAlive).<Integer>map(Entity::getId).toList());
               Entity foe = ids.stream()
                  .<Entity>map(mc.level::getEntity)
                  .filter(e -> e != null && e.isAlive())
                  .min(Comparator.comparingDouble(mc.player::distanceToSqr))
                  .orElse(null);
               ItemEntity drop = mc.level
                  .getEntitiesOfClass(ItemEntity.class, mc.player.getBoundingBox().inflate(20.0), item -> item.getItem().is(Errands.item("boar_tusk")))
                  .stream()
                  .min(Comparator.comparingDouble(mc.player::distanceToSqr))
                  .orElse(null);
               Entity target = (Entity)(drop != null ? drop : (this.kills < goalKills ? foe : null));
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
                     server(mc, p -> {
                        Vec3 at = SiteGround.near(p.level(), pos.add(drop != null ? 0.0 : 1.4, 0.0, 0.0), 2);
                        if (at != null) {
                           p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), p.getYRot(), 0.0F, true);
                        }

                        return null;
                     });
                  }

                  return false;
               }
            }
         }
      );
      s.action(
         phase + "_actual_loot_count",
         GAME,
         0.0F,
         (mc, log) -> log.log("Owned quest boars defeated " + this.kills + "; physical tusks " + server(mc, TuskHandInScenario::owned))
      );
   }
}
