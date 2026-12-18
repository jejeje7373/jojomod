package com.blockclover.client.qa.scenario;

import com.blockclover.client.loot.ClientLoot;
import com.blockclover.client.loot.LootRevealScreen;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.combat.Combat;
import com.blockclover.combat.Strike;
import com.blockclover.loot.LootRules;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.loot.RewardChests;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.loot.TrinketLoot;
import com.blockclover.network.LootRevealPayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverEntities;
import com.blockclover.stats.CloverStats;
import com.mojang.authlib.GameProfile;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class LootChestScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String FENCE = "prelude/may_west_fence";
   private static final String REVCHI = "prelude/m7";
   private static final String BOAR = "prelude/ev_boar";
   private static final String WORLD = System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat");
   private RoadTrinkets.Collection original;
   private Difficulty originalDifficulty;
   private GameType originalMode;
   private Set<String> before = Set.of();
   private Map<String, Double> rowsBefore = Map.of();
   private String keepsakeId = "";
   private String relogToken = "";

   @Override
   public String description() {
      return "Hage loot part B: reward chest stand, owner-only open, popup, equip, collection, exit, relog, death";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.bloomShots(s);
      s.action("stage_fence_fight", GAME, 0.5F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.original = RoadTrinkets.of(p);
         this.originalDifficulty = p.level().getDifficulty();
         this.originalMode = p.gameMode();
         p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
         p.setGameMode(GameType.SURVIVAL);
         p.setData(CloverAttachments.ROAD_TRINKETS, RoadTrinkets.Collection.EMPTY);
         QuestQa.reset(p);
         QuestQa.month(p, "may");
         QuestQa.complete(p, "prelude/may_mark");
         p.setData(CloverAttachments.ROAD_TRINKETS, RoadTrinkets.Collection.EMPTY);
         QuestQa.start(p, "prelude/may_west_fence");
         QuestQa.step(p, "prelude/may_west_fence");
         return QuestQa.goTo(p, "farmstead");
      }));
      s.waitFor("fence_wolves_spawn", ANY, 0.0F, 20.0F, mc -> server(mc, p -> Encounters.foes(p).stream().filter(LivingEntity::isAlive).count() >= 2L));
      s.action("kill_wolves_real_damage", ANY, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> {
         for (Mob m : Encounters.foes(p)) {
            if (m.isAlive()) {
               Combat.strike(p, m, Strike.hand(500.0, 0, 0.0));
            }
         }

         return null;
      }));
      s.waitFor("wolves_dead", ANY, 0.0F, 12.0F, mc -> server(mc, p -> Encounters.foes(p).stream().noneMatch(LivingEntity::isAlive)));
      s.action(
         "hand_in_to_farmer",
         ANY,
         0.5F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               QuestQa.step(p, "prelude/may_west_fence");
               Map<String, RoadTrinkets.PendingChest> chests = RoadTrinkets.of(p).chests();
               HageQa.result(
                  a,
                  "quest_done_writes_pending_chest",
                  chests.values().stream().anyMatch(c -> c.quest().equals("prelude/may_west_fence") && c.pool().equals("skirmish")),
                  chests.toString()
               );
               face(p, 0.0F, 20.0F);
               return null;
            }
         )
      );
      s.action("award_major_later", ANY, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> TrinketLoot.awardChest(p, "prelude/m7")));
      s.waitFor("chest_stands", ANY, 0.0F, 12.0F, mc -> server(mc, p -> RewardChests.standing(p) != null) && clientChest(mc) != null);
      s.capture("chest_spawn_rise", ANY, 0.15F);
      s.capture("chest_standing_common", ANY, 1.2F);
      s.action(
         "chest_on_real_ground",
         ANY,
         1.3F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               RewardChestEntity c = RewardChests.standing(p);
               BlockPos below = BlockPos.containing(c.getX(), c.getY() - 0.05, c.getZ());
               boolean ground = !c.level().getBlockState(below).getCollisionShape(c.level(), below).isEmpty();
               boolean clear = c.level().noCollision(c, c.getBoundingBox().deflate(0.02));
               double d = Math.sqrt(c.distanceToSqr(p));
               String oldest = RoadTrinkets.of(p).oldestChest();
               HageQa.result(
                  a,
                  "chest_in_front_on_ground",
                  ground && clear && d >= 1.0 && d <= 4.0 && c.owner().equals(p.getUUID()),
                  "ground " + ground + ", clear " + clear + ", distance " + d
               );
               HageQa.result(a, "oldest_chest_first", "prelude/may_west_fence".equals(RoadTrinkets.of(p).chests().get(oldest).quest()), "oldest " + oldest);
               return null;
            }
         )
      );

      for (String r : List.of("uncommon", "rare")) {
         s.action("tint_" + r, ANY, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            RewardChests.standing(p).setRarity(r);
            return null;
         }));
         s.capture("chest_tint_" + r, ANY, 1.0F);
      }

      s.action("tint_back_common", ANY, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         RewardChests.standing(p).setRarity("common");
         return null;
      }));
      s.action(
         "other_player_cannot_open",
         ANY,
         0.5F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               RewardChestEntity c = RewardChests.standing(p);
               FakePlayer other = FakePlayerFactory.get(
                  (ServerLevel)c.level(), new GameProfile(UUID.nameUUIDFromBytes("qa_loot_other".getBytes()), "qa_loot_other")
               );
               other.snapTo(c.getX() + 1.0, c.getY(), c.getZ(), 90.0F, 0.0F);
               InteractionResult rx = c.interact(other, InteractionHand.MAIN_HAND, c.position());
               HageQa.result(
                  a,
                  "other_player_refused",
                  !rx.consumesAction() && !c.isOpen() && !c.broadcastToPlayer(other) && RoadTrinkets.of(p).chests().size() == 2,
                  "result " + rx + ", open " + c.isOpen()
               );
               this.before = ids(p);
               return null;
            }
         )
      );
      click(s, "skirmish");
      s.capture("chest_open_lid", ANY, 0.5F);
      s.capture("chest_open_hold", ANY, 1.5F);
      s.waitFor("popup_skirmish_shows", ANY, 0.0F, 6.0F, mc -> LootRevealScreen.current() != null && LootRevealScreen.current().showing());
      s.action("popup_opens_at_burst", ANY, 0.0F, (mc, a) -> {
         long[] d = LootRevealScreen.current().openDelay();
         HageQa.result(a, "popup_opens_at_burst", d[0] >= d[1] && d[0] <= d[1] + 120L, "opened " + d[0] + " ms after received, burst " + d[1] + " ms");
      });
      s.action("payload_equals_collection_change", ANY, 0.4F, (mc, a) -> this.checkPayload(mc, a, "skirmish", 1));
      s.capture("popup_skirmish", ANY, 0.2F);
      s.action("close_skirmish_popup", ANY, 0.3F, (mc, a) -> LootRevealScreen.current().onClose());
      s.waitFor(
         "major_chest_stands",
         ANY,
         0.0F,
         12.0F,
         mc -> server(mc, p -> RewardChests.standing(p) != null && !RewardChests.standing(p).isOpen()) && clientChest(mc) != null
      );
      s.action("before_major", ANY, 0.8F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.before = ids(p);
         return null;
      }));
      click(s, "major");
      s.waitFor("popup_major_shows", ANY, 0.0F, 6.0F, mc -> LootRevealScreen.current() != null && LootRevealScreen.current().showing());
      s.action("major_payload", ANY, 0.6F, (mc, a) -> this.checkPayload(mc, a, "major", 3));
      s.capture("popup_major", ANY, 0.2F);
      s.waitFor("combat_lull", ANY, 0.0F, 5.0F, mc -> server(mc, p -> !CloverStats.fightingNow(p)));
      s.action("equip_keepsake_from_popup", ANY, 0.2F, (mc, a) -> {
         List<LootRevealPayload.Piece> pieces = LootRevealScreen.current().pieces();
         int i = 0;

         while (i < pieces.size() && !pieces.get(i).bound()) {
            i++;
         }

         this.keepsakeId = i < pieces.size() ? pieces.get(i).id() : "";
         this.rowsBefore = HageQa.onServer(mc, p -> rows(p));
         if (this.keepsakeId.isEmpty()) {
            HageQa.result(a, "major_has_keepsake", false, pieces.toString());
         } else {
            LootRevealScreen.current().equip(i);
         }
      });
      s.waitFor("keepsake_worn", ANY, 0.0F, 6.0F, mc -> RoadTrinkets.of(mc.player).worn().containsValue(this.keepsakeId));
      s.action("keepsake_stat_row_applies", ANY, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> {
         Map<String, Double> now = rows(p);
         boolean up = now.entrySet().stream().anyMatch(e -> e.getValue() > this.rowsBefore.getOrDefault(e.getKey(), 0.0));
         HageQa.result(a, "equip_from_popup_applies_row", up, this.rowsBefore + " -> " + now);
         return null;
      }));
      s.capture("popup_major_after_equip", ANY, 0.4F);
      s.action("view_collection", ANY, 0.2F, (mc, a) -> LootRevealScreen.current().viewCollection());
      s.waitFor("collection_opens", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
      s.capture("collection_view", ANY, 0.8F);
      s.action("close_collection", ANY, 0.3F, (mc, a) -> mc.gui.setScreen(null));
      this.commonDrops(s);
      longNamePopup(s);
      s.action("opened_chests_stay_in_view", ANY, 2.5F, (mc, a) -> HageQa.onServer(mc, p -> {
         List<RewardChestEntity> open = RewardChests.opened();
         HageQa.result(a, "opened_chest_stays_while_seen", open.size() == 2 && open.stream().noneMatch(Entity::isRemoved), open.toString());
         RewardChestEntity c = open.getFirst();
         float away = (float)Math.toDegrees(Math.atan2(-(p.getX() - c.getX()), p.getZ() - c.getZ()));
         double dx = p.getX() - c.getX();
         double dz = p.getZ() - c.getZ();
         double len = Math.max(0.1, Math.sqrt(dx * dx + dz * dz));
         p.teleportTo(p.level(), c.getX() + dx / len * 28.0, p.getY(), c.getZ() + dz / len * 28.0, Set.of(), away, 0.0F, true);
         return null;
      }));
      s.waitFor("opened_chests_leave_out_of_view", ANY, 0.0F, 8.0F, mc -> server(mc, p -> RewardChests.opened().isEmpty()));
      s.action("award_unopened", ANY, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.relogToken = TrinketLoot.awardChest(p, "prelude/ev_boar").orElse("");
         return null;
      }));
      s.waitFor("unopened_stands", ANY, 0.0F, 12.0F, mc -> server(mc, p -> RewardChests.standing(p) != null));
      s.action("relog_out", ANY, 0.5F, (mc, a) -> mc.disconnectFromWorld(Component.empty()));
      s.waitFor("title", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      s.action("relog_in", ANY, 2.0F, (mc, a) -> mc.createWorldOpenFlows().openWorld(WORLD, () -> {}));
      s.waitFor("back_in_world", ANY, 0.0F, 150.0F, mc -> mc.player != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null);
      s.waitFor(
         "relog_restands_chest",
         ANY,
         0.0F,
         20.0F,
         mc -> server(mc, p -> RoadTrinkets.of(p).chests().containsKey(this.relogToken) && RewardChests.standing(p) != null)
      );
      s.capture("chest_after_relog", ANY, 1.0F);
      s.command("die", GAME, 0.5F, "kill @a");
      s.action("respawn", DeathScreen.class, 1.0F, (mc, a) -> mc.player.respawn());
      s.waitFor(
         "death_keeps_chest",
         ANY,
         0.0F,
         20.0F,
         mc -> mc.player != null
            && mc.player.isAlive()
            && server(
               mc,
               p -> RoadTrinkets.of(p).chests().containsKey(this.relogToken)
                  && RewardChests.standing(p) != null
                  && RewardChests.standing(p).level() == p.level()
                  && RewardChests.standing(p).distanceToSqr(p) < 25.0
            )
      );
      s.capture("chest_after_death", ANY, 1.0F);
      s.action("restore", ANY, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> {
         RewardChestEntity c = RewardChests.standing(p);
         p.setData(CloverAttachments.ROAD_TRINKETS, this.original);
         if (c != null) {
            c.discard();
         }

         p.level().getServer().setDifficulty(this.originalDifficulty, true);
         p.setGameMode(this.originalMode);
         CloverStats.apply(p);
         return null;
      }));
      s.done(ANY, 0.5F);
   }

   private void bloomShots(ClientAudit.Script s) {
      int[] chestId = new int[]{-1};
      ArmorStand[] camera = new ArmorStand[]{null};
      s.command("bloom_noon", GAME, 0.5F, "time set 6000");
      s.command("bloom_clear", GAME, 0.0F, "weather clear");

      for (String r : List.of("common", "uncommon", "rare")) {
         s.action("bloom_stand_" + r, GAME, 0.2F, (mc, a) -> {
            Vec3[] at = HageQa.onServer(mc, p -> {
               ServerLevel level = p.level();
               level.getEntitiesOfClass(RewardChestEntity.class, p.getBoundingBox().inflate(32.0)).forEach(Entity::discard);
               Vec3 ground = SiteGround.near(level, p.position().add(6.0, 0.0, 0.0), 3, CloverEntities.REWARD_CHEST.get().getDimensions());
               if (ground == null) {
                  return null;
               } else {
                  RewardChestEntity c = RewardChestEntity.spawn(level, ground, 0.0F, r, p.getUUID(), false);
                  if (c == null) {
                     return null;
                  } else {
                     chestId[0] = c.getId();
                     double turn = Math.toRadians(40.0);
                     Vec3 out = new Vec3(Math.sin(turn), 0.0, Math.cos(turn));
                     Vec3 behind = ground.add(out.scale(6.5));
                     p.teleportTo(level, behind.x, ground.y, behind.z, Set.of(), 0.0F, 0.0F, true);
                     return new Vec3[]{ground, ground.add(out.scale(2.2)).add(0.0, 1.25, 0.0)};
                  }
               }
            });
            if (at == null) {
               HageQa.result(a, "bloom_chest_stands_" + r, false, "no ground or spawn failed");
            } else {
               Vec3 to = at[0].add(0.0, 0.5, 0.0).subtract(at[1]);
               float yaw = (float)Math.toDegrees(Math.atan2(-to.x, to.z));
               float pitch = (float)(-Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
               if (camera[0] == null) {
                  camera[0] = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
                  camera[0].getAttribute(Attributes.CAMERA_DISTANCE).setBaseValue(0.0);
                  camera[0].setInvisible(true);
               }

               ArmorStand cam = camera[0];
               cam.snapTo(at[1].x, at[1].y - cam.getEyeHeight(), at[1].z, yaw, pitch);
               cam.setYHeadRot(yaw);
               cam.xRotO = pitch;
               cam.yRotO = yaw;
               cam.yHeadRotO = yaw;
               mc.setCameraEntity(cam);
            }
         });
         s.waitFor("bloom_chest_seen_" + r, ANY, 0.0F, 10.0F, mc -> mc.level.getEntity(chestId[0]) instanceof RewardChestEntity c && c.rarity().equals(r));
         s.capture("bloom_" + r + "_closed", ANY, 1.2F);
         s.action("bloom_open_" + r, ANY, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            if (p.level().getEntity(chestId[0]) instanceof RewardChestEntity c) {
               c.triggerOpen();
            }

            return null;
         }));

         for (int[] shot : new int[][]{{8, 4}, {10, 5}, {12, 6}, {52, 26}}) {
            String name = "bloom_" + r + "_open_" + (shot[1] < 10 ? "0" + shot[1] : String.valueOf(shot[1]));
            s.waitFor(
               name + "_tick",
               ANY,
               0.0F,
               8.0F,
               mc -> mc.level.getEntity(chestId[0]) instanceof RewardChestEntity c && c.isOpen() && mc.level.getGameTime() - c.stateTick() >= shot[0]
            );
            s.capture(name, ANY, 0.0F);
         }
      }

      s.action("bloom_tidy", ANY, 0.2F, (mc, a) -> {
         mc.setCameraEntity(mc.player);
         HageQa.onServer(mc, p -> {
            if (p.level().getEntity(chestId[0]) instanceof RewardChestEntity c) {
               c.discard();
            }

            return null;
         });
      });
   }

   private static void longNamePopup(ClientAudit.Script s) {
      int[] saved = new int[3];
      s.action(
         "long_names_popup",
         ANY,
         0.0F,
         (mc, a) -> {
            saved[0] = mc.getWindow().getWidth();
            saved[1] = mc.getWindow().getHeight();
            saved[2] = (Integer)mc.options.guiScale().get();
            ClientLoot.receive(
               new LootRevealPayload(
                  false,
                  "major",
                  "prelude/m7",
                  List.of(
                     new LootRevealPayload.Piece("qa_long_1", "commoners_lucky_clover", "common", false),
                     new LootRevealPayload.Piece("qa_long_2", "hill_captains_signet", "rare", false),
                     new LootRevealPayload.Piece("qa_long_3", "matriarchs_tusk_circlet", "uncommon", true)
                  )
               )
            );
         }
      );

      for (int[] size : new int[][]{{1920, 1080}, {1280, 720}, {854, 480}}) {
         String name = "popup_long_names_" + size[0] + "x" + size[1];
         s.action(name + "_viewport", ANY, 0.0F, (mc, a) -> {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), size[0], size[1]);
            mc.options.guiScale().set(0);
         });
         s.waitFor(
            name + "_ready",
            ANY,
            0.0F,
            8.0F,
            mc -> mc.getWindow().getWidth() == size[0]
               && mc.getWindow().getHeight() == size[1]
               && LootRevealScreen.current() != null
               && LootRevealScreen.current().showing()
         );
         s.capture(name, ANY, 0.5F);
         s.action(
            name + "_centred",
            ANY,
            0.0F,
            (mc, a) -> {
               int t = QuestHud.frame().t();
               int[] d = LootRevealScreen.current().drawn();
               boolean centred = Math.abs(d[0] + d[2] / 2.0 - size[0] / 2.0) <= t
                  && Math.abs(d[1] + d[3] / 2.0 - size[1] / 2.0) <= t
                  && d[0] >= 0
                  && d[1] >= 0
                  && d[0] + d[2] <= size[0]
                  && d[1] + d[3] <= size[1];
               HageQa.result(a, name + "_centred", centred, Arrays.toString(d) + " t" + t);
            }
         );
      }

      s.action("long_names_close", ANY, 0.6F, (mc, a) -> {
         if (LootRevealScreen.current() != null) {
            LootRevealScreen.current().onClose();
         }
      });
      s.capture("hud_tracker_after_popup_854x480", ANY, 0.3F);
      s.action("long_names_restore", ANY, 0.3F, (mc, a) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), saved[0], saved[1]);
         mc.options.guiScale().set(saved[2]);
      });
   }

   private static RoadTrinkets.Collection uncleared(RoadTrinkets.Collection c, String quest) {
      return new RoadTrinkets.Collection(c.receipts(), c.worn(), c.pieces(), c.pity(), c.chests(), c.cleared().stream().filter(q -> !q.equals(quest)).toList());
   }

   private void commonDrops(ClientAudit.Script s) {
      LootRules.Data d = LootRules.data();
      List<String> skirmish = d.quests().stream().filter(q -> q.pool().equals("skirmish")).map(LootRules.Quest::id).toList();
      RoadTrinkets.Collection[] saved = new RoadTrinkets.Collection[1];
      String[] commonId = new String[]{""};
      s.action(
         "skirmish_30_unseeded",
         ANY,
         0.3F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               saved[0] = RoadTrinkets.of(p);
               int[] n = new int[3];
               int streak = 0;
               int worst = 0;

               for (int i = 0; i < 30; i++) {
                  String q = skirmish.get(i % skirmish.size());
                  p.setData(CloverAttachments.ROAD_TRINKETS, uncleared(RoadTrinkets.of(p), q));
                  String token = TrinketLoot.awardChest(p, q).orElseThrow();
                  String r = TrinketLoot.openChest(p, token).getFirst().rarity();
                  n[LootRules.rarityOrder(d, r)]++;
                  streak = r.equals("common") ? streak + 1 : 0;
                  worst = Math.max(worst, streak);
               }

               HageQa.result(
                  a,
                  "skirmish_30_has_commons",
                  n[0] > 0 && n[2] == 0 && worst <= d.pity().uncommonGuaranteeAfter(),
                  "common " + n[0] + " / uncommon " + n[1] + " / rare " + n[2] + ", longest run without an Uncommon " + worst
               );
               p.setData(CloverAttachments.ROAD_TRINKETS, saved[0]);
               return null;
            }
         )
      );
      s.action("seeded_skirmish_common", ANY, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> {
         String q = skirmish.getFirst();
         RoadTrinkets.Collection c = uncleared(saved[0], q).award(d, q, "qa_seeded", p.level().getGameTime());

         for (int seed = 1; seed < 200; seed++) {
            RoadTrinkets.Opened opened = c.open(d, "qa_seeded", RoadTrinkets.wearer(p), new LootRules.Rng(seed), () -> UUID.randomUUID().toString());
            RoadTrinkets.Owned piece = opened.pieces().getFirst();
            if (piece.rarity().equals("common") && c.best(piece.base()) == null) {
               commonId[0] = piece.id();
               p.setData(CloverAttachments.ROAD_TRINKETS, opened.next());
               PacketDistributor.sendToPlayer(p, LootRevealPayload.of(true, "skirmish", q, opened.pieces()), new CustomPacketPayload[0]);
               HageQa.result(a, "seeded_skirmish_rolls_common", true, "seed " + seed + ", " + piece.base() + " " + piece.rarity());
               return null;
            }
         }

         HageQa.result(a, "seeded_skirmish_rolls_common", false, "no Common in 200 seeds");
         return null;
      }));
      s.waitFor("popup_common_shows", ANY, 0.0F, 6.0F, mc -> LootRevealScreen.current() != null && LootRevealScreen.current().showing());
      s.action(
         "popup_and_collection_say_common_grey",
         ANY,
         0.4F,
         (mc, a) -> {
            List<LootRevealPayload.Piece> shown = LootRevealScreen.current().pieces();
            LootRules.Rarity tier = LootRules.findRarity(d, shown.getFirst().rarity());
            RoadTrinkets.Owned owned = RoadTrinkets.of(mc.player).piece(commonId[0]);
            boolean grey = tier != null && tier.id().equals("common") && tier.tone("b") == 9736325;
            HageQa.result(
               a,
               "popup_common_grey",
               shown.size() == 1
                  && shown.getFirst().id().equals(commonId[0])
                  && grey
                  && I18n.get("blockclover.loot.rarity." + tier.id(), new Object[0]).equals("Common"),
               "shown " + shown + ", tone " + (tier == null ? "none" : Integer.toHexString(tier.tone("b")))
            );
            HageQa.result(
               a,
               "collection_holds_common",
               owned != null && owned.rarity().equals("common") && RoadTrinkets.of(mc.player).best(owned.base()).id().equals(commonId[0]),
               "owned " + owned
            );
         }
      );
      s.capture("popup_seeded_common", ANY, 0.2F);
      s.action("common_view_collection", ANY, 0.2F, (mc, a) -> LootRevealScreen.current().viewCollection());
      s.waitFor("common_collection_opens", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
      s.capture("collection_with_common", ANY, 0.8F);
      s.action("common_drops_restore", ANY, 0.3F, (mc, a) -> {
         mc.gui.setScreen(null);
         HageQa.onServer(mc, p -> {
            p.setData(CloverAttachments.ROAD_TRINKETS, saved[0]);
            return null;
         });
      });
   }

   private static void click(ClientAudit.Script s, String label) {
      s.action("owner_clicks_" + label, ANY, 0.2F, (mc, a) -> {
         RewardChestEntity c = clientChest(mc);
         mc.gameMode.interact(mc.player, c, new EntityHitResult(c, c.position().add(0.0, 0.5, 0.0)), InteractionHand.MAIN_HAND);
      });
      s.waitFor(
         label + "_chest_opens",
         ANY,
         0.0F,
         5.0F,
         mc -> server(mc, p -> RewardChests.opened().stream().anyMatch(c -> c.owner().equals(p.getUUID()) && c.isOpen() && c.ticksInState() < 40L))
      );
   }

   private void checkPayload(Minecraft mc, ClientAudit.Script a, String pool, int count) throws Exception {
      List<LootRevealPayload.Piece> shown = LootRevealScreen.current().pieces();
      Set<String> gained = HageQa.onServer(mc, LootChestScenario::ids);
      gained.removeAll(this.before);
      Set<String> shownIds = new HashSet<>(shown.stream().map(LootRevealPayload.Piece::id).toList());
      boolean keepsake = !pool.equals("major") || shown.stream().anyMatch(LootRevealPayload.Piece::bound);
      HageQa.result(
         a,
         "popup_" + pool + "_equals_collection_change",
         shownIds.equals(gained) && shown.size() == count && keepsake,
         "shown " + shown + ", gained " + gained
      );
   }

   private static Set<String> ids(ServerPlayer p) {
      Set<String> out = new HashSet<>();

      for (RoadTrinkets.Owned o : RoadTrinkets.of(p).pieces()) {
         out.add(o.id());
      }

      return out;
   }

   private static Map<String, Double> rows(ServerPlayer p) {
      return RoadTrinkets.gear(RoadTrinkets.of(p), RoadTrinkets.wearer(p), RoadTrinkets.healthy(p)).rows();
   }

   private static void face(ServerPlayer p, float yaw, float pitch) {
      p.teleportTo(p.level(), p.getX(), p.getY(), p.getZ(), Set.of(), yaw, pitch, true);
   }

   private static RewardChestEntity clientChest(Minecraft mc) {
      if (mc.level != null && mc.player != null) {
         RewardChestEntity best = null;

         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof RewardChestEntity c && !c.isOpen() && (best == null || c.distanceToSqr(mc.player) < best.distanceToSqr(mc.player))) {
               best = c;
            }
         }

         return best;
      } else {
         return null;
      }
   }

   private static boolean server(Minecraft mc, Function<ServerPlayer, Boolean> fn) {
      try {
         return mc.getSingleplayerServer() != null && Boolean.TRUE.equals(HageQa.onServer(mc, fn));
      } catch (Exception var3) {
         return false;
      }
   }
}
