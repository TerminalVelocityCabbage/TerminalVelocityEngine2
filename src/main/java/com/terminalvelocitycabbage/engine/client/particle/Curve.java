package com.terminalvelocitycabbage.engine.client.particle;

import com.terminalvelocitycabbage.engine.util.Easing;

/**
 * A value that changes over a particle's life, such as its size or opacity.
 */
@FunctionalInterface
public interface Curve {

    /**
     * @param life How much of its life the particle has lived, 0 to 1
     */
    float at(float life);

    static Curve constant(float value) {
        return life -> value;
    }

    static Curve linear(float from, float to) {
        return life -> from + (to - from) * life;
    }

    static Curve eased(float from, float to, Easing.Direction direction, Easing.Function function) {
        return life -> from + (to - from) * Easing.ease(direction, function, life);
    }

    /**
     * Straight lines between points, holding the first and last values beyond them
     * @param points Each point's life then its value, in order of life: keys(0, 1, 0.75f, 1, 1, 0) holds 1, then falls to 0
     */
    static Curve keys(float... points) {
        if (points.length < 2 || points.length % 2 != 0) throw new IllegalArgumentException("A curve needs pairs of life and value, got " + points.length + " numbers");
        return life -> {
            if (life <= points[0]) return points[1];
            for (int i = 2; i < points.length; i += 2) {
                if (life >= points[i]) continue;
                float along = (life - points[i - 2]) / (points[i] - points[i - 2]);
                return points[i - 1] + (points[i + 1] - points[i - 1]) * along;
            }
            return points[points.length - 1];
        };
    }
}
