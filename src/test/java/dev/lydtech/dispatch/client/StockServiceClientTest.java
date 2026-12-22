package dev.lydtech.dispatch.client;

import dev.lydtech.dispatch.error.RetryableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.io.IOException;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class StockServiceClientTest {

    private static final String STOCK_SERVICE_ENDPOINT = "http://localhost:9999/api/stock";

    private static final String STOCK_SERVICE_QUERY = STOCK_SERVICE_ENDPOINT + "?item=my-item";

    private MockRestServiceServer mockServer;

    private StockServiceClient stockServiceClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder restClientBuilder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(restClientBuilder).build();
        stockServiceClient = new StockServiceClient(restClientBuilder.build());
        ReflectionTestUtils.setField(stockServiceClient, "stockServiceEndpoint", STOCK_SERVICE_ENDPOINT);
    }

    @Test
    void testCheckAvailability_Success() {
        mockServer.expect(requestTo(STOCK_SERVICE_QUERY)).andRespond(withSuccess("true", MediaType.TEXT_PLAIN));

        assertThat(stockServiceClient.checkAvailability("my-item"), equalTo("true"));
        mockServer.verify();
    }

    @Test
    void testCheckAvailability_ServerError() {
        mockServer.expect(requestTo(STOCK_SERVICE_QUERY)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThrows(RetryableException.class, () -> stockServiceClient.checkAvailability("my-item"));
        mockServer.verify();
    }

    @Test
    void testCheckAvailability_ResourceAccessException() {
        mockServer.expect(requestTo(STOCK_SERVICE_QUERY)).andRespond(request -> {
            throw new IOException("access exception");
        });

        assertThrows(RetryableException.class, () -> stockServiceClient.checkAvailability("my-item"));
        mockServer.verify();
    }

    @Test
    void testCheckAvailability_ClientError() {
        mockServer.expect(requestTo(STOCK_SERVICE_QUERY)).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThrows(HttpClientErrorException.class, () -> stockServiceClient.checkAvailability("my-item"));
        mockServer.verify();
    }

    @Test
    void testCheckAvailability_NonSuccessStatus() {
        mockServer.expect(requestTo(STOCK_SERVICE_QUERY))
            .andRespond(withStatus(HttpStatus.MULTIPLE_CHOICES).body("body"));

        Exception exception = assertThrows(Exception.class, () -> stockServiceClient.checkAvailability("my-item"));

        assertThat(exception.getMessage(), equalTo("error 300 MULTIPLE_CHOICES"));
        mockServer.verify();
    }

    @Test
    void testCheckAvailability_RuntimeException() {
        mockServer.expect(requestTo(STOCK_SERVICE_QUERY)).andRespond(request -> {
            throw new IllegalStateException("general exception");
        });

        assertThrows(IllegalStateException.class, () -> stockServiceClient.checkAvailability("my-item"));
        mockServer.verify();
    }

}
