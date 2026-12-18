package com.blockclover.client.magic.book;

import java.util.List;
import java.util.Map;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public record CloverBookAuraPose(
   int entityId,
   String element,
   float strength,
   float tick,
   float chargeTick,
   boolean firstPerson,
   boolean foilOnly,
   List<List<Vector3f>> surfaces,
   int exposedLeaves,
   CloverBookInk.Mesh ink,
   @Nullable Map<String, Double> edgeBeats
) {
   public CloverBookAuraPose(
      int entityId,
      String element,
      float strength,
      float tick,
      float chargeTick,
      boolean firstPerson,
      boolean foilOnly,
      List<List<Vector3f>> surfaces,
      int exposedLeaves,
      CloverBookInk.Mesh ink
   ) {
      this(entityId, element, strength, tick, chargeTick, firstPerson, foilOnly, surfaces, exposedLeaves, ink, null);
   }
}
