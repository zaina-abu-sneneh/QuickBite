package quickbite.client;

import quickbite.threads.CashierWorker;

import java.util.Scanner;

public class StressTestClient {
    public static void run(String host, int port, Scanner scanner) throws InterruptedException {
        System.out.print("How many cashiers (threads)? ");
        int cashiers = scanner.nextInt();
        System.out.print("How many orders per cashier? ");
        int orders = scanner.nextInt();

        if (cashiers <= 0 || orders <= 0) {
            System.err.println("Cashiers and orders must both be greater than zero.");
            return;
        }

        CashierWorker[] workers = new CashierWorker[cashiers];
        long start = System.nanoTime();

        for (int i = 0; i < cashiers; i++) {
            workers[i] = new CashierWorker(host, port, i + 1, orders);
            workers[i].start();
        }

        long cookedOrders = 0;
        int rejectedCashiers = 0;
        int failedCashiers = 0;
        for (CashierWorker worker : workers) {
            worker.join();
            cookedOrders += worker.getCookedOrderCount();
            if (worker.wasRejected()) {
                rejectedCashiers++;
            } else if (worker.hasFailed()) {
                failedCashiers++;
            }
        }

        double seconds = (System.nanoTime() - start) / 1_000_000_000.0;
        long throughput = seconds == 0 ? 0 : (long) (cookedOrders / seconds);
        System.out.println("Finished in " + seconds + " seconds!");
        System.out.println("Cooked orders: " + cookedOrders);
        System.out.println("Throughput: " + throughput + " cooked orders/sec");
        System.out.println("Rejected cashiers: " + rejectedCashiers);
        System.out.println("Failed cashiers: " + failedCashiers);
    }
}
