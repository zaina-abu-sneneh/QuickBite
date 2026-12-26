package quickbite.server;

import quickbite.protocol.FrameProtocol;
import quickbite.state.ServerRegistry;
import quickbite.threads.KitchenWorker;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.*;
// This server handles several cashiers at once, but limits both its worker threads and its waiting queue.
public class BoundedPoolServer {
    public static void runServer(int port, ServerRegistry registry, int poolSize, int queueSize,
                                 long orderProcessingDelayMillis) throws IOException {
        ThreadPoolExecutor pool = new ThreadPoolExecutor(
                poolSize, // the number of threads to keep in the pool, even if they are idle
                poolSize, // the maximum number of threads to allow in the pool
                60L, // this is the maximum time that excess idle threads will wait for new tasks before terminating.
                TimeUnit.SECONDS, // SAYS THAT 60L IS MEASURED IN SECONDS
                new ArrayBlockingQueue<>(queueSize)
        );

        ServerSocket serverSocket = new ServerSocket(port);
        while (true) {
            Socket client = serverSocket.accept();
            try {
                /*
                If a worker thread is available, the pool runs it.
                If all workers are busy but the queue has room, the task waits.
                The pool runs KitchenWorker.run() on one of its own threads; it does not create a new thread for every cashier.
                 */
                pool.execute(new KitchenWorker(client, registry, orderProcessingDelayMillis));
            } catch (RejectedExecutionException e) {
                Thread rejectionHandler = new Thread(() -> {
                    try (Socket rejectedClient = client) {
                        rejectedClient.setSoTimeout(5000);
                        DataOutputStream out = new DataOutputStream(rejectedClient.getOutputStream());
                        FrameProtocol.sendText(out, "SERVER_BUSY");
                        rejectedClient.shutdownOutput();

                        InputStream in = rejectedClient.getInputStream();
                        byte[] buffer = new byte[1024];
                        while (in.read(buffer) != -1) {
                            // Discard any orders the client already sent.
                        }
                    } catch (IOException ioException) {
                        System.err.println("Could not finish rejecting client: " + ioException.getMessage());
                    }
                }, "busy-client-handler");
                rejectionHandler.start();
            }
        }
    }
}
