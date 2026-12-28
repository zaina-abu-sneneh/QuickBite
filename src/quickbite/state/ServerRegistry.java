package quickbite.state;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.LongAdder;
/*
This class is the server’s shared memory.
It is created once in MainServer and passed to every worker.

It is like a dashboard database containing:
•total requests and orders
•total bytes
•active clients
•connection history
•client ID generation
 */
public class ServerRegistry {
    public final boolean useLongAdder;

    // 1. "synchronized" counters
    private long syncBytes = 0;
    private long syncRequests = 0;
    private long syncOrders = 0;
    private int syncActive = 0;

    // 2. "LongAdder" counters
    private final LongAdder adderBytes = new LongAdder();
    private final LongAdder adderRequests = new LongAdder();
    private final LongAdder adderOrders = new LongAdder();
    private final LongAdder adderActive = new LongAdder();

    // Active clients stay in connection order; history keeps its existing text format.
    private final Map<Integer, ActiveClient> activeClients = new LinkedHashMap<>();
    private final List<String> connectionHistory = new ArrayList<>();
    private int nextClientId = 1;

    public ServerRegistry(boolean useLongAdder) {
        this.useLongAdder = useLongAdder;
    }

    // because it is one instance in our code it doesn't need static fields or functions
    public synchronized int generateClientId() {
        return nextClientId++;
    }

    public void recordRequest(int bytes) {
        // With LongAdder, workers can update different internal cells instead of competing for one lock.
        if (useLongAdder) {
            adderBytes.add(bytes); // bytes = frame.length + 4 (header)
            adderRequests.increment();
        } else {
            synchronized (this) {
                syncBytes += bytes;
                syncRequests++;
            }
        }
    }

    // This is called only for valid ORDER: commands. For example, ACTIVE increases requests, but not orders.
    public void recordOrder() {
        if (useLongAdder) {
            adderOrders.increment();
        } else {
            synchronized (this) {
                syncOrders++;
            }
        }
    }

    public long getTotalOrders() {
        if (useLongAdder) return adderOrders.sum();
        synchronized (this) {
            return syncOrders;
        }
    }

    // Add cashier to Active Registry
    public void addActiveClient(int id, String ip, long startTime) {
        synchronized (this) {
            activeClients.put(id, new ActiveClient(ip, startTime));
            if (!useLongAdder) syncActive++;
        }
        if (useLongAdder) adderActive.increment();
    }

    // Remove from Active Registry and save to Connection History
    // Called when a client sends QUIT or its connection ends.
    public void moveClientToHistory(int id, String ip, long startTime, ClientStatus status) {
        synchronized (this) {
            activeClients.remove(id);
            long duration = System.currentTimeMillis() - startTime;
            connectionHistory.add("Cashier-" + id + " | IP: " + ip + " | Duration: " + duration + "ms | Status: " + status.name());
            if (!useLongAdder) syncActive--;
        }
        if (useLongAdder) adderActive.decrement();
    }

    // Scenario 1: ACTIVE request
    public synchronized String getActiveReport() {
        if (activeClients.isEmpty()) return "ACTIVE REGISTRY: No cashiers online.";
        StringBuilder sb = new StringBuilder("=== ACTIVE REGISTRY ===\n");
        long now = System.currentTimeMillis();
        for (Map.Entry<Integer, ActiveClient> entry : activeClients.entrySet()) {
            ActiveClient client = entry.getValue();
            long runningTime = now - client.startTime();
            sb.append("Cashier-").append(entry.getKey())
                    .append(" | IP: ").append(client.ip())
                    .append(" | Connected for: ").append(runningTime).append(" ms\n");
        }
        return sb.toString();
    }

    // Scenario 2: HISTORY request
    public synchronized String getHistoryReport() {
        if (connectionHistory.isEmpty()) return "CONNECTION HISTORY: No finished shifts yet.";
        StringBuilder sb = new StringBuilder("=== CONNECTION HISTORY ===\n");
        for (String record : connectionHistory) {
            sb.append(record).append("\n");
        }
        return sb.toString();
    }

    public synchronized String getStats() {
        if (useLongAdder) {
            return "[LongAdder] Active: " + adderActive.sum()
                    + " | Orders: " + adderOrders.sum()
                    + " | Requests: " + adderRequests.sum()
                    + " | Bytes: " + adderBytes.sum();
        } else {
            return "[synchronized] Active: " + syncActive
                    + " | Orders: " + syncOrders
                    + " | Requests: " + syncRequests
                    + " | Bytes: " + syncBytes;
        }
    }
}
