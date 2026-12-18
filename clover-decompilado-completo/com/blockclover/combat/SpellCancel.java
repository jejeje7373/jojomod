package com.blockclover.combat;

import com.blockclover.aim.SpellClip;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.combat.clash.ClashIndex;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverAntiMagicStrain;
import com.blockclover.magic.CloverAstaKit;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.network.SpellContactPayload;
import com.blockclover.relic.spell.MurmurationSpell;
import com.blockclover.relic.spell.TomePowersServer;
import com.blockclover.stats.HealthCombatActivity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.DoubleSupplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class SpellCancel {
   private static final List<SpellCancel.Cancelled> LISTENERS = new CopyOnWriteArrayList<>();
   @Nullable
   private static SpellCancel.Blade blade;

   private SpellCancel() {
   }

   public static void setBlade(SpellCancel.Blade next) {
      blade = next;
   }

   public static void onCancelled(SpellCancel.Cancelled listener) {
      LISTENERS.add(listener);
   }

   static boolean used() {
      return blade != null && blade.any();
   }

   static boolean missilesInPlay(LivingEntity caster) {
      return used()
         || CloverSwordGuard.possibleReturn(caster.level().getGameTime())
         || CloverAstaKit.anyDashCut()
         || TomePowersServer.reversalInPlay()
         || MurmurationSpell.orbitInPlay();
   }

   static boolean active(LivingEntity entity) {
      return blade != null && blade.active(entity);
   }

   static boolean touches(LivingEntity holder, Vec3 from, Vec3 to, double radius) {
      return blade != null && blade.contact(holder, from, to, radius) != null;
   }

   static void fire(ServerLevel level, LivingEntity caster, LivingEntity holder, String moveId, Vec3 at) {
      LISTENERS.forEach(l -> l.onCancelled(level, caster, holder, moveId, at));
   }

   @Nullable
   private static SpellCancel.Contact intercept(
      LivingEntity caster,
      ClashContacts.Key piece,
      Vec3 from,
      Vec3 to,
      double radius,
      @Nullable DoubleSupplier directDamage,
      double speed,
      boolean zone,
      boolean notifyCut
   ) {
      if (directDamage == null ? used() : missilesInPlay(caster)) {
         List<SpellCancel.Contact> contacts = new ArrayList<>();
         if (blade != null || CloverSwordGuard.possibleReturn(caster.level().getGameTime()) || CloverAstaKit.anyDashCut()) {
            for (LivingEntity holder : caster.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(radius + 4.5))) {
               if (holder.isAlive() && !holder.isSpectator() && ClashIndex.hostile(caster, holder)) {
                  Vec3 at = blade == null ? null : blade.contact(holder, from, to, radius);
                  if (at != null) {
                     contacts.add(new SpellCancel.Contact(holder, at, false));
                  }

                  if (directDamage != null && speed > 0.0 && holder instanceof ServerPlayer p) {
                     Vec3 flat = CloverSwordGuard.returnContact(p, from, to, radius);
                     if (flat != null) {
                        contacts.add(new SpellCancel.Contact(holder, flat, true));
                     }

                     if (at == null && flat == null && CloverAstaKit.dashCutReady(p)) {
                        AABB body = p.getBoundingBox().inflate(radius);
                        Vec3 touch = body.contains(from) ? from : (Vec3)body.clip(from, to).orElse(null);
                        if (touch != null) {
                           contacts.add(new SpellCancel.Contact(holder, touch, false, true));
                        }
                     }
                  }
               }
            }
         }

         if (directDamage != null && speed > 0.0 && TomePowersServer.reversalInPlay()) {
            TomePowersServer.CatchContact rev = TomePowersServer.previewCatchMissile(caster, piece, from, to, radius);
            if (rev != null) {
               contacts.add(new SpellCancel.Contact(rev.holder(), rev.at(), false, false, true));
            }
         }

         if (directDamage != null && speed > 0.0 && MurmurationSpell.orbitInPlay()) {
            MurmurationSpell.CatchContact bat = MurmurationSpell.previewCatchMissile(caster, piece, from, to, radius);
            if (bat != null) {
               contacts.add(SpellCancel.Contact.swallowed(bat.holder(), bat.at()));
            }
         }

         contacts.sort(Comparator.<SpellCancel.Contact>comparingDouble(cx -> from.distanceToSqr(cx.at())).thenComparingInt(cx -> cx.holder().getId()));

         for (SpellCancel.Contact c : contacts) {
            if (from.equals(c.at()) || SpellClip.clear(caster.level(), from, c.at(), caster)) {
               if (c.reversed()) {
                  if (TomePowersServer.commitCatchMissile(caster, c.holder(), piece, from, to, c.at(), radius, directDamage.getAsDouble(), speed)) {
                     return c;
                  }
               } else if (c.swallowed()) {
                  if (MurmurationSpell.commitCatchMissile(caster, c.holder(), piece, c.at())) {
                     return c;
                  }
               } else if (c.reflected()) {
                  ServerPlayer p = (ServerPlayer)c.holder();
                  if (CloverAntiMagicStrain.tryDeflect(p, piece)) {
                     if (caster instanceof ServerPlayer opponent) {
                        HealthCombatActivity.pursuedByPlayer(opponent);
                        HealthCombatActivity.pursuedByPlayer(p);
                     } else {
                        HealthCombatActivity.pursued(p);
                     }

                     CloverSwordGuard.returned(p);
                     CloverReturnedSpells.launch(p, piece, c.at(), speed, radius, directDamage.getAsDouble());
                     return c;
                  }
               } else if (c.dash()) {
                  CloverAntiMagicStrain.Cut dash = CloverAntiMagicStrain.tryDashCut((ServerPlayer)c.holder(), piece);
                  if (dash != CloverAntiMagicStrain.Cut.DENIED) {
                     confirm((ServerLevel)caster.level(), caster, c.holder(), piece, c.at(), false, dash == CloverAntiMagicStrain.Cut.FRACTURE);
                     return c;
                  }
               } else if (cut((ServerLevel)caster.level(), caster, c.holder(), piece, c.at(), zone, notifyCut)) {
                  return c;
               }
            }
         }

         return null;
      } else {
         return null;
      }
   }

   @Nullable
   static SpellCancel.Contact missile(
      LivingEntity caster, ClashContacts.Key piece, Vec3 from, Vec3 to, double radius, double directDamage, double speed, boolean notifyCut
   ) {
      return intercept(caster, piece, from, to, radius, () -> RoadTrinkets.spellHit(caster, piece.move(), (float)directDamage), speed, false, notifyCut);
   }

   @Nullable
   static SpellCancel.Contact missile(
      LivingEntity caster, ClashContacts.Key piece, Vec3 from, Vec3 to, double radius, DoubleSupplier effectiveDamage, double speed, boolean notifyCut
   ) {
      return intercept(caster, piece, from, to, radius, effectiveDamage, speed, false, notifyCut);
   }

   @Nullable
   static SpellCancel.Contact field(LivingEntity caster, ClashContacts.Key piece, Vec3 from, Vec3 to, double radius, boolean zone, boolean notifyCut) {
      return intercept(caster, piece, from, to, radius, null, 0.0, zone, notifyCut);
   }

   static boolean cut(ServerLevel level, LivingEntity caster, LivingEntity holder, ClashContacts.Key piece, Vec3 at, boolean zone, boolean fire) {
      if (holder instanceof ServerPlayer p) {
         CloverAntiMagicStrain.Cut result = CloverAntiMagicStrain.tryCut(p, piece, blade.swingStart(holder), zone);
         if (result == CloverAntiMagicStrain.Cut.DENIED) {
            return false;
         }

         fire = result == CloverAntiMagicStrain.Cut.FRACTURE;
      }

      confirm(level, caster, holder, piece, at, zone, fire);
      return true;
   }

   private static void confirm(ServerLevel level, LivingEntity caster, LivingEntity holder, ClashContacts.Key piece, Vec3 at, boolean zone, boolean fire) {
      boolean pvp = caster instanceof ServerPlayer && holder instanceof ServerPlayer;
      if (caster instanceof ServerPlayer player) {
         if (pvp) {
            HealthCombatActivity.pursuedByPlayer(player);
         } else {
            HealthCombatActivity.pursued(player);
         }
      }

      if (holder instanceof ServerPlayer playerx) {
         if (pvp) {
            HealthCombatActivity.pursuedByPlayer(playerx);
         } else {
            HealthCombatActivity.pursued(playerx);
         }
      }

      if (fire) {
         fire(level, caster, holder, piece.move(), at);
      }

      ClashIndex.contact(
         level, zone ? SpellContactPayload.Kind.ZONE_CUT : SpellContactPayload.Kind.CUT, piece, new ClashContacts.Key(holder.getId(), "", 0L, 0), at, 0.0
      );
   }

   public interface Blade {
      boolean any();

      boolean active(LivingEntity var1);

      @Nullable
      Vec3 contact(LivingEntity var1, Vec3 var2, Vec3 var3, double var4);

      long swingStart(LivingEntity var1);
   }

   @FunctionalInterface
   public interface Cancelled {
      void onCancelled(ServerLevel var1, LivingEntity var2, LivingEntity var3, String var4, Vec3 var5);
   }

   record Contact(LivingEntity holder, Vec3 at, boolean reflected, boolean dash, boolean reversed, boolean swallowed) {
      Contact(LivingEntity holder, Vec3 at, boolean reflected) {
         this(holder, at, reflected, false, false, false);
      }

      Contact(LivingEntity holder, Vec3 at, boolean reflected, boolean dash) {
         this(holder, at, reflected, dash, false, false);
      }

      Contact(LivingEntity holder, Vec3 at, boolean reflected, boolean dash, boolean reversed) {
         this(holder, at, reflected, dash, reversed, false);
      }

      static SpellCancel.Contact swallowed(LivingEntity holder, Vec3 at) {
         return new SpellCancel.Contact(holder, at, false, false, false, true);
      }
   }
}
