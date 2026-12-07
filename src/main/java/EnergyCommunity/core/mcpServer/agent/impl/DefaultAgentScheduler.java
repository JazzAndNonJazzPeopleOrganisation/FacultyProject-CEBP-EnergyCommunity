package EnergyCommunity.core.mcpServer.agent.impl;

import EnergyCommunity.core.mcpServer.agent.AgentSchedulerContract;
import EnergyCommunity.core.mcpServer.agent.EnergyOptimizationAgentContract;
import EnergyCommunity.core.mcpServer.agent.model.OptimizationRunReport;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Thread-safe daily scheduler implementing {@link AgentSchedulerContract}.
 * Runs {@link EnergyOptimizationAgentContract#runNightlyCommunityOptimization()} every evening
 * and supports immediate on-demand runs for demos and testing.
 */
public class DefaultAgentScheduler implements AgentSchedulerContract {

    private static final long ONE_DAY_SECONDS = TimeUnit.DAYS.toSeconds(1);

    private final EnergyOptimizationAgentContract agent;
    private final AtomicBoolean active = new AtomicBoolean(false);
    private ScheduledExecutorService executor;
    private ScheduledFuture<?> scheduledTask;

    public DefaultAgentScheduler(EnergyOptimizationAgentContract agent) {
        this.agent = Objects.requireNonNull(agent, "agent must not be null");
    }

    @Override
    public synchronized void scheduleNightlyJob(LocalTime eveningTriggerTime) {
        Objects.requireNonNull(eveningTriggerTime, "eveningTriggerTime must not be null");
        stopScheduler();

        this.executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "mcp-nightly-agent-scheduler");
            t.setDaemon(true);
            return t;
        });

        long initialDelay = computeInitialDelaySeconds(eveningTriggerTime);
        this.scheduledTask = executor.scheduleAtFixedRate(this::safeNightlyRun, initialDelay, ONE_DAY_SECONDS, TimeUnit.SECONDS);
        this.active.set(true);
        System.out.println("[MCP Scheduler] Nightly job scheduled daily at " + eveningTriggerTime + " (first run in " + initialDelay + "s).");
    }

    @Override
    public List<OptimizationRunReport> triggerImmediateRun() {
        System.out.println("[MCP Scheduler] Triggering immediate on-demand optimization run.");
        return agent.runNightlyCommunityOptimization();
    }

    @Override
    public synchronized void stopScheduler() {
        if (scheduledTask != null) {
            scheduledTask.cancel(false);
            scheduledTask = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        if (active.compareAndSet(true, false)) {
            System.out.println("[MCP Scheduler] Nightly scheduler stopped.");
        }
    }

    @Override
    public boolean isSchedulerActive() {
        return active.get();
    }

    private void safeNightlyRun() {
        try {
            List<OptimizationRunReport> reports = agent.runNightlyCommunityOptimization();
            long ok = reports.stream().filter(OptimizationRunReport::success).count();
            System.out.println("[MCP Scheduler] Nightly run completed: " + ok + "/" + reports.size() + " households optimized.");
        } catch (Exception e) {
            System.err.println("[MCP Scheduler] Nightly run failed: " + e.getMessage());
        }
    }

    private long computeInitialDelaySeconds(LocalTime triggerTime) {
        ZonedDateTime now = ZonedDateTime.now();
        ZonedDateTime next = now.with(triggerTime);
        if (!next.isAfter(now)) {
            next = next.plusDays(1);
        }
        return Math.max(1L, Duration.between(now, next).getSeconds());
    }
}
