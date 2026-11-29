-- InfraCare V2 Grants & Sample Seed Data
-- Note: User accounts are seeded at API startup from environment variables.

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'infracare_api') THEN
        GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO infracare_api;
        GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO infracare_api;
        -- audit_event is append-only; even API only inserts/selects
        REVOKE UPDATE, DELETE, TRUNCATE ON TABLE audit_event FROM infracare_api;
    END IF;

    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'infracare_worker') THEN
        REVOKE ALL ON ALL TABLES IN SCHEMA public FROM infracare_worker;
        REVOKE ALL ON ALL SEQUENCES IN SCHEMA public FROM infracare_worker;
        GRANT SELECT ON TABLE service TO infracare_worker;
        GRANT SELECT, UPDATE ON TABLE worker_task TO infracare_worker;
        GRANT INSERT, SELECT ON TABLE audit_event TO infracare_worker;
        GRANT USAGE, SELECT ON SEQUENCE audit_event_id_seq TO infracare_worker;
    END IF;
END
$$;

-- Standard sample SLA policy (labelled sample, not a production commitment)
INSERT INTO sla_policy (priority, ack_minutes, resolve_minutes, is_sample) VALUES
    ('P1', 15, 240, TRUE),
    ('P2', 30, 480, TRUE),
    ('P3', 120, 1440, TRUE),
    ('P4', 480, 4320, TRUE);

-- Standard system saved filters
INSERT INTO saved_filter (id, owner_id, name, definition, is_system) VALUES
    ('00000000-0000-0000-0000-000000000101', NULL, 'Open incidents', '{"status":["OPEN","ACKNOWLEDGED","INVESTIGATING","AWAITING_APPROVAL","RECOVERING"]}', TRUE),
    ('00000000-0000-0000-0000-000000000102', NULL, 'My incidents', '{"assignee":"me","activeOnly":true}', TRUE),
    ('00000000-0000-0000-0000-000000000103', NULL, 'Unassigned', '{"unassigned":true,"activeOnly":true}', TRUE),
    ('00000000-0000-0000-0000-000000000104', NULL, 'Awaiting my approval', '{"status":["AWAITING_APPROVAL"]}', TRUE),
    ('00000000-0000-0000-0000-000000000105', NULL, 'SLA breached or at risk', '{"slaState":["AT_RISK","BREACHED"],"activeOnly":true}', TRUE),
    ('00000000-0000-0000-0000-000000000106', NULL, 'Resolved in last 24 h', '{"status":["RESOLVED"],"resolvedWithinHours":24}', TRUE),
    ('00000000-0000-0000-0000-000000000107', NULL, 'Critical and high', '{"severity":["CRITICAL","HIGH"],"activeOnly":true}', TRUE);

-- Sample customers (fictional simulated environments)
INSERT INTO customer (id, customer_key, name, description, kind, status, is_sample_data) VALUES
    ('10000000-0000-0000-0000-000000000001', 'northwind', 'Northwind Retail (sample)', 'Simulated multi-tier commerce environment (Nginx storefront, Orders API, Orders PostgreSQL DB).', 'CUSTOMER', 'ACTIVE', TRUE),
    ('10000000-0000-0000-0000-000000000002', 'globex', 'Globex Logistics (sample)', 'Simulated shipment tracking gateway and standalone tracking API.', 'CUSTOMER', 'ACTIVE', TRUE),
    ('10000000-0000-0000-0000-000000000099', 'platform', 'InfraCare Platform (internal)', 'Internal platform self-monitoring targets and WSL2/Docker VM host metrics.', 'INTERNAL', 'ACTIVE', FALSE);

