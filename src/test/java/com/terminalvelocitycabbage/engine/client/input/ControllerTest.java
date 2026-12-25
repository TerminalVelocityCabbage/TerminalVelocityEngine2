package com.terminalvelocitycabbage.engine.client.input;

import com.terminalvelocitycabbage.engine.client.input.control.Control;
import com.terminalvelocitycabbage.engine.client.input.control.GamepadAxisControl;
import com.terminalvelocitycabbage.engine.client.input.control.KeyboardKeyControl;
import com.terminalvelocitycabbage.engine.client.input.control.MouseMovementControl;
import com.terminalvelocitycabbage.engine.client.input.control.MouseScrollControl;
import com.terminalvelocitycabbage.engine.client.input.controller.*;
import com.terminalvelocitycabbage.engine.client.input.types.ButtonAction;
import com.terminalvelocitycabbage.engine.client.input.types.GamepadInput;
import com.terminalvelocitycabbage.engine.client.input.types.KeyboardInput;
import com.terminalvelocitycabbage.engine.client.input.types.MouseInput;
import com.terminalvelocitycabbage.engine.client.input.types.MultiInputResolutionStrategy;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ControllerTest {

    //A key that is down when told to be, as there is no window to read one from
    private static class Key extends KeyboardKeyControl {

        private boolean down;

        Key() {
            super(KeyboardInput.Key.A);
        }

        @Override
        public boolean isPressed(InputHandler inputHandler) {
            return down;
        }

        void set(boolean down) {
            this.down = down;
            update(null, 10);
        }
    }

    private static class Stick extends GamepadAxisControl {

        private final float amount;

        Stick(float amount) {
            super(GamepadInput.Axis.values()[0], 1);
            this.amount = amount;
        }

        @Override
        public float getAmount() {
            return amount;
        }
    }

    private final Key key = new Key();

    //Whether a controller for action is enabled at each update, with the key up, down twice, then up twice
    private List<Boolean> enabledWhile(ButtonAction action) {
        List<Boolean> enabled = new ArrayList<>();
        var controller = new BooleanController(action, false, new Control[] {key}) {
            @Override
            public void act() {
                enabled.add(isEnabled());
            }
        };
        for (var down : new boolean[] {false, true, true, false, false}) {
            key.set(down);
            controller.processInputs();
        }
        return enabled;
    }

    @Test
    void buttonsKnowWhatChanged() {
        key.set(true);
        assertTrue(key.isPressed() && !key.isHolding() && !key.isReleased());
        assertEquals(1, key.getAmount());
        key.set(true);
        key.set(true);
        assertTrue(key.isPressed() && key.isHolding());
        assertEquals(20, key.getHoldTime()); //since the update that first saw it down
        key.set(false);
        assertTrue(key.isReleased() && !key.isPressed());
        assertEquals(0, key.getAmount());
        key.set(false);
        assertFalse(key.isReleased());
        assertEquals(0, key.getHoldTime());
    }

    @Test
    void booleansFollowTheirAction() {
        assertEquals(List.of(false, true, true, false, false), enabledWhile(ButtonAction.PRESSED));
        assertEquals(List.of(false, false, true, false, false), enabledWhile(ButtonAction.REPEAT));
        assertEquals(List.of(false, false, false, true, false), enabledWhile(ButtonAction.RELEASED));
        assertEquals(List.of(false, false, false, false, false), enabledWhile(ButtonAction.INVALID));
    }

    @Test
    void anyControlEnablesABoolean() {
        var other = new Key();
        List<Boolean> enabled = new ArrayList<>();
        var controller = new BooleanController(ButtonAction.PRESSED, false, new Control[] {key, other}) {
            @Override
            public void act() {
                enabled.add(isEnabled());
            }
        };
        key.set(true);
        controller.processInputs();
        key.set(false);
        other.set(true);
        controller.processInputs();
        other.set(false);
        controller.processInputs();
        assertEquals(List.of(true, true, false), enabled);
    }

    @Test
    void aStillMouseLeavesAHeldKeyAlone() {
        List<Boolean> enabled = new ArrayList<>();
        var controller = new BooleanController(ButtonAction.PRESSED, false, new Control[] {key,
                new MouseScrollControl(MouseInput.ScrollDirection.UP, 1), new MouseMovementControl(MouseInput.MovementAxis.UP, 1)}) {
            @Override
            public void act() {
                enabled.add(isEnabled());
            }
        };
        controller.processInputs();
        key.set(true);
        controller.processInputs();
        assertEquals(List.of(false, true), enabled);
    }

    //What a controller of two sticks and a key reads with the key up, down, then up again
    private List<Float> amountsOf(MultiInputResolutionStrategy strategy) {
        List<Float> amounts = new ArrayList<>();
        var controller = new FloatController(strategy, new Stick(0.75f), key, new Stick(0.5f)) {
            @Override
            public void act() {
                amounts.add(getAmount());
            }
        };
        for (var down : new boolean[] {false, true, false}) {
            key.set(down);
            controller.processInputs();
        }
        return amounts;
    }

    @Test
    void floatsResolveSeveralInputs() {
        assertEquals(List.of(0.75f, 1f, 0.75f), amountsOf(MultiInputResolutionStrategy.FLOAT_MAX));
        assertEquals(List.of(0.5f, 0.5f, 0.5f), amountsOf(MultiInputResolutionStrategy.FLOAT_MIN)); //of those in use
    }

    @Test
    void groupsKeepTheirInputsApart() {
        List<Float> amounts = new ArrayList<>();
        new GroupedController2f(group(0.75f), group(0.5f)) {
            @Override
            public void act() {
                amounts.addAll(List.of(getPositiveAmount(), getNegativeAmount(), getSummedAmount()));
            }
        }.processInputs();
        assertEquals(List.of(0.75f, 0.5f, 0.25f), amounts);

        amounts.clear();
        new GroupedController4f(group(0.1f), group(0.2f), group(0.3f), group(0.4f)) {
            @Override
            public void act() {
                amounts.addAll(List.of(getForwardAmount(), getBackwardAmount(), getLeftAmount(), getRightAmount()));
            }
        }.processInputs();
        assertEquals(List.of(0.1f, 0.2f, 0.3f, 0.4f), amounts);

        amounts.clear();
        new GroupedController6f(group(0.1f), group(0.2f), group(0.3f), group(0.4f), group(0.5f), group(0.6f)) {
            @Override
            public void act() {
                amounts.addAll(List.of(getForwardAmount(), getBackwardAmount(), getLeftAmount(), getRightAmount(), getUpAmount(), getDownAmount()));
            }
        }.processInputs();
        assertEquals(List.of(0.1f, 0.2f, 0.3f, 0.4f, 0.5f, 0.6f), amounts);
    }

    private static ControlGroup group(float amount) {
        return new ControlGroup(new Stick(amount));
    }

    private int pressesWhile(Duration delay, boolean... downs) {
        int[] presses = new int[1];
        var controller = new DelayedPressController(delay, key) {
            @Override
            public void onPress() {
                presses[0]++;
            }
        };
        for (var down : downs) {
            key.set(down);
            controller.processInputs();
        }
        return presses[0];
    }

    @Test
    void delayedPressesRepeatOnceTheDelayPassed() {
        assertEquals(1, pressesWhile(Duration.ofHours(1), true, true, true));
        assertEquals(2, pressesWhile(Duration.ofHours(1), true, false, true)); //a new press needn't wait
        assertEquals(3, pressesWhile(Duration.ZERO, true, true, true, false));
    }

    private int doublePressesWhile(Duration window, boolean... downs) {
        int[] presses = new int[1];
        var controller = new DoublePressController(window, key) {
            @Override
            public void onDoublePress() {
                presses[0]++;
            }
        };
        for (var down : downs) {
            key.set(down);
            controller.processInputs();
        }
        return presses[0];
    }

    @Test
    void doublePressesTakeTwoPressesInTime() {
        var hour = Duration.ofHours(1);
        assertEquals(0, doublePressesWhile(hour, true, true, true));
        assertEquals(1, doublePressesWhile(hour, true, false, true, true));
        assertEquals(1, doublePressesWhile(hour, true, false, true, false, true)); //the third starts over
        assertEquals(2, doublePressesWhile(hour, true, false, true, false, true, false, true));
        assertEquals(0, doublePressesWhile(Duration.ofNanos(-1), true, false, true)); //always too late
    }
}
