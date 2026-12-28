package quickbite.client;

import quickbite.protocol.FrameProtocol;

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
import java.util.List;
import java.util.Locale;
import java.util.Scanner;

public class InteractiveClient {
    public static void run(String host, int port, Scanner scanner) throws IOException {
        try (Socket socket = new Socket(host, port);
             DataInputStream in = new DataInputStream(socket.getInputStream());
             DataOutputStream out = new DataOutputStream(socket.getOutputStream())) {

            System.out.println("Connected! Type commands: ORDER:Burger | ACTIVE | HISTORY | CHUNK | QUIT");
            List<String> cookedOrders = new ArrayList<>();
            while (true) {
                System.out.print("> ");
                String input = scanner.nextLine().trim();

                if (input.toUpperCase(Locale.ROOT).startsWith("CHUNK:")
                        || input.equalsIgnoreCase("CHUNK_DONE")) {
                    System.out.println("Use CHUNK to send a receipt file.");
                } else if (input.equalsIgnoreCase("CHUNK")) {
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
                System.arraycopy(prefix, 0, packet, 0, prefix.length);
                System.arraycopy(chunk, 0, packet, prefix.length, bytesRead);
                FrameProtocol.sendBytes(out, packet);
            }
        }

        FrameProtocol.sendText(out, "CHUNK_DONE");
        return new String(FrameProtocol.readFrame(in), StandardCharsets.UTF_8);
    }
}
