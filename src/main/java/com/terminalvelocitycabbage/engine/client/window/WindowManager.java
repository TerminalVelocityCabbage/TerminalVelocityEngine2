package com.terminalvelocitycabbage.engine.client.window;

import com.terminalvelocitycabbage.engine.client.ClientBase;
import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.templates.events.UICharInputEvent;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.system.Callback;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.Platform;

import java.nio.FloatBuffer;
import java.util.*;
import java.util.stream.Collectors;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.system.MemoryUtil.NULL;

public class WindowManager {

    GLFWErrorCallback errorCallback;
    Callback debugProc;
    GLFWVidMode videoMode;

    //Stores a list of window handles that need to be destroyed on the main thread
    private List<WindowThread> windowsToDestroy = Collections.synchronizedList(new ArrayList<>());
    //Some monitor info (this should be expanded in the future)
    private int scaleX;
    //The (usually) active windows of this manager
    private Map<Long, WindowThread> threads = new HashMap<>();

    /**
     * Initializes this window manager and glfw
     */
    public void init() {

        //Create the error callback
        glfwSetErrorCallback(errorCallback = GLFWErrorCallback.createPrint(System.err));
        //Throw an error if glfw fails to init
        if (!glfwInit()) Log.crash("Unable to initialize GLFW", new IllegalStateException("GLFW was not initialized"));

        //configure glfw
        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE);
        glfwWindowHint(GLFW_SCALE_TO_MONITOR, GLFW_TRUE);
        //4x MSAA on the default framebuffer (GL_MULTISAMPLE is on by default), smoothing edges and sub-pixel geometry
        glfwWindowHint(GLFW_SAMPLES, 4);
        if (Platform.get() == Platform.MACOSX) {
            glfwWindowHint(GLFW_COCOA_RETINA_FRAMEBUFFER, GLFW_FALSE);
        }

