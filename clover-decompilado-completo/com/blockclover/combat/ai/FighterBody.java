package com.blockclover.combat.ai;

import com.blockclover.combat.Strike;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.WardRules;
import java.util.function.Supplier;
import net.minecraft.world.phys.Vec3;

public interface FighterBody extends FightBody {
   default boolean frozen() {
      return false;
   }

   boolean opening();

   boolean breakoutDue();

   boolean yielded();

   default boolean staggered() {
      return false;
   }

   default boolean telling() {
      return false;
   }

   boolean blocked();

   void moveTo(Vec3 var1, double var2);

   void strafe(Vec3 var1, Vec3 var2, double var3);

   void face(float var1, double var2);

   void halt();

   void drive(Vec3 var1);

   void jump(double var1);

   void playAction(String var1, boolean var2);

   void stopAction();

   default void actionBeat(FighterDef.Option option, Action.Beat beat, int windup) {
      this.actionBeat(option.kind(), beat);
   }

   default void actionBeat(String kind, Action.Beat beat) {
   }

   void playCombo(String var1, int var2);

   default void playCombo(String comboId, int step, double travel) {
      this.playCombo(comboId, step);
   }

   default void stopCombo() {
   }

   default void mode(String moveId, boolean on) {
   }

   default void dropMode(String moveId) {
      this.mode(moveId, false);
   }

   default boolean held(String moveId) {
      return true;
   }

   default void free(FightBody friend) {
   }

   boolean startCast(String var1, Supplier<Vec3> var2);

   default boolean playsAuthoritativeCasts() {
      return false;
   }

   void cancelCast();

   void tell(TellShape var1, int var2);

   default void tell(TellShape shape, int ticks, int holdTicks) {
      this.tell(shape, ticks);
   }

   default boolean showStep(String move, TellShape mark, int age, int remaining) {
      return false;
   }

   void dropTell();

   boolean strike(FightBody var1, Strike var2);

   void hyperArmour(int var1);

   void guard(int var1);

   void parry(int var1);

   void open(int var1);

   void stun(int var1);

   void breakout();

   void heal(double var1);

   default void restoreTrialPhaseResources(double manaFraction, double hpFraction) {
   }

   default void lightGuardContact() {
   }

   default boolean shield(double arc, double damage, int ticks) {
      return false;
   }

   default boolean ward(FightBody on, WardRules.Ward ward) {
      return false;
   }
}
