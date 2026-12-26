package quickbite.server;

import quickbite.state.ServerRegistry;
import quickbite.threads.KitchenWorker;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

public class SingleThreadServer {
    public static void runServer(int port, ServerRegistry registry, long orderProcessingDelayMillis) throws IOException {
        ServerSocket serverSocket = new ServerSocket(port);
        while (true) {
            Socket client = serverSocket.accept();
            // Handled directly on the single main thread (blocking baseline)
            KitchenWorker.handleConnection(client, registry, orderProcessingDelayMillis);
        }
    }
}
