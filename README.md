# QuickBite

A Java TCP client-server restaurant ordering project. It demonstrates message framing, cashier connections, and different ways for a server to handle multiple clients.

## Features

- Three server designs: single-threaded, one thread per client, and a bounded thread pool.
- Two counter implementations for tracking server statistics: `synchronized` and `LongAdder`.
- Interactive client for sending orders, viewing active clients and connection history, and transferring a receipt file.
- Stress-test client mode for sending orders from multiple cashier threads.
- Length-prefixed TCP messages, so the client and server can identify where each message ends.

## Requirements

- JDK 17 or newer.

## Compile and run

Run these commands from the project root in PowerShell. Keep the server running in one terminal, then open a second terminal for the client.

```powershell
New-Item -ItemType Directory -Force out
$files = Get-ChildItem -Path src -Recurse -Filter *.java | ForEach-Object FullName
javac -d out $files
```

In the first terminal, start the server:

```powershell
java -cp out quickbite.server.MainServer
```

Choose a server design and counter type when prompted, then enter the order-processing delay in milliseconds (`0` means no added delay). If you choose the bounded thread pool, also enter the number of worker threads and the maximum queue size.

In the second terminal, start the client:

```powershell
java -cp out quickbite.client.MainClient
```

Choose **1** for the interactive client or **2** for the stress test. The server and client use `127.0.0.1:9090`.

## Interactive commands

- `ORDER:Burger` — send an order.
- `ACTIVE` — show currently connected cashiers.
- `HISTORY` — show finished connections.
- `CHUNK` — send a receipt file. Press Enter at the file-path prompt to use `sample-receipt.txt`.
- `QUIT` — end the cashier's session. If any orders were cooked, the client asks whether to create and send a daily receipt first.

The server saves transferred receipt files in the server process's current working directory.
