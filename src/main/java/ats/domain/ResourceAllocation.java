package ats.domain;

import java.util.Objects;

/**
 * What a confirmed appointment holds for the time of its slot (B6): one specific
 * room or piece of equipment, or a quantity of a role's capacity.
 */
public class ResourceAllocation {
    private final Appointment appointment;
    private final ResourceType resourceType;
    private final Resource resource; // null for a role
    private final int quantity;

    public ResourceAllocation(Appointment appointment, ResourceType resourceType, Resource resource, int quantity) {
        this.appointment = Objects.requireNonNull(appointment);
        this.resourceType = Objects.requireNonNull(resourceType);
        if (resourceType.isRole() != (resource == null)) {
            throw new IllegalArgumentException("A role allocation names no resource; any other allocation names one");
        }
        if (resource != null && resource.getType() != resourceType) {
            throw new IllegalArgumentException("Resource " + resource + " is not a " + resourceType.getName());
        }
        if (quantity < 1) {
            throw new IllegalArgumentException("An allocation needs a quantity of at least 1");
        }
        this.resource = resource;
        this.quantity = quantity;
    }

    public Appointment getAppointment() { return appointment; }
    public ResourceType getResourceType() { return resourceType; }
    public Resource getResource() { return resource; }
    public int getQuantity() { return quantity; }

    /** The allocation lasts exactly as long as the appointment's slot. */
    public TimeSlot getSlot() { return appointment.getRequestedSlot(); }

    @Override
    public String toString() {
        return (resource != null ? resource.getName() : quantity + " x " + resourceType.getName())
                + " for " + appointment.getAppointmentId();
    }
}
