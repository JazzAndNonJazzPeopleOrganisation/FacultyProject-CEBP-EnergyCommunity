package EnergyCommunity.core.telemetry.client.impl;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * {@link HttpTextTransport} backed by JDK {@link HttpClient}.
 */
public class JavaNetHttpTextTransport implements HttpTextTransport {

    private static final Logger log = LoggerFactory.getLogger(JavaNetHttpTextTransport.class);

    private final HttpClient httpClient;
    private final Duration requestTimeout;

    public JavaNetHttpTextTransport(Duration requestTimeout) {
        this(HttpClient.newBuilder().connectTimeout(resolveTimeout(requestTimeout)).build(), requestTimeout);
    }

    public JavaNetHttpTextTransport(HttpClient httpClient, Duration requestTimeout) {
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient must not be null");
        this.requestTimeout = resolveTimeout(requestTimeout);
    }

    @Override
    public Optional<String> get(String url) {
        if (url == null || url.isBlank()) {
            return Optional.empty();
        }
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(requestTimeout)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return Optional.ofNullable(response.body());
            }
            log.debug("HTTP GET {} returned status {}", url, response.statusCode());
            return Optional.empty();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.debug("HTTP GET {} interrupted: {}", url, ex.getMessage());
            return Optional.empty();
        } catch (IOException | RuntimeException ex) {
            log.debug("HTTP GET {} failed: {}", url, ex.getMessage());
            return Optional.empty();
        }
    }

    private static Duration resolveTimeout(Duration timeout) {
        return (timeout != null && !timeout.isNegative() && !timeout.isZero()) ? timeout : Duration.ofSeconds(5);
    }
}
