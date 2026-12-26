package com.terminalvelocitycabbage.engine.client.ui;

import com.terminalvelocitycabbage.engine.client.ClientBase;
import com.terminalvelocitycabbage.tvevents.EventBus;
import com.terminalvelocitycabbage.engine.client.renderer.RenderGraph;
import com.terminalvelocitycabbage.engine.client.renderer.materials.Atlas;
import com.terminalvelocitycabbage.engine.client.renderer.materials.Texture;
import com.terminalvelocitycabbage.engine.client.input.types.MouseInput;
import com.terminalvelocitycabbage.engine.client.renderer.shader.ShaderProgramConfig;
import com.terminalvelocitycabbage.engine.client.scene.Scene;
import com.terminalvelocitycabbage.engine.client.ui.data.*;
import com.terminalvelocitycabbage.engine.client.ui.data.configs.*;
import com.terminalvelocitycabbage.engine.client.window.WindowProperties;
import com.terminalvelocitycabbage.engine.event.Event;
import com.terminalvelocitycabbage.engine.graph.RenderNode;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.state.State;
import com.terminalvelocitycabbage.engine.util.Color;
import com.terminalvelocitycabbage.engine.util.HeterogeneousMap;
import com.terminalvelocitycabbage.templates.events.UICharInputEvent;
import com.terminalvelocitycabbage.templates.events.UIClickEvent;
import com.terminalvelocitycabbage.templates.events.UIScrollEvent;
import org.joml.Vector2f;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVGGL3;
import org.lwjgl.system.MemoryStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;

import static org.lwjgl.nanovg.NanoVG.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.system.MemoryStack.stackPush;

/**
 * Base class for UI render nodes.
 * Users should extend this class and implement {@link #declareUI()} to define their interface.
 */
public abstract class UIRenderNode extends RenderNode implements UILayoutEngine.LayoutDataSource {

    private List<LayoutElement> sortedFloatingCache;
    private Map<Integer, Integer> declarationOrderCache;

    private final UIContext uiContext = new UIContext(); // this node's own layout, widget state and selection; input is shared
    private final Map<Integer, Integer> nvgImageCache = new HashMap<>();
    private final Set<Integer> selectableIds = new HashSet<>(); // the ids declared with selectableText this frame
    private final Map<Integer, Painter> painters = new HashMap<>(); // the ids declared with canvas this frame, and what draws them
    private Map<Integer, float[]> visibleBoxes = Map.of(); // last frame's: the part of each element no clipping ancestor cut away

    /**
     * Draws into an element's box with NanoVG, after its background, for shapes declarations can't make (icons, slider knobs).
     */
    @FunctionalInterface
    public interface Painter {
        void paint(long nvg, float x, float y, float width, float height);
    }

    private int getOrCreateNvgImage(long nvg, Texture texture) {
        int textureId = texture.getTextureID();
        if (nvgImageCache.containsKey(textureId)) {
            return nvgImageCache.get(textureId);
        }

        // We use the OpenGL texture ID to create a NanoVG image handle
        // We use the whole texture (could be an atlas)
        int handle = NanoVGGL3.nvglCreateImageFromHandle(nvg, textureId, texture.getWidth(), texture.getHeight(), 0);
        nvgImageCache.put(textureId, handle);
        return handle;
    }

    public UIRenderNode(ShaderProgramConfig shaderProgramConfig) {
        super(shaderProgramConfig);
    }

    @Override
    public void init(RenderGraph renderGraph) {
        super.init(renderGraph);
        for (Class<? extends Event> eventClass : getInterestedEvents()) {
            ClientBase.getInstance().getUIInput().listenTo(eventClass);
        }
    }

    /**
     * @return The list of event classes that this render node is interested in.
     */
    protected abstract Class<? extends Event>[] getInterestedEvents();

    /**
     * How many pixels of the window a unit of this node's UI covers. Everything it declares, text included, and the mouse
     * positions it reads are in units. Whole numbers keep pixel art even.
     */
    protected float scale(WindowProperties properties) {
        return 1;
    }

    /**
     * Hook for users to define the UI structure.
     */
    protected abstract void declareUI();

    @Override
    public Vector2f getImageDimensions(Identifier imageId, Identifier atlasId) {
        Texture texture = ClientBase.getInstance().getTextureCache().getTexture(imageId, atlasId);
        if (texture == null) return new Vector2f(0, 0);
        if (texture instanceof Atlas atlas) {
            Atlas.AtlasTexture info = atlas.getTextureInfo(imageId);
            if (info != null) return new Vector2f(info.size(), info.size());
        }
        return new Vector2f(texture.getWidth(), texture.getHeight());
    }

