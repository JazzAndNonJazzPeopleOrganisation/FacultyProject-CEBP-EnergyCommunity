package EnergyCommunity.deployment;

/**
 * Snapshot of a downstream infrastructure dependency evaluated at startup or via the health endpoint.
 */
public record DependencyStatus(
        String name,
        boolean healthy,
        boolean fallbackAvailable,
        String detail
) {
}
