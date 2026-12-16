package com.terminalvelocitycabbage.engine.util.blockbench;

import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.json.JsonFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class BlockbenchAnimationConverterTest {

    // Scales become pixels of grow by the animated bone's size, so TVAnimationEvaluator scales the bone back by the same amount
    @Test
    public void testScaleToGrow(@TempDir Path directory) throws IOException {
        Path model = directory.resolve("test.model.toml");
        Files.writeString(model, """
                [[bone]]
                	name = "wing"
                	size = [6.0, 0.5, 0.0]
                [[bone]]
                	name = "empty"
                """);
        Config animation = JsonFormat.minimalInstance().createParser().parse("""
                {"bones": {
                    "wing": {"scale": {"0.0": {"vector": [0, 0, 0]}, "1.0": {"vector": [1, 2, 1]}}},
                    "empty": {"scale": [0.5, 1, 1]}
                }}""");

        Config toml = BlockbenchAnimationConverter.convertToTveAnimation("test", animation, BlockbenchAnimationConverter.readBoneSizes(model));

        assertEquals(List.of(-3.0, -0.25, -1.0), toml.get(List.of("default", "wing", "grow", "0.0000", "to")));
        assertEquals(List.of(0.0, 0.25, 0.0), toml.get(List.of("default", "wing", "grow", "1.0000", "to")));
        assertEquals(List.of(-0.5, 0.0, 0.0), toml.get(List.of("default", "empty", "grow", "0.0000", "to"))); // no size: plain scale
    }
}
