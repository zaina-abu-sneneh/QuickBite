package quickbite.server;

import quickbite.state.ServerRegistry;

import java.io.IOException;
import java.util.Scanner;

public class MainServer {
    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        System.out.println("=== QUICKBITE SERVER SETUP ===");
        System.out.println("Choose Server Design: 1 = Single-Threaded | 2 = Thread-Per-Client | 3 = Bounded Thread Pool");
        int design = readIntSetting(scanner, "Enter server design (1, 2, or 3): ",
                1, 3, "Choose 1, 2, or 3.");

        System.out.println("Choose Counter Type: 1 = synchronized | 2 = LongAdder");
        int counterType = readIntSetting(scanner, "Enter counter type (1 or 2): ",
                1, 2, "Choose 1 or 2.");
        boolean useLongAdder = counterType == 2;

        long orderProcessingDelayMillis = readNonNegativeLongSetting(
                scanner, "Order processing delay in milliseconds (0 allowed): ");

        int workers = 0;
        int queueSize = 0;
        if (design == 3) {
            workers = readIntSetting(scanner, "Enter number of worker threads (e.g., 8): ",
                    1, Integer.MAX_VALUE, "Worker threads must be at least 1.");
            queueSize = readIntSetting(scanner, "Enter max queue size (e.g., 10): ",
                    1, Integer.MAX_VALUE, "Queue size must be at least 1.");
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
                System.out.println("Starting Bounded Pool Server on port " + port);
                BoundedPoolServer.runServer(port, registry, workers, queueSize, orderProcessingDelayMillis);
            }
        } catch (IOException e) {
            System.err.println("Could not start server: " + e.getMessage());
        }
    }

    private static int readIntSetting(Scanner scanner, String prompt, int minimum, int maximum,
                                      String validationMessage) {
        while (true) {
            System.out.print(prompt);
            try {
                int value = scanner.nextInt();
                if (value >= minimum && value <= maximum) {
                    return value;
                }
                System.err.println(validationMessage);
            } catch (java.util.InputMismatchException e) {
                scanner.nextLine();
                System.err.println("Please enter a whole number.");
            }
        }
    }

    private static long readNonNegativeLongSetting(Scanner scanner, String prompt) {
        while (true) {
            System.out.print(prompt);
            try {
                long value = scanner.nextLong();
                if (value >= 0) {
                    return value;
                }
                System.err.println("Order processing delay must be 0 or more.");
            } catch (java.util.InputMismatchException e) {
                scanner.nextLine();
                System.err.println("Please enter a whole number of milliseconds.");
            }
        }
    }
}
