package ats.registry;

import ats.domain.Resource;
import ats.domain.ResourceKind;
import ats.domain.ResourceRequirement;
import ats.domain.ResourceType;
import ats.domain.ServiceType;
import ats.persistence.ResourceCatalogMapper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * The clinic's predefined list of service types, resource types and resources (B6).
 * No use case creates or deletes them; they exist from start-up.
 */
public class ResourceCatalog {
    private final List<ResourceType> resourceTypes = new ArrayList<>();
    private final List<Resource> resources = new ArrayList<>();
    private final List<ServiceType> serviceTypes = new ArrayList<>();

    /** An in-memory catalog holding the clinic's standard list. */
    public ResourceCatalog() {
        loadStandardList();
    }

    /** A catalog stored in the database; the standard list is saved on first use. */
    public ResourceCatalog(ResourceCatalogMapper mapper) {
        if (mapper.isEmpty()) {
            loadStandardList();
            mapper.insertAll(resourceTypes, resources, serviceTypes);
        } else {
            resourceTypes.addAll(mapper.findResourceTypes());
            resources.addAll(mapper.findResources(resourceTypes));
            serviceTypes.addAll(mapper.findServiceTypes(resourceTypes));
        }
    }

    private void loadStandardList() {
        ResourceType procedureRoom = new ResourceType("PROC-ROOM", "Procedure room", ResourceKind.ROOM, 0);
        ResourceType ecg = new ResourceType("ECG", "ECG machine", ResourceKind.EQUIPMENT, 0);
        ResourceType ultrasound = new ResourceType("ULTRASOUND", "Ultrasound machine", ResourceKind.EQUIPMENT, 0);
        ResourceType nurse = new ResourceType("NURSE", "Assisting nurse", ResourceKind.ROLE, 2);
        resourceTypes.addAll(List.of(procedureRoom, ecg, ultrasound, nurse));

        resources.add(new Resource("RES-01", "Procedure Room 1", procedureRoom));
        resources.add(new Resource("RES-02", "Procedure Room 2", procedureRoom));
        resources.add(new Resource("RES-03", "ECG machine #1", ecg));
        resources.add(new Resource("RES-04", "Ultrasound machine #1", ultrasound));

        serviceTypes.add(ServiceType.GENERAL_CONSULTATION);
        serviceTypes.add(new ServiceType("ECG", "Electrocardiogram",
                List.of(new ResourceRequirement(ecg, 1))));
        serviceTypes.add(new ServiceType("ULTRASOUND", "Ultrasound examination",
                List.of(new ResourceRequirement(ultrasound, 1))));
        serviceTypes.add(new ServiceType("MINOR-PROC", "Minor procedure",
                List.of(new ResourceRequirement(procedureRoom, 1), new ResourceRequirement(nurse, 1))));
    }

    public Optional<ServiceType> findServiceType(String code) {
        return serviceTypes.stream().filter(s -> s.getCode().equalsIgnoreCase(code.trim())).findFirst();
    }

    public List<Resource> resourcesOfType(ResourceType type) {
        return resources.stream().filter(r -> r.getType() == type).toList();
    }

    public Optional<Resource> findResource(String resourceId) {
        return resources.stream().filter(r -> r.getResourceId().equalsIgnoreCase(resourceId.trim())).findFirst();
    }

    public Optional<ResourceType> findResourceType(String code) {
        return resourceTypes.stream().filter(t -> t.getCode().equalsIgnoreCase(code.trim())).findFirst();
    }

    public List<ServiceType> serviceTypes() { return Collections.unmodifiableList(serviceTypes); }
    public List<ResourceType> resourceTypes() { return Collections.unmodifiableList(resourceTypes); }
    public List<Resource> resources() { return Collections.unmodifiableList(resources); }
}
