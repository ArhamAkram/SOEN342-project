package ats.persistence;

import ats.domain.Resource;
import ats.domain.ResourceKind;
import ats.domain.ResourceRequirement;
import ats.domain.ResourceType;
import ats.domain.ServiceType;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Maps the predefined resource types, resources and service types to and from SQLite rows. */
public final class ResourceCatalogMapper {
    private final Database database;

    public ResourceCatalogMapper(Database database) {
        this.database = Objects.requireNonNull(database);
    }

    /** True on a new database, before the standard list has been saved. */
    public boolean isEmpty() {
        try (Connection connection = database.openConnection();
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT COUNT(*) FROM service_types")) {
            return !rows.next() || rows.getInt(1) == 0;
        } catch (SQLException e) {
            throw new PersistenceException("Cannot read the service types from SQLite", e);
        }
    }

    public void insertAll(List<ResourceType> resourceTypes, List<Resource> resources, List<ServiceType> serviceTypes) {
        try (Connection connection = database.openConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO resource_types(type_code, name, kind, capacity) VALUES(?, ?, ?, ?)")) {
                for (ResourceType type : resourceTypes) {
                    statement.setString(1, type.getCode());
                    statement.setString(2, type.getName());
                    statement.setString(3, type.getKind().name());
                    statement.setInt(4, type.getCapacity());
                    statement.executeUpdate();
                }
            }
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO resources(resource_id, name, type_code) VALUES(?, ?, ?)")) {
                for (Resource resource : resources) {
                    statement.setString(1, resource.getResourceId());
                    statement.setString(2, resource.getName());
                    statement.setString(3, resource.getType().getCode());
                    statement.executeUpdate();
                }
            }
            try (PreparedStatement service = connection.prepareStatement(
                    "INSERT INTO service_types(service_code, name) VALUES(?, ?)");
                 PreparedStatement requirement = connection.prepareStatement(
                         "INSERT INTO resource_requirements(service_code, type_code, quantity) VALUES(?, ?, ?)")) {
                for (ServiceType type : serviceTypes) {
                    service.setString(1, type.getCode());
                    service.setString(2, type.getName());
                    service.executeUpdate();
                    for (ResourceRequirement needed : type.getRequirements()) {
                        requirement.setString(1, type.getCode());
                        requirement.setString(2, needed.resourceType().getCode());
                        requirement.setInt(3, needed.quantity());
                        requirement.executeUpdate();
                    }
                }
            }
            connection.commit();
        } catch (SQLException e) {
            throw new PersistenceException("Cannot save the resource catalog to SQLite", e);
        }
    }

    public List<ResourceType> findResourceTypes() {
        String sql = "SELECT type_code, name, kind, capacity FROM resource_types ORDER BY type_code";
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            List<ResourceType> types = new ArrayList<>();
            while (rows.next()) {
                types.add(new ResourceType(rows.getString("type_code"), rows.getString("name"),
                        ResourceKind.valueOf(rows.getString("kind")), rows.getInt("capacity")));
            }
            return types;
        } catch (SQLException e) {
            throw new PersistenceException("Cannot load resource types from SQLite", e);
        }
    }

    public List<Resource> findResources(List<ResourceType> resourceTypes) {
        Map<String, ResourceType> typesByCode = byCode(resourceTypes);
        String sql = "SELECT resource_id, name, type_code FROM resources ORDER BY resource_id";
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            List<Resource> resources = new ArrayList<>();
            while (rows.next()) {
                resources.add(new Resource(rows.getString("resource_id"), rows.getString("name"),
                        require(typesByCode, rows.getString("type_code"))));
            }
            return resources;
        } catch (SQLException e) {
            throw new PersistenceException("Cannot load resources from SQLite", e);
        }
    }

    public List<ServiceType> findServiceTypes(List<ResourceType> resourceTypes) {
        Map<String, ResourceType> typesByCode = byCode(resourceTypes);
        Map<String, List<ResourceRequirement>> requirements = new LinkedHashMap<>();
        Map<String, String> names = new LinkedHashMap<>();
        String sql = """
                SELECT s.service_code, s.name, r.type_code, r.quantity
                FROM service_types s
                LEFT JOIN resource_requirements r ON r.service_code = s.service_code
                ORDER BY s.service_code, r.type_code
                """;
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                String code = rows.getString("service_code");
                names.put(code, rows.getString("name"));
                List<ResourceRequirement> needed = requirements.computeIfAbsent(code, c -> new ArrayList<>());
                String typeCode = rows.getString("type_code");
                if (typeCode != null) {
                    needed.add(new ResourceRequirement(require(typesByCode, typeCode), rows.getInt("quantity")));
                }
            }
        } catch (SQLException e) {
            throw new PersistenceException("Cannot load service types from SQLite", e);
        }
        List<ServiceType> services = new ArrayList<>();
        for (Map.Entry<String, String> entry : names.entrySet()) {
            String code = entry.getKey();
            // The default service is one shared object, so appointments made before and after a restart agree.
            boolean isDefault = code.equals(ServiceType.GENERAL_CONSULTATION.getCode()) && requirements.get(code).isEmpty();
            services.add(isDefault
                    ? ServiceType.GENERAL_CONSULTATION
                    : new ServiceType(code, entry.getValue(), requirements.get(code)));
        }
        return services;
    }

    private static Map<String, ResourceType> byCode(List<ResourceType> resourceTypes) {
        Map<String, ResourceType> typesByCode = new LinkedHashMap<>();
        for (ResourceType type : resourceTypes) {
            typesByCode.put(type.getCode(), type);
        }
        return typesByCode;
    }

    private static ResourceType require(Map<String, ResourceType> typesByCode, String code) {
        ResourceType type = typesByCode.get(code);
        if (type == null) {
            throw new PersistenceException("No resource type " + code + " in the persisted catalog",
                    new IllegalStateException("Resource type not found"));
        }
        return type;
    }
}
