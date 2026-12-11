package com.terminalvelocitycabbage.engine.registry;

import com.terminalvelocitycabbage.engine.debug.Log;

import java.util.Objects;

/**
 * A class which represents an identifier to a registered resource on the virtual filesystem
 */
public record Identifier(
		String namespace,   //The source or origin of this element (tve/minecraft/etc)
		String type,        //The type of this element (font/model/animation/etc)
		String name         //The actual name of this element (horse/arial/etc)
) {
	
	/**
	 * @param identifierString The string in format namespace:path to convert to an Identifier
	 * @return an identifier with the same format
	 */
	public static Identifier fromString(String identifierString) {
		if (!isValid(identifierString)) Log.error("Tried to parse invalid identifier string: " + identifierString);
		var split = identifierString.split(":");
		return new Identifier(split[0], split[1], split[2]);
	}

    /**
     * @param identifierString The string in format namespace:path to convert to an Identifier
     * @param defaultType The default type to use if the identifier string only has two parts
     * @return an identifier with the same format
     */
    public static Identifier fromString(String identifierString, String defaultType) {
        var split = identifierString.split(":");
        if (split.length == 2) return new Identifier(split[0], defaultType, split[1]);
        return fromString(identifierString);
    }

    /**
     * @param identifierString The identifier string to check for validity
     * @return true if the identifier string is valid, false otherwise
     */
	public static boolean isValid(String identifierString) {
        var split = identifierString.split(":");
		if (split.length != 3) return false;
		if (split[0].isEmpty() || split[1].isEmpty() || split[2].isEmpty()) return false;
		return true;
	}

	@Override
	public String toString() {
		return namespace + ':' + type + ":" + name;
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) return true; // lookups usually pass the registered instance itself
		if (o instanceof Identifier(String namespace1, String type1, String name1)) {
			return Objects.equals(namespace(), namespace1) && Objects.equals(type(), type1) && Objects.equals(name(), name1);
		}
		return false;
	}

	@Override
	public int hashCode() {
		// Same value as Objects.hash(namespace, type, name) without its varargs array; String caches its own hash, so this is
		// allocation free on hot map lookups (texture layers per meshed face)
		return 31 * (31 * (31 + Objects.hashCode(namespace)) + Objects.hashCode(type)) + Objects.hashCode(name);
	}
}
