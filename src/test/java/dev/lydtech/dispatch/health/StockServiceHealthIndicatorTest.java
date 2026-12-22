package dev.lydtech.dispatch.health;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class StockServiceHealthIndicatorTest {

    private static final String STOCK_SERVICE_ENDPOINT = "http://localhost:9999/stock";

    private MockRestServiceServer mockServer;

    private StockServiceHealthIndicator healthIndicator;

    @BeforeEach
    void setUp() {
        RestClient.Builder restClientBuilder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(restClientBuilder).build();
        healthIndicator = new StockServiceHealthIndicator(restClientBuilder.build());
        ReflectionTestUtils.setField(healthIndicator, "stockServiceEndpoint", STOCK_SERVICE_ENDPOINT);
    }

    @Test
    void reportsUpWhenStockServiceReturnsTrue() {
        mockServer.expect(requestTo(STOCK_SERVICE_ENDPOINT)).andRespond(withSuccess("true", MediaType.TEXT_PLAIN));

        Health health = healthIndicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        mockServer.verify();
    }

    @Test
    void reportsUpOnRepeatedChecks() {
        mockServer.expect(ExpectedCount.twice(), requestTo(STOCK_SERVICE_ENDPOINT))
            .andRespond(withSuccess("true", MediaType.TEXT_PLAIN));

        assertThat(healthIndicator.health().getStatus()).isEqualTo(Status.UP);
        assertThat(healthIndicator.health().getStatus()).isEqualTo(Status.UP);
        mockServer.verify();
    }

    @Test
    void reportsDownWhenStockServiceReturnsFalse() {
        mockServer.expect(requestTo(STOCK_SERVICE_ENDPOINT)).andRespond(withSuccess("false", MediaType.TEXT_PLAIN));

        Health health = healthIndicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        mockServer.verify();
    }

    @Test
    void reportsDownWhenStockServiceReturnsNoBody() {
        mockServer.expect(requestTo(STOCK_SERVICE_ENDPOINT)).andRespond(withStatus(HttpStatus.OK));

        Health health = healthIndicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        mockServer.verify();
    }

    @Test
    void reportsDownWithErrorWhenStockServiceIsUnreachable() {
        mockServer.expect(requestTo(STOCK_SERVICE_ENDPOINT)).andRespond(request -> {
            throw new IOException("connection refused");
        });

        Health health = healthIndicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails()).containsKey("error");
        mockServer.verify();
    }

}
