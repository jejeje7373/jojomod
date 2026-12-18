package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.Binds;
import com.blockclover.combat.Combat;
import com.blockclover.combat.CombatTable;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.FighterThrows;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.Strike;
import com.blockclover.combat.Tells;
import com.blockclover.combat.WardRules;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.combat.ai.RoadFighterAudio;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMoveSounds;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.stats.XpAwards;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class RoadCombatScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Vec3 STAGE = new Vec3(610.5, -60.0, 610.5);
   private static final List<String> KITS = List.of(
      "road_bandit",
      "road_hunter",
      "portal_warden",
      "portal_sentry",
      "temple_watchman",
      "temple_warden_shield",
      "temple_warden_spear",
      "temple_warden_blade",
      "temple_keeper",
      "road_mage_fire",
      "road_mage_gale",
      "road_mage_water",
      "road_wolf",
      "escort_wolf",
      "road_boar",
      "escort_boar",
      "bobcat"
   );
   private static final List<String> SPELLS = List.of(
      "mage_ember_bolt", "mage_flame_ring", "mage_gale_fan", "mage_gust_push", "mage_water_lash", "mage_tide_ward"
   );
   private final List<Entity> spawned = new ArrayList<>();
   private Mob caster;
   private Mob inside;
   private Mob outside;
   private volatile int casterId;
   private String spell = "";
   private long start;
   private long toldAt;
   private long hitAt;
   private long cuesBefore;
   private Vec3 saved;
   private GameType mode;
   private Difficulty savedDifficulty = Difficulty.NORMAL;
   private ServerLevel previous;

   @Override
   public String description() {
      return "Road to Kikka fighter kits, spell tells and damage, hunter throws, shield, ward and escort";
   }

   @Override
   public long timeoutSeconds() {
      return 620L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("arena", GAME, 1.0F, (mc, audit) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            this.previous = p.level();
            this.saved = p.position();
            this.mode = p.gameMode();
            MinecraftServer server = p.level().getServer();
            this.savedDifficulty = server.getWorldData().getDifficulty();
            server.setDifficulty(Difficulty.NORMAL, true);
            p.setGameMode(GameType.CREATIVE);
            p.teleportTo(p.level().getServer().overworld(), STAGE.x, STAGE.y, STAGE.z - 6.0, Set.of(), 0.0F, -14.0F, true);
            NeoForge.EVENT_BUS.addListener(this::observe);
            return null;
         });
      });
      s.waitFor(
         "arena_loaded",
         GAME,
         0.0F,
         30.0F,
         mc -> mc.player != null && Math.abs(mc.player.getX() - STAGE.x) < 2.0 && mc.level.isLoaded(mc.player.blockPosition().offset(0, 0, 8))
      );
      s.action(
         "all_road_fighters",
         GAME,
         0.5F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               for (String kit : KITS) {
                  String role = kit.equals("road_bandit") ? "caster" : "";
                  Mob f = this.body(p, kit, STAGE, role, null, false);
                  boolean matched = f.getMaxHealth() == (float)CombatTable.get().kit(kit).at(13).health()
                     && ((CloverFighter)f).brain() instanceof McBrain brain
                     && brain.kit().role().equals(role)
                     && !XpAwards.isEnemy(f)
                     && Combat.claimOf(f).owner().equals(p.getUUID());
                  if (kit.equals("bobcat")) {
                     matched &= f.getType() == CloverNpcs.BOBCAT.get();
                  }

                  HageQa.result(audit, kit, matched, "level 13, health " + f.getMaxHealth() + ", type " + f.getType() + ", role " + role);
                  f.discard();
               }

               return null;
            }
         )
      );

      for (String kit : KITS) {
         this.encounter(s, kit);
      }

      for (String move : SPELLS) {
         this.spell(s, move);
      }

      for (String move : List.of("hunter_throwing_knife", "hunter_throwing_knife_quick", "hunter_snare")) {
         this.thrown(s, move);
      }

      s.action(
         "shield_and_ward",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               this.tidy();
               Mob shield = this.body(p, "portal_warden", STAGE, "cover", null, false);
               shield.setYHeadRot(180.0F);
               HitStun.shield(shield, 65.0, 0.1, p.level().getGameTime() + 40L);
               float health = shield.getHealth();
               Combat.strike(p, shield, Strike.hand(10.0, 1, 0.0));
               HageQa.result(audit, "shield_front", Math.abs(health - shield.getHealth() - 1.0F) < 0.01, health + " to " + shield.getHealth());
               CombatTable.SwingRow finisher = CombatTable.get().swing("basic_brawl", 4);
               Combat.strike(p, shield, new Strike(6.0F, 1, 0.0, Strike.Kind.HAND, 0.0, null, finisher.poise(), finisher.breaksGuard()));
               HageQa.result(audit, "finisher_breaks_shield", HitStun.staggered(shield) && !HitStun.shielded(shield), "portal warden");
               Mob mage = this.body(p, "road_mage_water", STAGE.add(2.0, 0.0, 0.0), "", null, false);
               HitStun.ward(shield, new WardRules.Ward(mage.getUUID(), 24.0, 1, p.level().getGameTime() + 60L, 40, "", "mage_tide_ward"));
               float before = shield.getHealth();
               Combat.strike(p, shield, Strike.hand(10.0, 1, 0.0));
               HageQa.result(
                  audit,
                  "ward_absorbs_and_staggers_caster",
                  shield.getHealth() == before && !HitStun.warded(shield) && HitStun.staggered(mage),
                  "shield health " + before + " to " + shield.getHealth()
               );
               return null;
            }
         )
      );
      s.action("escort_wave", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.tidy();
         this.inside = CloverNpcs.spawnPerson(p.level(), "", STAGE, 0.0F, true);
         if (this.inside == null) {
            throw new IllegalStateException("escort failed to spawn");
         } else {
            this.spawned.add(this.inside);
            this.inside.setNoAi(true);
            this.caster = this.body(p, "escort_wolf", STAGE.add(0.0, 0.0, 1.8), "harrier", this.inside.getUUID(), true);
            HageQa.result(audit, "owner_and_escort", Combat.canHarm(this.caster, this.inside) && !Combat.canHarm(p, this.inside), "private seller");
            return null;
         }
      }));
      s.waitFor("harrier_hits_its_seller", GAME, 0.0F, 25.0F, mc -> serverCheck(mc, () -> this.inside.getHealth() < this.inside.getMaxHealth()));
      s.action("restore", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.tidy();
         p.teleportTo(this.previous, this.saved.x, this.saved.y, this.saved.z, Set.of(), 0.0F, 0.0F, true);
         p.setGameMode(this.mode);
         p.level().getServer().setDifficulty(this.savedDifficulty, true);
         return null;
      }));
      s.done(GAME, 0.2F);
   }

   private void encounter(ClientAudit.Script s, String kit) {
      String target = CombatTable.get().kit(kit).side().equals("guards") ? "road_bandit" : "temple_watchman";
      s.action(kit + "_encounter", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.tidy();
         this.inside = this.body(p, target, STAGE.add(1.7, 0.0, 0.0), "", null, false);
         this.caster = this.body(p, kit, STAGE.add(-1.7, 0.0, 0.0), "", null, true);
         return null;
      }));
      s.waitFor(
         kit + "_uses_its_brain",
         GAME,
         0.0F,
         18.0F,
         mc -> serverCheck(
            mc,
            () -> ((CloverFighter)this.caster).brain() instanceof McBrain b
               && this.inside.getUUID().equals(b.kit().view().target())
               && !b.kit().option().isEmpty()
         )
      );
      if (List.of("temple_keeper", "road_hunter", "portal_warden", "bobcat").contains(kit)) {
         s.capture(kit + "_engaged", GAME, 0.2F);
      }
   }

   private void spell(ClientAudit.Script s, String move) {
      String kit = switch (move) {
         case "mage_ember_bolt", "mage_flame_ring" -> "road_mage_fire";
         case "mage_gale_fan", "mage_gust_push" -> "road_mage_gale";
         default -> "road_mage_water";
      };
      this.setup(s, move, kit);
      s.action(move + "_cast", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.start = p.level().getGameTime();
         this.toldAt = this.hitAt = -1L;
         this.spell = move;
         this.cuesBefore = CloverMoveSounds.timedCueCount();
         HageQa.result(audit, move + "_accepted", CloverCastService.tryCastNpc(this.caster, move, () -> this.inside.position().add(0.0, 0.8, 0.0)), kit);
         return null;
      }));
      s.waitFor(move + "_visible", GAME, 0.0F, 8.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(this.casterId, mc.level.getGameTime());
         return cast != null && move.equals(cast.moveId()) ? mc.level.getGameTime() >= cast.startTick() + 9L : false;
      });
      s.capture(move, GAME, 0.12F);
      s.waitFor(move + "_impact", GAME, 0.0F, 8.0F, mc -> serverCheck(mc, () -> this.hitAt >= 0L));
      s.capture(move + "_impact", GAME, 0.04F);
      s.action(
         move + "_footprint",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               CombatTable.ShapeRow row = CombatTable.get().moves().get(move).getFirst();
               CloverGrimoires.Move page = CloverGrimoires.move(move);
               HageQa.result(
                  audit,
                  move + "_timing",
                  page != null && this.toldAt == row.params().get("tell").getAsInt() && Math.abs(this.hitAt - page.impactTick()) <= 1L,
                  "tell " + this.toldAt + ", hit " + this.hitAt
               );
               HageQa.result(
                  audit,
                  move + "_damage",
                  Math.abs(this.inside.getMaxHealth() - this.inside.getHealth() - row.damage() * Combat.moveScale(this.caster)) < 0.02
                     && this.outside.getHealth() == this.outside.getMaxHealth(),
                  "inside "
                     + this.inside.getHealth()
                     + " / "
                     + this.inside.getMaxHealth()
                     + ", outside "
                     + this.outside.getHealth()
                     + " / "
                     + this.outside.getMaxHealth()
               );
               long cues = CloverMoveSounds.timedCueCount() - this.cuesBefore;
               HageQa.result(audit, move + "_sound", cues > 0L, cues + " dispatched score cues");
               this.spell = "";
               return null;
            }
         )
      );
      s.waitFor(move + "_dissipates", GAME, 0.0F, 12.0F, mc -> mc.level.getGameTime() >= this.start + CloverGrimoires.move(move).lastTick() + 15L);
   }

   private void observe(Post e) {
      if (!this.spell.isEmpty() && this.caster != null && this.caster.isAlive()) {
         long age = this.caster.level().getGameTime() - this.start;
         if (this.toldAt < 0L && Tells.left(this.caster) > 0) {
            this.toldAt = age;
         }

         if (this.hitAt < 0L && this.inside.getHealth() < this.inside.getMaxHealth()) {
            this.hitAt = age;
         }
      }
   }

   private void thrown(ClientAudit.Script s, String move) {
      this.setup(s, move, "road_hunter");
      s.action(
         move + "_release",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               HageQa.result(
                  audit,
                  move + "_accepted",
                  FighterThrows.start(this.caster, move, () -> move.equals("hunter_snare") ? this.inside.position() : this.inside.getBoundingBox().getCenter()),
                  "native throw"
               );
               return null;
            }
         )
      );
      s.waitFor(
         move + "_lands",
         GAME,
         0.0F,
         8.0F,
         mc -> serverCheck(mc, () -> move.equals("hunter_snare") ? Binds.isBound(this.inside) : this.inside.getHealth() < this.inside.getMaxHealth())
      );
      s.check(move + "_contact_sound", GAME, 0.05F, mc -> serverCheck(mc, () -> RoadFighterAudio.cueCount(this.caster) > 0));
   }

   private void setup(ClientAudit.Script s, String move, String kit) {
      s.action(move + "_stage", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.tidy();
         this.caster = this.body(p, kit, STAGE.add(-1.25, 0.0, 0.0), "", null, false);
         this.casterId = this.caster.getId();
         this.inside = this.body(p, "temple_watchman", STAGE.add(1.25, 0.0, 0.0), "", null, false);
         this.outside = this.body(p, "temple_watchman", STAGE.add(1.0, 0.0, 7.0), "", null, false);
         return null;
      }));
      s.waitFor(move + "_tracked", GAME, 0.0F, 10.0F, mc -> mc.level.getEntity(this.casterId) != null);
   }

   private Mob body(ServerPlayer p, String kit, Vec3 pos, String role, UUID escort, boolean active) {
      Mob f = FighterKits.spawn(p.level(), kit, pos, -90.0F);
      if (f != null && FighterKits.attach(f, kit, 13, p.getUUID(), role, escort, false)) {
         this.spawned.add(f);
         f.setNoAi(!active);
         return f;
      } else {
         throw new IllegalStateException("Could not spawn " + kit);
      }
   }

   private void tidy() {
      this.spell = "";
      this.spawned.forEach(Entity::discard);
      this.spawned.clear();
   }

   private static boolean serverCheck(Minecraft mc, BooleanSupplier test) {
      try {
         return HageQa.onServer(mc, p -> test.getAsBoolean());
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
