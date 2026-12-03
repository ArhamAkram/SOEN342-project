package ats.domain;

import java.util.Objects;

/** "This service needs this many of that resource type" (B6). */
public record ResourceRequirement(ResourceType resourceType, int quantity) {
    public ResourceRequirement {
        Objects.requireNonNull(resourceType);
        if (quantity < 1) {
            throw new IllegalArgumentException("A requirement needs a quantity of at least 1");
        }
    }
}
