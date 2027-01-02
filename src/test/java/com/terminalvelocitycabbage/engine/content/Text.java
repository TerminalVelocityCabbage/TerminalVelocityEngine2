package com.terminalvelocitycabbage.engine.content;

import com.terminalvelocitycabbage.engine.filesystem.resources.Resource;

import java.io.DataInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;

// A file that is only text
public record Text(String asString) implements Resource {

    @Override
    public InputStream openStream() {
        throw new UnsupportedOperationException();
    }

    @Override
    public DataInputStream asDataStream() {
        throw new UnsupportedOperationException();
    }

    @Override
    public ByteBuffer asByteBuffer(boolean keepAlive) {
        throw new UnsupportedOperationException();
    }
}
