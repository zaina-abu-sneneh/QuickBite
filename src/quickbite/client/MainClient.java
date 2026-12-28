package quickbite.client;

import java.io.IOException;
import java.util.InputMismatchException;
import java.util.NoSuchElementException;
import java.util.Scanner;

public class MainClient {
    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        String host = "127.0.0.1";
        int port = 9090;

        try {
            System.out.println("=== QUICKBITE CLIENT ===");
            System.out.println("1 = Interactive Terminal (Test Orders, ACTIVE, HISTORY, 64KB Chunks)");
            System.out.println("2 = Stress Load Test (Find Server Throughput & Ceiling)");
            int choice = scanner.nextInt();
            scanner.nextLine();

            if (choice == 1) {
                InteractiveClient.run(host, port, scanner);
            } else if (choice == 2) {
                StressTestClient.run(host, port, scanner);
            } else {
                System.err.println("Choose 1 for interactive mode or 2 for stress-test mode.");
            }
        } catch (InputMismatchException e) {
            System.err.println("Please enter a number for the menu and stress-test values.");
        } catch (NoSuchElementException e) {
            System.err.println("Input ended before the client finished reading it.");
        } catch (IOException e) {
            System.err.println("Client network or receipt-file error: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("Client was interrupted while waiting for cashier workers.");
        }
    }
}
