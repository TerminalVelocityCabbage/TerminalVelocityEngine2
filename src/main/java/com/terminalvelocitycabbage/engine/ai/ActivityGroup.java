package com.terminalvelocitycabbage.engine.ai;

import java.util.ArrayList;
import java.util.List;

// An activity's behaviors, tried in the order given, plus the memories the activity needs to run and those it forgets when it ends
public class ActivityGroup {

    private final Activity activity;
    private final List<Behavior<?>> behaviors = new ArrayList<>();
    private final List<MemoryType<?>> required = new ArrayList<>(), clearedWhenStopped = new ArrayList<>();

    private ActivityGroup(Activity activity) {
        this.activity = activity;
    }

    public static ActivityGroup of(Activity activity, Behavior<?>... behaviors) {
        return new ActivityGroup(activity).behaviors(behaviors);
    }

    public ActivityGroup behaviors(Behavior<?>... behaviors) {
        this.behaviors.addAll(List.of(behaviors));
        return this;
    }

    // The activity only runs while all these memories hold values
    public ActivityGroup requires(MemoryType<?>... memories) {
        required.addAll(List.of(memories));
        return this;
    }

    // Memories cleared when another activity takes over from this one
    public ActivityGroup clearsWhenStopped(MemoryType<?>... memories) {
        clearedWhenStopped.addAll(List.of(memories));
        return this;
    }

    public Activity getActivity() {
        return activity;
    }

    public List<Behavior<?>> getBehaviors() {
        return behaviors;
    }

    public List<MemoryType<?>> getRequired() {
        return required;
    }

    public List<MemoryType<?>> getClearedWhenStopped() {
        return clearedWhenStopped;
    }
}
