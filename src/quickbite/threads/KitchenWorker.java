package quickbite.threads;

import quickbite.protocol.FrameProtocol;
import quickbite.state.ClientStatus;
import quickbite.state.ServerRegistry;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
/*
This class contains the server-side logic for one client connection: it reads requests, handles commands, sends replies, and records the connection when it ends.

In thread-per-client mode, KitchenWorker runs inside a new thread.
In the bounded pool, the thread pool executes the same KitchenWorker.
 */
public class KitchenWorker extends Thread {
    private final Socket socket;
    private final ServerRegistry registry;
    private final long orderProcessingDelayMillis;

    public KitchenWorker(Socket socket, ServerRegistry registry, long orderProcessingDelayMillis) {
        this.socket = socket;
        this.registry = registry;
        this.orderProcessingDelayMillis = orderProcessingDelayMillis;
    }

    @Override
    public void run() {
        handleConnection(socket, registry, orderProcessingDelayMillis);
    }

    // Shared logic so SingleThreadServer can also use it without calling .run() on a Thread
    public static void handleConnection(Socket socket, ServerRegistry registry, long orderProcessingDelayMillis) {
        // START OF CONNECTION SETUP
        int id = registry.generateClientId();
        String ip = socket.getInetAddress().getHostAddress();
        long startTime = System.currentTimeMillis();
        ClientStatus status = ClientStatus.DISCONNECTED;

        // PREPARE RECEIPT FILE INFORMATION : Cahier-<id>-receipt-<number>.txt
        int receiptNumber = 1;
        String receiptFileName = "Cashier-" + id + "-receipt-" + receiptNumber + ".txt";
        FileOutputStream receiptOutput = null;

        registry.addActiveClient(id, ip, startTime);

        try {
            DataInputStream in = new DataInputStream(socket.getInputStream());
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());
            long chunkBytes = 0;

            while (true) {
                // READING EACH MESSAGE
                byte[] frame = FrameProtocol.readFrame(in);
                registry.recordRequest(frame.length + 4);
                String command = new String(frame, StandardCharsets.UTF_8).trim();
                // EXTRACT THE COMMAND PART BEFORE ANY PAYLOAD
                int colonIndex = command.indexOf(':');
                String commandType = colonIndex >= 0
                        ? command.substring(0, colonIndex + 1)
                        : command;
                commandType = commandType.toUpperCase(Locale.ROOT);

                boolean quitRequested = false;

                switch (commandType) {
                    case "ORDER:" -> {
                        registry.recordOrder();
                        Thread.sleep(orderProcessingDelayMillis);
                        FrameProtocol.sendText(out, "COOKED -> " + command);
                    }
                    case "CHUNK:" -> {
                        if (receiptOutput == null) {
                            receiptOutput = new FileOutputStream(receiptFileName);
                        }
                        receiptOutput.write(frame, "CHUNK:".length(), frame.length - "CHUNK:".length());
                        chunkBytes += frame.length - "CHUNK:".length();
                    }
                    case "CHUNK_DONE" -> {
                        if (receiptOutput == null) {
                            receiptOutput = new FileOutputStream(receiptFileName);
                        }
                        receiptOutput.close();
                        receiptOutput = null;
                        FrameProtocol.sendText(out, "RECEIVED RECEIPT FILE (" + chunkBytes + " bytes), saved as " + receiptFileName);
                        chunkBytes = 0;
                        receiptNumber++;
                        receiptFileName = "Cashier-" + id + "-receipt-" + receiptNumber + ".txt";
                    }
                    case "ACTIVE" -> {
                        FrameProtocol.sendText(out, registry.getActiveReport());
                    }
                    case "HISTORY" -> {
                        FrameProtocol.sendText(out, registry.getHistoryReport());
                    }
                    case "QUIT" -> {
                        status = ClientStatus.SHIFT_COMPLETED;
                        FrameProtocol.sendText(out, "GOODBYE");
                        quitRequested = true;
                    }
                    default -> {
                        // Safety net: Always reply so the client never freezes on a typo!
                        FrameProtocol.sendText(out, "INVALID COMMAND. Use: ORDER:item | ACTIVE | HISTORY | CHUNK | QUIT");
                    }
                }

                if (quitRequested) break;
            }
        } catch (EOFException e) {
            // EOFException can happen when the client closes while the worker is reading a frame.
            // The client closed the connection without sending QUIT.
        } catch (SocketException e) {
            System.err.println("Connection error for Cashier-" + id + " (" + ip + "): " + e.getMessage());
        } catch (IOException e) {
            System.err.println("I/O error for Cashier-" + id + " (" + ip + "): " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("Kitchen worker interrupted for Cashier-" + id);
        } finally {
            registry.moveClientToHistory(id, ip, startTime, status);
            if (receiptOutput != null) {
                try {
                    receiptOutput.close();
                } catch (IOException e) {
                    System.err.println("Could not close receipt file for Cashier-" + id + ": " + e.getMessage());
                }
            }
            try {
                socket.close();
            } catch (IOException e) {
                System.err.println("Could not close socket for Cashier-" + id + ": " + e.getMessage());
            }
        }
    }

}