-- Sample assets
INSERT INTO asset (id, customer_id, name, asset_type, hostname, environment, status) VALUES
    ('20000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'Northwind Demo Cluster', 'CONTAINER_GROUP', 'nw-lab', 'demo', 'ACTIVE'),
    ('20000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000002', 'Globex Demo Cluster', 'CONTAINER_GROUP', 'gx-lab', 'demo', 'ACTIVE'),
    ('20000000-0000-0000-0000-000000000099', '10000000-0000-0000-0000-000000000099', 'Lab Host (Docker VM)', 'HOST', 'node-exporter', 'demo', 'ACTIVE');

-- Sample services
INSERT INTO service (id, customer_id, asset_id, service_key, name, service_type, environment, endpoint, health_check_type, health_check_target, container_ref, criticality, owner_team, tags, description, status) VALUES
    ('30000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', '20000000-0000-0000-0000-000000000001', 'nw-storefront', 'Northwind Storefront', 'WEB', 'demo', 'http://nw-storefront:8080', 'HTTP', 'http://nw-storefront:8080/healthz', 'nw-storefront', 'CRITICAL', 'Commerce Edge', ARRAY['demo','nginx','edge'], 'Simulated Nginx storefront proxying /api/ to nw-orders-api.', 'ACTIVE'),
    ('30000000-0000-0000-0000-000000000002', '10000000-0000-0000-0000-000000000001', '20000000-0000-0000-0000-000000000001', 'nw-orders-api', 'Northwind Orders API', 'API', 'demo', 'http://nw-orders-api:8080', 'HTTP', 'http://nw-orders-api:8080/actuator/health', 'nw-orders-api', 'HIGH', 'Orders Core', ARRAY['demo','spring-boot'], 'Simulated Spring Boot orders service backed by nw-orders-db.', 'ACTIVE'),
    ('30000000-0000-0000-0000-000000000003', '10000000-0000-0000-0000-000000000001', '20000000-0000-0000-0000-000000000001', 'nw-orders-db', 'Northwind Orders DB', 'DATABASE', 'demo', 'nw-orders-db:5432', 'TCP', 'nw-orders-db:5432', 'nw-orders-db', 'CRITICAL', 'Data Platform', ARRAY['demo','postgres'], 'Simulated customer PostgreSQL database (isolated on lab network).', 'ACTIVE'),
    ('30000000-0000-0000-0000-000000000004', '10000000-0000-0000-0000-000000000002', '20000000-0000-0000-0000-000000000002', 'gx-gateway', 'Globex API Gateway', 'WEB', 'demo', 'http://gx-gateway:8080', 'HTTP', 'http://gx-gateway:8080/healthz', 'gx-gateway', 'HIGH', 'Gateway Ops', ARRAY['demo','nginx'], 'Simulated Nginx reverse proxy for Globex tracking API.', 'ACTIVE'),
    ('30000000-0000-0000-0000-000000000005', '10000000-0000-0000-0000-000000000002', '20000000-0000-0000-0000-000000000002', 'gx-tracking-api', 'Globex Tracking API', 'API', 'demo', 'http://gx-tracking-api:8080', 'HTTP', 'http://gx-tracking-api:8080/actuator/health', 'gx-tracking-api', 'HIGH', 'Tracking Core', ARRAY['demo','spring-boot'], 'Standalone Spring Boot shipment tracking API.', 'ACTIVE'),
    ('30000000-0000-0000-0000-000000000090', '10000000-0000-0000-0000-000000000099', '20000000-0000-0000-0000-000000000099', 'lab-host', 'Lab host (Docker VM)', 'HOST', 'demo', 'http://node-exporter:9100', 'HTTP', 'http://node-exporter:9100/metrics', NULL, 'MEDIUM', 'Platform SRE', ARRAY['platform','node-exporter'], 'Linux VM hosting Docker (WSL2 on Windows).', 'ACTIVE'),
    ('30000000-0000-0000-0000-000000000091', '10000000-0000-0000-0000-000000000099', '20000000-0000-0000-0000-000000000099', 'infracare-api', 'InfraCare API', 'PLATFORM', 'demo', 'http://api:8081', 'HTTP', 'http://api:8081/actuator/health/readiness', NULL, 'HIGH', 'Platform SRE', ARRAY['platform','api'], 'InfraCare control-plane REST API.', 'ACTIVE'),
    ('30000000-0000-0000-0000-000000000092', '10000000-0000-0000-0000-000000000099', '20000000-0000-0000-0000-000000000099', 'infracare-worker', 'InfraCare Worker', 'PLATFORM', 'demo', 'http://worker:8082', 'HTTP', 'http://worker:8082/actuator/health', NULL, 'HIGH', 'Platform SRE', ARRAY['platform','worker'], 'InfraCare restricted recovery worker.', 'ACTIVE'),
    ('30000000-0000-0000-0000-000000000093', '10000000-0000-0000-0000-000000000099', '20000000-0000-0000-0000-000000000099', 'prometheus', 'Prometheus', 'PLATFORM', 'demo', 'http://prometheus:9090', 'HTTP', 'http://prometheus:9090/-/ready', NULL, 'HIGH', 'Platform SRE', ARRAY['platform','monitoring'], 'Metrics scraper and alert rule evaluator.', 'ACTIVE'),
    ('30000000-0000-0000-0000-000000000094', '10000000-0000-0000-0000-000000000099', '20000000-0000-0000-0000-000000000099', 'alertmanager', 'Alertmanager', 'PLATFORM', 'demo', 'http://alertmanager:9093', 'HTTP', 'http://alertmanager:9093/-/ready', NULL, 'HIGH', 'Platform SRE', ARRAY['platform','alerting'], 'Alert grouping, silencing, and webhook delivery.', 'ACTIVE'),
    ('30000000-0000-0000-0000-000000000095', '10000000-0000-0000-0000-000000000099', '20000000-0000-0000-0000-000000000099', 'grafana', 'Grafana', 'PLATFORM', 'demo', 'http://grafana:3000', 'HTTP', 'http://grafana:3000/api/health', NULL, 'MEDIUM', 'Platform SRE', ARRAY['platform','dashboards'], 'Dashboards for infrastructure, customer services, and platform metrics.', 'ACTIVE');

-- Service dependencies
INSERT INTO service_dependency (service_id, depends_on_service_id) VALUES
    ('30000000-0000-0000-0000-000000000001', '30000000-0000-0000-0000-000000000002'),
    ('30000000-0000-0000-0000-000000000002', '30000000-0000-0000-0000-000000000003'),
    ('30000000-0000-0000-0000-000000000004', '30000000-0000-0000-0000-000000000005');

-- Default sample SLO targets (99.5% over 7 days)
INSERT INTO slo_target (service_id, target_percent, window_days) VALUES
    ('30000000-0000-0000-0000-000000000001', 99.500, 7),
    ('30000000-0000-0000-0000-000000000002', 99.500, 7),
    ('30000000-0000-0000-0000-000000000003', 99.900, 7),
    ('30000000-0000-0000-0000-000000000004', 99.500, 7),
    ('30000000-0000-0000-0000-000000000005', 99.500, 7);
