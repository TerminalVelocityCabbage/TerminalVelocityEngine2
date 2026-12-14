package com.terminalvelocitycabbage.engine.client.ui;

import com.terminalvelocitycabbage.engine.client.ClientBase;
import com.terminalvelocitycabbage.engine.client.ui.data.*;
import com.terminalvelocitycabbage.engine.client.ui.data.configs.LayoutConfig;
import com.terminalvelocitycabbage.engine.client.ui.data.configs.TextElementConfig;
import com.terminalvelocitycabbage.engine.event.Event;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.state.State;
import org.lwjgl.glfw.GLFW;

import java.util.*;

public class UIContext {

    public static final Padding DEFAULT_PADDING = new Padding();
    public static final Margin DEFAULT_MARGIN = new Margin();
    public static final BorderWidth DEFAULT_BORDER_WIDTH = new BorderWidth();
    public static final CornerRadius DEFAULT_CORNER_RADIUS = new CornerRadius();
    public static final Sizing DEFAULT_SIZING = new Sizing(SizingAxis.fit(), SizingAxis.fit());
    public static final ChildAlignment DEFAULT_ALIGNMENT = new ChildAlignment(UI.HorizontalAlignment.LEFT, UI.VerticalAlignment.TOP);
    public static final LayoutConfig DEFAULT_LAYOUT = new LayoutConfig(DEFAULT_SIZING, DEFAULT_PADDING, DEFAULT_MARGIN, 0, DEFAULT_ALIGNMENT, UI.LayoutDirection.LEFT_TO_RIGHT, false, 0.0f);

    private final Map<Integer, UIElementData> lastFrameElementData = new HashMap<>();
    private final Stack<Integer> idStack = new Stack<>();
    private final Stack<Integer> autoIdCounterStack = new Stack<>();
    private final Stack<Integer> hookIndexStack = new Stack<>();
    private final Set<Class<? extends Event>> registeredEvents = new HashSet<>();

    private final UIInputState currentInputState = new UIInputState();
    private final UIInputState pendingInputState = new UIInputState();

    private final Map<Integer, Object> persistentStates = new HashMap<>();
    private final Set<Integer> accessedStatesThisFrame = new HashSet<>();

    private LayoutElement rootElement;
    private LayoutElement lastFrameRootElement;
    private LayoutElement currentElement;

    private final Map<String, ElementDeclaration> elementDeclarationCache = new HashMap<>();
    private final Map<String, TextElementConfig> textElementConfigCache = new HashMap<>();

    private final UISelection selection = new UISelection();
    private volatile boolean leftDown; // set from the input thread by UIClickController

    public UIContext() {
        autoIdCounterStack.push(0);
        hookIndexStack.push(0);
    }

    public void setLeftDown(boolean leftDown) {
        this.leftDown = leftDown;
    }

    public UISelection getSelection() {
        return selection;
    }

    // Puts the selected text on the clipboard; GLFW wants this on the main thread, where input controllers run
    public void copySelectionToClipboard() {
        var text = selection.getText();
        long window = ClientBase.getInstance().getWindowManager().getFocusedWindow();
        if (!text.isEmpty() && window != -1) GLFW.glfwSetClipboardString(window, text);
    }

    public void listenTo(Class<? extends Event> eventClass) {
        if (registeredEvents.add(eventClass)) {
            ClientBase.getInstance().getEventBus().subscribe(eventClass).handle(event -> {
                synchronized (pendingInputState) {
                    pendingInputState.getEvents().add((Event) event);
                }
            });
        }
    }

    public UIElementData getElementData(int id) {
        return lastFrameElementData.getOrDefault(id, UIElementData.DEFAULT);
    }

    public UIInputState getInputState() {
        return currentInputState;
    }

    public void pushId(int id) {
        idStack.push(id);
        autoIdCounterStack.push(0);
        hookIndexStack.push(0);
    }

    public void popId() {
        idStack.pop();
        autoIdCounterStack.pop();
        hookIndexStack.pop();
    }

    public <T> State<T> getOrCreatePersistentState(int stateId, T defaultValue) {
        accessedStatesThisFrame.add(stateId);
        if (!persistentStates.containsKey(stateId)) {
            persistentStates.put(stateId, new State<>(defaultValue));
        }
        return (State<T>) persistentStates.get(stateId);
    }

