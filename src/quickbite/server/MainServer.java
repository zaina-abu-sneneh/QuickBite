package quickbite.server;

import quickbite.state.ServerRegistry;

import java.io.IOException;
import java.util.Scanner;

public class MainServer {
    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        System.out.println("=== QUICKBITE SERVER SETUP ===");
        System.out.println("Choose Server Design: 1 = Single-Threaded | 2 = Thread-Per-Client | 3 = Bounded Thread Pool");
        int design = scanner.nextInt();

        System.out.println("Choose Counter Type: 1 = synchronized | 2 = LongAdder");
        boolean useLongAdder = (scanner.nextInt() == 2);

        System.out.print("Order processing delay in milliseconds (0 allowed): ");
        long orderProcessingDelayMillis = scanner.nextLong();
        if (orderProcessingDelayMillis < 0) {
            System.err.println("Order processing delay cannot be negative.");
            return;
        }

        ServerRegistry registry = new ServerRegistry(useLongAdder);

        // Background thread to print throughput every 2 seconds
        Thread statsThread = new Thread(() -> {
            long lastOrders = 0;
            String previousLine = null;
            while (true) {
                try {
                    Thread.sleep(2000);
                    long currentOrders = registry.getTotalOrders();
                    long ordersPerSecond = (currentOrders - lastOrders) / 2;
                    lastOrders = currentOrders;
                    String line = registry.getStats() + " | Speed: " + ordersPerSecond + " orders/sec";
                    if (!line.equals(previousLine)) {
                        System.out.println(line);
                        previousLine = line;
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        });
        statsThread.setDaemon(true);// won’t keep the program running by itself if the server stops (The JVM exits when the only threads running are all daemon threads)
        statsThread.start();

        int port = 9090;
        try {
            if (design == 1) {
                System.out.println("Starting Single-Threaded Server on port " + port);
                SingleThreadServer.runServer(port, registry, orderProcessingDelayMillis);
            } else if (design == 2) {
                System.out.println("Starting Unbounded Thread-Per-Client Server on port " + port);
                UnboundedThreadServer.runServer(port, registry, orderProcessingDelayMillis);
            } else {
                System.out.print("Enter number of worker threads (e.g., 8): ");
                int workers = scanner.nextInt();
                System.out.print("Enter max queue size (e.g., 10): ");
                int queueSize = scanner.nextInt();
                System.out.println("Starting Bounded Pool Server on port " + port);
                BoundedPoolServer.runServer(port, registry, workers, queueSize, orderProcessingDelayMillis);
            }
        } catch (IOException e) {
            System.err.println("Could not start server: " + e.getMessage());
        }
    }
}
