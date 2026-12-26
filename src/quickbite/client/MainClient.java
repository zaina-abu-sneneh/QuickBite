package quickbite.client;

import quickbite.protocol.FrameProtocol;
import quickbite.threads.CashierWorker;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.InputMismatchException;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Scanner;

public class MainClient {
    public static void main(String[] args) {
        // STARTING THE CLIENT
        Scanner scanner = new Scanner(System.in);
        String host = "127.0.0.1";
        int port = 9090;

        try {
            System.out.println("=== QUICKBITE CLIENT ===");
            System.out.println("1 = Interactive Terminal (Test Orders, ACTIVE, HISTORY, 64KB Chunks)");
            System.out.println("2 = Stress Load Test (Find Server Throughput & Ceiling)");
            // CHOOSING A MODE
            int choice = scanner.nextInt();
            scanner.nextLine(); // Clear newline


            if (choice == 1) // MODE 1: INTERACTIVE CASHIER
            {
                // PUTTING THE SOCKET IN THE PARENTHESES TELLS JAVA THIS IS A RESOURCE I'M USING; PLEASE CLOSE IT WHEN I'M DONE.
                // THE DIFFERENCE FROM NORMAL TRY-CATCH-FINALLY THAT IN THE TRY-WITH-RESOURCES JAVA CLOSES IT FOR ME.
                try (Socket socket = new Socket(host, port);
                     DataInputStream in = new DataInputStream(socket.getInputStream());
                     DataOutputStream out = new DataOutputStream(socket.getOutputStream())) {

                    System.out.println("Connected! Type commands: ORDER:Burger | ACTIVE | HISTORY | CHUNK | QUIT");
                    List<String> cookedOrders = new ArrayList<>();
                    while (true) {
                        System.out.print("> ");
                        String input = scanner.nextLine().trim();

                        if (input.equalsIgnoreCase("CHUNK")) {
                            System.out.print("Receipt file path (Enter for sample-receipt.txt): ");
                            String receiptFileName = scanner.nextLine().trim();
                            if (receiptFileName.isEmpty()) {
                                receiptFileName = "sample-receipt.txt";
                            }
                            try {
                                String reply = sendReceiptFile(receiptFileName, in, out);
                                if (reply.equalsIgnoreCase("SERVER_BUSY")) {
                                    System.out.println("Server is full, please try again later.");
                                    break;
                                }
                                System.out.println(reply);
                            } catch (FileNotFoundException e) {
                                System.out.println("Receipt file not found: " + receiptFileName);
                            }

                        } else {
                            if (input.equalsIgnoreCase("QUIT") && !cookedOrders.isEmpty()) {
                                String answer;
                                do {
                                    System.out.print("Send today's receipt before leaving? (y/n) ");
                                    answer = scanner.nextLine().trim();
                                } while (!answer.equalsIgnoreCase("y") && !answer.equalsIgnoreCase("n"));

                                if (answer.equalsIgnoreCase("y")) {
                                    String receiptPath = createDailyReceiptFile(cookedOrders);
                                    String receiptReply = sendReceiptFile(receiptPath, in, out);
                                    if (receiptReply.equalsIgnoreCase("SERVER_BUSY")) {
                                        System.out.println("Server is full, please try again later.");
                                        break;
                                    }
                                    System.out.println(receiptReply);
                                }
                            }

                            FrameProtocol.sendText(out, input);
                            String reply = new String(FrameProtocol.readFrame(in), StandardCharsets.UTF_8);
                            if (reply.equalsIgnoreCase("SERVER_BUSY")) {
                                System.out.println("Server is full, please try again later.");
                                break;
                            }
                            if (reply.startsWith("COOKED")) {
                                cookedOrders.add(input);
                            }
                            System.out.println(reply);
                            if (input.equalsIgnoreCase("QUIT")) break;
                        }
                    }
                }

            }
            else if (choice == 2) // MODE 2: STRESS TEST
            {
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
                    workers[i].start(); // Start each cashier thread
                }

                long cookedOrders = 0;
                int rejectedCashiers = 0;
                int failedCashiers = 0;
                for (CashierWorker w : workers) {
                    w.join(); // Wait for all cashiers to finish
                    cookedOrders += w.getCookedOrderCount();
                    if (w.wasRejected()) {
                        rejectedCashiers++;
                    } else if (w.hasFailed()) {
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

    private static String createDailyReceiptFile(List<String> cookedOrders) throws IOException {
        String fileName = "daily-receipt-" + System.currentTimeMillis() + ".txt";
        StringBuilder contents = new StringBuilder("Date: ")
                .append(LocalDate.now())
                .append(System.lineSeparator())
                .append("Cooked orders:")
                .append(System.lineSeparator());
        for (String order : cookedOrders) {
            contents.append(order).append(System.lineSeparator());
        }
        contents.append("Total orders: ").append(cookedOrders.size()).append(System.lineSeparator());
        Files.writeString(Path.of(fileName), contents.toString(), StandardCharsets.UTF_8);
        return fileName;
    }

    private static String sendReceiptFile(String receiptFileName, DataInputStream in, DataOutputStream out) throws IOException {
        byte[] prefix = "CHUNK:".getBytes(StandardCharsets.US_ASCII);
        byte[] chunk = new byte[FrameProtocol.CHUNK_SIZE];

        try (InputStream receipt = new FileInputStream(receiptFileName)) {
            int bytesRead;
            while ((bytesRead = receipt.read(chunk)) != -1) {
                byte[] packet = new byte[prefix.length + bytesRead];
                System.arraycopy(prefix, 0, packet, 0, prefix.length); // COPY PREFIX TO THE START OF THE PACKET
                System.arraycopy(chunk, 0, packet, prefix.length, bytesRead); // COPY THE FILE BYTES AFTER THE PREFIX
                FrameProtocol.sendBytes(out, packet);
            }
        }

        FrameProtocol.sendText(out, "CHUNK_DONE");
        return new String(FrameProtocol.readFrame(in), StandardCharsets.UTF_8);
    }
}
