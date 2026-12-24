package com.terminalvelocitycabbage.engine.client.renderer;

import com.terminalvelocitycabbage.engine.client.renderer.RenderGraph.RenderPath;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RenderPathTest {

    private static final Identifier SKY = id("sky"), WATER = id("water"), CLOUDS = id("clouds"), STARS = id("stars"), RAIN = id("rain");

    private static Identifier id(String name) {
        return new Identifier("test", "render_node", name);
    }

    // Routes stand in for render nodes, which need a window
    private static void add(RenderPath.Config path, Identifier... nodes) {
        for (var node : nodes) path.route(node, (_, _) -> true, RenderPath.builder());
    }

    @Test
    void addsNodesAroundOthersInOrder() {
        var path = RenderPath.builder();
        add(path, SKY, WATER);
        path.after(SKY, nodes -> add(nodes, STARS, CLOUDS)).before(WATER, nodes -> add(nodes, RAIN));
        assertEquals(List.of(SKY, STARS, CLOUDS, RAIN, WATER), path.getNodes());
        assertThrows(IllegalArgumentException.class, () -> path.after(id("moon"), nodes -> add(nodes, id("tides"))));
    }
}
