package ats.domain;

import java.util.Objects;

/**
 * A kind of resource a service may need, e.g. "Procedure room" or "Assisting nurse" (B6).
 * Rooms and equipment have individual {@link Resource}s; a role has only a capacity,
 * because roles are not tied to specific personnel.
 */
public class ResourceType {
    private final String code;
    private final String name;
    private final ResourceKind kind;
    private final int capacity; // used for ROLE only: how many can be busy at the same time

    public ResourceType(String code, String name, ResourceKind kind, int capacity) {
        this.code = Objects.requireNonNull(code);
        this.name = Objects.requireNonNull(name);
        this.kind = Objects.requireNonNull(kind);
        if (kind == ResourceKind.ROLE && capacity < 1) {
            throw new IllegalArgumentException("A role needs a capacity of at least 1");
        }
        this.capacity = kind == ResourceKind.ROLE ? capacity : 0;
    }

    public String getCode() { return code; }
    public String getName() { return name; }
    public ResourceKind getKind() { return kind; }
    public int getCapacity() { return capacity; }
    public boolean isRole() { return kind == ResourceKind.ROLE; }

    @Override
    public String toString() {
        return name + " (" + kind + (isRole() ? ", capacity " + capacity : "") + ")";
    }
}
