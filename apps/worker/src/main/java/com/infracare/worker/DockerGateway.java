package com.infracare.worker;

import java.util.Map;

public interface DockerGateway {

    ContainerSnapshot inspect(String containerName);

    String fetchLogsTail(String containerName, int tailLines, int maxBytes);

    void restartContainer(String containerName, int timeoutSeconds);

    void stopContainer(String containerName, int timeoutSeconds);

    void startContainer(String containerName);

    record ContainerSnapshot(
            boolean exists,
            String id,
            String status,
            int exitCode,
            boolean oomKilled,
            int restartCount,
            Map<String, String> labels) {
        public boolean hasLabLabel() {
            return labels != null && "true".equalsIgnoreCase(labels.get("infracare.lab"));
        }
    }
}
