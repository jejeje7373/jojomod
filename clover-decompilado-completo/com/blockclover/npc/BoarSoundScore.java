package com.blockclover.npc;

import com.blockclover.combat.ai.Action;

public final class BoarSoundScore {
   private static final BoarSoundScore.Plant[] RUN = new BoarSoundScore.Plant[]{
      new BoarSoundScore.Plant(0.0, false, 0.86F),
      new BoarSoundScore.Plant(0.125, false, 0.77F),
      new BoarSoundScore.Plant(0.375, true, 1.0F),
      new BoarSoundScore.Plant(0.5, true, 0.89F)
   };
   private static final BoarSoundScore.Plant[] WALK = new BoarSoundScore.Plant[]{
      new BoarSoundScore.Plant(0.0, false, 0.9F),
      new BoarSoundScore.Plant(0.25, true, 1.0F),
      new BoarSoundScore.Plant(0.5, false, 0.87F),
      new BoarSoundScore.Plant(0.75, true, 0.97F)
   };
   private static final String[] HOOVES = new String[]{"boar_hoof_1", "boar_hoof_2", "boar_hoof_3", "boar_hoof_4", "boar_hoof_5", "boar_hoof_6"};
   private final BoarSoundScore.Output atBoar;
   private final double walkTicks;
   private final double runTicks;
   private int seed;
   private int hindTake;
   private int foreTake;
   private int efforts;
   private int impacts;
   private int strikes;
   private int voices;
   private boolean charging;
   private boolean hit;
   private boolean goring;
   private boolean dead;
   private long lastVoice = -4611686018427387904L;

   BoarSoundScore(BoarSoundScore.Output atBoar, int seed, double walkSeconds, double runSeconds) {
      this.atBoar = atBoar;
      this.seed = seed;
      this.hindTake = this.foreTake = Math.floorMod(seed, 3);
      this.efforts = this.impacts = this.strikes = this.voices = seed & 1;
      this.walkTicks = walkSeconds * 20.0;
      this.runTicks = runSeconds * 20.0;
   }

   public void warn() {
      if (!this.dead) {
         this.atBoar.play("boar_alert", 0.86F, 1.0F);
      }
   }

   public void action(String kind, Action.Beat beat) {
      if (!this.dead) {
         switch (beat) {
            case BEGIN:
               this.goring = kind.equals("gore");
               if (kind.equals("shout")) {
                  this.effort(0.9F, 0.95F);
               }
               break;
            case CLIP:
               if (this.goring) {
                  this.effort(0.55F, 1.08F);
               }
               break;
            case LAUNCH:
               if (kind.equals("charge")) {
                  this.charging = true;
                  this.hit = false;
                  this.effort(0.96F, 1.0F);
               }
               break;
            case FINISH:
               if (this.charging) {
                  if (!this.hit) {
                     this.atBoar.play("boar_skid", 0.79F, 1.0F);
                  }

                  this.atBoar.play("boar_recover", this.hit ? 0.53F : 0.44F, 1.0F);
               } else if (kind.equals("stomp")) {
                  this.hoof(true, 1.05F);
               }

               this.charging = this.goring = false;
               break;
            case INTERRUPT:
               this.charging = this.goring = false;
         }
      }
   }

   private void effort(float gain, float rate) {
      this.atBoar.play((this.efforts++ & 1) == 0 ? "boar_charge" : "boar_charge_2", gain, rate);
   }

   public void impact(boolean guarded, BoarSoundScore.Output atVictim) {
      if (!this.dead) {
         this.hit = true;
         atVictim.play((this.impacts++ & 1) == 0 ? "boar_impact" : "boar_impact_2", guarded ? 0.59F : (this.goring ? 0.8F : 0.94F), 1.0F);
      }
   }

   public void damaged(long tick, boolean struck, boolean guarded, boolean alive) {
      if (struck) {
         this.atBoar.play((this.strikes++ & 1) == 0 ? "boar_struck" : "boar_struck_2", guarded ? 0.45F : 0.68F, 1.0F);
      }

      if (alive && !this.dead && tick - this.lastVoice >= 7L) {
         this.voice(0.76F, 1.0F);
         this.lastVoice = tick;
      }
   }

   public void death() {
      if (!this.dead) {
         this.dead = true;
         this.charging = false;
         this.voice(0.87F, 0.88F);
      }
   }

   private void voice(float gain, float pitch) {
      this.atBoar.play((this.voices++ & 1) == 0 ? "boar_hurt" : "boar_hurt_2", gain, pitch);
   }

   void movement(long tick, String clip, int clipTick, boolean grounded, boolean stunned, double speed) {
      if (!this.dead) {
         if (clip.isEmpty()) {
            if (grounded && !stunned && !(speed <= 0.25)) {
               boolean run = speed > 3.2;
               double period = run ? this.runTicks : this.walkTicks;
               float gain = this.charging ? 0.9F : (run ? 0.6F : 0.36F);

               for (BoarSoundScore.Plant plant : run ? RUN : WALK) {
                  double cycle = Math.ceil(tick / period - plant.phase - 1.0E-8);
                  if ((cycle + plant.phase) * period - tick < 0.99999999) {
                     this.hoof(plant.fore, gain * plant.weight);
                  }
               }
            }
         } else {
            if (clip.equals("charge") && (clipTick == 8 || clipTick == 13 || clipTick == 17 || clipTick == 22)) {
               this.hoof(clipTick == 13 || clipTick == 22, 0.35F);
            }
         }
      }
   }

   private void hoof(boolean fore, float gain) {
      this.seed = this.seed * 1664525 + 1013904223;
      int change = 1 + (this.seed >>> 31);
      int take;
      if (fore) {
         this.foreTake = (this.foreTake + change) % 3;
         take = 3 + this.foreTake;
      } else {
         this.hindTake = (this.hindTake + change) % 3;
         take = this.hindTake;
      }

      this.atBoar.play(HOOVES[take], gain, 1.0F);
   }

   @FunctionalInterface
   public interface Output {
      void play(String var1, float var2, float var3);
   }

   private record Plant(double phase, boolean fore, float weight) {
   }
}
