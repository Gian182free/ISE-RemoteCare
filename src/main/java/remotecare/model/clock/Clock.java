package remotecare.model.clock;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Manages the simulation time and pulse ticks, notifying registered components 
 * and listeners at each time step update within the RemoteCare system.
 */
public class Clock {
    private long currentTick = 0;
    private final List<TickListener> listeners = new ArrayList<>();
    private boolean running = false;

    private ScheduledExecutorService scheduler;

    public synchronized void start(final long periodMs) {
        if (running) {
            return;
        }
        running = true;
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            final Thread t = new Thread(r, "remotecare-clock");
            t.setDaemon(true);
            return t;
        });
        scheduler.scheduleAtFixedRate(() -> {
            synchronized (Clock.this) {
                if (!running) {
                    return;
                }
                pulse();
            }
        }, periodMs, periodMs, TimeUnit.MILLISECONDS);
    }

    public synchronized void stop() {
        running = false;
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }

    public synchronized void register(TickListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public synchronized void unregister(TickListener listener) {
        listeners.remove(listener);
    }

    public synchronized void pulse() {
        currentTick++;
        for (TickListener listener : listeners) {
            listener.onTick(currentTick);
        }
    }

    public synchronized long getCurrentTick() {
        return currentTick;
    }

    public synchronized boolean isRunning() {
        return running;
    }

    public synchronized void setRunning(boolean running) {
        this.running = running;
    }
}