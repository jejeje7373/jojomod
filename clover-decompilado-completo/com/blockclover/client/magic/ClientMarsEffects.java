package com.blockclover.client.magic;

import com.blockclover.client.combat.ClientDodgePose;
import com.blockclover.client.combat.ClientWarnings;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.magic.vfx.CloverMarsWorldVisuals;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.magic.CloverMarsGeometry;
import com.blockclover.magic.CloverMarsKit;
import com.blockclover.magic.CloverModeSyncRules;
import com.blockclover.magic.CloverSampledPaths;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMarsEventPayload;
import com.blockclover.skill.SkillCueState;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class ClientMarsEffects {
   public static final String HARPE = "mars_harpe";
   public static final String ARMOR = "mars_nemean_armor";
   public static final String TALOS = "mars_talos_puppet_cluster";
   public static final String SWORD = "mars_laevateinn";
   public static final String TITAN = "mars_heavy_armored_titan";
   private static final int[] SWORD_HITS = new int[]{157, 181, 211};
   private static final int[] TITAN_HITS = new int[]{152, 180, 220};
   private static final int[] SWORD_READY = new int[]{136, 168, 192};
   private static final int[] SWORD_START = new int[]{142, 172, 196};
   private static final int[] SWORD_WIND = new int[]{15, 12, 15};
   private static final int[] TITAN_WIND = new int[]{12, 14, 22};
   private static final int[] SWORD_REC = new int[]{11, 11, 16};
   private static final int[] TITAN_REC = new int[]{10, 12, 18};
   private static final double LOCK_EASE = 3.0;
   private static final LinkedHashMap<ClientMarsEffects.Key, ClientMarsEffects.Run> RUNS = new LinkedHashMap<>();

   private ClientMarsEffects() {
   }

   public static boolean known(String id) {
      return switch (id) {
         case "mars_harpe", "mars_nemean_armor", "mars_talos_puppet_cluster", "mars_laevateinn", "mars_heavy_armored_titan" -> true;
         default -> false;
      };
   }

   public static void receive(CloverMarsEventPayload e) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && known(e.move())) {
         if (ClientFightGroups.hasGhost(e.casterId())) {
            conceal(e.casterId());
         } else {
            long now = level.getGameTime();
            Iterator<Entry<ClientMarsEffects.Key, ClientMarsEffects.Run>> it = RUNS.entrySet().iterator();

            while (it.hasNext()) {
               ClientMarsEffects.Run existing = it.next().getValue();
               if (existing.finished(now)) {
                  existing.cancelled = true;
                  it.remove();
                  if ("mars_harpe".equals(existing.cast.move())) {
                     ClientWarnings.drop(existing.cast.casterId(), existing.cast.start(), "mars_harpe");
                  }

                  CloverMarsWorldVisuals.remove(existing);
               }
            }

            if ("cancel".equals(e.event())) {
               it = RUNS.entrySet().iterator();

               while (it.hasNext()) {
                  ClientMarsEffects.Run existing = it.next().getValue();
                  if (existing.cast.casterId() == e.casterId()
                     && existing.cast.move().equals(e.move())
                     && (
                        existing.cast.start() == e.start()
                           || existing.synthetic
                           || "mars_nemean_armor".equals(e.move())
                           || "mars_heavy_armored_titan".equals(e.move())
                     )) {
                     existing.cancelled = true;
                     it.remove();
                     if ("mars_harpe".equals(existing.cast.move())) {
                        ClientWarnings.drop(existing.cast.casterId(), existing.cast.start(), "mars_harpe");
                     }

                     CloverMarsWorldVisuals.remove(existing);
                  }
               }

               if ("mars_harpe".equals(e.move())) {
                  ClientWarnings.drop(e.casterId(), e.start(), "mars_harpe");
               }

               ClientMarsSound.accept(e);
            } else {
               if ("off".equals(e.event()) && ("mars_nemean_armor".equals(e.move()) || "mars_heavy_armored_titan".equals(e.move()))) {
                  it = RUNS.entrySet().iterator();

                  while (it.hasNext()) {
                     ClientMarsEffects.Run existing = it.next().getValue();
                     if (existing.synthetic && existing.cast.casterId() == e.casterId() && existing.cast.move().equals(e.move())) {
                        existing.cancelled = true;
                        it.remove();
                        CloverMarsWorldVisuals.remove(existing);
                     }
                  }
               }

               ClientMarsEffects.Key key = new ClientMarsEffects.Key(e.casterId(), e.start(), e.move());
               ClientMarsEffects.Run r = RUNS.get(key);
               if (r == null) {
                  if (!e.event().equals("cast") || e.start() + 720L < now) {
                     return;
                  }

                  if ("mars_nemean_armor".equals(e.move()) || "mars_heavy_armored_titan".equals(e.move())) {
                     Iterator<Entry<ClientMarsEffects.Key, ClientMarsEffects.Run>> itx = RUNS.entrySet().iterator();

                     while (itx.hasNext()) {
                        ClientMarsEffects.Run existing = itx.next().getValue();
                        if (existing.synthetic && existing.cast.casterId() == e.casterId() && existing.cast.move().equals(e.move())) {
                           existing.cancelled = true;
                           itx.remove();
                           CloverMarsWorldVisuals.remove(existing);
                        }
                     }
                  }

                  evictIfFull();
                  r = new ClientMarsEffects.Run(e);
                  RUNS.put(key, r);
               }

               if (!r.history.contains(e)) {
                  r.history.add(e);
                  String var17 = e.event();
                  switch (var17) {
                     case "lock":
                     case "release":
                        if (r.formed == null) {
                           r.formed = e;
                           r.lockSeen = CloverEffectClock.now();
                        }
                        break;
                     case "order":
                        if (r.formed == null) {
                           r.formed = e;
                        }
                        break;
                     case "swing":
                        if (e.step() >= 0 && e.step() < 3) {
                           r.swing = e;
                        }
                        break;
                     case "absorb":
                        r.absorbed = e;
                        break;
                     case "plant":
                        r.plant = e;
                        break;
                     case "off":
                        r.off = e;
                        if ("mars_harpe".equals(e.move())) {
                           ClientWarnings.drop(e.casterId(), e.start(), "mars_harpe");
                        }
                        break;
                     case "tell":
                        if ("mars_harpe".equals(e.move()) && e.step() == -1) {
                           if (r.firstTellTick < 0L) {
                              r.firstTellTick = e.tick();
                           }

                           long lockTick = e.start() + CloverMarsKit.page("mars_harpe").commit() + CloverMarsGeometry.bladeCount() - 1L;
                           boolean locked = e.tick() >= lockTick;
                           ClientWarnings.sample(e.casterId(), e.start(), "mars_harpe", e.tick(), e.pos(), e.yaw(), CloverMarsGeometry.hitRadius(), 0.0, locked);
                        }
                  }

                  CloverMarsWorldVisuals.accept(r);
                  ClientMarsSound.accept(e);
               }
            }
         }
      }
   }

   private static void evictIfFull() {
      while (RUNS.size() >= 64) {
         Entry<ClientMarsEffects.Key, ClientMarsEffects.Run> evicted = RUNS.pollFirstEntry();
         if (evicted != null) {
            ClientMarsEffects.Run r = evicted.getValue();
            r.cancelled = true;
            if ("mars_harpe".equals(r.cast.move())) {
               ClientWarnings.drop(r.cast.casterId(), r.cast.start(), "mars_harpe");
            }

            CloverMarsWorldVisuals.remove(r);
         }
      }
   }

   private static boolean hasNonEndingRun(int owner, String move, double now) {
      for (ClientMarsEffects.Run r : RUNS.values()) {
         if (r.cast.casterId() == owner && move.equals(r.cast.move()) && !r.baseEnded(now) && r.off == null) {
            return true;
         }
      }

      return false;
   }

   public static void reconcile(ClientLevel level, double effectNow) {
      CloverMarsWorldVisuals.settleMounts(level, effectNow);
      long gameTick = level.getGameTime();
      Iterator<Entry<ClientMarsEffects.Key, ClientMarsEffects.Run>> it = RUNS.entrySet().iterator();

      while (it.hasNext()) {
         ClientMarsEffects.Run r = it.next().getValue();
         if (r.finished(effectNow)) {
            r.cancelled = true;
            it.remove();
            if ("mars_harpe".equals(r.cast.move())) {
               ClientWarnings.drop(r.cast.casterId(), r.cast.start(), "mars_harpe");
            }

            CloverMarsWorldVisuals.remove(r);
         } else {
            String m = r.cast.move();
            if ("mars_nemean_armor".equals(m) || "mars_heavy_armored_titan".equals(m)) {
               int owner = r.cast.casterId();
               if (ClientFightGroups.hasGhost(owner)) {
                  r.cancelled = true;
                  it.remove();
                  CloverMarsWorldVisuals.remove(r);
               } else {
                  Entity ent = level.getEntity(owner);
                  boolean present = ent instanceof LivingEntity;
                  boolean alive = present && ent.isAlive() && !ent.isSpectator();
                  if (present && alive) {
                     double age = Math.max(0.0, effectNow - r.cast.start());
                     if (r.formed != null || r.synthetic || !(age < ("mars_nemean_armor".equals(m) ? 32.0 : 44.0))) {
                        CloverMarsStatus st = CloverMarsStatus.of((LivingEntity)ent);
                        boolean statusActive = "mars_nemean_armor".equals(m)
                           ? st.armorHp() > 0.0F && st.armorEnd() > gameTick
                           : st.titanHp() > 0.0F && st.titanEnd() > gameTick;
                        if (statusActive) {
                           r.sawStatusActive = true;
                           r.statusOffSince = Double.NaN;
                        } else if (Double.isNaN(r.statusOffSince)) {
                           r.statusOffSince = effectNow;
                        }

                        double offElapsed = Double.isNaN(r.statusOffSince) ? 0.0 : Math.max(0.0, effectNow - r.statusOffSince);
                        if (CloverModeSyncRules.reconcile(present, alive, statusActive, true, r.off != null, r.synthetic, r.sawStatusActive, age, offElapsed)
                           == CloverModeSyncRules.ReconcileAction.DROP) {
                           r.cancelled = true;
                           it.remove();
                           CloverMarsWorldVisuals.remove(r);
                        }
                     }
                  } else {
                     r.cancelled = true;
                     it.remove();
                     CloverMarsWorldVisuals.remove(r);
                  }
               }
            }
         }
      }

      for (AbstractClientPlayer player : level.players()) {
         if (player.isAlive() && !player.isSpectator() && !ClientFightGroups.hasGhost(player.getId())) {
            CloverMarsStatus stx = CloverMarsStatus.of(player);
            if (stx.armorHp() > 0.0F && stx.armorEnd() > gameTick && !hasNonEndingRun(player.getId(), "mars_nemean_armor", effectNow)) {
               synthesizeHeld(player, "mars_nemean_armor", gameTick);
            }

            if (stx.titanHp() > 0.0F && stx.titanEnd() > gameTick && !hasNonEndingRun(player.getId(), "mars_heavy_armored_titan", effectNow)) {
               synthesizeHeld(player, "mars_heavy_armored_titan", gameTick);
            }
         }
      }
   }

   private static void synthesizeHeld(AbstractClientPlayer player, String move, long gameTick) {
      long start = CloverModeSyncRules.syntheticStartTick(gameTick, move);
      ClientMarsEffects.Key key = new ClientMarsEffects.Key(player.getId(), start, move);
      if (!RUNS.containsKey(key)) {
         evictIfFull();
         Vec3 pos = player.position();
         Vec3 aim = pos.add(player.getLookAngle().scale(8.0));
         CloverMarsEventPayload payload = new CloverMarsEventPayload(player.getId(), move, start, "release", -1, -1, pos, aim, player.yBodyRot, gameTick);
         ClientMarsEffects.Run r = new ClientMarsEffects.Run(payload, true);
         RUNS.put(key, r);
         CloverMarsWorldVisuals.accept(r);
      }
   }

   @Nullable
   public static ClientMarsEffects.Run run(int owner, long start, String move) {
      return RUNS.get(new ClientMarsEffects.Key(owner, start, move));
   }

   public static boolean wearing(int owner) {
      return worn(owner, 0);
   }

   public static boolean tucked(int owner) {
      return worn(owner, 8);
   }

   private static boolean worn(int owner, int fromAge) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && !RUNS.isEmpty()) {
         long now = level.getGameTime();

         for (ClientMarsEffects.Run r : RUNS.values()) {
            if (r.cast.casterId() == owner && r.cast.move().equals("mars_nemean_armor") && !r.baseEnded(now) && now - r.cast.start() >= fromAge) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   public static List<CloverMarsEventPayload> events(int owner, long start) {
      for (ClientMarsEffects.Run r : RUNS.values()) {
         if (r.cast.casterId() == owner && r.cast.start() == start) {
            return r.view;
         }
      }

      return List.of();
   }

   @Nullable
   public static CloverMarsEventPayload latest(int owner, String move) {
      CloverMarsEventPayload found = null;

      for (ClientMarsEffects.Run r : RUNS.values()) {
         if (r.cast.casterId() == owner && r.cast.move().equals(move)) {
            found = r.history.getLast();
         }
      }

      return found;
   }

   @Nullable
   public static ClientMarsEffects.Run body(int owner, double now) {
      ClientMarsEffects.Run chosen = null;
      int priority = 0;

      for (ClientMarsEffects.Run r : RUNS.values()) {
         if (r.cast.casterId() == owner && !r.baseEnded(now) && (!r.cast.move().equals("mars_nemean_armor") || r.formed == null && r.off == null)) {
            int p = r.off != null
               ? 1
               : (
                  !r.swinging(now) && r.formed != null
                     ? (
                        r.cast.move().equals("mars_heavy_armored_titan")
                           ? 4
                           : (
                              !r.cast.move().equals("mars_harpe") && !r.cast.move().equals("mars_talos_puppet_cluster")
                                 ? 2
                                 : (now - r.formed.tick() < 14.0 ? 4 : 0)
                           )
                     )
                     : 5
               );
            if (p > 0 && p >= priority) {
               chosen = r;
               priority = p;
            }
         }
      }

      return chosen;
   }

   public static boolean guarding(LivingEntity player, double now) {
      if (player.isAlive() && !player.isSpectator() && CloverMarsStatus.of(player).guarding()) {
         ClientMarsEffects.Run action = body(player.getId(), now);
         return action == null ? true : action.formed != null && action.off == null && !action.swinging(now) && action.cast.move().equals("mars_laevateinn");
      } else {
         return false;
      }
   }

   public static double poseTick(int owner, String move, double now) {
      for (ClientMarsEffects.Run item : RUNS.reversed().values()) {
         if (item.cast.casterId() == owner && item.cast.move().equals(move)) {
            return item.visualTick(now);
         }
      }

      return 0.0;
   }

   public static double harpePitch(LivingEntity entity, double now, float partial) {
      for (ClientMarsEffects.Run item : RUNS.reversed().values()) {
         if (item.cast.casterId() == entity.getId() && item.cast.move().equals("mars_harpe") && !item.baseEnded(now)) {
            return item.harpePitch(now, partial);
         }
      }

      return 0.0;
   }

   public static double harpeBookPitch(LivingEntity entity, double now, float partial, boolean firstPerson) {
      for (ClientMarsEffects.Run item : RUNS.reversed().values()) {
         if (item.cast.casterId() == entity.getId() && item.cast.move().equals("mars_harpe") && !item.baseEnded(now)) {
            double castTick = now - item.cast.start();
            if (firstPerson) {
               return CloverMarsGeometry.harpeFirstPersonBookPitch(-Math.toRadians(entity.getViewXRot(partial)), castTick);
            }

            return CloverMarsGeometry.harpePosePitch(item.harpePitch(now, partial), castTick).book();
         }
      }

      return 0.0;
   }

   public static double riderHeight(LivingEntity entity, float partial) {
      double now = (float)entity.level().getGameTime() + partial;

      for (ClientMarsEffects.Run r : RUNS.reversed().values()) {
         if (r.cast.casterId() == entity.getId() && r.cast.move().equals("mars_heavy_armored_titan") && !r.finished(now)) {
            double[] ride = CloverSampledPaths.sample("mars_heavy_armored_titan", -1, "ride", r.visualTick(now), false);
            return ride == null ? 0.0 : ride[1];
         }
      }

      return 0.0;
   }

   public static double swordCamera(LivingEntity entity, float partial) {
      double now = (float)entity.level().getGameTime() + partial;

      for (ClientMarsEffects.Run r : RUNS.reversed().values()) {
         if (r.cast.casterId() == entity.getId() && r.cast.move().equals("mars_laevateinn") && !r.finished(now)) {
            double formed = Math.clamp((now - r.cast.start()) / 46.0, 0.0, 1.0);
            return r.off == null ? formed : formed * Math.clamp(1.0 - (now - r.off.tick()) / 12.0, 0.0, 1.0);
         }
      }

      return 0.0;
   }

   static void conceal(int owner) {
      Iterator<Entry<ClientMarsEffects.Key, ClientMarsEffects.Run>> it = RUNS.entrySet().iterator();

      while (it.hasNext()) {
         Entry<ClientMarsEffects.Key, ClientMarsEffects.Run> entry = it.next();
         if (entry.getKey().owner == owner) {
            ClientMarsEffects.Run r = entry.getValue();
            r.cancelled = true;
            if ("mars_harpe".equals(r.cast.move())) {
               ClientWarnings.drop(r.cast.casterId(), r.cast.start(), "mars_harpe");
            }

            it.remove();
         }
      }

      CloverMarsWorldVisuals.conceal(owner);
   }

   public static void clear() {
      RUNS.clear();
      CloverMarsWorldVisuals.clear();
   }

   private record Key(int owner, long start, String move) {
   }

   public static final class Run {
      public final CloverMarsEventPayload cast;
      private final List<CloverMarsEventPayload> history = new ArrayList<>();
      private final List<CloverMarsEventPayload> view = Collections.unmodifiableList(this.history);
      @Nullable
      public CloverMarsEventPayload formed;
      @Nullable
      public CloverMarsEventPayload swing;
      @Nullable
      public CloverMarsEventPayload off;
      @Nullable
      public CloverMarsEventPayload absorbed;
      @Nullable
      public CloverMarsEventPayload plant;
      public long firstTellTick = -1L;
      public boolean cancelled;
      public final boolean synthetic;
      boolean sawStatusActive;
      double statusOffSince = Double.NaN;
      private double lockSeen = Double.NaN;
      private double lingerUntil = Double.NEGATIVE_INFINITY;

      private Run(CloverMarsEventPayload c) {
         this(c, false);
      }

      private Run(CloverMarsEventPayload c, boolean synthetic) {
         this.cast = c;
         this.synthetic = synthetic;
         if (synthetic) {
            this.formed = c;
            this.sawStatusActive = true;
         }
      }

      public List<CloverMarsEventPayload> events() {
         return this.view;
      }

      @Nullable
      public CloverMarsEventPayload event(String kind, int step) {
         for (int i = this.history.size() - 1; i >= 0; i--) {
            CloverMarsEventPayload e = this.history.get(i);
            if (e.event().equals(kind) && e.step() == step) {
               return e;
            }
         }

         return null;
      }

      public boolean swinging(double now) {
         if (this.swing != null && this.off == null && (this.cast.move().equals("mars_laevateinn") || this.cast.move().equals("mars_heavy_armored_titan"))) {
            int i = this.swing.step();
            return now
               < this.swing.tick()
                  + (
                     this.cast.move().equals("mars_laevateinn")
                        ? ClientMarsEffects.SWORD_WIND[i] + ClientMarsEffects.SWORD_REC[i]
                        : ClientMarsEffects.TITAN_WIND[i] + ClientMarsEffects.TITAN_REC[i]
                  );
         } else {
            return false;
         }
      }

      public boolean baseEnded(double now) {
         double age = now - this.cast.start();
         if (!this.cancelled && !(age > 720.0) && !(age < -60.0)) {
            String var5 = this.cast.move();

            return switch (var5) {
               case "mars_harpe" -> age > 95.0;
               case "mars_talos_puppet_cluster" -> age > 133.0;
               case "mars_nemean_armor", "mars_heavy_armored_titan", "mars_laevateinn" -> this.off != null
                  && now - this.off.tick() > (this.cast.move().equals("mars_nemean_armor") ? 31 : (this.cast.move().equals("mars_laevateinn") ? 57 : 51));
               default -> true;
            };
         } else {
            return true;
         }
      }

      public boolean finished(double now) {
         if (this.cancelled) {
            return true;
         } else {
            double cueEnd = this.liveSkillCueEnd();
            if (Double.isFinite(cueEnd)) {
               this.lingerUntil = Math.max(this.lingerUntil, cueEnd + 12.0);
            }

            return !this.baseEnded(now) ? false : !(now < this.lingerUntil);
         }
      }

      private double liveSkillCueEnd() {
         if (!this.cast.move().equals("mars_harpe") && !this.cast.move().equals("mars_nemean_armor")) {
            return Double.NaN;
         } else {
            List<SkillCueState> cues = ClientSkills.cues(this.cast.casterId());
            if (cues.isEmpty()) {
               return Double.NaN;
            } else {
               String castTag = Long.toString(this.cast.start());
               double maxUntil = Double.NaN;

               for (SkillCueState cue : cues) {
                  String tagged = cue.text("cast", "");
                  if (tagged.isEmpty() || tagged.equals(castTag)) {
                     String k = cue.kind();
                     boolean match = this.cast.move().equals("mars_harpe")
                        ? k.equals("set_the_edge") || k.equals("chisel_edge") || k.equals("crystal_provocation")
                        : k.equals("sheltering_shoulder")
                           || k.equals("crystal_debt")
                           || k.equals("crystal_debt_mana")
                           || k.equals("spiked_plates")
                           || k.equals("cover_pulse")
                           || k.equals("cover_leave");
                     if (match) {
                        maxUntil = Double.isFinite(maxUntil) ? Math.max(maxUntil, (double)cue.until()) : cue.until();
                     }
                  }
               }

               return maxUntil;
            }
         }
      }

      public double visualTick(double now) {
         double age = Math.max(0.0, now - this.cast.start());
         if (this.cast.move().equals("mars_harpe") || this.cast.move().equals("mars_talos_puppet_cluster")) {
            return age;
         } else if (this.off != null) {
            return (this.cast.move().equals("mars_nemean_armor") ? 68 : (this.cast.move().equals("mars_heavy_armored_titan") ? 348 : 236))
               + Math.max(0.0, now - this.off.tick());
         } else if (this.formed == null) {
            return Math.min(age, this.cast.move().equals("mars_nemean_armor") ? 28.0 : (this.cast.move().equals("mars_laevateinn") ? 46.0 : 39.0));
         } else if (!this.cast.move().equals("mars_nemean_armor")) {
            int i = this.swing == null ? 0 : this.swing.step();
            if (this.swinging(now)) {
               double since = Math.max(0.0, now - this.swing.tick());
               return this.cast.move().equals("mars_heavy_armored_titan")
                  ? ClientMarsEffects.TITAN_HITS[i] - ClientMarsEffects.TITAN_WIND[i] + since
                  : Math.max((double)ClientMarsEffects.SWORD_START[i], ClientMarsEffects.SWORD_HITS[i] - ClientMarsEffects.SWORD_WIND[i] + since);
            } else if (this.cast.move().equals("mars_laevateinn")) {
               double since = this.swing == null
                  ? now - this.formed.tick()
                  : now - this.swing.tick() - ClientMarsEffects.SWORD_WIND[i] - ClientMarsEffects.SWORD_REC[i];
               return ClientMarsEffects.SWORD_READY[this.swing == null ? 0 : (i + 1) % 3] + Math.min(3.0, Math.max(0.0, since));
            } else {
               ClientLevel level = Minecraft.getInstance().level;
               Entity owner = level == null ? null : level.getEntity(this.cast.casterId());
               if (owner == null || !(Math.hypot(owner.getX() - owner.xo, owner.getZ() - owner.zo) > 0.004)) {
                  return 308.0 + Math.max(0.0, now - this.formed.tick()) % 40.0;
               } else {
                  return this.plant != null
                     ? 70 + 16 * Math.floorMod(this.plant.step(), 2) + Math.min(16.0, Math.max(0.0, now - this.plant.tick()))
                     : 56.0 + Math.max(0.0, now - this.formed.tick()) % 16.0;
               }
            }
         } else {
            return this.absorbed != null && now - this.absorbed.tick() < 16.0
               ? 48.0 + Math.max(0.0, now - this.absorbed.tick())
               : 28.0 + Math.max(0.0, now - this.formed.tick()) % 40.0;
         }
      }

      public CastStartPayload placement(double now) {
         return this.placement(now, (float)(now - Math.floor(now)));
      }

      public CastStartPayload placement(double now, float part) {
         return this.placement(now, part, false);
      }

      public CastStartPayload drawnPlacement(double now, float part) {
         return this.placement(now, part, true);
      }

      private CastStartPayload placement(double now, float part, boolean drawn) {
         Minecraft mc = Minecraft.getInstance();
         Entity entity = mc.level == null ? null : mc.level.getEntity(this.cast.casterId());
         CloverMarsEventPayload locked = this.off != null
            ? this.off
            : (
               this.swinging(now)
                  ? this.swing
                  : (!this.cast.move().equals("mars_harpe") && !this.cast.move().equals("mars_talos_puppet_cluster") ? null : this.formed)
            );
         Vec3 origin = locked == null ? (entity == null ? this.cast.origin() : drawnFeet(entity, part, drawn)) : locked.origin();
         float yaw = locked == null ? (entity == null ? this.cast.yaw() : entity.getViewYRot(part)) : locked.yaw();
         if (locked != null && locked == this.formed && entity != null && this.cast.move().equals("mars_harpe") && now - this.lockSeen < 3.0) {
            double u = Math.clamp((now - this.lockSeen) / 3.0, 0.0, 1.0);
            u = u * u * (3.0 - 2.0 * u);
            float live = entity.getViewYRot(part);
            yaw = live + Mth.wrapDegrees(yaw - live) * (float)u;
            origin = drawnFeet(entity, part, drawn).lerp(origin, u);
         }

         CloverMarsEventPayload aimEvent = this.off != null ? (this.swing != null ? this.swing : this.formed) : locked;
         if (this.cast.move().equals("mars_harpe") && locked == this.formed && this.formed != null) {
            for (int j = 9; j >= 0; j--) {
               CloverMarsEventPayload e = this.event("aim", j);
               if (e != null) {
                  aimEvent = e;
                  break;
               }
            }
         }

         Vec3 aim = aimEvent != null
            ? aimEvent.pos()
            : (entity == null ? this.cast.pos() : origin.add(entity.getViewVector(part).scale(Math.max(1.0, this.cast.origin().distanceTo(this.cast.pos())))));
         return new CastStartPayload(
            this.cast.casterId(), this.cast.move(), this.cast.start(), origin, yaw, entity == null ? 0.0F : entity.getViewXRot(part), aim, origin.y, 0
         );
      }

      public double harpePitch(double now, float part) {
         if (!this.cast.move().equals("mars_harpe")) {
            return 0.0;
         } else {
            Minecraft mc = Minecraft.getInstance();
            Entity entity = mc.level == null ? null : mc.level.getEntity(this.cast.casterId());
            double live = entity == null ? 0.0 : Math.clamp(-Math.toRadians(entity.getViewXRot(part)), -Math.toRadians(85.0), Math.toRadians(85.0));
            if (this.formed == null) {
               return live;
            } else {
               CloverMarsEventPayload latestAim = this.formed;

               for (int j = 9; j >= 0; j--) {
                  CloverMarsEventPayload e = this.event("aim", j);
                  if (e != null) {
                     latestAim = e;
                     break;
                  }
               }

               Vec3 loc = CloverMarsGeometry.local(this.formed.origin(), this.formed.yaw(), latestAim.pos());
               double locked = CloverMarsGeometry.aimPitch(loc);
               double effectNow = CloverEffectClock.now();
               if (entity != null && Double.isFinite(this.lockSeen) && effectNow - this.lockSeen < 3.0) {
                  double u = Math.clamp((effectNow - this.lockSeen) / 3.0, 0.0, 1.0);
                  u = u * u * (3.0 - 2.0 * u);
                  return live + (locked - live) * u;
               } else {
                  return locked;
               }
            }
         }
      }

      private static Vec3 drawnFeet(Entity entity, float part, boolean drawn) {
         Vec3 feet = entity.getPosition(part);
         Minecraft mc = Minecraft.getInstance();
         if (drawn && (mc.getCameraEntity() != entity || !mc.options.getCameraType().isFirstPerson())) {
            return entity instanceof AbstractClientPlayer p ? ClientDodgePose.renderFeet(p, part, feet) : feet;
         } else {
            return feet;
         }
      }
   }
}
