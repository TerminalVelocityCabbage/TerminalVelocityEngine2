package com.terminalvelocitycabbage.engine.client.sound;

import com.terminalvelocitycabbage.engine.debug.Log;
import org.lwjgl.openal.ALC;
import org.lwjgl.openal.ALCCapabilities;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

import static org.lwjgl.openal.AL.createCapabilities;
import static org.lwjgl.openal.ALC10.*;
import static org.lwjgl.system.MemoryUtil.NULL;

public class SoundDeviceManager {

    private long device;
    private long context;

    public void init() {
        this.device = alcOpenDevice((ByteBuffer) null);
        if (device == NULL) {
            Log.crash("OpenAL Device Error", new IllegalStateException("Failed to open the default OpenAL device."));
        }
        ALCCapabilities deviceCaps = ALC.createCapabilities(device);
        this.context = alcCreateContext(device, (IntBuffer) null);
        if (context == NULL) {
            Log.crash("OpenAL Context Error", new IllegalStateException("Failed to create OpenAL context."));
        }
        alcMakeContextCurrent(context);
        createCapabilities(deviceCaps);
    }

    public void cleanup() {
        alcMakeContextCurrent(NULL); //one in use can't be destroyed
        alcDestroyContext(context);
        alcCloseDevice(device);
    }

}