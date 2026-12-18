package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.CombatSwings;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.MeleeContactShape;
import com.blockclover.combat.MoveHits;
import com.blockclover.combat.Strike;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.EquipTrinketPayload;
import com.blockclover.npc.CloverFighter;
import com.blockclover.quest.QuestService;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.StatRules;
import com.google.gson.JsonElement;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class RoadTrinketsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Map<String, List<String>> POOLS = Map.of(
      "washout",
      List.of("copper_cuff", "braided_cord", "bell_bangle"),
      "west_portal",
      List.of("warden_iron_ring", "cinder_seal_ring"),
      "temple",
      List.of("mural_circlet", "limestone_circlet")
   );
   private static final RoadTrinkets.Collection SAVED = new RoadTrinkets.Collection(
      Map.of("washout", "bell_bangle", "west_portal", "warden_iron_ring", "temple", "limestone_circlet"),
      Map.of("bracelet", "bell_bangle", "ring", "warden_iron_ring", "crown", "limestone_circlet")
   );
   private final RoadTrinkets.Collection empty = RoadTrinkets.Collection.EMPTY;
   private RoadTrinkets.Collection original;
   private CloverPlayerGrimoire originalBook;
   private GameType originalMode;
   private Boolean originalAntiFlag;
   private Mob spellTarget;
   private double expectedHit;

   @Override
   public String description() {
      return "Seven Road to Kikka trinkets, reward eligibility, equipment authority and persistence";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("isolate_bulk_reward_notifications", GAME, 0.0F, (mc, audit) -> QuestUiQa.hold(true));
      s.action(
         "road_piece_grants_and_buffs",
         GAME,
         0.5F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               this.original = RoadTrinkets.of(p);
               this.originalBook = CloverPlayerGrimoire.of(p);
               this.originalMode = p.gameMode();
               p.setGameMode(GameType.SURVIVAL);
               this.originalAntiFlag = QuestService.state(p).flags.put("grimoire.anti_magic", false);
               p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("magna")));

               for (Entry<String, List<String>> source : POOLS.entrySet()) {
                  Set<String> earned = rolls(p, source.getKey());
                  HageQa.result(audit, source.getKey() + "_pool", earned.equals(Set.copyOf(source.getValue())), earned.toString());

                  for (String piece : source.getValue()) {
                     checkBonus(audit, p, source.getKey(), piece);
                  }
               }

               p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("asta")));
               Set<String> asta = rolls(p, "washout");
               HageQa.result(audit, "anti_magic_bracelet_pool", asta.equals(Set.of("bell_bangle", "copper_cuff")), asta.toString());
               p.setData(CloverAttachments.ROAD_TRINKETS, this.empty);
               HageQa.result(
                  audit,
                  "unavailable_source",
                  RoadTrinkets.grant(p, "daily").isEmpty() && RoadTrinkets.of(p).equals(this.empty),
                  "daily preview cannot be claimed"
               );
               p.setData(CloverAttachments.ROAD_TRINKETS, new RoadTrinkets.Collection(SAVED.receipts(), Map.of()));
               CloverStats.apply(p);
               return null;
            }
         )
      );
      s.waitFor("collection_synced_to_owner", GAME, 0.0F, 12.0F, mc -> RoadTrinkets.of(mc.player).receipts().equals(SAVED.receipts()));
      s.action("equipment_requests_from_client", GAME, 0.0F, (mc, audit) -> {
         send("necklace", "bell_bangle");
         send("necklace", "inkstone_pendant");

         for (Entry<String, String> entry : SAVED.worn().entrySet()) {
            send(entry.getKey(), entry.getValue());
         }
      });
      s.waitFor("only_valid_requests_apply", GAME, 0.0F, 12.0F, mc -> RoadTrinkets.of(mc.player).equals(SAVED));
      s.action(
         "equipment_save_roundtrip_and_combat",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               Codec<RoadTrinkets.Collection> codec = RoadTrinkets.Collection.CODEC.codec();
               JsonElement json = (JsonElement)codec.encodeStart(JsonOps.INSTANCE, RoadTrinkets.of(p)).getOrThrow();
               HageQa.result(
                  audit, "equipment_save_roundtrip", ((RoadTrinkets.Collection)codec.parse(JsonOps.INSTANCE, json).getOrThrow()).equals(SAVED), json.toString()
               );
               p.hurtServer(p.level(), p.damageSources().generic(), 1.0F);
               HageQa.result(audit, "equipment_combat_window", CloverStats.recentCombat(p), "player took damage");
               return null;
            }
         )
      );
      s.action("request_unequip_while_in_combat", GAME, 0.0F, (mc, audit) -> send("ring", ""));
      s.action("server_keeps_worn_ring", GAME, 0.5F, (mc, audit) -> HageQa.onServer(mc, p -> {
         HageQa.result(audit, "denied_combat_swap", CloverStats.recentCombat(p) && RoadTrinkets.of(p).equals(SAVED), RoadTrinkets.of(p).toString());
         return null;
      }));
      s.command("die_wearing_the_trinkets", GAME, 0.0F, "kill @p");
      s.action("respawn", DeathScreen.class, 0.3F, (mc, audit) -> mc.player.respawn());
      s.waitFor("collection_and_equipment_survive_respawn", GAME, 0.0F, 20.0F, mc -> mc.player.isAlive() && RoadTrinkets.of(mc.player).equals(SAVED));
      s.action(
         "respawned_attributes",
         GAME,
         0.5F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               StatRules.Derived d = base(p);
               HageQa.result(
                  audit,
                  "respawn_applies_three_items",
                  near(p.getMaxHealth(), d.health() * 1.06)
                     && near(p.getAttributeValue(Attributes.MOVEMENT_SPEED), p.getAttribute(Attributes.MOVEMENT_SPEED).getBaseValue() * 1.06)
                     && near(CloverStats.derived(p).knockbackResist(), Math.min(1.0, d.knockbackResist() + 0.08)),
                  "health " + p.getMaxHealth() + ", speed " + p.getAttributeValue(Attributes.MOVEMENT_SPEED)
               );
               return null;
            }
         )
      );
      s.action("remove_ring_out_of_combat", GAME, 0.0F, (mc, audit) -> send("ring", ""));
      s.waitFor("valid_removal_synced", GAME, 0.0F, 12.0F, mc -> !RoadTrinkets.of(mc.player).worn().containsKey("ring"));
      s.action(
         "stage_damage_checks_on_flat",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(mc, p -> p.teleportTo(p.level().getServer().overworld(), 444.5, -60.0, 444.5, Set.of(), 0.0F, 0.0F, true))
      );
      s.waitFor("flat_ready", GAME, 0.0F, 20.0F, mc -> Math.abs(mc.player.getX() - 444.5) < 1.0 && mc.level.isLoaded(mc.player.blockPosition().offset(0, 0, 5)));
      s.action(
         "native_fist_and_sword_damage",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               Cow target = (Cow)EntityTypes.COW.create(p.level(), EntitySpawnReason.COMMAND);
               target.setNoAi(true);
               target.snapTo(p.getX(), p.getY(), p.getZ(), 0.0F, 0.0F);
               p.level().addFreshEntity(target);
               RoadTrinkets.Collection worn = new RoadTrinkets.Collection(
                  Map.of("washout", "copper_cuff", "temple", "mural_circlet"), Map.of("bracelet", "copper_cuff", "crown", "mural_circlet")
               );
               p.setData(CloverAttachments.ROAD_TRINKETS, this.empty);
               p.setHealth(p.getMaxHealth());
               double sword = swing(p, target, true);
               double fist = swing(p, target, false);
               p.setData(CloverAttachments.ROAD_TRINKETS, worn);
               double base = base(p).meleeDamage();
               double healthy = (base + 0.13) / base;
               double swordHealthy = swing(p, target, true);
               double fistHealthy = swing(p, target, false);
               p.setHealth(Math.nextDown(p.getMaxHealth() * 0.75F));
               double swordLow = swing(p, target, true);
               double fistLow = swing(p, target, false);
               HageQa.result(
                  audit,
                  "sword_contact_with_cuff_and_composure",
                  sword > 0.0 && near(swordHealthy, sword * healthy) && near(swordLow, sword * ((base + 0.05) / base)),
                  sword + " / " + swordHealthy + " / " + swordLow
               );
               HageQa.result(
                  audit,
                  "fist_contact_with_cuff_and_composure",
                  fist > 0.0 && near(fistHealthy, fist * healthy) && near(fistLow, fist * ((base + 0.05) / base)),
                  fist + " / " + fistHealthy + " / " + fistLow
               );
               target.discard();
               return null;
            }
         )
      );
      this.directSpell(s, "magna_exploding_fireball", false);
      this.directSpell(s, "magna_exploding_fireball", true);
      this.directSpell(s, "hage_three_leaf_mana_bolt", false);
      s.action(
         "private_quest_enemies_and_kill_credit",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               FakePlayer stranger = new FakePlayer(p.level(), new GameProfile(UUID.randomUUID(), "OtherTraveler"));
               Mob ally = FighterKits.spawn(p.level(), "asta_ally", p.position(), 0.0F);
               FighterKits.attach(ally, "asta_ally", 9, p.getUUID());

               for (String kit : List.of("road_boar", "road_hunter")) {
                  Mob enemy = FighterKits.spawn(p.level(), kit, p.position().add(0.0, 0.0, 3.0), 180.0F, p.getUUID());
                  FighterKits.attach(enemy, kit, 9, p.getUUID(), "", null, true);
                  CloverFighter subject = (CloverFighter)enemy;
                  boolean isolated = enemy.broadcastToPlayer(p)
                     && !enemy.broadcastToPlayer(stranger)
                     && subject.sharesSpace(p)
                     && !subject.sharesSpace(stranger)
                     && !Combat.canHarm(stranger, enemy)
                     && !enemy.hurtServer(p.level(), p.damageSources().playerAttack(stranger), 1.0F);
                  boolean owned = Combat.strike(p, enemy, Strike.hand(1.0, 0, 0.0))
                     && Combat.strike(ally, enemy, Strike.hand(1.0, 0, 0.0))
                     && p.getUUID().equals(Combat.creditOf(ally));
                  HageQa.result(audit, kit + "_ownership", isolated && owned, "foreign damage, tracking, body push and owner/ally hit credit");
                  enemy.discard();
               }

               ally.discard();
               return null;
            }
         )
      );
      s.action("restore", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.ROAD_TRINKETS, this.original);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.originalBook);
         if (this.originalAntiFlag == null) {
            QuestService.state(p).flags.remove("grimoire.anti_magic");
         } else {
            QuestService.state(p).flags.put("grimoire.anti_magic", this.originalAntiFlag);
         }

         p.setGameMode(this.originalMode);
         CloverStats.apply(p);
         return null;
      }));
      s.action("resume_quest_notifications", GAME, 0.0F, (mc, audit) -> QuestUiQa.hold(false));
      s.done(GAME, 0.3F);
   }

   private void directSpell(ClientAudit.Script s, String move, boolean removeAfterLaunch) {
      String name = move + (removeAfterLaunch ? "_ring_removed_in_flight" : "_with_ring");
      s.action(name + "_launch", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         Map<String, String> receipts = Map.of("west_portal", "cinder_seal_ring");
         p.setData(CloverAttachments.ROAD_TRINKETS, new RoadTrinkets.Collection(receipts, Map.of("ring", "cinder_seal_ring")));
         p.teleportTo(p.level(), p.getX() + 12.0, p.getY(), p.getZ(), Set.of(), 0.0F, 0.0F, true);
         Vec3 spot = p.position().add(0.0, 0.0, 4.0);
         this.spellTarget = FighterKits.spawn(p.level(), "temple_watchman", spot, 180.0F);
         FighterKits.attach(this.spellTarget, "temple_watchman", 13, p.getUUID(), "", null, false);
         this.spellTarget.setNoAi(true);
         boolean fire = move.equals("magna_exploding_fireball");
         long start = p.level().getGameTime();
         CastStartPayload cast = new CastStartPayload(p.getId(), move, start, p.position(), 0.0F, 0.0F, spot.add(0.0, 1.0, 0.0), spot.y, 12);
         if (fire) {
            CloverMagnaCombat.launch(p, cast);
         } else {
            MoveHits.launch(move, p, cast, start);
         }

         if (removeAfterLaunch) {
            p.setData(CloverAttachments.ROAD_TRINKETS, new RoadTrinkets.Collection(receipts, Map.of()));
         }

         this.expectedHit = fire ? 12.0 * CloverStats.derived(p).spellDamage() * (removeAfterLaunch ? 1.0 : 1.06) : 8.0;
         return null;
      }));
      s.waitFor(name + "_hits", GAME, 0.0F, 10.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> this.spellTarget.getHealth() < this.spellTarget.getMaxHealth());
         } catch (Exception var3x) {
            throw new IllegalStateException(var3x);
         }
      });
      s.action(name + "_damage", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         double actual = this.spellTarget.getMaxHealth() - this.spellTarget.getHealth();
         HageQa.result(audit, name, Math.abs(actual - this.expectedHit) < 0.002, actual + " expected " + this.expectedHit);
         this.spellTarget.discard();
         return null;
      }));
   }

   private static Set<String> rolls(ServerPlayer p, String source) {
      Set<String> earned = new HashSet<>();
      RoadTrinkets.Collection initial = RoadTrinkets.Collection.EMPTY;
      p.getRandom().setSeed(40719L);

      for (int i = 0; i < 12; i++) {
         p.setData(CloverAttachments.ROAD_TRINKETS, initial);
         String piece = RoadTrinkets.grant(p, source);
         if (piece.isEmpty() || !RoadTrinkets.grant(p, source).isEmpty()) {
            throw new IllegalStateException("Invalid receipt for " + source);
         }

         earned.add(piece);
      }

      return earned;
   }

   private static void checkBonus(ClientAudit.Script audit, ServerPlayer p, String source, String piece) {
      RoadTrinkets.Collection claim = new RoadTrinkets.Collection(Map.of(source, piece), Map.of());
      StatRules.Derived base = base(p);
      p.setData(CloverAttachments.ROAD_TRINKETS, claim);
      CloverStats.apply(p);
      p.setHealth(p.getMaxHealth());
      double attack = p.getAttributeValue(Attributes.ATTACK_DAMAGE);
      double speed = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
      RoadTrinkets.equip(p, RoadTrinkets.PIECES.get(piece).slot(), piece);
      StatRules.Derived d = CloverStats.derived(p);

      boolean active = switch (piece) {
         case "copper_cuff" -> near(d.meleeDamage(), base.meleeDamage() + 0.05) && p.getAttributeValue(Attributes.ATTACK_DAMAGE) > attack;
         case "braided_cord" -> near(d.regenActive(), base.regenActive() * 1.15) && near(d.regenResting(), base.regenResting());
         case "bell_bangle" -> near(p.getAttributeValue(Attributes.MOVEMENT_SPEED), speed * 1.06);
         case "warden_iron_ring" -> {
            boolean raised = near(p.getMaxHealth(), base.health() * 1.06) && near(p.getHealth(), base.health());
            p.setHealth(p.getMaxHealth());
            RoadTrinkets.equip(p, "ring", "");
            boolean capped = near(p.getHealth(), base.health());
            RoadTrinkets.equip(p, "ring", piece);
            yield raised && capped;
         }
         case "cinder_seal_ring" -> CloverMagnaKit.PAGES.stream().allMatch(move -> near(RoadTrinkets.spellHit(p, move, 10.0F), 10.6))
            && near(RoadTrinkets.spellHit(p, "noelle_sea_dragons_waterball", 10.0F), 10.0);
         case "mural_circlet" -> {
            boolean healthy = near(d.meleeDamage(), base.meleeDamage() + 0.08) && near(d.regenActive(), base.regenActive() * 1.2);
            p.setHealth(Math.nextDown(p.getMaxHealth() * 0.75F));
            yield healthy && near(CloverStats.derived(p).meleeDamage(), base.meleeDamage()) && near(CloverStats.derived(p).regenActive(), base.regenActive());
         }
         case "limestone_circlet" -> near(d.knockbackResist(), Math.min(1.0, base.knockbackResist() + 0.08)) && near(RoadTrinkets.restDelay(p, 10.0), 6.0);
         default -> throw new IllegalArgumentException(piece);
      };
      HageQa.result(
         audit,
         piece,
         active && RoadTrinkets.of(p).wearing(piece),
         "worn "
            + RoadTrinkets.of(p).worn()
            + ", current HP "
            + p.getHealth()
            + " / "
            + p.getMaxHealth()
            + ", active regen "
            + d.regenActive()
            + ", melee "
            + d.meleeDamage()
      );
   }

   private static StatRules.Derived base(ServerPlayer p) {
      return StatRules.derive(CloverStats.table(), CloverStats.stats(p));
   }

   private static double swing(ServerPlayer player, LivingEntity target, boolean sword) {
      target.setHealth(target.getMaxHealth());
      if (sword) {
         CombatSwings.greatsword(player, target, 0, false, false);
      } else {
         MeleeContactShape.Box fist = new MeleeContactShape.Box(
            target.getBoundingBox().getCenter(), new Vec3(0.1, 0.0, 0.0), new Vec3(0.0, 0.1, 0.0), new Vec3(0.0, 0.0, 0.1)
         );
         CombatSwings.meleeContact(player, 0, player.getYRot(), List.of(fist));
      }

      return target.getMaxHealth() - target.getHealth();
   }

   private static boolean near(double a, double b) {
      return Math.abs(a - b) < 1.0E-4;
   }

   private static void send(String slot, String piece) {
      ClientPacketDistributor.sendToServer(new EquipTrinketPayload(slot, piece), new CustomPacketPayload[0]);
   }
}
