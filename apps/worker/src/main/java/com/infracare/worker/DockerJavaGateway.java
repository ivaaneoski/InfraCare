package com.infracare.worker;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.async.ResultCallback;
import com.github.dockerjava.api.command.InspectContainerResponse;
import com.github.dockerjava.api.exception.NotFoundException;
import com.github.dockerjava.api.model.Frame;
import com.github.dockerjava.core.DefaultDockerClientConfig;
import com.github.dockerjava.core.DockerClientImpl;
import com.github.dockerjava.httpclient5.ApacheDockerHttpClient;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

@Component
public class DockerJavaGateway implements DockerGateway {

    private final DockerClient dockerClient;

    public DockerJavaGateway(WorkerProperties properties) {
        String dockerHost =
                properties.dockerHost() != null && !properties.dockerHost().isBlank()
                        ? properties.dockerHost()
                        : "tcp://socket-proxy:2375";
        DefaultDockerClientConfig config =
                DefaultDockerClientConfig.createDefaultConfigBuilder()
                        .withDockerHost(dockerHost)
                        .build();
        ApacheDockerHttpClient httpClient =
                new ApacheDockerHttpClient.Builder()
                        .dockerHost(config.getDockerHost())
                        .connectionTimeout(Duration.ofSeconds(5))
                        .responseTimeout(Duration.ofSeconds(30))
                        .build();
        this.dockerClient = DockerClientImpl.getInstance(config, httpClient);
    }

    @Override
    public ContainerSnapshot inspect(String containerName) {
        try {
            InspectContainerResponse resp = dockerClient.inspectContainerCmd(containerName).exec();
            InspectContainerResponse.ContainerState state = resp.getState();
            String status =
                    state != null && state.getStatus() != null
                            ? state.getStatus().toLowerCase()
                            : "unknown";
            int exitCode =
                    state != null && state.getExitCodeLong() != null
                            ? state.getExitCodeLong().intValue()
                            : 0;
            boolean oomKilled = state != null && Boolean.TRUE.equals(state.getOOMKilled());
            int restarts = resp.getRestartCount() != null ? resp.getRestartCount() : 0;
            Map<String, String> labels =
                    resp.getConfig() != null && resp.getConfig().getLabels() != null
                            ? resp.getConfig().getLabels()
                            : Map.of();
            return new ContainerSnapshot(
                    true, resp.getId(), status, exitCode, oomKilled, restarts, labels);
        } catch (NotFoundException ex) {
            return new ContainerSnapshot(false, "", "not_found", -1, false, 0, Map.of());
        }
    }

    @Override
    public String fetchLogsTail(String containerName, int tailLines, int maxBytes) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            dockerClient
                    .logContainerCmd(containerName)
                    .withStdOut(true)
                    .withStdErr(true)
                    .withTail(tailLines)
                    .exec(
                            new ResultCallback.Adapter<Frame>() {
                                @Override
                                public void onNext(Frame frame) {
                                    if (out.size() < maxBytes && frame.getPayload() != null) {
                                        int remaining = maxBytes - out.size();
                                        int len = Math.min(remaining, frame.getPayload().length);
                                        out.write(frame.getPayload(), 0, len);
                                    }
                                }
                            })
                    .awaitCompletion(5, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
            return "";
        }
        return out.toString(StandardCharsets.UTF_8);
    }

    @Override
    public void restartContainer(String containerName, int timeoutSeconds) {
        dockerClient
                .restartContainerCmd(containerName)
                .withTimeout(Math.min(timeoutSeconds, 30))
                .exec();
    }

    @Override
    public void stopContainer(String containerName, int timeoutSeconds) {
        dockerClient
                .stopContainerCmd(containerName)
                .withTimeout(Math.min(timeoutSeconds, 15))
                .exec();
    }

    @Override
    public void startContainer(String containerName) {
        dockerClient.startContainerCmd(containerName).exec();
    }
}
