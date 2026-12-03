package ats.registry;

import ats.domain.Appointment;
import ats.domain.Resource;
import ats.domain.ResourceAllocation;
import ats.domain.ResourceRequirement;
import ats.domain.ResourceType;
import ats.domain.ServiceType;
import ats.domain.TimeSlot;
import ats.persistence.ResourceAllocationMapper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Store of resource allocations and expert on whether a resource is free (B6).
 * It guarantees that no room or piece of equipment is held by two overlapping
 * appointments and that a role is never used beyond its capacity.
 */
public class ResourceSchedule {
    private final ResourceCatalog catalog;
    private final ResourceAllocationMapper mapper;
    private final List<ResourceAllocation> allocations = new ArrayList<>();

    public ResourceSchedule(ResourceCatalog catalog) {
        this.catalog = catalog;
        this.mapper = null;
    }

    public ResourceSchedule(ResourceCatalog catalog, ResourceAllocationMapper mapper, AppointmentBook appointments) {
        this.catalog = catalog;
        this.mapper = Objects.requireNonNull(mapper);
        Map<String, Appointment> appointmentsById = new HashMap<>();
        appointments.all().forEach(a -> appointmentsById.put(a.getAppointmentId(), a));
        Map<String, ResourceType> typesByCode = new HashMap<>();
        catalog.resourceTypes().forEach(t -> typesByCode.put(t.getCode(), t));
        Map<String, Resource> resourcesById = new HashMap<>();
        catalog.resources().forEach(r -> resourcesById.put(r.getResourceId(), r));
        allocations.addAll(mapper.findAll(appointmentsById, typesByCode, resourcesById));
    }

    /** True if everything the service needs is free for the whole of the slot. */
    public boolean canAllocate(ServiceType service, TimeSlot slot) {
        for (ResourceRequirement requirement : service.getRequirements()) {
            if (available(requirement.resourceType(), slot) < requirement.quantity()) {
                return false;
            }
        }
        return true;
    }

    /** The name of the first required resource type that is not free, if any. */
    public Optional<ResourceType> firstUnavailable(ServiceType service, TimeSlot slot) {
        return service.getRequirements().stream()
                .filter(r -> available(r.resourceType(), slot) < r.quantity())
                .map(ResourceRequirement::resourceType)
                .findFirst();
    }

    /** Allocates what the appointment's service needs for its slot. Called when it is confirmed. */
    public List<ResourceAllocation> allocate(Appointment appointment) {
        ServiceType service = appointment.getServiceType();
        TimeSlot slot = appointment.getRequestedSlot();
        if (!canAllocate(service, slot)) {
            throw new IllegalStateException("A resource needed for " + service.getName() + " is not free");
        }
        List<ResourceAllocation> created = new ArrayList<>();
        for (ResourceRequirement requirement : service.getRequirements()) {
            ResourceType type = requirement.resourceType();
            if (type.isRole()) {
                created.add(new ResourceAllocation(appointment, type, null, requirement.quantity()));
            } else {
                freeResources(type, slot).stream()
                        .limit(requirement.quantity())
                        .forEach(resource -> created.add(new ResourceAllocation(appointment, type, resource, 1)));
            }
        }
        for (ResourceAllocation allocation : created) {
            if (mapper != null) {
                mapper.insert(allocation);
            }
            allocations.add(allocation);
        }
        return created;
    }

    /** Releases everything the appointment holds. Called when it is cancelled. */
    public void release(Appointment appointment) {
        if (allocations.removeIf(a -> a.getAppointment() == appointment) && mapper != null) {
            mapper.deleteFor(appointment);
        }
    }

    public List<ResourceAllocation> forAppointment(Appointment appointment) {
        return allocations.stream().filter(a -> a.getAppointment() == appointment).toList();
    }

    public List<ResourceAllocation> all() {
        return Collections.unmodifiableList(allocations);
    }

    private int available(ResourceType type, TimeSlot slot) {
        if (!type.isRole()) {
            return freeResources(type, slot).size();
        }
        int busy = allocations.stream()
                .filter(a -> a.getResourceType() == type && a.getSlot().overlaps(slot))
                .mapToInt(ResourceAllocation::getQuantity)
                .sum();
        return type.getCapacity() - busy;
    }

    private List<Resource> freeResources(ResourceType type, TimeSlot slot) {
        return catalog.resourcesOfType(type).stream()
                .filter(resource -> allocations.stream()
                        .noneMatch(a -> a.getResource() == resource && a.getSlot().overlaps(slot)))
                .toList();
    }
}
