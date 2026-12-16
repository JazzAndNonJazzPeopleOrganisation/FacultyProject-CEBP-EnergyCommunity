package EnergyCommunity.core.telemetry.client.impl;

import java.util.Optional;

/**
 * Minimal HTTP text transport abstraction supporting GET requests without
 * coupling callers directly to {@link java.net.http.HttpClient}.
 */
public interface HttpTextTransport {

    /**
     * Performs an HTTP GET request and returns the body when the response status is 2xx.
     *
     * @param url Target URL
     * @return Response body for 2xx status, or empty for 404/non-2xx/unreachable responses
     */
    Optional<String> get(String url);
}
