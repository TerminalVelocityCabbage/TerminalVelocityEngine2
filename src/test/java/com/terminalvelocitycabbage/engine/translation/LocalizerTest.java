package com.terminalvelocitycabbage.engine.translation;

import com.terminalvelocitycabbage.engine.filesystem.GameFileSystem;
import com.terminalvelocitycabbage.engine.filesystem.resources.Resource;
import com.terminalvelocitycabbage.engine.filesystem.resources.ResourceCategory;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.DataInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LocalizerTest {

    private static final Identifier GREETING = key("game", "greeting"), FAREWELL = key("game", "farewell"), UNKNOWN = key("game", "unknown"), OTHER_MOD = key("mod", "greeting");

    private Localizer localizer;

    private static Identifier key(String namespace, String name) {
        return new Identifier(namespace, "translation", name);
    }

    private record Text(String asString) implements Resource {
        @Override public InputStream openStream() { return null; }
        @Override public DataInputStream asDataStream() { return null; }
        @Override public ByteBuffer asByteBuffer(boolean keepAlive) { return null; }
    }

    //Two languages, of which the German one is missing a text and falls back to one that isn't there, then to English
    @BeforeEach
    void setUp() {
        var files = Map.<Identifier, Resource>of(
                ResourceCategory.LOCALIZATION.identifierOf("game", "en-us"), new Text("greeting = \"Hello {0}\"\nfarewell = \"Bye\""),
                ResourceCategory.LOCALIZATION.identifierOf("game", "de"), new Text("greeting = \"Hallo {0}\"\n[meta]\nfallbacks = [\"fr\", \"en-us\"]"));
        localizer = new Localizer(new GameFileSystem() {
            @Override
            public Map<Identifier, Resource> getResourcesOfType(ResourceCategory category) {
                return category == ResourceCategory.LOCALIZATION ? files : Map.of();
            }
        });
        for (var key : new Identifier[] {GREETING, FAREWELL, UNKNOWN, OTHER_MOD}) localizer.getTranslationRegistry().register(key, null);
        localizer.init();
    }

    @Test
    void fillsInArguments() {
        assertEquals("Hello Ada", localizer.localize(GREETING, "Ada"));
        assertEquals("Bye", localizer.localize(FAREWELL));
    }

    @Test
    void changesLanguageAndFallsBack() {
        localizer.changeLanguage(Language.GERMAN_STANDARD);
        assertEquals("Hallo Ada", localizer.localize(GREETING, "Ada"));
        assertEquals("Bye", localizer.localize(FAREWELL));

        localizer.changeLanguage(Language.ENGLISH_UNITED_STATES);
        assertEquals("Hello Ada", localizer.localize(GREETING, "Ada"));
    }

    //So that what is missing shows on screen
    @Test
    void untranslatedTextsShowTheirKey() {
        assertEquals("game:translation:unknown", localizer.localize(UNKNOWN));
        assertEquals("mod:translation:greeting", localizer.localize(OTHER_MOD));
        localizer.changeLanguage(Language.FRENCH_STANDARD);
        assertEquals("game:translation:greeting", localizer.localize(GREETING));
    }
}
