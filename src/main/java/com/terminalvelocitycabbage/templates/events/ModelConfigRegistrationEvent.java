package com.terminalvelocitycabbage.templates.events;

import com.terminalvelocitycabbage.engine.TerminalVelocityEngine;
import com.terminalvelocitycabbage.engine.client.renderer.elements.VertexFormat;
import com.terminalvelocitycabbage.engine.client.renderer.model.Mesh;
import com.terminalvelocitycabbage.engine.client.renderer.model.MeshTexturePair;
import com.terminalvelocitycabbage.engine.client.renderer.model.ModelConfig;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.TVModel;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.TVModelDataMesh;
import com.terminalvelocitycabbage.engine.event.RegistryEvent;
import com.terminalvelocitycabbage.engine.filesystem.resources.ResourceCategory;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Registry;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ModelConfigRegistrationEvent extends RegistryEvent<ModelConfig> {

    public static final Identifier EVENT = TerminalVelocityEngine.identifierOf("event", "model_config_registration");

    private final Registry<Mesh> meshRegistry;

    public ModelConfigRegistrationEvent(Registry<ModelConfig> modelConfigRegistry, Registry<Mesh> meshRegistry) {
        super(EVENT, modelConfigRegistry);
        this.meshRegistry = meshRegistry;
    }

    public Identifier registerModel(String namespace, String modelName, Identifier meshIdentifier, Identifier textureIdentifier) {
        return registerModel(namespace, modelName, List.of(new MeshTexturePair(meshIdentifier, textureIdentifier)));
    }

    public Identifier registerModel(String namespace, String modelName, List<MeshTexturePair> meshTexturePairs) {
        return register(new Identifier(namespace, "model", modelName), new ModelConfig(meshTexturePairs)).getIdentifier();
    }

    public Identifier registerTVModel(String namespace, String modelName, VertexFormat meshFormat) {
        var identifier = ResourceCategory.MODEL.identifierOf(namespace, modelName);
        registerTVModel(namespace, TVModel.of(identifier), meshFormat);
        return identifier;
    }

    /** Registers a model that was read already */
    public void registerTVModel(String namespace, TVModel model, VertexFormat meshFormat) {
        // Register meshes for each layer, shared by the variants that hide no bones and one set per variant that does
        Set<Identifier> registered = new HashSet<>();
        for (String variantName : model.variants().keySet()) {
            var excluded = model.variants().get(variantName).excludedBones();
            for (String layer : model.metadata().textureLayers().keySet()) {
                Identifier meshId = TVModel.meshIdentifier(namespace, model, variantName, layer);
                if (registered.add(meshId)) meshRegistry.register(meshId, new Mesh(meshFormat, new TVModelDataMesh(model, layer, excluded)));
            }
        }
        // Register model config for each variant
        for (String variantName : model.variants().keySet()) {
            Identifier modelId = new Identifier(namespace, "model_variant", model.metadata().name() + "_" + variantName);
            register(modelId, TVModel.configOf(namespace, model, variantName));
        }
    }

    public Identifier variantIdentifier(String namespace, String model, String variant) {
        return new Identifier(namespace, "model_variant", model + "_" + variant);
    }
}
