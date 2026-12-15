package shop;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Charges an order through the payment gateway's HTTP API. */
public class PaymentClient {

  public record Charge(String id, Money amount) {}

  private static final Pattern ID = Pattern.compile("\"id\"\\s*:\\s*\"([^\"]+)\"");
  private static final Pattern REASON = Pattern.compile("\"reason\"\\s*:\\s*\"([^\"]+)\"");

  private final URI baseUrl;
  private final HttpClient http;
  private final Duration timeout;

  public PaymentClient(URI baseUrl, Duration timeout) {
    this.baseUrl = baseUrl;
    this.timeout = timeout;
    this.http = HttpClient.newBuilder().connectTimeout(timeout).build();
  }

  public Charge charge(String orderRef, Money amount) {
    String body =
        "{\"orderRef\":\"" + orderRef + "\",\"amount\":\"" + amount + "\",\"currency\":\"USD\"}";
    HttpRequest request =
        HttpRequest.newBuilder(baseUrl.resolve("/charges"))
            .timeout(timeout)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
    HttpResponse<String> response;
    try {
      response = http.send(request, HttpResponse.BodyHandlers.ofString());
    } catch (IOException e) {
      throw new PaymentGatewayException("Payment gateway unreachable at " + baseUrl, e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new PaymentGatewayException("Interrupted while charging " + orderRef, e);
    }
    return switch (response.statusCode()) {
      case 201 -> new Charge(extract(ID, response.body()), amount);
      case 402 -> throw new PaymentDeclinedException(extract(REASON, response.body()));
      default ->
          throw new PaymentGatewayException(
              "Unexpected gateway status " + response.statusCode() + " for " + orderRef, null);
    };
  }

  private static String extract(Pattern pattern, String json) {
    Matcher m = pattern.matcher(json);
    if (!m.find()) {
      throw new PaymentGatewayException("Unreadable gateway response: " + json, null);
    }
    return m.group(1);
  }
}
