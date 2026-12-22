package dev.lydtech.dispatch.health;

import dev.lydtech.dispatch.test.config.ComposeTestSupport;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.info.BuildProperties;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.ComposeContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureMetrics
@ActiveProfiles("docker")
@Testcontainers
@Slf4j
public class ActuatorInfoIT {

    @Container
    static final ComposeContainer COMPOSE_CONTAINER = ComposeTestSupport.composeContainer(ActuatorInfoIT.class)
        .withServices(ComposeTestSupport.KAFKA_SERVICE, ComposeTestSupport.WIREMOCK_SERVICE,
                ComposeTestSupport.TRACKING_SERVICE)
        .withExposedService(ComposeTestSupport.KAFKA_SERVICE, ComposeTestSupport.KAFKA_PORT, Wait.forHealthcheck())
        .withExposedService(ComposeTestSupport.WIREMOCK_SERVICE, ComposeTestSupport.WIREMOCK_PORT,
                Wait.forHttp("/actuator/health/readiness").forPort(ComposeTestSupport.WIREMOCK_PORT))
        .withExposedService(ComposeTestSupport.TRACKING_SERVICE, ComposeTestSupport.TRACKING_SERVICE_PORT,
                Wait.forHttp("/actuator/health/readiness").forPort(ComposeTestSupport.TRACKING_SERVICE_PORT));

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    BuildProperties buildProperties;

    @Autowired
    private MockMvc mockMvc;

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        ComposeTestSupport.registerProperties(registry, COMPOSE_CONTAINER);
    }

    @Test
    void actuatorInfoTest() throws Exception {
        mockMvc.perform(get("/actuator/info"))
            .andExpect(status().isOk())
            .andDo(result -> log.info("Response (pretty):\n{}", pretty(result.getResponse().getContentAsString())))

            .andExpect(jsonPath("$.git.commit.id.abbrev").isString())

            .andExpect(jsonPath("$.build.artifact").value(buildProperties.getArtifact()))
            .andExpect(jsonPath("$.build.group").value(buildProperties.getGroup()));
    }

    @Test
    void actuatorHealthTest() throws Exception {
        mockMvc.perform(get("/actuator/health/readiness"))
            .andExpect(status().isOk())
            .andDo(result -> log.info("Response (pretty):\n{}", pretty(result.getResponse().getContentAsString())))
            .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void kafkaHealthIndicatorTest() throws Exception {
        mockMvc.perform(get("/actuator/health/kafka"))
            .andExpect(status().isOk())
            .andDo(result -> log.info("Response (pretty):\n{}", pretty(result.getResponse().getContentAsString())))
            .andExpect(jsonPath("$.status").value("UP"))
            .andExpect(jsonPath("$.details.kafkaBootstrapServers").value(bootstrapServers))
            .andExpect(jsonPath("$.details.kafkaResponse").value("Topic: health-check, Partition: 0, Offset: 0"))
            .andExpect(jsonPath("$.details.clusterId").value("Mk3OEYBSD34fcwNTJENDM2Qk_DISPATCH"))
            .andExpect(jsonPath("$.details.nodes").isArray())
            .andExpect(jsonPath("$.details.nodes[0]").value(bootstrapServers))
            .andExpect(jsonPath("$.details.consumerGroups").isArray())
            .andExpect(jsonPath("$.details.consumerGroups")
                .value(containsInAnyOrder("dispatch.order.created.group", "tracking.dispatch.tracking")))
            .andExpect(jsonPath("$.details.topics").isArray())
            .andExpect(jsonPath("$.details.topics").value(containsInAnyOrder("order.created", "health-check",
                    "dispatch.tracking", "tracking.status", "order.dispatched")));
    }

    private String pretty(String body) {
        try {
            Object json = OBJECT_MAPPER.readValue(body, Object.class);
            return OBJECT_MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(json);
        }
        catch (Exception _) {
            // Falls kein valides JSON: unverändert zurückgeben
            return body;
        }
    }

}
