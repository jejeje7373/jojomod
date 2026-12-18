package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.combat.CloverRevchiStatus;
import com.blockclover.combat.RevchiBindingAimRules;
import com.blockclover.combat.RevchiChainPath;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.magic.motion.RevchiEncounterChains;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverPerson;
import java.util.ArrayList;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class CloverRevchiEncounterSource implements CloverVfxSource {
   private final CloverMoveDef move;
   private final CloverMoveMotion motion;
   private final CloverCastRig rig;
   private final CastStartPayload opening;
   private final boolean binding;
   private final double[] obstruction = new double[4];
   @Nullable
   private CastStartPayload placement;
   private RevchiChainPath[] paths = new RevchiChainPath[0];
   private int obstructionTick = -1;
   private int cachedBoundId = -1;

   static boolean isBossCast(CastStartPayload cast) {
      if (!CloverRevchiKit.isPage(cast.moveId())) {
         return false;
      } else {
         ClientLevel level = Minecraft.getInstance().level;
         return level != null && level.getEntity(cast.entityId()) instanceof CloverPerson;
      }
   }

   CloverRevchiEncounterSource(CloverMoveDef move, CloverCastRig rig, CastStartPayload opening) {
      this.move = move;
      this.motion = CloverMoveMotion.forMove(move);
      this.rig = rig;
      this.opening = opening;
      this.binding = "revchi_iron_chain_binding".equals(opening.moveId());
      Arrays.fill(this.obstruction, Double.POSITIVE_INFINITY);
   }

   static boolean showChainPiece(boolean blocked) {
      return !blocked;
   }

   static double chainDissolve(double authoredDissolve) {
      return authoredDissolve;
   }

   static boolean shouldLinger(String moveId, long age, double lastTick) {
      return "revchi_iron_chain_binding".equals(moveId) && age >= CloverRevchiKit.binding().encounterImpact() && age <= lastTick;
   }

   boolean isBinding() {
      return this.binding;
   }

   boolean holdingCutsceneBind(long gameTime) {
      if (this.binding && this.cachedBoundId >= 0) {
         ClientLevel level = Minecraft.getInstance().level;
         if (level == null) {
            return false;
         } else {
            return level.getEntity(this.opening.entityId()) instanceof CloverPerson caster && "cutscene_revchi".equals(caster.npcId())
               ? level.getEntity(this.cachedBoundId) instanceof LivingEntity le && le.isAlive() && CloverRevchiStatus.of(le).bound(gameTime)
               : false;
         }
      } else {
         return false;
      }
   }

   @Override
   public void evaluate(double tick, CloverVfxSource.Sink sink) {
      this.rig.beginFrame();
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null) {
         if (level.getEntity(this.opening.entityId()) instanceof CloverPerson person) {
            boolean cutsceneHold = this.holdingCutsceneBind(level.getGameTime()) && tick > 56.0;
            double encounterTick = cutsceneHold ? 46.0 + Math.sin((tick - 56.0) * 0.14) * 3.0 : tick;
            CloverRevchiKit.MoveSpec bindingSpec = CloverRevchiKit.binding();
            double releaseBeat = this.move.beat("release");
            double evalTick = this.binding
               ? RevchiBindingAimRules.encounterVisualTick(
                  encounterTick,
                  releaseBeat,
                  bindingSpec.commit(),
                  bindingSpec.beat("travel"),
                  bindingSpec.impact(),
                  bindingSpec.encounterCommit(),
                  bindingSpec.encounterImpact()
               )
               : encounterTick;
            ArrayList<CloverMoveCore.LayerState> states = new ArrayList<>(CloverMoveCore.evaluate(this.move, evalTick, this.rig, this.motion, null).layers());
            if (this.binding) {
               for (int i = 0; i < states.size(); i++) {
                  CloverMoveDef.Layer layer = this.move.layers().get(i);
                  if ("path:lash".equals(layer.anchor())) {
                     int strand = (int)layer.params().num("c", 0.0);
                     double strandTick = RevchiBindingAimRules.encounterStrandVisualTick(
                        encounterTick,
                        strand,
                        releaseBeat,
                        bindingSpec.beat("travel"),
                        bindingSpec.impact(),
                        bindingSpec.encounterCommit(),
                        bindingSpec.encounterImpact()
                     );
                     states.set(i, CloverMoveCore.evaluateLayer(this.move, layer, strandTick, this.rig, this.motion, 2048));
                  }
               }
            }

            int spent = person.revchiSpentMask(this.opening.startTick());
            boolean lingeringBind = cutsceneHold;
            if (spent < 0) {
               if (this.binding && this.cachedBoundId >= 0) {
                  lingeringBind = true;
                  spent = 1;
               } else {
                  if (!person.npcId().equals("chain_bandit")) {
                     CloverMoveCoreVfxSource.walk(states, sink);
                     return;
                  }

                  if (tick >= RevchiEncounterChains.launch(this.opening.moveId(), 0)) {
                     return;
                  }

                  spent = 0;
               }
            }

            int liveBoundId = lingeringBind ? this.cachedBoundId : person.revchiBoundEntityId();
            if (this.binding && liveBoundId >= 0) {
               this.cachedBoundId = liveBoundId;
            }

            Entity bound = liveBoundId >= 0 ? level.getEntity(liveBoundId) : null;
            if (lingeringBind && !(bound instanceof LivingEntity le && le.isAlive() && CloverRevchiStatus.of(le).boundUntil() > level.getGameTime())) {
               bound = null;
            }

            CastStartPayload aim = ClientCasts.current(this.opening.entityId(), this.opening.startTick(), this.opening.moveId());
            if (aim == null) {
               aim = this.placement != null ? this.placement : this.opening;
            }

            double lastContact = this.binding ? RevchiEncounterChains.rakeEnd(this.opening.moveId(), 2) : CloverRevchiKit.viper().finalAt();
            if (!lingeringBind && encounterTick >= RevchiEncounterChains.launch(this.opening.moveId(), 0) && encounterTick <= lastContact) {
               if (!aim.equals(this.placement)) {
                  this.paths = RevchiChainPath.of(aim, this.move, this.rig.core());
                  this.placement = aim;
                  Arrays.fill(this.obstruction, Double.POSITIVE_INFINITY);
                  this.obstructionTick = -1;
               }

               if (this.obstructionTick != (int)encounterTick) {
                  this.obstructionTick = (int)encounterTick;

                  for (int ix = 0; ix < this.paths.length; ix++) {
                     if (this.obstructionTick + 1 >= RevchiEncounterChains.launch(this.opening.moveId(), ix) && this.obstructionTick <= lastContact) {
                        this.obstruction[ix] = this.paths[ix].obstruction(level, person, this.obstructionTick + 1);
                     }
                  }
               }
            }

            double[] shift = null;

            label204:
            for (int ixx = 0; ixx < states.size(); ixx++) {
               CloverMoveCore.LayerState state = states.get(ixx);
               if (state != null && state.visible()) {
                  CloverMoveDef.Layer layer = this.move.layers().get(ixx);
                  if (this.binding && attached(layer.anchor(), layer.id())) {
                     if (layer.id().equals("bind") && (spent & 1) == 0) {
                        for (int strand = 0; strand < this.paths.length; strand++) {
                           double end = RevchiEncounterChains.rakeEnd(this.opening.moveId(), strand);
                           if (encounterTick >= end - 2.0 && encounterTick <= end && !this.paths[strand].blocked(encounterTick, 0, this.obstruction[strand])) {
                              CloverMoveCoreVfxSource.model(state, ixx, sink, chainDissolve(state.dissolve()));
                              continue label204;
                           }
                        }
                        continue;
                     }

                     if (bound == null || !bound.isAlive()) {
                        continue;
                     }

                     if (shift == null) {
                        Vec3 feet = bound.getPosition((float)(tick - Math.floor(tick)));
                        CloverMoveSpace space = new CloverMoveSpace(aim.origin().x, aim.groundY(), aim.origin().z, aim.yaw());
                        shift = space.toLab(new double[]{feet.x, feet.y, feet.z});
                        double[] authoredFeet = this.rig.anchor("target_feet", evalTick);

                        for (int axis = 0; axis < 3; axis++) {
                           shift[axis] -= authoredFeet[axis];
                        }
                     }

                     if (state.pos() != null) {
                        translate(state.pos(), shift);
                     }

                     if (state.particles() != null) {
                        for (CloverMoveCore.Particle particle : state.particles()) {
                           translate(particle.pos(), shift);
                        }
                     }

                     if (layer.id().equals("bind")) {
                        CloverMoveCoreVfxSource.model(state, ixx, sink, chainDissolve(state.dissolve()));
                        continue;
                     }
                  }

                  String anchor = layer.anchor();
                  if (!"path:lash".equals(anchor) && !"path:head".equals(anchor) && !"path:body".equals(anchor)) {
                     if (!lingeringBind) {
                        CloverMoveCoreVfxSource.walkOne(state, ixx, sink);
                     }
                  } else if (!lingeringBind) {
                     int strandx = (int)layer.params().num(this.binding ? "c" : "v", 0.0);
                     int piece = (int)layer.params().num("k", 0.0);
                     if ("path:body".equals(anchor)) {
                        piece += 1 + 12 * (int)layer.params().num("g", 0.0);
                     }

                     boolean blocked = strandx < this.paths.length && this.paths[strandx].blocked(encounterTick, piece, this.obstruction[strandx]);
                     if (showChainPiece(blocked)) {
                        CloverMoveCoreVfxSource.model(state, ixx, sink, chainDissolve(state.dissolve()));
                     }
                  }
               }
            }
         }
      }
   }

   private static boolean attached(String anchor, String id) {
      return "target".equals(anchor) || "target_feet".equals(anchor) || "path:stake".equals(anchor) || "path:landing".equals(anchor) || id.equals("bind");
   }

   private static void translate(double[] point, double[] offset) {
      for (int i = 0; i < 3; i++) {
         point[i] += offset[i];
      }
   }
}