    @Override
    public void execute(Scene scene, WindowProperties properties, HeterogeneousMap renderConfig, long deltaTime) {

        sortedFloatingCache = null;
        declarationOrderCache = null;
        selectableIds.clear();
        painters.clear();

        UIContext context = getUIContext();
        float scale = scale(properties), width = properties.getWidth() / scale, height = properties.getHeight() / scale;
        context.beginFrame(width, height, scale);
        
        // 1. Declare UI
        declareUI();
        context.closeElement(); // Close the window root
        
        // 2. Layout, once text is measured at the size on screen it is rasterized at, as its widths round differently at each scale
        long nvg = ClientBase.getInstance().getNvgContext();
        nvgBeginFrame(nvg, width, height, scale);
        UILayoutEngine layoutEngine = new UILayoutEngine(this);
        layoutEngine.runLayout(context.getRootElement(), width, height);
        
        // 3. Store layout for next frame queries
        Map<Integer, UIElementData> nextFrameData = new HashMap<>();
        collectElementData(context.getRootElement(), nextFrameData);
        context.endFrame(nextFrameData);
        var visible = new HashMap<Integer, float[]>();
        collectVisibleBoxes(context.getRootElement(), new float[]{-Float.MAX_VALUE, -Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, visible);
        visibleBoxes = visible;

        // 4. Render
        updateSelection(nvg, context);
        renderElement(nvg, context.getRootElement());
        nvgEndFrame(nvg);

        glEnable(GL_DEPTH_TEST);
        glDisable(GL_STENCIL_TEST);
        glEnable(GL_CULL_FACE);
        glCullFace(GL_BACK);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    }

    protected UIElement container(String props, Runnable children) {
        return container(getUIContext().generateAutoId(), ElementDeclaration.of(props), children);
    }

    protected UIElement container(int id, String props, Runnable children) {
        return container(id, ElementDeclaration.of(props), children);
    }

    /**
     * Starts an element declaration with the given configuration and child elements.
     * @param declaration The configuration for this element.
     * @param children A Runnable that declares the child elements.
     * @return A handle to the declared element.
     */
    protected UIElement container(ElementDeclaration declaration, Runnable children) {
        return container(getUIContext().generateAutoId(), declaration, children);
    }

    /**
     * Starts an element declaration with a specific ID label.
     * @param idLabel The label to hash for this element's ID.
     * @param declaration The configuration for this element.
     * @param children A Runnable that declares the child elements.
     * @return A handle to the declared element.
     */
    protected UIElement container(String idLabel, ElementDeclaration declaration, Runnable children) {
        return container(id(idLabel), declaration, children);
    }

    /**
     * Starts an element declaration with a specific ID.
     * @param id The ID for this element, typically generated via {@link #id(String)}.
     * @param declaration The configuration for this element.
     * @param children A Runnable that declares the child elements.
     * @return A handle to the declared element.
     */
    protected UIElement container(int id, ElementDeclaration declaration, Runnable children) {
        getUIContext().openElement(id, declaration);
        if (children != null) {
            children.run();
        }
        getUIContext().closeElement();
        return new UIElement(id, getUIContext());
    }

    protected UIElement text(String text, String props) {
        return text(text, TextElementConfig.of(props));
    }

    /**
     * Declares a text element.
     * @param text The string to display.
     * @param props The configuration properties for the text.
     * @return A handle to the declared element.
     */
    protected UIElement text(String text, TextElementConfig props) {
        return text(getUIContext().generateAutoId(), text, props);
    }

    /**
     * Declares a text element with a specific ID label.
     * @param idLabel The label to hash for this element's ID.
     * @param text The string to display.
     * @param props The configuration properties for the text.
     * @return A handle to the declared element.
     */
    protected UIElement text(String idLabel, String text, TextElementConfig props) {
        return text(id(idLabel), text, props);
    }

    /**
     * Declares a text element with a specific ID.
     * @param id The ID for this element.
     * @param text The string to display.
     * @param props The configuration properties for the text.
     * @return A handle to the declared element.
     */
    protected UIElement text(int id, String text, TextElementConfig props) {
        getUIContext().addTextElement(id, text, props);
        return new UIElement(id, getUIContext());
    }

    /**
     * Declares a text element the player can select by dragging across it, from one selectable text element to another,
     * and copy (see {@link UIContext#copySelectionToClipboard()}). Selectable text must be left aligned, and this node must
     * listen for {@link UIClickEvent} with a UIClickController for the left button running.
     * @param id The ID for this element, which keeps the selection on it while the text around it changes.
     * @param text The string to display.
     * @param props The configuration properties for the text.
     * @return A handle to the declared element.
     */
    protected UIElement selectableText(int id, String text, TextElementConfig props) {
        selectableIds.add(id);
        return text(id, text, props);
    }

    protected UIElement selectableText(String idLabel, String text, TextElementConfig props) {
        return selectableText(id(idLabel), text, props);
    }

    /**
     * Declares an element drawn by painter, inside the box its props give it.
     * @param id The ID for this element.
     * @param props The configuration properties for the element.
     * @param painter What draws it, each frame.
     * @return A handle to the declared element.
     */
    protected UIElement canvas(int id, String props, Painter painter) {
        painters.put(id, painter);
        return container(id, props, null);
    }

    protected UIElement image(String props) {
        return image(ElementDeclaration.of(props));
    }

    /**
     * Declares an image element.
     * @param props The configuration properties for the image.
     * @return A handle to the declared element.
     */
    protected UIElement image(ImageElementConfig.Builder props) {
        return image(getUIContext().generateAutoId(), props);
    }

    /**
     * Declares an image element with a specific ID label.
     * @param idLabel The label to hash for this element's ID.
     * @param props The configuration properties for the image.
     * @return A handle to the declared element.
     */
    protected UIElement image(String idLabel, ImageElementConfig.Builder props) {
        return image(id(idLabel), props);
    }

    /**
     * Declares an image element with a specific ID.
     * @param id The ID for this element.
     * @param props The configuration properties for the image.
     * @return A handle to the declared element.
     */
    protected UIElement image(int id, ImageElementConfig.Builder props) {
        var builder = ElementDeclaration.builder().image(props);
        return container(id, builder.build(), null);
    }

    /**
     * Declares an image element.
     * @param props The configuration properties for the image element.
     * @return A handle to the declared element.
     */
    protected UIElement image(ElementDeclaration props) {
        return image(getUIContext().generateAutoId(), props);
    }

    /**
     * Declares an image element with a specific ID label.
     * @param idLabel The label to hash for this element's ID.
     * @param props The configuration properties for the image element.
     * @return A handle to the declared element.
     */
    protected UIElement image(String idLabel, ElementDeclaration props) {
        return image(id(idLabel), props);
    }

    /**
     * Declares an image element with a specific ID.
     * @param id The ID for this element.
     * @param props The configuration properties for the image element.
     * @return A handle to the declared element.
     */
    protected UIElement image(int id, ElementDeclaration props) {
        return container(id, props, null);
    }

    /**
     * Declares a scrollable container.
     * @param containerDecl The configuration for the container itself.
     * @param scrollbarDecl The configuration for the scrollbar (width, background, etc.).
     * @param children A Runnable that declares the child elements.
     * @return A handle to the declared element.
     */
    protected UIElement scrollableContainer(String containerDecl, String scrollbarDecl, Runnable children) {
        return scrollableContainer(getUIContext().generateAutoId(), ElementDeclaration.of(containerDecl), ElementDeclaration.of(scrollbarDecl), children);
    }

    /**
     * Declares a scrollable container with a specific ID label.
     * @param idLabel The label to hash for this element's ID.
     * @param containerDecl The configuration for the container itself.
     * @param scrollbarDecl The configuration for the scrollbar (width, background, etc.).
     * @param children A Runnable that declares the child elements.
     * @return A handle to the declared element.
     */
    protected UIElement scrollableContainer(String idLabel, String containerDecl, String scrollbarDecl, Runnable children) {
        return scrollableContainer(id(idLabel), ElementDeclaration.of(containerDecl), ElementDeclaration.of(scrollbarDecl), children);
    }

    /**
     * Declares a scrollable container.
     * @param containerDecl The configuration for the container itself.
     * @param scrollbarDecl The configuration for the scrollbar (width, background, etc.).
     * @param children A Runnable that declares the child elements.
     * @return A handle to the declared element.
     */
    protected UIElement scrollableContainer(ElementDeclaration containerDecl, ElementDeclaration scrollbarDecl, Runnable children) {
        return scrollableContainer(getUIContext().generateAutoId(), containerDecl, scrollbarDecl, children);
    }

    /**
     * Declares a scrollable container with a specific ID label.
     * @param idLabel The label to hash for this element's ID.
     * @param containerDecl The configuration for the container itself.
     * @param scrollbarDecl The configuration for the scrollbar (width, background, etc.).
     * @param children A Runnable that declares the child elements.
     * @return A handle to the declared element.
     */
    protected UIElement scrollableContainer(String idLabel, ElementDeclaration containerDecl, ElementDeclaration scrollbarDecl, Runnable children) {
        return scrollableContainer(id(idLabel), containerDecl, scrollbarDecl, children);
    }

    /**
     * Declares a scrollable container with a specific ID.
     * @param id The ID for this element.
     * @param containerDecl The configuration for the container itself.
     * @param scrollbarDecl The configuration for the scrollbar (width, background, etc.).
     * @param children A Runnable that declares the child elements.
     * @return A handle to the declared element.
     */
    protected UIElement scrollableContainer(int id, ElementDeclaration containerDecl, ElementDeclaration scrollbarDecl, Runnable children) {
        State<Float> scrollPct = useState(id + "_scroll_pct", 0.0f);

        int contentContainerId = getUIContext().hashString(id + "_scroll_container", 0, id);
        UIElement containerElement = new UIElement(id, getUIContext());
        UIElement contentElement = new UIElement(contentContainerId, getUIContext());

        float containerHeight = containerElement.height();
        float contentHeight = contentElement.preferredHeight();

        float scrollableRange = Math.max(0, contentHeight - containerHeight);

        final float SCROLL_SPEED = 20f;

        // Handle scroll input
        if (scrollableRange > 0) {
            float totalDelta = 0;
            for (Event event : heardEvents(id, UIScrollEvent.EVENT)) {
                if (event instanceof UIScrollEvent scrollEvent) {
                    totalDelta += scrollEvent.getDelta().y * SCROLL_SPEED;
                }
            }
            if (totalDelta != 0) {
                float deltaPct = totalDelta / scrollableRange;
                scrollPct.setValue(Math.max(0f, Math.min(1f, scrollPct.getValue() - deltaPct)));
            }
        } else {
            scrollPct.setValue(0f);
        }

        float scrollbarHeight = contentHeight > 0 ? (containerHeight * (containerHeight / contentHeight)) : containerHeight;
        scrollbarHeight = Math.max(Math.min(containerHeight, 20f), Math.min(containerHeight, scrollbarHeight));

        // Dragging the scrollbar: its track runs the container's height down its right padding (at least the bar's width), so a
        // press anywhere on it grabs the bar, where the pointer is on the bar, or by its middle off it, jumping there. While the
        // button stays down the bar follows the pointer, wherever on screen that goes
        int trackId = getUIContext().hashString(id + "_scroll_track", 0, id);
        int scrollbarId = getUIContext().hashString(id + "_scrollbar", 0, trackId);
        State<Boolean> dragging = useState(id + "_scroll_dragging", false);
        State<Float> grabOffset = useState(id + "_scroll_grab", 0f);
        float pointerY = getUIContext().getInputState().getMousePosition().y;
        if (!getUIContext().getInputState().isLeftDown()) {
            dragging.setValue(false);
        } else if (scrollableRange > 0 && heardEvent(trackId, UIClickEvent.EVENT) != null) {
            dragging.setValue(true);
            grabOffset.setValue(heardEvent(scrollbarId, UIClickEvent.EVENT) != null ? pointerY - new UIElement(scrollbarId, getUIContext()).y() : scrollbarHeight / 2);
        }
        float track = containerHeight - scrollbarHeight;
        if (dragging.getValue() && scrollableRange > 0 && track > 0) {
            scrollPct.setValue(Math.max(0f, Math.min(1f, (pointerY - grabOffset.getValue() - containerElement.y()) / track)));
        }

        float contentOffset = scrollPct.getValue() * scrollableRange;

        float scrollbarOffset = scrollPct.getValue() * (containerHeight - scrollbarHeight);

        var finalContainerDecl = new ElementDeclaration(
                containerDecl.layout(),
                containerDecl.backgroundColor(),
                containerDecl.cornerRadius(),
                containerDecl.image(),
                containerDecl.floating(),
                ClipElementConfig.builder()
                        .vertical(true)
                        .childOffset(new Vector2f(0, contentOffset))
                        .build(),
                containerDecl.border()
        );

        var contentContainerDecl = ElementDeclaration.builder()
                .layout(LayoutConfig.builder()
                        .sizing(new Sizing(SizingAxis.grow(), SizingAxis.fit()))
                        .layoutDirection(containerDecl.layout().layoutDirection())
                        .wrap(containerDecl.layout().wrap())
                        .childGap(containerDecl.layout().childGap())
                        .childAlignment(containerDecl.layout().childAlignment())
                        .aspectRatio(containerDecl.layout().aspectRatio()))
                .build();

        var finalScrollbarDecl = new ElementDeclaration(
                new LayoutConfig(
                        new Sizing(scrollbarDecl.layout().sizing().width(), SizingAxis.fixed(scrollbarHeight)),
                        scrollbarDecl.layout().padding(),
                        scrollbarDecl.layout().margin(),
                        scrollbarDecl.layout().childGap(),
                        scrollbarDecl.layout().childAlignment(),
                        scrollbarDecl.layout().layoutDirection(),
                        scrollbarDecl.layout().wrap(),
                        scrollbarDecl.layout().aspectRatio()
                ),
                scrollbarDecl.backgroundColor(),
                scrollbarDecl.cornerRadius(),
                scrollbarDecl.image(),
                FloatingElementConfig.builder()
                        .offset(new Vector2f(0, scrollbarOffset))
                        .expand(scrollbarDecl.floating() != null ? scrollbarDecl.floating().expand() : null)
                        .attachTo(UI.FloatingAttachToElement.ELEMENT_WITH_ID, trackId)
                        .attachPoints(new FloatingAttachPoints(UI.FloatingAttachPointType.TOP_RIGHT, UI.FloatingAttachPointType.TOP_RIGHT))
                        .pointerCaptureMode(UI.PointerCaptureMode.PASSTHROUGH) // so presses on it reach the track too
                        .build(),
                scrollbarDecl.clip(),
                scrollbarDecl.border()
        );

        float trackWidth = Math.max(containerDecl.layout().padding().right(), new UIElement(scrollbarId, getUIContext()).width());
        var trackDecl = ElementDeclaration.builder()
                .layout(LayoutConfig.builder().sizing(new Sizing(SizingAxis.fixed(trackWidth), SizingAxis.fixed(containerHeight))))
                .floating(FloatingElementConfig.builder()
                        .attachTo(UI.FloatingAttachToElement.ELEMENT_WITH_ID, id)
                        .attachPoints(new FloatingAttachPoints(UI.FloatingAttachPointType.TOP_RIGHT, UI.FloatingAttachPointType.TOP_RIGHT))
                        .pointerCaptureMode(UI.PointerCaptureMode.CAPTURE))
                .build();

        return container(id, finalContainerDecl, () -> {
            container(id + "_scroll_container", contentContainerDecl, children);
            // Only show scrollbar if content is larger than container
            if (scrollableRange > 0) {
                container(id + "_scroll_track", trackDecl, () -> container(id + "_scrollbar", finalScrollbarDecl, () -> {}));
            }
        });
    }

    protected UIElement input(String props, String cursorProps, String textProps) {
        return input(getUIContext().generateAutoId(), ElementDeclaration.of(props), ElementDeclaration.of(cursorProps), TextElementConfig.of(textProps));
    }

    protected UIElement input(int id, String props, String cursorProps, String textProps) {
        return input(id, ElementDeclaration.of(props), ElementDeclaration.of(cursorProps), TextElementConfig.of(textProps));
    }

    protected UIElement input(String idLabel, String props, String cursorProps, String textProps) {
        return input(id(idLabel), ElementDeclaration.of(props), ElementDeclaration.of(cursorProps), TextElementConfig.of(textProps));
    }

    protected UIElement input(ElementDeclaration containerDecl, ElementDeclaration cursorDecl, TextElementConfig textProps) {
        return input(getUIContext().generateAutoId(), containerDecl, cursorDecl, textProps);
    }

    protected UIElement input(String idLabel, ElementDeclaration containerDecl, ElementDeclaration cursorDecl, TextElementConfig textProps) {
        return input(id(idLabel), containerDecl, cursorDecl, textProps);
    }

    protected UIElement input(int id, ElementDeclaration containerDecl, ElementDeclaration cursorDecl, TextElementConfig textProps) {
        State<String> text = useState(id + "_text", "");
        State<Boolean> focused = useState(id + "_focused", false);

        if (heardEvent(UIClickEvent.EVENT) != null) {
            focused.setValue(heardEvent(id, UIClickEvent.EVENT) != null);
        }

        if (focused.getValue()) {
            for (Event event : heardEvents(UICharInputEvent.EVENT)) {
                if (event instanceof UICharInputEvent charInputEvent) {
                    if (charInputEvent.isSpecialInput()) {
                        if (!text.getValue().isEmpty() && charInputEvent.isBackspace()) {
                            text.setValue(text.getValue().substring(0, text.getValue().length() - 1));
                        }
                    } else {
                        text.setValue(text.getValue() + charInputEvent.getCharacterString());
                    }
                }
            }
        }

        return container(id, containerDecl, () -> {
            text(id + "_text_el", text.getValue(), textProps);
            if (focused.getValue() && (System.currentTimeMillis() % 1000 < 500)) {
                container(id + "_cursor_el", cursorDecl, () -> {});
            }
        });
    }


    /**
     * Generates a stable integer ID from a string label.
     * @param label The label to hash.
     * @return A hashed ID.
     */
    protected int id(String label) {
        return getUIContext().hashString(label);
    }

    /**
     * Retrieves or creates a persistent state object tied to the current element's declaration order.
     * @param initialValue The value to initialize the state with if it doesn't exist.
     * @param <T> The type of the state value.
     * @return The persistent State object.
     */
    protected <T> State<T> useState(T initialValue) {
        return useState(getUIContext().getNextHookId(), initialValue);
    }

    /**
     * Retrieves or creates a persistent state object tied to a specific key within the current element.
     * @param key A unique key for this state within the current element.
     * @param initialValue The value to initialize the state with if it doesn't exist.
     * @param <T> The type of the state value.
     * @return The persistent State object.
     */
    protected <T> State<T> useState(String key, T initialValue) {
        return useState(getUIContext().getHookId(key), initialValue);
    }

    private <T> State<T> useState(int id, T initialValue) {
        return getUIContext().getOrCreatePersistentState(id, initialValue);
    }

    /**
     * Checks if the element with the given ID is currently hovered by the pointer.
     * @param id The ID of the element to check.
     * @return true if hovered, false otherwise.
     */
    protected boolean isHovered(int id) {
        Vector2f mousePos = getUIContext().getInputState().getMousePosition();
        if (isEventCapturedByHigherFloatingElement(mousePos, id)) {
            return false;
        }
        return isPositionInside(mousePos, id);
    }

    /**
     * Checks if the given position is inside the element with the given ID.
     * @param pos The position to check.
     * @param elementId The ID of the element.
     * @return true if inside, false otherwise.
     */
    protected boolean isPositionInside(Vector2f pos, int elementId) {
        UIElementData data = getUIContext().getElementData(elementId);
        if (!data.found()) return false;
        // rows scrolled out of a list keep their place on screen, where they mustn't be hovered or clicked
        float[] visible = visibleBoxes.get(elementId);
        if (visible != null && (pos.x < visible[0] || pos.y < visible[1] || pos.x > visible[2] || pos.y > visible[3])) return false;

        BoundingBox bb = data.boundingBox();
        return pos.x >= bb.position().x && pos.x <= bb.position().x + bb.size().x &&
                pos.y >= bb.position().y && pos.y <= bb.position().y + bb.size().y;
    }

    /**
     * Checks if an event of the given type targeting the specified element occurred this frame.
     * @param elementId The ID of the element to check.
     * @param eventType The identifier of the event type.
     * @return The Event if heard, null otherwise.
     */
    protected Event heardEvent(int elementId, Identifier eventType) {
        for (Event event : getUIContext().getInputState().getEvents()) {
            if (event.getIdentifier().equals(eventType) && isEventTargetingElement(elementId)) {
                return event;
            }
        }
        return null;
    }

    /**
     * Checks if a global event of the given type occurred this frame.
     * @param eventType The identifier of the event type.
     * @return The Event if heard, null otherwise.
     */
    protected Event heardEvent(Identifier eventType) {
        for (Event event : getUIContext().getInputState().getEvents()) {
            if (event.getIdentifier().equals(eventType)) {
                return event;
            }
        }
        return null;
    }

    /**
     * @param elementId The ID of the element to check.
     * @param eventType The identifier of the event type.
     * @return A list of all events of the given type that targeted the specified element this frame.
     */
    protected List<Event> heardEvents(int elementId, Identifier eventType) {
        List<Event> results = new ArrayList<>();
        for (Event event : getUIContext().getInputState().getEvents()) {
            if (event.getIdentifier().equals(eventType) && isEventTargetingElement(elementId)) {
                results.add(event);
            }
        }
        return results;
    }

    private boolean isEventTargetingElement(int elementId) {
        var mousePos = getUIContext().getInputState().getMousePosition();
        return isPositionInside(mousePos, elementId) && !isEventCapturedByHigherFloatingElement(mousePos, elementId);
    }

    /**
     * @param eventType The identifier of the event type.
     * @return A list of all global events of the given type that occurred this frame.
     */
    protected List<Event> heardEvents(Identifier eventType) {
        List<Event> results = new ArrayList<>();
        for (Event event : getUIContext().getInputState().getEvents()) {
            if (event.getIdentifier().equals(eventType)) {
                results.add(event);
            }
        }
        return results;
    }

    private boolean isEventCapturedByHigherFloatingElement(Vector2f pos, int elementId) {

        var root = getUIContext().getLastFrameRootElement();
        if (root == null) return false;

        var element = findElementById(root, elementId);
        if (pos == null || element == null) return false;

        if (sortedFloatingCache == null) {
            List<LayoutElement> allFloating = new ArrayList<>();
            collectCapturingFloatingElements(root, allFloating);
            
            List<LayoutElement> allElements = new ArrayList<>();
            collectAllElements(root, allElements);
            
            declarationOrderCache = new HashMap<>();
            for (int i = 0; i < allElements.size(); i++) {
                declarationOrderCache.put(allElements.get(i).id(), i);
            }

            allFloating.sort((e1, e2) -> {
                int z1 = e1.declaration().floating().zIndex();
                int z2 = e2.declaration().floating().zIndex();
                if (z1 != z2) return Integer.compare(z2, z1); // Higher z-index first
                return Integer.compare(declarationOrderCache.get(e2.id()), declarationOrderCache.get(e1.id())); // Later declaration first
            });
            
            sortedFloatingCache = allFloating;
        }

        // An element inside a floating one (a popup's options) is on that one's layer: compared by its z, and not covered by it
        var layer = element;
        while (layer != null && (layer.declaration() == null || layer.declaration().floating() == null)) layer = layer.parent();
        int targetZ = layer != null ? layer.declaration().floating().zIndex() : Integer.MIN_VALUE;
        int targetDeclIndex = declarationOrderCache.get(layer != null ? layer.id() : elementId);

        for (LayoutElement floatingElement : sortedFloatingCache) {
            if (floatingElement == layer) break; // Reached the element's own layer
            if (isAncestor(floatingElement, element)) continue; // a floating element inside another (a popup's scrollbar)

            // Does this floating element capture input and cover the position?
            if (floatingElement.declaration().floating().pointerCaptureMode() == UI.PointerCaptureMode.CAPTURE &&
                isPositionInside(pos, floatingElement.id())) {
                
                int fZ = floatingElement.declaration().floating().zIndex();
                if (fZ > targetZ) return true;
                if (fZ == targetZ && declarationOrderCache.get(floatingElement.id()) > targetDeclIndex) return true;
            }
        }

        return false;
    }

    private void collectAllElements(LayoutElement element, List<LayoutElement> results) {
        if (element == null) return;
        results.add(element);
        for (LayoutElement child : element.children()) {
            collectAllElements(child, results);
        }
    }

    private LayoutElement findElementById(LayoutElement root, int id) {
        if (root.id() == id) return root;
        for (LayoutElement child : root.children()) {
            LayoutElement found = findElementById(child, id);
            if (found != null) return found;
        }
        return null;
    }

    private static boolean isAncestor(LayoutElement ancestor, LayoutElement element) {
        for (var parent = element.parent(); parent != null; parent = parent.parent()) if (parent == ancestor) return true;
        return false;
    }

    private void collectCapturingFloatingElements(LayoutElement element, List<LayoutElement> results) {
        if (element == null) return;
        if (element.declaration() != null && element.declaration().floating() != null) {
            results.add(element);
        }
        for (LayoutElement child : element.children()) {
            collectCapturingFloatingElements(child, results);
        }
    }

    // A selectable text element in the laid out tree, and the part of it that shows: its box cut down by every clipping
    // container around it (left, top, right, bottom)
    private record Selectable(LayoutElement element, float[] visible) {
    }

    // Selecting text: a left press on selectable text starts a selection, dragging moves its end (to the nearest text when the
    // pointer leaves it), and a press elsewhere clears it. Also keeps the text that is selected, for copying. Runs after layout,
    // so points are tested against where the text is drawn this frame
    private void updateSelection(long nvg, UIContext context) {
        if (selectableIds.isEmpty()) return;
        var selectables = new ArrayList<Selectable>();
        gatherSelectables(context.getRootElement(), new float[]{-Float.MAX_VALUE, -Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, selectables);
        var order = new HashMap<Integer, Integer>();
        for (int i = 0; i < selectables.size(); i++) order.put(selectables.get(i).element().id(), i);
        var selection = context.getSelection();
        selection.setOrder(order);

        for (Event event : heardEvents(UIClickEvent.EVENT)) {
            if (event instanceof UIClickEvent click && click.getButton() == MouseInput.Button.LEFT_CLICK) {
                selection.start(pointAt(nvg, selectables, new Vector2f(click.getPosition()).div(context.getScale()), true));
            }
        }
        var input = context.getInputState();
        if (!input.isLeftDown()) {
            selection.stopDragging();
        } else if (selection.isDragging()) {
            var point = pointAt(nvg, selectables, input.getMousePosition(), false);
            if (point != null) selection.dragTo(point);
        }

        var selected = new StringJoiner("\n");
        for (var selectable : selectables) {
            var text = selectable.element().text();
            int[] range = selection.rangeIn(selectable.element().id(), text.length());
            if (range != null) selected.add(text.substring(range[0], range[1]));
        }
        selection.setText(selected.toString());
    }

    // The selectable text elements under this one in declaration order, with what part of each is visible
    private void gatherSelectables(LayoutElement element, float[] clip, List<Selectable> out) {
        if (element == null) return;
        float x0 = Math.max(clip[0], element.getX()), y0 = Math.max(clip[1], element.getY());
        float x1 = Math.min(clip[2], element.getX() + element.getWidth()), y1 = Math.min(clip[3], element.getY() + element.getHeight());
        if (element.isText()) {
            if (selectableIds.contains(element.id())) out.add(new Selectable(element, new float[]{x0, y0, x1, y1}));
            return;
        }
        boolean clipping = element.declaration() != null && element.declaration().clip() != null && (element.declaration().clip().horizontal() || element.declaration().clip().vertical());
        var childClip = clipping ? new float[]{x0, y0, x1, y1} : clip;
        for (LayoutElement child : element.children()) gatherSelectables(child, childClip, out);
    }

    // The character the point is at: in the visible part of a selectable text when it has to be, otherwise in the nearest one
    private UISelection.Point pointAt(long nvg, List<Selectable> selectables, Vector2f point, boolean inside) {
        Selectable nearest = null;
        float nearestY = Float.MAX_VALUE, nearestX = Float.MAX_VALUE;
        for (var selectable : selectables) {
            var v = selectable.visible();
            if (v[2] <= v[0] || v[3] <= v[1]) continue; // scrolled out of view
            float dy = point.y < v[1] ? v[1] - point.y : Math.max(0, point.y - v[3]);
            float dx = point.x < v[0] ? v[0] - point.x : Math.max(0, point.x - v[2]);
            if (dy < nearestY || (dy == nearestY && dx < nearestX)) {
                nearest = selectable;
                nearestY = dy;
                nearestX = dx;
            }
        }
        if (nearest == null || (inside && (nearestY > 0 || nearestX > 0))) return null;
        var element = nearest.element();
        prepareFont(nvg, element.textConfig());
        var rows = new TextRows(nvg, element.text(), element.textConfig(), element.getX(), element.getY(), element.getWidth());
        return new UISelection.Point(element.id(), rows.indexAt(point.x, point.y, element.getY()));
    }

    // Sets the NanoVG font state for measuring a text element's characters: its font, left and top aligned
    private void prepareFont(long nvg, TextElementConfig config) {
        nvgFontSize(nvg, config.fontSize());
        nvgTextLetterSpacing(nvg, config.letterSpacing());
        nvgTextLineHeight(nvg, config.lineHeight() > 0 ? config.lineHeight() / (float) config.fontSize() : 1.0f);
        if (config.fontIdentifier() != null) {
            ClientBase.getInstance().getFontRegistry().get(config.fontIdentifier()).getOrLoadFont(nvg);
            nvgFontFace(nvg, config.fontIdentifier().toString());
        }
        nvgTextAlign(nvg, NVG_ALIGN_TOP | NVG_ALIGN_LEFT);
    }

    private void collectElementData(LayoutElement element, Map<Integer, UIElementData> dataMap) {
        if (element == null) return;
        dataMap.put(element.id(), new UIElementData(
                new BoundingBox(new Vector2f(element.getPosition()), new Vector2f(element.getSize())),
                new Vector2f(element.getPreferredWidth(), element.getPreferredHeight()),
                true));
        for (LayoutElement child : element.children()) {
            collectElementData(child, dataMap);
        }
    }

    // The part of each element under this one that shows, as left, top, right and bottom: its box cut down by every clipping
    // container around it, as rendering's scissors cut it
    private void collectVisibleBoxes(LayoutElement element, float[] clip, Map<Integer, float[]> boxes) {
        if (element == null) return;
        float[] visible = {Math.max(clip[0], element.getX()), Math.max(clip[1], element.getY()),
                Math.min(clip[2], element.getX() + element.getWidth()), Math.min(clip[3], element.getY() + element.getHeight())};
        boxes.put(element.id(), visible);
        boolean clipping = element.declaration() != null && element.declaration().clip() != null && (element.declaration().clip().horizontal() || element.declaration().clip().vertical());
        for (LayoutElement child : element.children()) collectVisibleBoxes(child, clipping ? visible : clip, boxes);
    }

    private void renderElement(long nvg, LayoutElement element) {

        if (element.isText()) {
            renderText(nvg, element);
        } else {
            renderContainer(nvg, element);
            Painter painter = painters.get(element.id());
            if (painter != null) {
                nvgSave(nvg);
                painter.paint(nvg, element.getX(), element.getY(), element.getWidth(), element.getHeight());
                nvgRestore(nvg);
            }

            boolean clipping = element.declaration() != null && element.declaration().clip() != null && (element.declaration().clip().horizontal() || element.declaration().clip().vertical());
            if (clipping) {
                nvgSave(nvg);
                nvgIntersectScissor(nvg, element.getX(), element.getY(), element.getWidth(), element.getHeight());
            }

            // Render non-floating children first
            for (LayoutElement child : element.children()) {
                if (child.declaration() == null || child.declaration().floating() == null) {
                    renderElement(nvg, child);
                }
            }

            // Then render floating children (effectively on top) sorted by zIndex
            List<LayoutElement> floatingChildren = new ArrayList<>();
            for (LayoutElement child : element.children()) {
                if (child.declaration() != null && child.declaration().floating() != null) {
                    floatingChildren.add(child);
                }
            }
            // Sort by zIndex, then by declaration order
            floatingChildren.sort((e1, e2) -> {
                int zDiff = Integer.compare(e1.declaration().floating().zIndex(), e2.declaration().floating().zIndex());
                if (zDiff != 0) return zDiff;
                return Integer.compare(element.children().indexOf(e1), element.children().indexOf(e2));
            });
            for (LayoutElement floatingChild : floatingChildren) {
                renderElement(nvg, floatingChild);
            }

            if (clipping) {
                nvgRestore(nvg);
            }
        }
    }

    private void renderContainer(long nvg, LayoutElement element) {

        ElementDeclaration decl = element.declaration();
        if (decl == null) return;

        float x = element.getX();
        float y = element.getY();
        float w = element.getWidth();
        float h = element.getHeight();

        CornerRadius cr = decl.cornerRadius() != null ? decl.cornerRadius() : UIContext.DEFAULT_CORNER_RADIUS;

        // 1. Background
        if (decl.backgroundColor() != null && decl.backgroundColor().a() > 0) {
            try (MemoryStack stack = stackPush()) {
                nvgBeginPath(nvg);
                nvgRoundedRectVarying(nvg, x, y, w, h, cr.topLeft(), cr.topRight(), cr.bottomRight(), cr.bottomLeft());
                NVGColor color = NVGColor.malloc(stack);
                nvgRGBAf(decl.backgroundColor().r(), decl.backgroundColor().g(), decl.backgroundColor().b(), decl.backgroundColor().a(), color);
                nvgFillColor(nvg, color);
                nvgFill(nvg);
            }
        }

        // 2. Image
        if (decl.image() != null) {
            ImageElementConfig imageConfig = decl.image();
            Identifier imageId = imageConfig.imageIdentifier();
            Identifier atlasId = imageConfig.atlasIdentifier();
            Texture texture = ClientBase.getInstance().getTextureCache().getTexture(imageId, atlasId);
            if (texture != null) {
                int nvgImage = getOrCreateNvgImage(nvg, texture);
                if (nvgImage != 0) {
                    float sx = 0, sy = 0, sw = texture.getWidth(), sh = texture.getHeight();
                    if (texture instanceof Atlas atlas) {
                        Atlas.AtlasTexture info = atlas.getTextureInfo(imageId);
                        if (info != null) {
                            sx = info.x();
                            sy = info.y();
                            sw = info.size();
                            sh = info.size();
                        }
                    }

                    if (imageConfig.slice() != null) {
                        renderSliced(nvg, nvgImage, texture, imageConfig.slice(), sx, sy, sw, sh, x, y, w, h);
                    } else                     try (MemoryStack stack = stackPush()) {
                        NVGPaint paint = NVGPaint.malloc(stack);
                        float scaleX = w / sw;
                        float scaleY = h / sh;
                        nvgImagePattern(nvg, x - sx * scaleX, y - sy * scaleY, texture.getWidth() * scaleX, texture.getHeight() * scaleY, 0, nvgImage, 1.0f, paint);

                        nvgBeginPath(nvg);
                        nvgRoundedRectVarying(nvg, x, y, w, h, cr.topLeft(), cr.topRight(), cr.bottomRight(), cr.bottomLeft());
                        nvgFillPaint(nvg, paint);
                        nvgFill(nvg);
                    }
                }
            }
        }

        // 3. Borders
        if (decl.border() != null) {
            BorderElementConfig border = decl.border();
            BorderWidth bw = border.width();
            Color bc = border.color();

            try (MemoryStack stack = stackPush()) {
                NVGColor color = NVGColor.malloc(stack);
                nvgRGBAf(bc.r(), bc.g(), bc.b(), bc.a(), color);

                // If all border widths are equal, we can use a single stroke
                if (bw.left() == bw.right() && bw.left() == bw.top() && bw.left() == bw.bottom() && bw.left() > 0) {
                    float strokeWidth = bw.left();
                    nvgBeginPath(nvg);
                    // Inset the path by half the stroke width to make it an "inside" border
                    float inset = strokeWidth / 2f;
                    nvgRoundedRectVarying(nvg, x + inset, y + inset, w - strokeWidth, h - strokeWidth,
                            Math.max(0, cr.topLeft() - inset),
                            Math.max(0, cr.topRight() - inset),
                            Math.max(0, cr.bottomRight() - inset),
                            Math.max(0, cr.bottomLeft() - inset));
                    nvgStrokeColor(nvg, color);
                    nvgStrokeWidth(nvg, strokeWidth);
                    nvgStroke(nvg);
                } else {
                    // Non-uniform borders: Draw as individual rectangles
                    // Top
                    if (bw.top() > 0) {
                        nvgBeginPath(nvg);
                        nvgRect(nvg, x, y, w, bw.top());
                        nvgFillColor(nvg, color);
                        nvgFill(nvg);
                    }
                    // Bottom
                    if (bw.bottom() > 0) {
                        nvgBeginPath(nvg);
                        nvgRect(nvg, x, y + h - bw.bottom(), w, bw.bottom());
                        nvgFillColor(nvg, color);
                        nvgFill(nvg);
                    }
                    // Left
                    if (bw.left() > 0) {
                        nvgBeginPath(nvg);
                        nvgRect(nvg, x, y, bw.left(), h);
                        nvgFillColor(nvg, color);
                        nvgFill(nvg);
                    }
                    // Right
                    if (bw.right() > 0) {
                        nvgBeginPath(nvg);
                        nvgRect(nvg, x + w - bw.right(), y, bw.right(), h);
                        nvgFillColor(nvg, color);
                        nvgFill(nvg);
                    }
                }
            }
        }
    }

    // Draws the part of a texture at sx, sy over an element as its slices say. Each patch lies on whole pixels of the window and isn't
    // antialiased, or the ones next to each other would show a seam
    private void renderSliced(long nvg, int nvgImage, Texture texture, NineSlice slice, float sx, float sy, float sw, float sh, float x, float y, float w, float h) {
        float scale = getUIContext().getScale();
        nvgShapeAntiAlias(nvg, false);
        slice.forEachPatch(sw, sh, w, h, patch -> {
            float left = Math.round((x + patch.x()) * scale) / scale, top = Math.round((y + patch.y()) * scale) / scale;
            float width = Math.round((x + patch.x() + patch.width()) * scale) / scale - left, height = Math.round((y + patch.y() + patch.height()) * scale) / scale - top;
            if (width <= 0 || height <= 0) return;
            float scaleX = width / patch.sourceWidth(), scaleY = height / patch.sourceHeight();
            try (MemoryStack stack = stackPush()) {
                var paint = nvgImagePattern(nvg, left - (sx + patch.sourceX()) * scaleX, top - (sy + patch.sourceY()) * scaleY,
                        texture.getWidth() * scaleX, texture.getHeight() * scaleY, 0, nvgImage, 1, NVGPaint.malloc(stack));
                nvgBeginPath(nvg);
                nvgRect(nvg, left, top, width, height);
                nvgFillPaint(nvg, paint);
                nvgFill(nvg);
            }
        });
        nvgShapeAntiAlias(nvg, true);
    }

    private void renderText(long nvg, LayoutElement element) {
        TextElementConfig config = element.textConfig();
        if (config == null) return;

        try (MemoryStack stack = stackPush()) {
            nvgFontSize(nvg, config.fontSize());
            nvgTextLetterSpacing(nvg, config.letterSpacing());
            nvgTextLineHeight(nvg, config.lineHeight() > 0 ? config.lineHeight() / (float) config.fontSize() : 1.0f);

            if (config.fontIdentifier() != null) {
                ClientBase.getInstance().getFontRegistry().get(config.fontIdentifier()).getOrLoadFont(nvg);
                nvgFontFace(nvg, config.fontIdentifier().toString());
            }

            int align = NVG_ALIGN_TOP;
            align |= switch (config.textAlignment()) {
                case LEFT -> NVG_ALIGN_LEFT;
                case CENTER -> NVG_ALIGN_CENTER;
                case RIGHT -> NVG_ALIGN_RIGHT;
            };
            nvgTextAlign(nvg, align);

            // the selected part of selectable text, behind the text
            int[] selected = selectableIds.contains(element.id()) && config.textAlignment() == UI.TextAlignment.LEFT
                    ? getUIContext().getSelection().rangeIn(element.id(), element.text().length()) : null;
            if (selected != null) {
                NVGColor highlight = NVGColor.malloc(stack);
                nvgRGBAf(0.3f, 0.5f, 1f, 0.5f, highlight);
                nvgFillColor(nvg, highlight);
                new TextRows(nvg, element.text(), config, element.getX(), element.getY(), element.getWidth()).highlight(nvg, selected[0], selected[1]);
            }

            NVGColor color = NVGColor.malloc(stack);
            if (config.textColor() != null) {
                nvgRGBAf(config.textColor().r(), config.textColor().g(), config.textColor().b(), config.textColor().a(), color);
            } else {
                nvgRGBAf(1, 1, 1, 1, color); // Default white
            }
            nvgFillColor(nvg, color);

            float x = element.getX();
            if (config.wrapMode() == UI.TextWrapMode.NONE) {
                if (config.textAlignment() == UI.TextAlignment.CENTER) {
                    x += element.getWidth() / 2f;
                } else if (config.textAlignment() == UI.TextAlignment.RIGHT) {
                    x += element.getWidth();
                }
                nvgText(nvg, x, element.getY(), element.text());
            } else {
                nvgTextBox(nvg, x, element.getY(), element.getWidth(), element.text());
            }
        }
    }

    @Override
    public Vector2f measureText(String text, TextElementConfig config, float maxWidth) {
        long nvg = ClientBase.getInstance().getNvgContext();
        nvgFontSize(nvg, config.fontSize());
        nvgTextLetterSpacing(nvg, config.letterSpacing());
        nvgTextLineHeight(nvg, config.lineHeight() > 0 ? config.lineHeight() / (float) config.fontSize() : 1.0f);
        int align = NVG_ALIGN_TOP;
        align |= switch (config.textAlignment()) {
            case LEFT -> NVG_ALIGN_LEFT;
            case CENTER -> NVG_ALIGN_CENTER;
            case RIGHT -> NVG_ALIGN_RIGHT;
        };
        nvgTextAlign(nvg, align);
        if (config.fontIdentifier() != null) {
            ClientBase.getInstance().getFontRegistry().get(config.fontIdentifier()).getOrLoadFont(nvg);
            nvgFontFace(nvg, config.fontIdentifier().toString());
        }
        float[] bounds = new float[4];
        if (config.wrapMode() != UI.TextWrapMode.NONE) {
            nvgTextBoxBounds(nvg, 0, 0, maxWidth, text, bounds);
        } else {
            nvgTextBounds(nvg, 0, 0, text, bounds);
        }
        return new Vector2f(bounds[2] - bounds[0], bounds[3] - bounds[1]);
    }

    protected UIContext getUIContext() {
        return uiContext;
    }

    protected static String props(String... props) {
        return String.join(" ", props);
    }

}
