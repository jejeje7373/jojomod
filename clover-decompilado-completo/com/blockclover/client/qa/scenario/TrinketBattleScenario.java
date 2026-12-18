package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ClientWorldInteract;
import com.blockclover.client.loot.LootRevealScreen;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.loot.RewardChests;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.loot.TrinketLoot;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.LootRevealPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.HealthCombatActivity;
import java.util.List;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class TrinketBattleScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final String ROAD_RING = "warden_iron_ring";
   private static final String ROAD_ID = "road:west_portal";
   private RoadTrinkets.Collection original;
   private CloverPlayerGrimoire book;
   private GameType mode;
   private Difficulty difficulty;
   private float health;
   private long deadline;
   private long fireballEnd;
   private String reward;

   @Override
   public String description() {
      return "Reward chest and Equipment swaps with Battle Mode on and off";
   }

   @Override
   public long timeoutSeconds() {
      return 90L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.command("flat_world", GAME, 0.3F, "execute in minecraft:overworld run tp @a 2680.5 -60 2680.5 0 20");
      s.waitFor("on_flat", GAME, 0.3F, 12.0F, mc -> mc.level.dimension() == Level.OVERWORLD && Math.abs(mc.player.getX() - 2680.5) < 1.0);
      s.action("stage_owned_ring_and_book", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.original = RoadTrinkets.of(p);
         this.book = CloverPlayerGrimoire.of(p);
         this.mode = p.gameMode();
         this.difficulty = p.level().getDifficulty();
         this.health = p.getHealth();
         this.deadline = (Long)p.getData(CloverAttachments.STAT_COMBAT_UNTIL);
         p.level().getServer().setDifficulty(Difficulty.PEACEFUL, true);
         p.setGameMode(GameType.SURVIVAL);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("magna")));
         p.setData(CloverAttachments.ROAD_TRINKETS, new RoadTrinkets.Collection(Map.of("west_portal", "warden_iron_ring"), Map.of()));
         CloverStats.apply(p);
         p.setHealth(p.getMaxHealth());
         return null;
      }));
      s.waitFor(
         "book_and_ring_synced",
         GAME,
         0.0F,
         10.0F,
         mc -> mc.player.onGround() && CloverPlayerGrimoire.is(mc.player, "magna") && RoadTrinkets.of(mc.player).piece("road:west_portal") != null
      );
      this.exercise(s, true, "prelude/m7");
      this.exercise(s, false, "prelude/aug_stronghold");
      s.action("launch_fireball", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         Vec3 at = p.position();
         CloverMagnaKit.Page page = CloverMagnaKit.page("magna_exploding_fireball");
         long start = p.level().getGameTime() - page.beat("travel");
         this.fireballEnd = start + page.beat("end");
         CloverMagnaCombat.launch(p, new CastStartPayload(p.getId(), "magna_exploding_fireball", start, at, 0.0F, 0.0F, at.add(0.0, 4.0, 15.0), at.y, 12));
         return null;
      }));
      s.action(
         "check_live_spell",
         GAME,
         0.4F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               RoadTrinkets.equip(p, "ring", "");
               HageQa.result(
                  a,
                  "live_fireball_blocks_removal",
                  CloverStats.fightingNow(p) && "road:west_portal".equals(RoadTrinkets.of(p).worn().get("ring")),
                  RoadTrinkets.of(p).worn().toString()
               );
               return null;
            }
         )
      );
      s.waitFor("past_fireball_end", GAME, 0.0F, 8.0F, mc -> mc.level.getGameTime() > this.fireballEnd + 3L);
      s.action(
         "wear_passive_equipment",
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               RoadTrinkets.equip(p, "ring", this.reward);
               HageQa.result(
                  a,
                  "combat_released",
                  !CloverStats.fightingNow(p) && CloverStats.recentCombat(p) && this.reward.equals(RoadTrinkets.of(p).worn().get("ring")),
                  "fireball finished, scorch remains"
               );
               p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("luck")));
               CloverPages.qaOpenAll(p);
               CloverMana.fillFresh(p);
               CloverLuckCombat.qaPreEquip(p, "luck_thunder_god_boots");
               return null;
            }
         )
      );
      s.action(
         "restore",
         GAME,
         0.4F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               RoadTrinkets.equip(p, "ring", "road:west_portal");
               HageQa.result(
                  a,
                  "idle_boots_allow_swap",
                  CloverLuckCombat.handlesMelee(p) && CloverStats.recentCombat(p) && "road:west_portal".equals(RoadTrinkets.of(p).worn().get("ring")),
                  RoadTrinkets.of(p).worn().toString()
               );
               CloverLuckCombat.clearEquipment(p);
               p.setData(CloverAttachments.ROAD_TRINKETS, this.original);
               p.setData(CloverAttachments.BOUND_GRIMOIRES, this.book);
               p.setData(CloverAttachments.STAT_COMBAT_UNTIL, this.deadline);
               CloverStats.syncResetWindow(p);
               RewardChests.opened().stream().filter(c -> p.getUUID().equals(c.owner())).forEach(Entity::discard);
               p.level().getServer().setDifficulty(this.difficulty, true);
               p.setGameMode(this.mode);
               CloverStats.apply(p);
               p.setHealth(this.health);
               return null;
            }
         )
      );
      s.done(GAME, 0.3F);
   }

   private void exercise(ClientAudit.Script s, boolean battle, String quest) {
      String name = battle ? "battle_on" : "battle_off";
      s.action(name + "_toggle", GAME, 0.0F, (mc, a) -> {
         if (BattleMode.on() != battle) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      s.waitFor(name + "_stance", GAME, 0.0F, 6.0F, mc -> BattleMode.on() == battle && BattleMode.bookDrawn(mc.player) == battle);
      s.action(
         name + "_award",
         GAME,
         0.2F,
         (mc, a) -> HageQa.result(a, name + "_reward_chest", HageQa.onServer(mc, p -> TrinketLoot.awardChest(p, quest).isPresent()), quest)
      );
      int[] aimed = new int[]{0};
      s.waitFor(name + "_aim_at_chest", GAME, 0.0F, 12.0F, mc -> {
         RewardChestEntity chest = LootRevealScenario.clientChest(mc);
         if (chest == null) {
            return false;
         } else {
            BattleInteractLogsScenario.steerCrosshair(mc, chest.getBoundingBox().getCenter());
            aimed[0] = mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == chest && ClientWorldInteract.claimsUse(mc) ? aimed[0] + 1 : 0;
            return aimed[0] >= 3;
         }
      });
      s.capture(name + "_chest", GAME, 0.1F);
      s.action(
         name + "_use",
         GAME,
         0.0F,
         (mc, a) -> {
            HageQa.onServer(
               mc,
               p -> {
                  if (battle) {
                     HealthCombatActivity.pursued(p);
                  } else {
                     boolean hit = p.hurtServer(p.level(), p.damageSources().generic(), 1.0F);
                     RoadTrinkets.equip(p, "ring", "");
                     HageQa.result(
                        a,
                        "hit_blocks_removal",
                        hit && CloverStats.fightingNow(p) && "road:west_portal".equals(RoadTrinkets.of(p).worn().get("ring")),
                        "hurtTime=" + p.hurtTime
                     );
                  }

                  return null;
               }
            );
            KeyMapping.click(mc.options.keyUse.getKey());
         }
      );
      s.waitFor(name + "_popup_ready", ClientAudit.AnyScreen.class, 0.0F, 8.0F, mc -> {
         LootRevealScreen popup = LootRevealScreen.current();
         return popup != null && !popup.guarded() && popup.showing() && popup.drawn()[2] > 0;
      });
      s.action(name + "_click_popup_equip", LootRevealScreen.class, 0.1F, (mc, a) -> {
         LootRevealScreen popup = LootRevealScreen.current();
         LootRevealPayload.Piece ring = popup.pieces().stream().filter(piece -> piece.bound()).findFirst().orElseThrow();
         this.reward = ring.id();
         double[] centre = popup.controlCentre("equip" + popup.pieces().indexOf(ring));
         LootRevealScenario.click(popup, centre[0], centre[1]);
      });
      this.verify(s, name + "_reward", battle, LootRevealScreen.class, false);
      s.key(name + "_dismiss", LootRevealScreen.class, 0.0F, 256);
      EquipmentEntryScenario.openWithE(s, name);
      EquipmentEntryScenario.click(s, name + "_equipment", "tab.equipment");
      s.waitFor(name + "_slots", SHEET, 0.0F, 5.0F, mc -> EquipmentEntryScenario.hasRegion(mc, "gear.slot.ring"));
      EquipmentEntryScenario.click(s, name + "_rings", "gear.slot.ring");
      s.waitFor(name + "_owned", SHEET, 0.0F, 5.0F, mc -> EquipmentEntryScenario.hasRegion(mc, "gear.item.warden_iron_ring"));
      EquipmentEntryScenario.click(s, name + "_select", "gear.item.warden_iron_ring");
      s.waitFor(name + "_selected", SHEET, 0.0F, 5.0F, mc -> "warden_iron_ring".equals(((CloverStatSheetScreen)mc.gui.screen()).selectedEquipment()));
      EquipmentEntryScenario.click(s, name + "_equip_from_inventory", "gear.apply");
      this.verify(s, name + "_inventory", battle, SHEET, true);
      s.key(name + "_close", SHEET, 0.0F, 69);
   }

   private void verify(ClientAudit.Script s, String name, boolean battle, Class<?> screen, boolean inventory) {
      s.waitFor(
         name + "_synced", screen, 0.0F, 4.0F, mc -> (inventory ? "road:west_portal" : this.reward).equals(RoadTrinkets.of(mc.player).worn().get("ring"))
      );
      s.action(
         name + "_server",
         screen,
         0.0F,
         (mc, a) -> {
            RoadTrinkets.Collection gear = RoadTrinkets.of(mc.player);
            boolean stance = BattleMode.on() == battle && BattleMode.bookDrawn(mc.player) == battle;
            HageQa.onServer(
               mc,
               p -> {
                  HageQa.result(
                     a,
                     name + "_during_reset_lock",
                     stance
                        && CloverMeleeCombo.bookBattle(p) == battle
                        && CloverStats.recentCombat(p)
                        && !CloverStats.fightingNow(p)
                        && gear.equals(RoadTrinkets.of(p))
                        && gear.piece(this.reward) != null
                        && gear.piece("road:west_portal") != null,
                     "battle="
                        + CloverMeleeCombo.bookBattle(p)
                        + ", worn="
                        + gear.worn()
                        + ", reset ticks left="
                        + ((Long)p.getData(CloverAttachments.STAT_COMBAT_UNTIL) - CloverStats.worldClock(p))
                  );
                  return null;
               }
            );
         }
      );
      s.capture(name + "_worn", screen, 0.2F);
   }
}
