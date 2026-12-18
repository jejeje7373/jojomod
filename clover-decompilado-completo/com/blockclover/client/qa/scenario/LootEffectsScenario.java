package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.combat.FighterKits;
import com.blockclover.loot.LootRules;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.EquipTrinketPayload;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.StatRules;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

public final class LootEffectsScenario implements ClientQaScenario, QuestClientModel.Listener {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String OLD_SAVE = "{\"receipts\":{\"washout\":\"bell_bangle\",\"west_portal\":\"warden_iron_ring\"},\"worn\":{\"bracelet\":\"bell_bangle\",\"ring\":\"warden_iron_ring\"}}";
   private RoadTrinkets.Collection original;
   private CloverPlayerGrimoire originalBook;
   private GameType originalMode;
   private Difficulty originalDifficulty;
   private Mob spellTarget;
   private double bareHit;
   private PlayerStats originalStats;
   @Nullable
   private volatile String blockedKey;
   private boolean clientFit;

   @Override
   public String description() {
      return "Hage loot part A: Road save migration, Ember Band focus, Iron Hearth Ring ward";
   }

   @Override
   public long timeoutSeconds() {
      return 120L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("stage_on_flat", GAME, 0.3F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.original = RoadTrinkets.of(p);
         this.originalBook = CloverPlayerGrimoire.of(p);
         this.originalMode = p.gameMode();
         this.originalDifficulty = p.level().getDifficulty();
         p.setGameMode(GameType.SURVIVAL);
         p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("magna")));
         return p.teleportTo(p.level().getServer().overworld(), 444.5, -60.0, 444.5, Set.of(), 0.0F, 0.0F, true);
      }));
      s.waitFor("flat_ready", GAME, 0.0F, 20.0F, mc -> Math.abs(mc.player.getX() - 444.5) < 1.0 && mc.level.isLoaded(mc.player.blockPosition().offset(0, 0, 5)));
      s.action(
         "load_old_road_save",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               RoadTrinkets.Collection old = (RoadTrinkets.Collection)RoadTrinkets.Collection.CODEC
                  .codec()
                  .parse(
                     JsonOps.INSTANCE,
                     JsonParser.parseString(
                        "{\"receipts\":{\"washout\":\"bell_bangle\",\"west_portal\":\"warden_iron_ring\"},\"worn\":{\"bracelet\":\"bell_bangle\",\"ring\":\"warden_iron_ring\"}}"
                     )
                  )
                  .getOrThrow();
               p.setData(CloverAttachments.ROAD_TRINKETS, old);
               CloverStats.apply(p);
               StatRules.Derived d = base(p);
               HageQa.result(
                  audit,
                  "old_save_migrated",
                  old.pieces().size() == 2
                     && "warden_iron_ring".equals(old.wornBase("ring"))
                     && "road:west_portal".equals(old.worn().get("ring"))
                     && "uncommon".equals(old.best("warden_iron_ring").rarity()),
                  old.toString()
               );
               HageQa.result(
                  audit,
                  "migrated_pieces_apply",
                  near(p.getMaxHealth(), d.health() * 1.06)
                     && near(p.getAttributeValue(Attributes.MOVEMENT_SPEED), p.getAttribute(Attributes.MOVEMENT_SPEED).getBaseValue() * 1.06),
                  "health " + p.getMaxHealth() + " of " + d.health() + ", speed " + p.getAttributeValue(Attributes.MOVEMENT_SPEED)
               );
               return null;
            }
         )
      );
      s.waitFor("migrated_collection_synced", GAME, 0.0F, 12.0F, mc -> RoadTrinkets.of(mc.player).pieces().size() == 2);
      s.action("remove_ring_by_instance", GAME, 0.0F, (mc, audit) -> send("ring", ""));
      s.waitFor("ring_removed", GAME, 0.0F, 12.0F, mc -> !RoadTrinkets.of(mc.player).worn().containsKey("ring"));
      s.action("equip_ring_by_instance", GAME, 0.0F, (mc, audit) -> send("ring", "road:west_portal"));
      s.waitFor("ring_equipped_again", GAME, 0.0F, 12.0F, mc -> "road:west_portal".equals(RoadTrinkets.of(mc.player).worn().get("ring")));
      s.action("migrated_ring_applies_again", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         HageQa.result(audit, "reequipped_ring_health", near(p.getMaxHealth(), base(p).health() * 1.06), "health " + p.getMaxHealth());
         return null;
      }));
      s.action(
         "fit_stage_pieces",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               QuestClientModel.listen(this);
               this.originalStats = CloverStats.stats(p);
               p.setData(
                  CloverAttachments.ROAD_TRINKETS,
                  RoadTrinkets.Collection.EMPTY
                     .plus(own("qa-clover", "commoners_lucky_clover"))
                     .plus(own("qa-ember", "ember_band"))
                     .plus(own("qa-tide", "tide_band"))
                     .plus(own("qa-null", "null_iron_band"))
               );
               return null;
            }
         )
      );
      s.waitFor("fit_pieces_synced", GAME, 0.0F, 12.0F, mc -> RoadTrinkets.of(mc.player).pieces().size() == 4);
      this.fit(s, "human_commoner_clover", "human", "commoner", "magna", "necklace", "qa-clover", null);
      this.fit(s, "human_noble_clover", "human", "noble", "magna", "necklace", "qa-clover", null);
      this.fit(s, "elf_commoner_clover_refused", "elf", "commoner", "magna", "necklace", "qa-clover", "blockclover.loot.refused.race.human");
      this.fit(s, "devil_clover_refused", "devil", "mid", "magna", "necklace", "qa-clover", "blockclover.loot.refused.race.human");
      this.fit(s, "fire_book_ember_band", "human", "commoner", "magna", "bracelet", "qa-ember", null);
      this.fit(s, "fire_book_tide_band_refused", "human", "commoner", "magna", "bracelet", "qa-tide", "blockclover.loot.refused.element.water");
      this.fit(s, "anti_magic_devil_null_iron", "devil", "mid", "asta", "bracelet", "qa-null", null);
      this.fit(s, "fire_book_null_iron_refused", "human", "commoner", "magna", "bracelet", "qa-null", "blockclover.loot.refused.element.anti_magic");
      s.action("fit_restore_stats", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         QuestClientModel.unlisten(this);
         CloverStats.set(p, this.originalStats);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("magna")));
         return null;
      }));
      this.fireball(s, false);
      this.fireball(s, true);
      s.action(
         "iron_hearth_ring_mob_hit",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               Husk husk = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
               husk.setNoAi(true);
               husk.snapTo(p.getX() + 1.0, p.getY(), p.getZ(), 0.0F, 0.0F);
               p.level().addFreshEntity(husk);
               p.setData(CloverAttachments.ROAD_TRINKETS, RoadTrinkets.Collection.EMPTY);
               CloverStats.apply(p);
               double bare = hit(husk, p);
               RoadTrinkets.Owned ring = new RoadTrinkets.Owned("qa-hearth", "iron_hearth_ring", "uncommon", false, "qa");
               RoadTrinkets.Collection gear = RoadTrinkets.Collection.EMPTY.plus(ring).equip(LootRules.data(), "ring", "qa-hearth", RoadTrinkets.wearer(p));
               p.setData(CloverAttachments.ROAD_TRINKETS, gear);
               CloverStats.apply(p);
               double warded = hit(husk, p);
               husk.discard();
               HageQa.result(
                  audit,
                  "iron_hearth_uncommon_melee_minus_6",
                  bare > 0.0 && Math.abs(warded - bare * 0.94) < 0.002,
                  "bare " + bare + ", warded " + warded + ", expected " + bare * 0.94
               );
               return null;
            }
         )
      );
      s.action("restore", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.ROAD_TRINKETS, this.original);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.originalBook);
         p.level().getServer().setDifficulty(this.originalDifficulty, true);
         p.setGameMode(this.originalMode);
         CloverStats.apply(p);
         p.setHealth(p.getMaxHealth());
         return null;
      }));
      s.done(GAME, 0.3F);
   }

   private void fireball(ClientAudit.Script s, boolean band) {
      String name = band ? "ember_band_fireball" : "bare_fireball";
      s.action(
         name + "_launch",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               RoadTrinkets.Owned ember = new RoadTrinkets.Owned("qa-ember", "ember_band", "uncommon", false, "qa");
               RoadTrinkets.Collection gear = RoadTrinkets.Collection.EMPTY.plus(ember);
               p.setData(CloverAttachments.ROAD_TRINKETS, band ? gear.equip(LootRules.data(), "bracelet", "qa-ember", RoadTrinkets.wearer(p)) : gear);
               CloverStats.apply(p);
               Vec3 spot = p.position().add(0.0, 0.0, 4.0);
               this.spellTarget = FighterKits.spawn(p.level(), "temple_watchman", spot, 180.0F);
               FighterKits.attach(this.spellTarget, "temple_watchman", 13, p.getUUID(), "", null, false);
               this.spellTarget.setNoAi(true);
               long start = p.level().getGameTime();
               CloverMagnaCombat.launch(
                  p, new CastStartPayload(p.getId(), "magna_exploding_fireball", start, p.position(), 0.0F, 0.0F, spot.add(0.0, 1.0, 0.0), spot.y, 12)
               );
               return null;
            }
         )
      );
      s.waitFor(name + "_hits", GAME, 0.0F, 10.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> this.spellTarget.getHealth() < this.spellTarget.getMaxHealth());
         } catch (Exception var3x) {
            throw new IllegalStateException(var3x);
         }
      });
      s.action(
         name + "_damage",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               double actual = this.spellTarget.getMaxHealth() - this.spellTarget.getHealth();
               this.spellTarget.discard();
               if (!band) {
                  this.bareHit = actual;
                  return null;
               } else {
                  HageQa.result(
                     audit,
                     "ember_band_uncommon_fire_plus_7",
                     this.bareHit > 0.0 && Math.abs(actual - this.bareHit * 1.07) < 0.002 && RoadTrinkets.of(p).wearing("ember_band"),
                     "bare " + this.bareHit + ", with band " + actual + ", expected " + this.bareHit * 1.07
                  );
                  return null;
               }
            }
         )
      );
   }

   @Override
   public void notice(QuestState.Notice n) {
      if ("blocked".equals(n.kind())) {
         this.blockedKey = n.key();
      }
   }

   private void fit(ClientAudit.Script s, String name, String race, String cls, String book, String slot, String id, @Nullable String refused) {
      s.action(name + "_stage", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.blockedKey = null;
         RoadTrinkets.Collection empty = RoadTrinkets.of(p).equip(LootRules.data(), slot, "", RoadTrinkets.wearer(p));
         p.setData(CloverAttachments.ROAD_TRINKETS, empty);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of(book)));
         CloverStats.set(p, CloverStats.stats(p).withRoll(race, cls));
         return null;
      }));
      s.waitFor(
         name + "_synced",
         GAME,
         0.0F,
         12.0F,
         mc -> race.equals(CloverStats.stats(mc.player).race())
            && cls.equals(CloverStats.stats(mc.player).cls())
            && CloverPlayerGrimoire.owned(mc.player) != null
            && book.equals(CloverPlayerGrimoire.owned(mc.player).id())
            && !RoadTrinkets.of(mc.player).worn().containsKey(slot)
      );
      s.action(name + "_equip", GAME, 0.0F, (mc, audit) -> {
         LootRules.Base base = LootRules.findBase(LootRules.data(), RoadTrinkets.of(mc.player).piece(id).base());
         this.clientFit = LootRules.canWear(LootRules.data(), base, RoadTrinkets.wearer(mc.player));
         send(slot, id);
      });
      s.waitFor(name + "_answered", GAME, 0.0F, 12.0F, mc -> refused == null ? id.equals(RoadTrinkets.of(mc.player).worn().get(slot)) : this.blockedKey != null);
      s.action(
         name + "_check",
         GAME,
         0.2F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               RoadTrinkets.Collection gear = RoadTrinkets.of(p);
               boolean worn = id.equals(gear.worn().get(slot));
               LootRules.Gear rows = RoadTrinkets.gear(gear, RoadTrinkets.wearer(p), RoadTrinkets.healthy(p));
               boolean applies = !rows.rows().isEmpty() || !rows.focus().isEmpty();
               boolean ok = refused == null ? this.clientFit && worn && applies : !this.clientFit && !worn && refused.equals(this.blockedKey);
               HageQa.result(
                  audit,
                  "fit_" + name,
                  ok,
                  race
                     + " "
                     + cls
                     + " "
                     + book
                     + ": client fit "
                     + this.clientFit
                     + ", worn "
                     + worn
                     + ", applies "
                     + applies
                     + ", notice "
                     + this.blockedKey
                     + (this.blockedKey == null ? "" : " \"" + Component.translatable(this.blockedKey).getString() + "\"")
               );
               return null;
            }
         )
      );
   }

   private static RoadTrinkets.Owned own(String id, String base) {
      return new RoadTrinkets.Owned(id, base, "uncommon", false, "qa");
   }

   private static double hit(Mob attacker, ServerPlayer p) {
      p.setHealth(p.getMaxHealth());
      p.setAbsorptionAmount(0.0F);
      p.invulnerableTime = 0;
      float before = p.getHealth();
      attacker.doHurtTarget(p.level(), p);
      return before - p.getHealth();
   }

   private static StatRules.Derived base(ServerPlayer p) {
      return StatRules.derive(CloverStats.table(), CloverStats.stats(p));
   }

   private static boolean near(double a, double b) {
      return Math.abs(a - b) < 1.0E-4;
   }

   private static void send(String slot, String instance) {
      ClientPacketDistributor.sendToServer(new EquipTrinketPayload(slot, instance), new CustomPacketPayload[0]);
   }
}
