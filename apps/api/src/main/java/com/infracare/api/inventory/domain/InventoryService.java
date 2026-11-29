package com.infracare.api.inventory.domain;

import com.infracare.api.audit.domain.AuditService;
import com.infracare.api.common.domain.DomainException;
import com.infracare.api.common.domain.InfraCareProperties;
import com.infracare.api.inventory.persistence.AssetEntity;
import com.infracare.api.inventory.persistence.AssetRepository;
import com.infracare.api.inventory.persistence.CustomerEntity;
import com.infracare.api.inventory.persistence.CustomerRepository;
import com.infracare.api.inventory.persistence.ServiceDependencyEntity;
import com.infracare.api.inventory.persistence.ServiceDependencyRepository;
import com.infracare.api.inventory.persistence.ServiceEntity;
import com.infracare.api.inventory.persistence.ServiceRepository;
import com.infracare.api.inventory.persistence.SloTargetEntity;
import com.infracare.api.inventory.persistence.SloTargetRepository;
import com.infracare.contracts.ActorType;
import com.infracare.contracts.Criticality;
import com.infracare.contracts.CustomerKind;
import com.infracare.contracts.CustomerStatus;
import com.infracare.contracts.HealthCheckType;
import com.infracare.contracts.ServiceType;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryService {

    private final CustomerRepository customerRepository;
    private final AssetRepository assetRepository;
    private final ServiceRepository serviceRepository;
    private final ServiceDependencyRepository dependencyRepository;
    private final SloTargetRepository sloTargetRepository;
    private final AuditService auditService;
    private final InfraCareProperties properties;
    private final Clock clock;

    public InventoryService(
            CustomerRepository customerRepository,
            AssetRepository assetRepository,
            ServiceRepository serviceRepository,
            ServiceDependencyRepository dependencyRepository,
            SloTargetRepository sloTargetRepository,
            AuditService auditService,
            InfraCareProperties properties,
            Clock clock) {
        this.customerRepository = customerRepository;
        this.assetRepository = assetRepository;
        this.serviceRepository = serviceRepository;
        this.dependencyRepository = dependencyRepository;
        this.sloTargetRepository = sloTargetRepository;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<CustomerEntity> listCustomers(Pageable pageable) {
        return customerRepository.findAll(pageable);
    }

    @Transactional(readOnly = true)
    public List<CustomerEntity> allCustomers() {
        return customerRepository.findAll();
    }

    @Transactional(readOnly = true)
    public CustomerEntity requireCustomer(UUID id) {
        return customerRepository
                .findById(id)
                .orElseThrow(
                        () ->
                                new DomainException(
                                        HttpStatus.NOT_FOUND,
                                        "CUSTOMER_NOT_FOUND",
                                        "Customer not found: " + id));
    }

    @Transactional(readOnly = true)
    public Optional<CustomerEntity> findCustomerByKey(String customerKey) {
        if (customerKey == null || customerKey.isBlank()) {
            return Optional.empty();
        }
        return customerRepository.findByCustomerKeyIgnoreCase(customerKey.trim());
    }

    @Transactional
    public CustomerEntity createCustomer(
            String customerKey,
            String name,
            String description,
            CustomerKind kind,
            boolean sampleData,
            String actorUsername) {
        String cleanKey = customerKey.trim().toLowerCase(Locale.ROOT);
        if (customerRepository.findByCustomerKeyIgnoreCase(cleanKey).isPresent()) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "CUSTOMER_KEY_EXISTS",
                    "Customer key already exists: " + cleanKey);
        }
        Instant now = clock.instant();
        CustomerEntity entity =
                new CustomerEntity(
                        UUID.randomUUID(),
                        cleanKey,
                        name.trim(),
                        description,
                        kind,
                        CustomerStatus.ACTIVE,
                        sampleData,
                        now);
        CustomerEntity saved = customerRepository.save(entity);
        auditService.record(
                ActorType.USER,
                actorUsername,
                "CUSTOMER_CREATED",
                "CUSTOMER",
                saved.getId().toString(),
                null,
                Map.of("customerKey", saved.getCustomerKey(), "name", saved.getName()));
        return saved;
    }

    @Transactional
    public CustomerEntity updateCustomer(
            UUID id, String name, String description, CustomerStatus status, String actorUsername) {
        CustomerEntity entity = requireCustomer(id);
        if (name != null && !name.isBlank()) {
            entity.setName(name.trim());
        }
        if (description != null) {
            entity.setDescription(description);
        }
        if (status != null) {
            entity.setStatus(status);
        }
        entity.setUpdatedAt(clock.instant());
        CustomerEntity saved = customerRepository.save(entity);
        auditService.record(
                ActorType.USER,
                actorUsername,
                "CUSTOMER_UPDATED",
                "CUSTOMER",
                saved.getId().toString(),
                null,
                Map.of("customerKey", saved.getCustomerKey(), "status", saved.getStatus().name()));
        return saved;
    }

    @Transactional(readOnly = true)
    public List<AssetEntity> listAssetsForCustomer(UUID customerId) {
        requireCustomer(customerId);
        return assetRepository.findByCustomerIdOrderByNameAsc(customerId);
    }

    @Transactional(readOnly = true)
    public Page<ServiceEntity> listServices(
            UUID customerId, ServiceType serviceType, Pageable pageable) {
        Specification<ServiceEntity> spec =
                (root, query, cb) -> {
                    List<jakarta.persistence.criteria.Predicate> preds = new ArrayList<>();
                    if (customerId != null) {
                        preds.add(cb.equal(root.get("customerId"), customerId));
                    }
                    if (serviceType != null) {
                        preds.add(cb.equal(root.get("serviceType"), serviceType));
                    }
                    return cb.and(preds.toArray(jakarta.persistence.criteria.Predicate[]::new));
                };
        return serviceRepository.findAll(spec, pageable);
    }

    @Transactional(readOnly = true)
    public List<ServiceEntity> listServicesForCustomer(UUID customerId) {
        requireCustomer(customerId);
        return serviceRepository.findByCustomerIdOrderByNameAsc(customerId);
    }

    @Transactional(readOnly = true)
    public List<ServiceEntity> allServices() {
        return serviceRepository.findAll();
    }

    @Transactional(readOnly = true)
    public ServiceEntity requireService(UUID id) {
        return serviceRepository
                .findById(id)
                .orElseThrow(
                        () ->
                                new DomainException(
                                        HttpStatus.NOT_FOUND,
                                        "SERVICE_NOT_FOUND",
                                        "Service not found: " + id));
    }

    @Transactional(readOnly = true)
    public Optional<ServiceEntity> findServiceByCustomerAndKey(UUID customerId, String serviceKey) {
        if (customerId == null || serviceKey == null || serviceKey.isBlank()) {
            return Optional.empty();
        }
        return serviceRepository.findByCustomerIdAndServiceKeyIgnoreCase(
                customerId, serviceKey.trim());
    }

    @Transactional(readOnly = true)
    public Optional<ServiceEntity> findServiceByKey(String serviceKey) {
        if (serviceKey == null || serviceKey.isBlank()) {
            return Optional.empty();
        }
        return serviceRepository.findByServiceKeyIgnoreCase(serviceKey.trim());
    }

    @Transactional
    public ServiceEntity createService(
            UUID customerId,
            UUID assetId,
            String serviceKey,
            String name,
            ServiceType serviceType,
            String environment,
            String endpoint,
            HealthCheckType healthCheckType,
            String healthCheckTarget,
            String containerRef,
            Criticality criticality,
            String ownerTeam,
            List<String> tags,
            String description,
            String actorUsername) {
        requireCustomer(customerId);
        String cleanKey = serviceKey.trim().toLowerCase(Locale.ROOT);
        if (serviceRepository
                .findByCustomerIdAndServiceKeyIgnoreCase(customerId, cleanKey)
                .isPresent()) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "SERVICE_KEY_EXISTS",
                    "Service key already exists for customer: " + cleanKey);
        }
        validateHealthCheckTarget(healthCheckType, healthCheckTarget);
        Instant now = clock.instant();
        ServiceEntity entity =
                new ServiceEntity(
                        UUID.randomUUID(),
                        customerId,
                        assetId,
                        cleanKey,
                        name.trim(),
                        serviceType,
                        environment.trim(),
                        endpoint,
                        healthCheckType,
                        healthCheckTarget,
                        containerRef,
                        criticality,
                        ownerTeam,
                        tags,
                        description,
                        "ACTIVE",
                        now);
        ServiceEntity saved = serviceRepository.save(entity);
        auditService.record(
                ActorType.USER,
                actorUsername,
                "SERVICE_CREATED",
                "SERVICE",
                saved.getId().toString(),
                null,
                Map.of("serviceKey", saved.getServiceKey(), "customerId", customerId.toString()));
        return saved;
    }

    @Transactional
    public ServiceEntity updateService(
            UUID id,
            String name,
            String endpoint,
            HealthCheckType healthCheckType,
            String healthCheckTarget,
            Criticality criticality,
            String ownerTeam,
            List<String> tags,
            String description,
            String status,
            String actorUsername) {
        ServiceEntity entity = requireService(id);
        HealthCheckType effectiveType =
                healthCheckType != null ? healthCheckType : entity.getHealthCheckType();
        String effectiveTarget =
                healthCheckTarget != null ? healthCheckTarget : entity.getHealthCheckTarget();
        validateHealthCheckTarget(effectiveType, effectiveTarget);

        if (name != null && !name.isBlank()) {
            entity.setName(name.trim());
        }
        if (endpoint != null) {
            entity.setEndpoint(endpoint);
        }
        if (healthCheckType != null) {
            entity.setHealthCheckType(healthCheckType);
        }
        if (healthCheckTarget != null) {
            entity.setHealthCheckTarget(healthCheckTarget);
        }
        if (criticality != null) {
            entity.setCriticality(criticality);
        }
        if (ownerTeam != null) {
            entity.setOwnerTeam(ownerTeam);
        }
        if (tags != null) {
            entity.setTags(tags);
        }
        if (description != null) {
            entity.setDescription(description);
        }
        if (status != null && !status.isBlank()) {
            entity.setStatus(status.trim());
        }
        entity.setUpdatedAt(clock.instant());
        ServiceEntity saved = serviceRepository.save(entity);
        auditService.record(
                ActorType.USER,
                actorUsername,
                "SERVICE_UPDATED",
                "SERVICE",
                saved.getId().toString(),
                null,
                Map.of("serviceKey", saved.getServiceKey()));
        return saved;
    }

    @Transactional(readOnly = true)
    public DependencyGraph getDependencies(UUID serviceId) {
        requireService(serviceId);
        List<UUID> upstreamIds =
                dependencyRepository.findByIdServiceId(serviceId).stream()
                        .map(d -> d.getId().getDependsOnServiceId())
                        .toList();
        List<UUID> downstreamIds =
                dependencyRepository.findByIdDependsOnServiceId(serviceId).stream()
                        .map(d -> d.getId().getServiceId())
                        .toList();
        List<ServiceEntity> upstream =
                upstreamIds.isEmpty() ? List.of() : serviceRepository.findAllById(upstreamIds);
        List<ServiceEntity> downstream =
                downstreamIds.isEmpty() ? List.of() : serviceRepository.findAllById(downstreamIds);
        return new DependencyGraph(upstream, downstream);
    }

    @Transactional
    public DependencyGraph replaceDependencies(
            UUID serviceId, List<UUID> dependsOnServiceIds, String actorUsername) {
        requireService(serviceId);
        List<UUID> targets =
                dependsOnServiceIds == null
                        ? List.of()
                        : dependsOnServiceIds.stream().distinct().toList();
        for (UUID targetId : targets) {
            if (serviceId.equals(targetId)) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "DEPENDENCY_CYCLE",
                        "A service cannot depend on itself.");
            }
            requireService(targetId);
        }

        // Build adjacency map for cycle check: node -> dependsOn
        Map<UUID, Set<UUID>> graph = new HashMap<>();
        for (ServiceDependencyEntity dep : dependencyRepository.findAll()) {
            graph.computeIfAbsent(dep.getId().getServiceId(), k -> new HashSet<>())
                    .add(dep.getId().getDependsOnServiceId());
        }
        graph.put(serviceId, new HashSet<>(targets));

        // If any target can reach serviceId, adding serviceId -> target creates a cycle
        for (UUID target : targets) {
            if (canReach(graph, target, serviceId)) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "DEPENDENCY_CYCLE",
                        "Dependency cycle detected involving service " + target);
            }
        }

        dependencyRepository.deleteAllByServiceId(serviceId);
        dependencyRepository.flush();
        for (UUID targetId : targets) {
            dependencyRepository.save(new ServiceDependencyEntity(serviceId, targetId));
        }

        auditService.record(
                ActorType.USER,
                actorUsername,
                "SERVICE_DEPENDENCIES_UPDATED",
                "SERVICE",
                serviceId.toString(),
                null,
                Map.of("dependsOnCount", targets.size()));
        return getDependencies(serviceId);
    }

    @Transactional(readOnly = true)
    public List<UUID> findTransitiveUpstreamIds(UUID serviceId) {
        Map<UUID, List<UUID>> adj = new HashMap<>();
        for (ServiceDependencyEntity dep : dependencyRepository.findAll()) {
            adj.computeIfAbsent(dep.getId().getServiceId(), k -> new ArrayList<>())
                    .add(dep.getId().getDependsOnServiceId());
        }
        Set<UUID> visited = new LinkedHashSet<>();
        ArrayDeque<UUID> queue = new ArrayDeque<>(adj.getOrDefault(serviceId, List.of()));
        while (!queue.isEmpty()) {
            UUID curr = queue.poll();
            if (visited.add(curr)) {
                for (UUID next : adj.getOrDefault(curr, List.of())) {
                    if (!visited.contains(next)) {
                        queue.add(next);
                    }
                }
            }
        }
        return new ArrayList<>(visited);
    }

    @Transactional(readOnly = true)
    public List<UUID> findTransitiveDownstreamIds(UUID upstreamServiceId) {
        Map<UUID, List<UUID>> rev = new HashMap<>();
        for (ServiceDependencyEntity dep : dependencyRepository.findAll()) {
            rev.computeIfAbsent(dep.getId().getDependsOnServiceId(), k -> new ArrayList<>())
                    .add(dep.getId().getServiceId());
        }
        Set<UUID> visited = new LinkedHashSet<>();
        ArrayDeque<UUID> queue = new ArrayDeque<>(rev.getOrDefault(upstreamServiceId, List.of()));
        while (!queue.isEmpty()) {
            UUID curr = queue.poll();
            if (visited.add(curr)) {
                for (UUID next : rev.getOrDefault(curr, List.of())) {
                    if (!visited.contains(next)) {
                        queue.add(next);
                    }
                }
            }
        }
        return new ArrayList<>(visited);
    }

    @Transactional(readOnly = true)
    public Optional<SloTargetEntity> findSloTarget(UUID serviceId) {
        return sloTargetRepository.findById(serviceId);
    }

    @Transactional(readOnly = true)
    public List<SloTargetEntity> allSloTargets() {
        return sloTargetRepository.findAll();
    }

    @Transactional
    public SloTargetEntity upsertSloTarget(
            UUID serviceId, BigDecimal targetPercent, int windowDays, String actorUsername) {
        requireService(serviceId);
        if (windowDays != 1 && windowDays != 7 && windowDays != 30) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_SLO_WINDOW",
                    "SLO windowDays must be 1, 7, or 30");
        }
        SloTargetEntity entity =
                sloTargetRepository
                        .findById(serviceId)
                        .orElseGet(
                                () ->
                                        new SloTargetEntity(
                                                serviceId,
                                                targetPercent,
                                                windowDays,
                                                clock.instant()));
        entity.setTargetPercent(targetPercent);
        entity.setWindowDays(windowDays);
        entity.setUpdatedAt(clock.instant());
        SloTargetEntity saved = sloTargetRepository.save(entity);
        auditService.record(
                ActorType.USER,
                actorUsername,
                "SLO_TARGET_UPDATED",
                "SERVICE",
                serviceId.toString(),
                null,
                Map.of("targetPercent", targetPercent.toString(), "windowDays", windowDays));
        return saved;
    }

    public void validateHealthCheckTarget(HealthCheckType type, String target) {
        if (type == null || type == HealthCheckType.NONE) {
            return;
        }
        if (target == null || target.isBlank()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_HEALTH_TARGET",
                    "healthCheckTarget is required when healthCheckType is " + type);
        }
        String host = extractHost(type, target.trim());
        List<String> allowed =
                properties.probe() != null ? properties.probe().allowedHosts() : List.of();
        boolean permitted = allowed.stream().anyMatch(entry -> entry.equalsIgnoreCase(host));
        if (!permitted) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "TARGET_HOST_NOT_ALLOWED",
                    "Health check host '" + host + "' is not in the configured allow-list");
        }
    }

    private String extractHost(HealthCheckType type, String target) {
        try {
            if (type == HealthCheckType.HTTP) {
                URI uri = URI.create(target);
                String scheme = uri.getScheme();
                if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
                    throw new DomainException(
                            HttpStatus.BAD_REQUEST,
                            "INVALID_HEALTH_TARGET",
                            "HTTP healthCheckTarget must use http or https scheme");
                }
                if (uri.getHost() == null || uri.getHost().isBlank()) {
                    throw new DomainException(
                            HttpStatus.BAD_REQUEST,
                            "INVALID_HEALTH_TARGET",
                            "Invalid HTTP healthCheckTarget URI");
                }
                return uri.getHost();
            }
            // TCP host:port
            URI uri = URI.create("tcp://" + target);
            if (uri.getHost() == null || uri.getHost().isBlank() || uri.getPort() <= 0) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_HEALTH_TARGET",
                        "TCP healthCheckTarget must be host:port");
            }
            return uri.getHost();
        } catch (IllegalArgumentException ex) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_HEALTH_TARGET",
                    "Malformed healthCheckTarget: " + target);
        }
    }

    private boolean canReach(Map<UUID, Set<UUID>> graph, UUID start, UUID target) {
        Set<UUID> visited = new HashSet<>();
        ArrayDeque<UUID> queue = new ArrayDeque<>();
        queue.add(start);
        while (!queue.isEmpty()) {
            UUID current = queue.poll();
            if (current.equals(target)) {
                return true;
            }
            if (visited.add(current)) {
                for (UUID next : graph.getOrDefault(current, Set.of())) {
                    if (!visited.contains(next)) {
                        queue.add(next);
                    }
                }
            }
        }
        return false;
    }

    public record DependencyGraph(List<ServiceEntity> upstream, List<ServiceEntity> downstream) {}
}