        //get monitor content scale (this should be expanded)
        try (MemoryStack s = stackPush()) {
            FloatBuffer px = s.mallocFloat(1);
            glfwGetMonitorContentScale(glfwGetPrimaryMonitor(), px, null);
            scaleX = (int)px.get(0);
        }
    }

    /**
     * The actual window update loop
     * @return Whether this game context should stop
     */
    public boolean loop() {
        //Destroy all destroyable windows before polling for events
        windowsToDestroy.forEach(window -> {
            System.out.println("Made it to the end of life of a window");
            destroyWindow(window);
            System.out.println("destroyed window " + window);
        });
        //Reset for the next loop
        windowsToDestroy.clear();

        //Poll for window events (like input or closing etc.)
        glfwPollEvents();
        //TODO make this configurable? poll events is good for always listening, wait events does not push a new frame unless there was an event
        //wait events does not work for controllers, it only listens for callback updates.
        //glfwWaitEvents();

        //Don't update the threads if there is nothing to update
        if (!hasAliveWindow()) return true;

        //Check for window close requests
        threads.forEach((window, glfwThread) -> {
            if (glfwWindowShouldClose(window)) glfwThread.destroyThread();
        });

        return false;
    }

    /**
     * Destroys this window manager and glfw context
     */
    public void destroy() {

        //Mark all windows as needing to quit
        threads.forEach((window, glfwThread) -> {
            glfwThread.quit = true;
        });

        //wait for all window threads to die by updating this list of boolean states until no more are true
        List<Boolean> threadStates;
        int numAlive;
        do {
            numAlive = 0;
            threadStates = threads.values().stream().map(Thread::isAlive).toList();
            for (int i = 0; i < threadStates.size(); i++) {
                if (threadStates.get(i)) numAlive++;
            }
        } while (numAlive != 0);

        //Terminate this glfw instance
        glfwTerminate();
        //Free the error callback
        Objects.requireNonNull(glfwSetErrorCallback(null)).free();
    }

    /**
     * Creates a new window in this manager and opens it
     * @param properties The properties that the new window should posess
     * @return the glfw window handle of the newly created window
     */
    public long createNewWindow(WindowProperties properties) {

        //Create the glfw window
        long windowID = glfwCreateWindow(properties.getWidth(), properties.getHeight(), properties.getTitle(), NULL, NULL);
        //Error if the window is not created successfully
        if (windowID == NULL) {
            throw new IllegalStateException("Failed to create GLFW window.");
        }

        //Add this window to the list of active window threads
        threads.put(windowID, new WindowThread(windowID, this, properties));

        //Set focus state callback
        glfwSetWindowFocusCallback(windowID, (long window, boolean isActive) -> {
            properties.setFocused(isActive);
        });

        //Set mouse enter callback
        glfwSetCursorEnterCallback(windowID, (window, entered) -> {
            properties.setMousedOver(entered);
        });

        //Set char callback
        glfwSetCharCallback(windowID, (long window, int character) -> {
            ClientBase.getInstance().getInputCallbackListener().charCallback(window, character);
        });

        glfwSetKeyCallback(windowID, (long window, int key, int scancode, int action, int mods) -> {
            if (action == GLFW_RELEASE) return; // a press and each repeat while held, so a held backspace keeps deleting
            // ctrl+v types what is on the clipboard, without its line breaks, so anything that takes typing takes a paste
            if (key == GLFW_KEY_V && (mods & GLFW_MOD_CONTROL) != 0 && glfwGetClipboardString(window) instanceof String clipboard) {
                clipboard.codePoints().filter(character -> !Character.isISOControl(character))
                        .forEach(character -> ClientBase.getInstance().getEventBus().publish(new UICharInputEvent(character, null)).now());
            }
            ClientBase.getInstance().getEventBus().publish(new UICharInputEvent(-1,
                    new UICharInputEvent.SpecialInputKey(
                    key == GLFW_KEY_BACKSPACE,
                    key == GLFW_KEY_DELETE,
                    key == GLFW_KEY_ENTER,
                    key == GLFW_KEY_TAB,
                    (mods & GLFW_MOD_SHIFT) != 0,
                    (mods & GLFW_MOD_CONTROL) != 0,
                    (mods & GLFW_MOD_ALT) != 0,
                    key == GLFW_KEY_LEFT,
                    key == GLFW_KEY_RIGHT,
                    key == GLFW_KEY_HOME,
                    key == GLFW_KEY_END
            ))).now();
        });

        //Set cursor pos callback
        glfwSetCursorPosCallback(windowID, (long window, double x, double y) -> {
            ClientBase.getInstance().getInputCallbackListener().cursorPosCallback(window, x, y);
        });

        //Set Mouse Scroll callback
        glfwSetScrollCallback(windowID, (window, deltaX, deltaY) -> {
            ClientBase.getInstance().getInputCallbackListener().scrollCallback(window, deltaX, deltaY);
        });

        //Center the window on the primary monitor
        //TODO allow the createWindow method to configure this somehow
        videoMode = glfwGetVideoMode(glfwGetPrimaryMonitor());
        glfwSetWindowPos(windowID, (videoMode.width() - properties.getWidth()) / 2, (videoMode.height() - properties.getHeight()) / 2);

        //Set the window title
        glfwSetWindowTitle(windowID, properties.getTitle());

        //Show the window
        glfwShowWindow(windowID);

        //Start the window update loop
        threads.get(windowID).start();

        return windowID;
    }

    /**
     * Destroys the specified window, must be called from the main thread
     * @param thread The thread which will be destroyed
     */
    private void destroyWindow(WindowThread thread) {
        thread.destroyWindow();
        //Prevent an IllegalStateException on last destroyed window
        if (threads.size() > 1) {
            threads.remove(thread.getWindowHandle());
        }
    }

    /**
     * @return Whether this window manager has any alive windows
     */
    private boolean hasAliveWindow() {
        for (WindowThread thread : threads.values()) {
            if (!thread.quit) return true;
        }
        return false;
    }

    /**
     * Queues the specified window for destruction when it is safe to do so
     * @param thread The thread which you wish to destroy
     */
    public void queueDestroyWindow(WindowThread thread) {
        windowsToDestroy.add(thread);
    }

    /**
     * @param windowHandle the glfw window handle that you wish to retrieve properties for
     * @return The {@link WindowProperties} of the specified window
     */
    public WindowProperties getPropertiesFromWindow(long windowHandle) {
        if (!threads.containsKey(windowHandle)) return null;
        return threads.get(windowHandle).getProperties();
    }

    /**
     * @return A list of window handles for all currently open windows controlled by TVE
     */
    public List<Long> getAllOpenWindows() {
        return threads.values().stream().map(WindowThread::getWindowHandle).collect(Collectors.toList());
    }

    /**
     * @return The window handle of (or -1) the currently active window
     */
    public long getFocusedWindow() {
        for (WindowThread thread : threads.values()) {
            if (thread.getProperties().isFocused()) return thread.getWindowHandle();
        }
        return -1;
    }

    /**
     * @param windowHandle the windowHandle to get the deltaTime of
     * @return this window's deltaTime
     */
    public long deltaTime(long windowHandle) {
        return threads.get(windowHandle).getDeltaTime();
    }

    /**
     * @param windowHandle the windowHandle to get the deltaTime of
     * @return this window's deltaTime
     */
    public long runtime(long windowHandle) {
        return threads.get(windowHandle).getRuntime();
    }

    /**
     * @return The window handle of (or -1) the currently moused over window
     */
    public long getMousedOverWindow() {
        for (WindowThread thread : threads.values()) {
            if (thread.getProperties().isMousedOver()) return thread.getWindowHandle();
        }
        return -1;
    }

    /**
     * Focuses the specified window
     * @param window The glfw handle to the window which is desired to be focused
     */
    public void focusWindow(long window) {
        //Windows refuses focus to processes that aren't foreground; briefly going topmost still raises the window over others
        glfwSetWindowAttrib(window, GLFW_FLOATING, GLFW_TRUE);
        glfwFocusWindow(window);
        glfwSetWindowAttrib(window, GLFW_FLOATING, GLFW_FALSE);
    }

    public void changeCursorVisibility(long window, boolean lockCursor, boolean hideCursor) {
        if (lockCursor) glfwSetInputMode(window, GLFW_CURSOR, GLFW_CURSOR_DISABLED);
        if (hideCursor && !lockCursor) glfwSetInputMode(window, GLFW_CURSOR, GLFW_CURSOR_HIDDEN);
        if (!lockCursor && !hideCursor) glfwSetInputMode(window, GLFW_CURSOR, GLFW_CURSOR_NORMAL);
    }

    /**
     * Closes the currently focused window
     */
    public void closeFocusedWindow() {
        threads.get(getFocusedWindow()).destroyThread();
    }

    /**
     * Closes the currently moused over window
     */
    public void closeMousedOverWindow() {
        threads.get(getMousedOverWindow()).destroyThread();
    }
}
