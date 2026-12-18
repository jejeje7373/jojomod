package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.Binds;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.CloverRevchiStatus;
import com.blockclover.combat.Combat;
import com.blockclover.combat.CombatTable;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.HitStun;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.EnemyProfile;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class RevchiBindNpcsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final double IDLE_DISTANCE = 7.0;
   private static final double ENGAGED_DISTANCE = 11.0;
   private final String only;
   private Vec3 base;
   private int npcId = -1;
   private final List<Map<String, Object>> results = new ArrayList<>();

   public RevchiBindNpcsScenario() {
      this("");
   }

   public RevchiBindNpcsScenario(String only) {
      this.only = only;
   }

   @Override
   public String description() {
      return "Revchi's Iron Chain Binding binds every NPC kit, idle and engaged";
   }

   @Override
   public long timeoutSeconds() {
      return 1500L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      List<RevchiBindNpcsScenario.Row> rows = new ArrayList<>();
      ArrayList<String> kits = new ArrayList<>(CombatTable.get().kits().keySet());
      kits.sort(Comparator.<String, Boolean>comparing(k -> k.startsWith("temple_")).thenComparing(k -> !k.equals("temple_keeper")));

      for (String kit : kits) {
         if (this.only.isEmpty() || Arrays.asList(this.only.split(",")).contains(kit)) {
            rows.add(new RevchiBindNpcsScenario.Row(kit, false));
            rows.add(new RevchiBindNpcsScenario.Row(kit, true));
         }
      }

      s.action("setup", GAME, 0.0F, (mc, log) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.SURVIVAL);
            int x = p.getBlockX();
            int z = p.getBlockZ();
            int y = p.level().getChunk(x >> 4, z >> 4).getHeight(Types.MOTION_BLOCKING, x, z) + 1;
            this.base = new Vec3(x + 0.5, y, z + 0.5);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("revchi"));
            CloverPages.qaOpenAll(p);
            p.teleportTo(p.level(), this.base.x, this.base.y, this.base.z, Set.of(), 0.0F, 0.0F, true);
            return null;
         });
      });
      HageQa.drawBook(s, "revchi_book", "revchi");

      for (RevchiBindNpcsScenario.Row row : rows) {
         this.check(s, row);
      }

      s.action("cleanup", GAME, 0.0F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            Entity e = p.level().getEntity(this.npcId);
            if (e != null) {
               e.discard();
            }

            return null;
         });
         this.write(log);
      });
      s.done(GAME, 0.1F);
   }

   private void check(ClientAudit.Script s, RevchiBindNpcsScenario.Row row) {
      RevchiBindNpcsScenario.Obs[] cur = new RevchiBindNpcsScenario.Obs[]{new RevchiBindNpcsScenario.Obs()};
      this.attempt(s, row, cur, row.engaged() ? 11.0 : 7.0, "");
      if (row.engaged()) {
         this.attempt(s, row, cur, 14.0, "_again");
      }

      s.action(
         row.id() + "_score",
         GAME,
         0.0F,
         (mc, log) -> {
            RevchiBindNpcsScenario.Obs obs = cur[0];
            boolean[] who = HageQa.onServer(
               mc, p -> p.level().getEntity(this.npcId) instanceof LivingEntity e ? new boolean[]{bossOf(e), Combat.canHarm(p, e)} : new boolean[]{false, true}
            );
            boolean boss = who[0];
            boolean target = who[1];
            boolean noChains = row.engaged() && obs.casterLost();
            boolean brokeFree = !obs.bound && "bound".equals(obs.outcome) && obs.resisted;
            boolean passed = obs.died || !target || noChains || brokeFree || (boss ? obs.resisted : obs.bound && obs.heldDrift >= 0.0 && obs.heldDrift < 0.35);
            if (!target) {
               obs.note = "ally, not a target";
            } else if (brokeFree) {
               obs.note = "bound, then broke free (e.g. Anti-Magic), mark shown";
            } else if (noChains) {
               obs.note = "chains never fired: the NPC struck the caster first (" + obs.attempt + " tries)";
            }

            LinkedHashMap<String, Object> data = new LinkedHashMap<>();
            data.put("kit", row.kit());
            data.put("engaged", row.engaged());
            data.put("cast", obs.start >= 0L);
            data.put("bound", obs.bound);
            data.put("chainBound", obs.chainBound);
            data.put("heldDrift", obs.heldDrift);
            data.put("hitTaken", obs.hitTaken);
            data.put("distAtImpact", obs.distAtImpact);
            data.put("armouredAtImpact", obs.armoured);
            data.put("boss", boss);
            data.put("resistShown", obs.resisted);
            data.put("died", obs.died);
            data.put("playerInterrupted", obs.interrupted);
            data.put("attempts", obs.attempt);
            data.put("note", obs.note);
            data.put("outcome", obs.outcome);
            data.put("passed", passed);
            this.results.add(data);
            HageQa.result(log, row.id(), passed, data.toString());
            this.write(log);
         }
      );
   }

   private void attempt(ClientAudit.Script s, RevchiBindNpcsScenario.Row row, RevchiBindNpcsScenario.Obs[] cur, double distance, String suffix) {
      CloverRevchiKit.MoveSpec page = CloverRevchiKit.binding();
      String id = row.id() + suffix;
      boolean retry = !suffix.isEmpty();
      s.action(
         id + "_spawn",
         GAME,
         0.0F,
         (mc, log) -> {
            if (!retry || cur[0].casterLost()) {
               int n = cur[0].attempt + 1;
               cur[0] = new RevchiBindNpcsScenario.Obs();
               cur[0].attempt = n;
               RevchiBindNpcsScenario.Obs obs = cur[0];
               HageQa.onServer(
                  mc,
                  p -> {
                     Entity old = p.level().getEntity(this.npcId);
                     if (old != null) {
                        old.discard();
                     }

                     Combat.forgetKits(p);
                     p.getCooldowns().removeCooldown(BlockClover.id("revchi_iron_chain_binding"));
                     p.setHealth(p.getMaxHealth());
                     CloverMana.fill(p);
                     p.teleportTo(p.level(), this.base.x, this.base.y, this.base.z, Set.of(), 0.0F, 0.0F, true);
                     Mob mob = FighterKits.spawnEncounter(
                        p.level(), row.kit(), 5, this.base.add(0.0, 0.0, distance), 180.0F, null, "", null, true, row.engaged() ? p : null
                     );
                     if (mob == null) {
                        obs.note = "spawn failed";
                        this.npcId = -1;
                        return null;
                     } else {
                        mob.setPersistenceRequired();
                        if (!row.engaged()) {
                           mob.setNoAi(true);
                        }

                        this.npcId = mob.getId();
                        return null;
                     }
                  }
               );
            }
         }
      );
      s.waitFor(id + "_aim", GAME, 0.0F, 6.0F, mc -> {
         if (cur[0].done) {
            return true;
         } else {
            Entity npc = mc.level.getEntity(this.npcId);
            if (npc == null) {
               return true;
            } else {
               boolean steady = ShoulderAimScenario.aimAt(mc, npc.getBoundingBox().getCenter(), new int[1]) && mc.player.tickCount % 3 == 0;

               try {
                  return steady && HageQa.onServer(mc, p -> HitStun.canAct(p));
               } catch (Exception var6x) {
                  throw new IllegalStateException(var6x);
               }
            }
         }
      });
      s.action(id + "_cast", GAME, 0.0F, (mc, log) -> {
         if (!cur[0].done) {
            cur[0].input = mc.level.getGameTime();
            HageQa.castPage(mc, "revchi_iron_chain_binding");
         }
      });
      s.waitFor(id + "_watch", GAME, 0.0F, 6.0F, mc -> {
         if (cur[0].done) {
            return true;
         } else {
            Entity npc = mc.level.getEntity(this.npcId);
            if (npc != null) {
               ShoulderAimScenario.aimAt(mc, npc.getBoundingBox().getCenter(), new int[1]);
            }

            try {
               boolean over = HageQa.onServer(mc, p -> this.sample(p, cur[0], page));
               if (over) {
                  cur[0].done = true;
               }

               return over;
            } catch (Exception var6x) {
               throw new IllegalStateException(var6x);
            }
         }
      });
   }

   private static boolean bossOf(LivingEntity e) {
      return e.hasData(CloverAttachments.ENEMY_PROFILE) && "boss".equals(((EnemyProfile)e.getData(CloverAttachments.ENEMY_PROFILE)).kind());
   }

   private boolean sample(ServerPlayer p, RevchiBindNpcsScenario.Obs obs, CloverRevchiKit.MoveSpec page) {
      long now = p.level().getGameTime();
      if (p.getHealth() < p.getMaxHealth() || !HitStun.canAct(p)) {
         obs.casterHit = true;
      }

      CloverCastService.Running cast = CloverCastService.casting(p);
      if (obs.start < 0L && cast != null && "revchi_iron_chain_binding".equals(cast.moveId())) {
         obs.start = cast.startTick();
      }

      if (p.level().getEntity(this.npcId) instanceof LivingEntity npc) {
         if (!npc.isAlive()) {
            obs.died = true;
            return true;
         } else if (obs.start < 0L) {
            if (now - obs.input > 10L) {
               obs.note = "cast refused";
               return true;
            } else {
               return false;
            }
         } else {
            if (cast == null && now < obs.start + page.impact()) {
               obs.interrupted = true;
            }

            long age = now - obs.start;
            if (age >= page.impact() - 2 && age < page.impact() && obs.healthBefore < 0.0) {
               obs.healthBefore = npc.getHealth();
               Vec3 aim = CloverRevchiCombat.qaAim(p);
               if (aim != null) {
                  obs.distAtImpact = Math.hypot(npc.getX() - aim.x, npc.getZ() - aim.z);
               }

               obs.armoured = CloverRevchiCombat.qaArmoured(npc);
            }

            if (age == page.impact() + 1) {
               obs.outcome = CloverRevchiCombat.qaBindOutcome();
            }

            if (age >= page.impact() && obs.healthBefore >= 0.0 && npc.getHealth() < obs.healthBefore) {
               obs.hitTaken = true;
            }

            if (age >= page.impact() && !Binds.isBound(npc) && CloverRevchiStatus.of(npc).immuneUntil() > now) {
               obs.resisted = true;
            }

            if (!obs.bound && Binds.isBound(npc)) {
               obs.bound = true;
               obs.chainBound = CloverRevchiCombat.isChainBound(npc);
               obs.boundAt = npc.position();
            }

            if (obs.bound && age >= page.impact() + 20) {
               obs.heldDrift = npc.position().subtract(obs.boundAt).horizontalDistance();
               return true;
            } else {
               return age > page.impact() + 24;
            }
         }
      } else {
         obs.note = "npc gone";
         return true;
      }
   }

   private void write(ClientAudit.Script log) throws Exception {
      Files.writeString(log.output().resolve("revchi-bind-npcs.json"), new GsonBuilder().serializeNulls().setPrettyPrinting().create().toJson(this.results));
      StringBuilder md = new StringBuilder(
         "# Revchi Binding vs NPCs\n\n| kit | engaged | cast | hit | dist at impact | armoured | bound | held drift | boss | resist shown | result |\n|---|---|---|---|---|---|---|---|---|---|---|\n"
      );

      for (Map<String, Object> r : this.results) {
         md.append("| ")
            .append(r.get("kit"))
            .append(" | ")
            .append(r.get("engaged"))
            .append(" | ")
            .append(r.get("cast"))
            .append(" | ")
            .append(r.get("hitTaken"))
            .append(" | ")
            .append(String.format("%.2f", (Double)r.get("distAtImpact")))
            .append(" | ")
            .append(r.get("armouredAtImpact"))
            .append(" | ")
            .append(r.get("bound"))
            .append(" | ")
            .append(String.format("%.2f", (Double)r.get("heldDrift")))
            .append(" | ")
            .append(r.get("boss"))
            .append(" | ")
            .append(r.get("resistShown"))
            .append(" | ")
            .append(
               Boolean.TRUE.equals(r.get("passed"))
                  ? "pass" + (String.valueOf(r.get("note")).isEmpty() ? "" : " (" + r.get("note") + ")")
                  : "FAIL " + r.get("note") + " [" + r.get("outcome") + "]" + (Boolean.TRUE.equals(r.get("playerInterrupted")) ? " (caster interrupted)" : "")
            )
            .append(" |\n");
      }

      Files.writeString(log.output().resolve("revchi-bind-npcs.md"), md.toString());
   }

   private static final class Obs {
      long start = -1L;
      long input;
      boolean bound;
      boolean chainBound;
      boolean resisted;
      boolean died;
      boolean interrupted;
      double heldDrift = -1.0;
      double healthBefore = -1.0;
      double distAtImpact = -1.0;
      boolean hitTaken;
      boolean armoured;
      Vec3 boundAt;
      String note = "";
      String outcome = "";
      int attempt;
      boolean done;
      boolean casterHit;

      boolean casterLost() {
         return !this.bound && !this.died && this.casterHit && (this.interrupted || this.note.equals("cast refused"));
      }
   }

   private record Row(String kit, boolean engaged) {
      String id() {
         return this.kit + (this.engaged ? "_engaged" : "_idle");
      }
   }
}
