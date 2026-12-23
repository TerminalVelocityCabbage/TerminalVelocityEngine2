package com.terminalvelocitycabbage.templates.events;

import com.terminalvelocitycabbage.engine.TerminalVelocityEngine;
import com.terminalvelocitycabbage.engine.client.particle.ParticleEffect;
import com.terminalvelocitycabbage.engine.event.RegistryEvent;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Registry;

public class ParticleEffectRegistrationEvent extends RegistryEvent<ParticleEffect> {

    public static final Identifier EVENT = TerminalVelocityEngine.identifierOf("event", "particle_effect_registration");

    public ParticleEffectRegistrationEvent(Registry<ParticleEffect> registry) {
        super(EVENT, registry);
    }

    public Identifier registerEffect(String namespace, String name, ParticleEffect effect) {
        return register(new Identifier(namespace, "particle_effect", name), effect).getIdentifier();
    }
}
