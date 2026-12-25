package com.terminalvelocitycabbage.engine.state;

import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.templates.events.StateChangedEvent;
import com.terminalvelocitycabbage.tvevents.EventBus;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StateHandlerTest {

    private static final Identifier SCORE = new Identifier("test", "state", "score");

    @Test
    void tellsListenersAboutNewValues() {
        var bus = new EventBus();
        var handler = new StateHandler(bus);
        List<Object> heard = new ArrayList<>();
        bus.subscribe(StateChangedEvent.class).handle(event -> heard.add(event.getState().getValue()));

        handler.addState(SCORE, 1);
        var state = handler.<Integer>getState(SCORE);
        assertEquals(1, state.getValue());
        assertEquals(List.of(), heard);

        handler.updateState(SCORE, 2);
        assertEquals(2, state.getValue());
        assertEquals(List.of(2), heard);
    }

    @Test
    void namesAMissingState() {
        var handler = new StateHandler(new EventBus());
        var missing = assertThrows(RuntimeException.class, () -> handler.getState(SCORE));
        assertTrue(missing.getMessage().contains(SCORE.toString()), missing.getMessage());
    }
}
