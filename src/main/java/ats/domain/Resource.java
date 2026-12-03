package ats.domain;

import java.util.Objects;

/** One bookable room or piece of equipment, e.g. "Procedure Room 1" (B6). */
public class Resource {
    private final String resourceId;
    private final String name;
    private final ResourceType type;

    public Resource(String resourceId, String name, ResourceType type) {
        this.resourceId = Objects.requireNonNull(resourceId);
        this.name = Objects.requireNonNull(name);
        this.type = Objects.requireNonNull(type);
        if (type.isRole()) {
            throw new IllegalArgumentException("A role has no individual resources");
        }
    }

    public String getResourceId() { return resourceId; }
    public String getName() { return name; }
    public ResourceType getType() { return type; }

    @Override
    public String toString() {
        return resourceId + " " + name;
    }
}
