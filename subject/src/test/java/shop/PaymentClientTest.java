package shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class PaymentClientTest {

  private final FakeGateway gateway = new FakeGateway();
  private final PaymentClient client = new PaymentClient(gateway.url(), Duration.ofSeconds(2));

  @AfterEach
  void stopGateway() {
    gateway.close();
  }

  @Test
  void anApprovedChargeReturnsTheGatewayId() {
    assertThat(client.charge("cust-1-2026-11-02", Money.of("12.00")).id()).isEqualTo("ch_1");
  }

  @Test
  void sendsTheAmountAsADecimalString() {
    client.charge("cust-1-2026-11-02", Money.of("12.00"));

    assertThat(gateway.requests).singleElement().asString().contains("\"amount\":\"12.00\"");
  }

  @Test
  void aDeclinedChargeThrowsWithTheReason() {
    gateway.mode = FakeGateway.Mode.DECLINE;

    assertThatThrownBy(() -> client.charge("cust-1-2026-11-02", Money.of("12.00")))
        .isInstanceOf(PaymentDeclinedException.class)
        .hasMessage("Payment declined: insufficient_funds");
  }

  @Test
  void aGatewayErrorIsReported() {
    gateway.mode = FakeGateway.Mode.ERROR;

    assertThatThrownBy(() -> client.charge("cust-1-2026-11-02", Money.of("12.00")))
        .isInstanceOf(PaymentGatewayException.class)
        .hasMessageContaining("Unexpected gateway status 500");
  }

  @Test
  void anUnreachableGatewayIsReported() {
    PaymentClient offline = new PaymentClient(URI.create("http://127.0.0.1:1"), Duration.ofSeconds(1));

    assertThatThrownBy(() -> offline.charge("cust-1-2026-11-02", Money.of("12.00")))
        .isInstanceOf(PaymentGatewayException.class)
        .hasMessageContaining("unreachable");
  }
}
