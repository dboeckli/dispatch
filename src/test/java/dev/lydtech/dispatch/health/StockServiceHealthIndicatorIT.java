package dev.lydtech.dispatch.health;

import dev.lydtech.dispatch.test.config.ComposeTestSupport;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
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
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("docker")
@Testcontainers
@Slf4j
class StockServiceHealthIndicatorIT {

    @Container
    static final ComposeContainer COMPOSE_CONTAINER = ComposeTestSupport
        .composeContainer(StockServiceHealthIndicatorIT.class)
        .withServices(ComposeTestSupport.KAFKA_SERVICE, ComposeTestSupport.WIREMOCK_SERVICE)
        .withExposedService(ComposeTestSupport.KAFKA_SERVICE, ComposeTestSupport.KAFKA_PORT, Wait.forHealthcheck())
        .withExposedService(ComposeTestSupport.WIREMOCK_SERVICE, ComposeTestSupport.WIREMOCK_PORT,
                Wait.forHttp("/actuator/health/readiness").forPort(ComposeTestSupport.WIREMOCK_PORT));

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        ComposeTestSupport.registerProperties(registry, COMPOSE_CONTAINER);
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    void kafkaHealthIndicatorTest() throws Exception {
        MvcResult result = mockMvc.perform(get("/actuator/health/stockService"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"))
            .andReturn();

        log.info("Kafka Health Response: {}", result.getResponse().getContentAsString());
    }

}