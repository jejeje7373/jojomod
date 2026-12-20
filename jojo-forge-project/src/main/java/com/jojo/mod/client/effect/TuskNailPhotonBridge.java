package com.jojo.mod.client.effect;

import com.jojo.mod.entity.projectile.TuskNailProjectile;
import com.lowdragmc.photon.client.fx.EntityEffect;
import com.lowdragmc.photon.client.fx.FX;
import com.lowdragmc.photon.client.fx.FXEffect;
import com.lowdragmc.photon.client.fx.FXHelper;
import com.lowdragmc.photon.client.fx.FXRuntime;
import com.lowdragmc.photon.client.fx.EntityEffect.AutoRotate;
import com.lowdragmc.photon.client.gameobject.IFXObject;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Puente seguro hacia Photon 1.1.17 para disparar assets/jojo/fx/tusk_nail_act1.fx
 * y tusk_nail_act2.fx en el proyectil y punto de salida. Si el .fx no existe aun,
 * retorna false silenciosamente para usar la estela continua conectada como fallback.
 */
public final class TuskNailPhotonBridge {
   public static final ResourceLocation FX_ACT1 = new ResourceLocation("jojo", "tusk_nail_act1");
   public static final ResourceLocation FX_ACT2 = new ResourceLocation("jojo", "tusk_nail_act2");
   private static Boolean photonAvailable;

   private TuskNailPhotonBridge() {
   }

   private static boolean isPhotonAvailable() {
      if (photonAvailable == null) {
         try {
            Class.forName("com.lowdragmc.photon.client.fx.FXHelper", false, TuskNailPhotonBridge.class.getClassLoader());
            photonAvailable = Boolean.TRUE;
         } catch (Throwable t) {
            photonAvailable = Boolean.FALSE;
         }
      }
      return photonAvailable.booleanValue();
   }

   public static boolean trySpawnMuzzleFx(Level level, Vec3 pos, Vec3 dir, boolean bluePalette) {
      if (!isPhotonAvailable() || level == null || pos == null || dir == null || dir.lengthSqr() < 1.0E-6) {
         return false;
      }
      try {
         return BridgeImpl.spawnMuzzleFx(level, pos, dir, bluePalette ? FX_ACT1 : FX_ACT2);
      } catch (Throwable t) {
         return false;
      }
   }

   public static boolean tryAttachProjectileFx(TuskNailProjectile projectile) {
      if (!isPhotonAvailable() || projectile == null || projectile.level() == null) {
         return false;
      }
      try {
         ResourceLocation fxId = projectile.getAct() <= 1 ? FX_ACT1 : FX_ACT2;
         return BridgeImpl.attachProjectileFx(projectile, fxId);
      } catch (Throwable t) {
         return false;
      }
   }

   private static final class BridgeImpl {
      private static final ConcurrentHashMap<ResourceLocation, FX> FX_CACHE = new ConcurrentHashMap<>();
      private static final Set<ResourceLocation> MISSING_FX = ConcurrentHashMap.newKeySet();

      private static FX resolveFx(ResourceLocation fxId) {
         if (fxId == null || MISSING_FX.contains(fxId)) {
            return null;
         }
         FX cached = FX_CACHE.get(fxId);
         if (cached != null) {
            return cached;
         }
         FX loaded = FXHelper.getFX(fxId);
         if (loaded == null) {
            MISSING_FX.add(fxId);
            return null;
         }
         FX_CACHE.put(fxId, loaded);
         return loaded;
      }

      static boolean spawnMuzzleFx(Level level, Vec3 pos, Vec3 dir, ResourceLocation fxId) {
         FX fx = resolveFx(fxId);
         if (fx == null) {
            return false;
         }
         MuzzlePointEffect effect = new MuzzlePointEffect(
            fx, level, new Vector3f((float)pos.x, (float)pos.y, (float)pos.z), dirQuaternion(dir)
         );
         effect.start();
         return true;
      }

      static boolean attachProjectileFx(TuskNailProjectile projectile, ResourceLocation fxId) {
         FX fx = resolveFx(fxId);
         if (fx == null) {
            return false;
         }
         List<EntityEffect> cached = EntityEffect.CACHE.get(projectile);
         if (cached != null) {
            for (int i = 0; i < cached.size(); i++) {
               EntityEffect existing = cached.get(i);
               if (existing != null && existing.getFx() == fx) {
                  FXRuntime runtime = existing.getRuntime();
                  if (runtime != null && runtime.isAlive()) {
                     return true;
                  }
               }
            }
         }
         EntityEffect effect = new EntityEffect(fx, projectile.level(), projectile, AutoRotate.FORWARD);
         effect.setAllowMulti(true);
         effect.start();
         return true;
      }

      private static Quaternionf dirQuaternion(Vec3 dir) {
         Vec3 norm = dir.normalize();
         Vector3f target = new Vector3f((float)norm.x, (float)norm.y, (float)norm.z);
         Quaternionf q = new Quaternionf();
         if (target.z < -0.999F) {
            q.rotationY((float)Math.PI);
         } else {
            q.rotationTo(new Vector3f(0.0F, 0.0F, 1.0F), target);
         }
         return q;
      }
   }

   private static final class MuzzlePointEffect extends FXEffect {
      private final Vector3f worldPos;
      private int ageTicks;

      MuzzlePointEffect(FX fx, Level level, Vector3f worldPos, Quaternionf rot) {
         super(fx, level);
         this.worldPos = worldPos;
         this.setRotation(rot);
         this.setAllowMulti(true);
      }

      @Override
      public void updateFXObjectTick(IFXObject fxObject) {
         if (this.runtime != null && fxObject == this.runtime.getRoot()) {
            this.ageTicks++;
            if (this.ageTicks > 12) {
               this.runtime.destroy(false);
            }
         }
      }

      @Override
      public void updateFXObjectFrame(IFXObject fxObject, float partialTicks) {
         if (this.runtime != null && fxObject == this.runtime.getRoot()) {
            this.runtime.getRoot().updatePos(this.worldPos);
            this.runtime.getRoot().updateRotation(this.rotation);
         }
      }

      @Override
      public void start() {
         this.runtime = this.fx.createRuntime();
         IFXObject root = this.runtime.getRoot();
         if (root != null) {
            root.updatePos(this.worldPos);
            root.updateRotation(this.rotation);
            root.updateScale(this.scale);
         }
         this.runtime.emmit(this);
      }
   }
}