    public int getNextHookId() {
        int index = hookIndexStack.pop();
        int nextIndex = index + 1;
        hookIndexStack.push(nextIndex);
        return hashString("hook", index, idStack.isEmpty() ? 0 : idStack.peek());
    }

    public int getHookId(String key) {
        return hashString("hook_" + key, 0, 71);
    }

    public int generateAutoId() {
        int parentId = idStack.isEmpty() ? 0 : idStack.peek();
        int counter = autoIdCounterStack.pop();
        counter++;
        autoIdCounterStack.push(counter);
        
        return hashString("autoId", counter, parentId);
    }

    public int hashString(String label) {
        return hashString(label, 0, idStack.isEmpty() ? 0 : idStack.peek());
    }

    public int hashString(String label, int offset, int baseId) {
        int hash = 7;
        if (label != null) {
            for (int i = 0; i < label.length(); i++) {
                hash = hash * 31 + label.charAt(i);
            }
        }
        hash = hash * 31 + offset;
        hash = hash * 31 + baseId;
        return hash;
    }

    public void beginFrame(float width, float height) {
        lastFrameRootElement = rootElement;

        // Snapshot input
        currentInputState.copyFrom(pendingInputState);
        pendingInputState.resetOneTimeState();

        // Update continuous state
        var listener = ClientBase.getInstance().getInputCallbackListener();
        currentInputState.getMousePosition().set((float)listener.getMouseX(), (float)listener.getMouseY());
        currentInputState.setLeftDown(leftDown);

        idStack.clear();
        autoIdCounterStack.clear();
        autoIdCounterStack.push(0);
        hookIndexStack.clear();
        hookIndexStack.push(0);
        accessedStatesThisFrame.clear();

        // Create an implicit root element that fills the window
        int rootId = hashString("window_root", 0, 0);
        ElementDeclaration rootDecl = ElementDeclaration.builder()
                .layout(LayoutConfig.builder().sizing(new Sizing(SizingAxis.fixed(width), SizingAxis.fixed(height))))
                .build();
        rootElement = new LayoutElement(rootId, rootDecl, null);
        rootElement.setWidth(width);
        rootElement.setHeight(height);
        currentElement = rootElement;
        pushId(rootId);
    }

    public void openElement(int id, ElementDeclaration declaration) {
        LayoutElement element = new LayoutElement(id, declaration, currentElement);
        if (rootElement == null) {
            rootElement = element;
        }
        if (currentElement != null) {
            currentElement.children().add(element);
        }
        currentElement = element;
        pushId(id);
    }

    public void closeElement() {
        if (currentElement != null) {
            currentElement = currentElement.parent();
        }
        popId();
    }

    public void addTextElement(int id, String text, TextElementConfig config) {
        LayoutElement element = new LayoutElement(id, text, config, currentElement);
        if (currentElement != null) {
            currentElement.children().add(element);
        }
    }

    public LayoutElement getRootElement() {
        return rootElement;
    }

    public LayoutElement getLastFrameRootElement() {
        return lastFrameRootElement;
    }

    public void endFrame(Map<Integer, UIElementData> newFrameData) {
        lastFrameElementData.clear();
        lastFrameElementData.putAll(newFrameData);

        // Cleanup stale states
        persistentStates.keySet().removeIf(id -> !accessedStatesThisFrame.contains(id));
    }

    public LayoutElement getCurrentElement() {
        return currentElement;
    }

    public Optional<ElementDeclaration> getCachedElementDeclaration(String declaration) {
        return Optional.ofNullable(elementDeclarationCache.get(declaration));
    }

    public void cacheElementDeclaration(String declaration, ElementDeclaration decl) {
        elementDeclarationCache.put(declaration, decl);
    }

    public Optional<TextElementConfig> getCachedTextConfig(String declaration) {
        return Optional.ofNullable(textElementConfigCache.get(declaration));
    }

    public void cacheTextConfig(String declaration, TextElementConfig decl) {
        textElementConfigCache.put(declaration, decl);
    }
}
