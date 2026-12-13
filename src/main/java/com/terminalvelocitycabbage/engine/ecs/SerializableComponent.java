package com.terminalvelocitycabbage.engine.ecs;

import com.terminalvelocitycabbage.engine.registry.Identifier;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * A component whose data is saved and sent with its entity by {@link Manager#writeEntity} and {@link Manager#readEntity}.
 * Register it with {@link Manager#registerComponent(Class, Identifier)} to give it
 * the identifier it is written under; one registered without one stays out of written entities.
 */
public interface SerializableComponent extends Component {

    /**
     * Writes this component's data
     * @param out the stream to write to
     */
    void write(DataOutput out) throws IOException;

    /**
     * Sets this component's data to what {@link #write} wrote. Called on a component that may already hold data, e.g. from a
     * template or an earlier read, so it must set every field it writes
     * @param in the stream to read from, holding only this component's data
     */
    void read(DataInput in) throws IOException;
}
