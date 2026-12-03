package net.arna.jcraft.common.gravity.util;

import net.arna.jcraft.common.gravity.api.RotationParameters;
import net.minecraft.core.Direction;

public class Gravity {
   private final Direction direction;
   private final int priority;
   private int duration;
   private final String source;
   private final RotationParameters rotationParameters;

   public Gravity(Direction _direction, int _priority, int _duration, String _source, RotationParameters _rotationParameters) {
      this.direction = _direction;
      this.priority = _priority;
      this.duration = _duration;
      this.source = _source;
      this.rotationParameters = _rotationParameters;
   }

   public Gravity(Direction _direction, int _priority, int _duration, String _source) {
      this(_direction, _priority, _duration, _source, new RotationParameters());
   }

   public Gravity(Gravity copyFrom) {
      this(copyFrom.direction(), copyFrom.priority(), copyFrom.duration(), copyFrom.source(), copyFrom.rotationParameters());
   }

   public Direction direction() {
      return this.direction;
   }

   public int duration() {
      return this.duration;
   }

   public int priority() {
      return this.priority;
   }

   public String source() {
      return this.source;
   }

   public RotationParameters rotationParameters() {
      return this.rotationParameters;
   }

   public void decrementDuration() {
      this.duration--;
   }
}
