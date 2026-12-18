package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.network.CastStartPayload;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;

final class CastM1Case {
   final String book;
   final String move;
   String label;
   String returnToMode;
   String calibrationCase;
   int bufferLead;
   int acceptDelay;
   int rejectedLead;
   boolean buffersEveryPress;
   double distance = 1.65;
   int followup = 3;
   int first = 0;
   int second = 1;
   int maxTicks = 900;
   Consumer<ClientAudit.Script> prepare = s -> {};
   Consumer<ClientAudit.Script> cleanup = s -> {};
   Predicate<Minecraft> ready = mc -> true;
   CastM1Case.Input input;
   CastM1Case.During during = (mc, age) -> {};
   CastM1Case.CastStart castStart;
   Predicate<ServerPlayer> legal = CastM1Scenario::fistsLegal;
   Predicate<ServerPlayer> ongoing;
   CastM1Case.Attack strike = (p, now) -> {
      MeleeComboChain.State m = CloverMeleeCombo.state(p);
      return m.active(now) ? new CastM1Case.Strike(m.step(), m.startTick(), MeleeComboChain.clip(m.step())) : CastM1Case.Strike.NONE;
   };
   CastM1Case.Body body;
   CastM1Case.ExternalBody externalBody;

   private CastM1Case(String book, String move) {
      this.book = book;
      this.move = move;
      this.label = move;
      this.castStart = (mc, after) -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         return cast != null && move.equals(cast.moveId()) && cast.startTick() >= after - 1L ? cast.startTick() : -1L;
      };
   }

   static CastM1Case page(String book, String move) {
      return new CastM1Case(book, move);
   }

   CastM1Case named(String name) {
      this.label = name;
      return this;
   }

   CastM1Case noReplayControl(String earlierCase, int ticksBeforeUnlock) {
      this.calibrationCase = earlierCase;
      this.rejectedLead = ticksBeforeUnlock;
      return this;
   }

   CastM1Case bufferControl(String earlierCase, int ticksBeforeUnlock) {
      this.calibrationCase = earlierCase;
      this.bufferLead = ticksBeforeUnlock;
      return this;
   }

   CastM1Case acceptDelay(int ticks) {
      this.acceptDelay = ticks;
      return this;
   }

   CastM1Case distance(double value) {
      this.distance = value;
      return this;
   }

   CastM1Case prepare(Consumer<ClientAudit.Script> value) {
      this.prepare = value;
      return this;
   }

   CastM1Case ready(Predicate<Minecraft> value) {
      this.ready = value;
      return this;
   }

   CastM1Case input(CastM1Case.Input value) {
      this.input = value;
      return this;
   }

   CastM1Case castStart(CastM1Case.CastStart value) {
      this.castStart = value;
      return this;
   }

   CastM1Case during(CastM1Case.During value) {
      this.during = value;
      return this;
   }

   CastM1Case legal(Predicate<ServerPlayer> value) {
      this.legal = value;
      return this;
   }

   CastM1Case ongoing(Predicate<ServerPlayer> value) {
      this.ongoing = value;
      return this;
   }

   CastM1Case strike(CastM1Case.Attack value) {
      this.strike = value;
      return this;
   }

   CastM1Case body(CastM1Case.Body value) {
      this.body = value;
      return this;
   }

   CastM1Case externalBody(CastM1Case.ExternalBody value) {
      this.externalBody = value;
      return this;
   }

   CastM1Case followup(int ticks) {
      this.followup = ticks;
      return this;
   }

   CastM1Case strikeContactsAndReturn(String modeId) {
      this.returnToMode = modeId;
      return this;
   }

   CastM1Case expectedSteps(int first, int next) {
      this.first = first;
      this.second = next;
      return this;
   }

   CastM1Case timeout(int ticks) {
      this.maxTicks = ticks;
      return this;
   }

   CastM1Case cleanup(Consumer<ClientAudit.Script> value) {
      this.cleanup = value;
      return this;
   }

   interface Attack {
      CastM1Case.Strike read(ServerPlayer var1, long var2);
   }

   interface Body {
      boolean drawn(Minecraft var1, int var2, String var3, ComboOneMotion.Pose var4);
   }

   interface CastStart {
      long read(Minecraft var1, long var2);
   }

   interface During {
      void tick(Minecraft var1, int var2) throws Exception;
   }

   interface ExternalBody {
      boolean drawn(Minecraft var1, int var2, long var3);
   }

   interface Input {
      void press(Minecraft var1) throws Exception;
   }

   record Strike(int step, long started, String clip) {
      static final CastM1Case.Strike NONE = new CastM1Case.Strike(-1, -1L, "");
   }
}
