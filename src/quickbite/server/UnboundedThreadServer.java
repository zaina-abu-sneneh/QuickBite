package quickbite.server;

import quickbite.state.ServerRegistry;
import quickbite.threads.KitchenWorker;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

public class UnboundedThreadServer {
    public static void runServer(int port, ServerRegistry registry, long orderProcessingDelayMillis) throws IOException {
        ServerSocket serverSocket = new ServerSocket(port);
        while (true) {
            Socket client = serverSocket.accept();
            KitchenWorker worker = new KitchenWorker(client, registry, orderProcessingDelayMillis);
            worker.start(); // Spawns a new thread for each client
        }
    }
}
