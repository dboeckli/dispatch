package dev.lydtech.dispatch.test.config;

import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.Ports;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.util.TestSocketUtils;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.ComposeContainer;
import org.testcontainers.containers.ContainerState;

import java.io.File;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public final class ComposeTestSupport {

    public static final String KAFKA_SERVICE = "kafka";

    public static final int KAFKA_PORT = 29092;

    public static final String WIREMOCK_SERVICE = "wiremock";

    public static final int WIREMOCK_PORT = 8080;

    public static final String TRACKING_SERVICE = "tracking-service";

    public static final int TRACKING_SERVICE_PORT = 8081;

    public static final String BUSYBOX_SERVICE = "busybox";

    private static final String PROJECT_NAME = "dispatch";

    private static final String KAFKA_HOST_PORT_ENV = "KAFKA_HOST_PORT";

    private static final String KAFKA_ADVERTISED_HOST_ENV = "KAFKA_ADVERTISED_HOST";

    private static final String WIREMOCK_HOST_PORT_ENV = "WIREMOCK_HOST_PORT";

    private static final String TRACKING_SERVICE_HOST_PORT_ENV = "TRACKING_SERVICE_HOST_PORT";

    private ComposeTestSupport() {
    }

    public static ComposeContainer composeContainer(Class<?> testClass) {
        Set<Integer> reservedPorts = new HashSet<>();
        return new ComposeContainer(projectName(testClass), new File("compose.yaml"))
            .withEnv(KAFKA_HOST_PORT_ENV, String.valueOf(findAvailableTcpPort(reservedPorts)))
            .withEnv(KAFKA_ADVERTISED_HOST_ENV, DockerClientFactory.instance().dockerHostIpAddress())
            .withEnv(WIREMOCK_HOST_PORT_ENV, String.valueOf(findAvailableTcpPort(reservedPorts)))
            .withEnv(TRACKING_SERVICE_HOST_PORT_ENV, String.valueOf(findAvailableTcpPort(reservedPorts)));
    }

    public static String projectName(Class<?> testClass) {
        String className = testClass.getSimpleName().replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
        return PROJECT_NAME + "-" + className;
    }

    public static String kafkaBootstrapServers(ComposeContainer composeContainer) {
        return DockerClientFactory.instance().dockerHostIpAddress() + ":"
                + mappedComposePort(composeContainer, KAFKA_SERVICE, KAFKA_PORT);
    }

    public static String stockServiceEndpoint(ComposeContainer composeContainer) {
        return "http://" + composeContainer.getServiceHost(WIREMOCK_SERVICE, WIREMOCK_PORT) + ":"
                + composeContainer.getServicePort(WIREMOCK_SERVICE, WIREMOCK_PORT) + "/api/stock";
    }

    public static void registerKafkaProperties(DynamicPropertyRegistry registry, ComposeContainer composeContainer) {
        registry.add("spring.kafka.bootstrap-servers", () -> kafkaBootstrapServers(composeContainer));
        registry.add("spring.kafka.admin.properties.bootstrap.servers", () -> kafkaBootstrapServers(composeContainer));
        registry.add("spring.kafka.consumer.bootstrap-servers", () -> kafkaBootstrapServers(composeContainer));
    }

    public static void registerStockServiceProperties(DynamicPropertyRegistry registry,
            ComposeContainer composeContainer) {
        registry.add("dispatch.stockServiceEndpoint", () -> stockServiceEndpoint(composeContainer));
    }

    public static void registerProperties(DynamicPropertyRegistry registry, ComposeContainer composeContainer) {
        registerKafkaProperties(registry, composeContainer);
        registerStockServiceProperties(registry, composeContainer);
    }

    private static int findAvailableTcpPort(Set<Integer> reservedPorts) {
        int port;
        do {
            port = TestSocketUtils.findAvailableTcpPort();
        }
        while (!reservedPorts.add(port));
        return port;
    }

    private static int mappedComposePort(ComposeContainer composeContainer, String serviceName, int containerPort) {
        ContainerState container = composeContainer.getContainerByServiceName(serviceName)
            .orElseThrow(() -> new IllegalStateException("Compose service not found: " + serviceName));
        Ports.Binding[] bindings = container.getContainerInfo()
            .getNetworkSettings()
            .getPorts()
            .getBindings()
            .get(new ExposedPort(containerPort));
        if (bindings == null || bindings.length == 0 || bindings[0] == null) {
            throw new IllegalStateException(
                    "No host port binding found for service " + serviceName + " port " + containerPort);
        }
        return Integer.parseInt(bindings[0].getHostPortSpec());
    }

}
