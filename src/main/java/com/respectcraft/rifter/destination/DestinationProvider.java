package com.respectcraft.rifter.destination;

import java.util.Collection;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Source of destination descriptions (Dimension Rifter Phase 1). The {@link DestinationRegistry} asks providers in
 * registration order. Built in: the datapack provider ({@code rifter_destination} JSON) and the procedural provider
 * (signatures from {@code PRC} codes). Future providers (WorldForge exports, event or temporary destinations) register
 * with {@link DestinationRegistry#registerProvider} from the mod constructor. Providers only describe; they never create
 * worlds and must be cheap and side-effect free (called on the server thread).
 */
public interface DestinationProvider {
    ResourceLocation id();

    /** Destinations that exist without being found first (listed in the journal per their discovery rule). */
    Collection<RifterDestination> listed();

    Optional<RifterDestination> byId(ResourceLocation id);

    /** Destination for a normalized code (see {@link DestinationCodes}). */
    Optional<RifterDestination> byCode(String normalizedCode);
}
