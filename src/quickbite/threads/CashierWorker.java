package quickbite.threads;

import quickbite.protocol.FrameProtocol;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.Socket;

public class CashierWorker extends Thread {
    private final String host;
    private final int port;
    private final int cashierNumber;
    private final int orderCount;

    public CashierWorker(String host, int port, int cashierNumber, int orderCount) {
        this.host = host;
        this.port = port;
        this.cashierNumber = cashierNumber;
        this.orderCount = orderCount;
    }

    @Override
    public void run() {
        try (Socket socket = new Socket(host, port)) {
            DataInputStream in = new DataInputStream(socket.getInputStream());
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());

            // 1. Send all orders back-to-back (Pipelining - no waiting!)
            for (int i = 1; i <= orderCount; i++) {
                String order = "ORDER:Cashier" + cashierNumber + "_Burger" + i;
                FrameProtocol.sendText(out, order);
            }
            FrameProtocol.sendText(out, "QUIT");

            // 2. Read all replies
            for (int i = 1; i <= orderCount; i++) {
                String reply = new String(FrameProtocol.readFrame(in));
                if (reply.equalsIgnoreCase("SERVER_BUSY")) {
                    System.out.println("Cashier " + cashierNumber + " rejected (Queue Full!)");
                    return;
                }
            }
            FrameProtocol.readFrame(in); // Read GOODBYE
        } catch (Exception e) {
            System.out.println("Cashier " + cashierNumber + " connection error: " + e.getMessage());
        }
    }
}
