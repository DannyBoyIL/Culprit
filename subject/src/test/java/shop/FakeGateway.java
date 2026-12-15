package shop;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** An in-process stand-in for the payment gateway's sandbox. */
final class FakeGateway implements AutoCloseable {

  enum Mode {
    APPROVE,
    DECLINE,
    ERROR
  }

  final List<String> requests = new CopyOnWriteArrayList<>();
  volatile Mode mode = Mode.APPROVE;

  private final HttpServer server;
  private final AtomicInteger charges = new AtomicInteger();
  private final Duration coldStart;

  FakeGateway() {
    this(Duration.ZERO);
  }

  /** Like the real sandbox, the first request after start-up can be slow. */
  static FakeGateway withColdStart(Duration coldStart) {
    return new FakeGateway(coldStart);
  }

  private FakeGateway(Duration coldStart) {
    this.coldStart = coldStart;
    try {
      server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
    server.createContext("/charges", this::handle);
    server.setExecutor(Executors.newCachedThreadPool());
    server.start();
  }

  URI url() {
    return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
  }

  private void handle(HttpExchange exchange) throws IOException {
    requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
    if (charges.incrementAndGet() == 1 && !coldStart.isZero()) {
      sleep(coldStart);
    }
    switch (mode) {
      case APPROVE -> respond(exchange, 201, "{\"id\":\"ch_" + charges.get() + "\"}");
      case DECLINE -> respond(exchange, 402, "{\"reason\":\"insufficient_funds\"}");
      case ERROR -> respond(exchange, 500, "{\"error\":\"internal\"}");
    }
  }

  private static void respond(HttpExchange exchange, int status, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.sendResponseHeaders(status, bytes.length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(bytes);
    }
  }

  private static void sleep(Duration d) {
    try {
      Thread.sleep(d);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  @Override
  public void close() {
    server.stop(0);
  }
}
