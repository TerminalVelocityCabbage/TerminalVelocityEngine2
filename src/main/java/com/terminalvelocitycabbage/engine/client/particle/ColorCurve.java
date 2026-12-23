package com.terminalvelocitycabbage.engine.client.particle;

import com.terminalvelocitycabbage.engine.util.Color;
import org.joml.Vector4f;

/**
 * A color that changes over a particle's life. It multiplies the particle's texture, and its alpha is the particle's opacity.
 */
@FunctionalInterface
public interface ColorCurve {

    /**
     * @param life How much of its life the particle has lived, 0 to 1
     * @param dest Where to write the color, as red, green, blue and alpha
     */
    void at(float life, Vector4f dest);

    /**
     * Blends through colors spread evenly over the particle's life
     */
    static ColorCurve gradient(Color... colors) {
        if (colors.length == 0) throw new IllegalArgumentException("A gradient needs at least one color");
        return (life, dest) -> {
            float at = Math.clamp(life, 0f, 1f) * (colors.length - 1);
            int from = Math.min((int) at, Math.max(0, colors.length - 2));
            Color a = colors[from], b = colors[Math.min(from + 1, colors.length - 1)];
            float t = at - from;
            dest.set(a.r() + (b.r() - a.r()) * t, a.g() + (b.g() - a.g()) * t, a.b() + (b.b() - a.b()) * t, a.a() + (b.a() - a.a()) * t);
        };
    }
}
