package com.terminalvelocitycabbage.engine.content;

// A number a content file can set: its default and its limits. whole ones only take integers
public record Property(float value, float min, float max, boolean whole) {}
