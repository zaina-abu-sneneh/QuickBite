package quickbite.threads;

import quickbite.protocol.FrameProtocol;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class CashierWorker extends Thread {
    private final String host;
    private final int port;
    private final int cashierNumber;
    private final int orderCount;
    private final AtomicInteger cookedOrderCount = new AtomicInteger();
    private final AtomicBoolean rejected = new AtomicBoolean();
    private final AtomicBoolean failed = new AtomicBoolean();

    public CashierWorker(String host, int port, int cashierNumber, int orderCount) {
        this.host = host;
        this.port = port;
        this.cashierNumber = cashierNumber;
        this.orderCount = orderCount;
    }

    public int getCookedOrderCount() {
        return cookedOrderCount.get();
    }

    public boolean wasRejected() {
        return rejected.get();
    }

    public boolean hasFailed() {
        return failed.get();
    }

    @Override
    public void run() {
        try (Socket socket = new Socket(host, port)) {
            DataInputStream in = new DataInputStream(socket.getInputStream());
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());

            Thread replyReader = new Thread(() -> readReplies(socket, in),
                    "cashier-" + cashierNumber + "-reply-reader");
            replyReader.start();

            try {
                for (int i = 1; i <= orderCount && !rejected.get(); i++) {
                    String order = "ORDER:Cashier" + cashierNumber + "_Burger" + i;
                    FrameProtocol.sendText(out, order);
                }
                if (!rejected.get()) {
                    FrameProtocol.sendText(out, "QUIT");
                }
            } catch (IOException e) {
                if (!rejected.get()) {
                    failed.set(true);
                }
                try {
                    socket.close();
                } catch (IOException closeException) {
                    failed.set(true);
                }
            }

            replyReader.join();
        } catch (IOException e) {
            if (!rejected.get()) {
                failed.set(true);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (!rejected.get()) {
                failed.set(true);
            }
        }
    }

    private void readReplies(Socket socket, DataInputStream in) {
        try {
            while (true) {
                String reply = new String(FrameProtocol.readFrame(in), StandardCharsets.UTF_8);
                if (reply.equalsIgnoreCase("SERVER_BUSY")) {
                    rejected.set(true);
                    socket.close();
                    return;
                }
                if (reply.startsWith("COOKED")) {
                    cookedOrderCount.incrementAndGet();
                }
                if (reply.equalsIgnoreCase("GOODBYE")) {
                    return;
                }
            }
        } catch (IOException e) {
            if (!rejected.get()) {
                failed.set(true);
            }
        }
    }
}
