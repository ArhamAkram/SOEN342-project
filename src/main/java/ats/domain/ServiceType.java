package ats.domain;

import java.util.List;
import java.util.Objects;

/** A kind of service an appointment is for, with the resources it needs (B6). */
public class ServiceType {
    /** The default service: an ordinary consultation that needs no shared resource. */
    public static final ServiceType GENERAL_CONSULTATION =
            new ServiceType("CONSULT", "General consultation", List.of());

    private final String code;
    private final String name;
    private final List<ResourceRequirement> requirements;

    public ServiceType(String code, String name, List<ResourceRequirement> requirements) {
        this.code = Objects.requireNonNull(code);
        this.name = Objects.requireNonNull(name);
        this.requirements = List.copyOf(requirements);
    }

    public String getCode() { return code; }
    public String getName() { return name; }
    public List<ResourceRequirement> getRequirements() { return requirements; }

    @Override
    public String toString() {
        return code + " " + name;
    }
}
