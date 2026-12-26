package quickbite.protocol;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
/*
This file solves one problem
HOW CAN CLIENT AND SERVER KNOW WHERE ONE MESSAGE ENDS AND ANOTHER BEGINS?
TCP sends a stream of bytes, so it does not preserve messages.
 */
public class FrameProtocol {
    // test chunk size
    // The client uses this as the maximum amount of receipt-file data it reads into one chunk.
    public static final int CHUNK_SIZE = 64 * 1024; // 64 KB, 65536 bytes
    public static final int MAX_FRAME_SIZE = 10 * 1024 * 1024; // 10 MB

    // Send a message with a 4-byte length header
    public static void sendText(DataOutputStream out, String message) throws IOException {
        byte[] data = message.getBytes(StandardCharsets.UTF_8);
        sendBytes(out, data);
    }

    // Send raw bytes (used for 64 KB chunks) with a 4-byte length header
    public static void sendBytes(DataOutputStream out, byte[] data) throws IOException {
        out.writeInt(data.length); // Header: "Next N bytes are one message"
        out.write(data);           // Body: Actual message
        out.flush();
    }

    // Read one complete length-prefixed message
    // The server receives each frame using readFrame() and processes it in KitchenWorker.
    public static byte[] readFrame(DataInputStream in) throws IOException {
        int length = in.readInt(); // Read the 4-byte header first
        if (length < 0 || length > MAX_FRAME_SIZE) {
            throw new IOException("Invalid frame length: " + length);
        }
        byte[] data = new byte[length];
        in.readFully(data);        // Read exact N bytes
        // we use readFully because TCP does not guarantee that all bytes arrive together
        // readFully() combines those parts until all 100 bytes have arrived.
        return data;
    }
}
