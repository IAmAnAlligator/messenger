package com.jeannimi.messenger.integration.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.jeannimi.messenger.adapter.out.notification.FcmCompatiblePushService;
import java.security.Security;
import nl.martijndwars.webpush.Encoding;
import nl.martijndwars.webpush.Notification;
import org.apache.http.Header;
import org.apache.http.client.methods.HttpPost;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class FcmCompatiblePushServiceIT {

  private static final String VAPID_PUBLIC_KEY =
      "BGgL7I82SAQM78oyGwaJdrQFhVfZqL9h4Y18BLtgJQ-9pSGXwxqAWQudqmcv41RcWgk1ssUeItv4-8khxbhYveM=";

  private static final String VAPID_PRIVATE_KEY = "ANlfcVVFB4JiMYcI74_h9h04QZ1Ks96AyEa1yrMgDwn3";

  private static final String P256DH =
      "BGgL7I82SAQM78oyGwaJdrQFhVfZqL9h4Y18BLtgJQ-9pSGXwxqAWQudqmcv41RcWgk1ssUeItv4-8khxbhYveM=";

  private static final String AUTH = "IOScBh9LW5mJ_K2JwXyNqQ==";

  private static final String FCM_ENDPOINT = "https://fcm.googleapis.com/fcm/send/test-token";

  private static final String PUSH_ENDPOINT = "https://push.example.com/subscription/test";

  private static final String SUBJECT = "mailto:test@example.com";

  private static FcmCompatiblePushService pushService;

  @BeforeAll
  static void setUp() throws Exception {
    if (Security.getProvider("BC") == null) {
      Security.addProvider(new BouncyCastleProvider());
    }

    pushService = new FcmCompatiblePushService(VAPID_PUBLIC_KEY, VAPID_PRIVATE_KEY, SUBJECT);
  }

  @Test
  void shouldPreparePostForFcmEndpoint() throws Exception {
    Notification notification = createNotification(FCM_ENDPOINT);

    HttpPost request = pushService.preparePost(notification, Encoding.AES128GCM);

    assertThat(request).isNotNull();
    assertThat(request.getMethod()).isEqualTo("POST");

    assertThat(request.getURI().toString()).isEqualTo("https://fcm.googleapis.com/wp/test-token");

    assertThat(request.getEntity()).isNotNull();
    assertThat(request.getEntity().getContentLength()).isPositive();

    assertThat(request.getFirstHeader("Content-Encoding").getValue()).isEqualTo("aes128gcm");

    assertThat(request.getFirstHeader("Content-Type").getValue())
        .isEqualTo("application/octet-stream");

    assertThat(request.getFirstHeader("TTL")).isNotNull();

    assertThat(request.getFirstHeader("Authorization"))
        .isNotNull()
        .extracting(Header::getValue)
        .asString()
        .startsWith("vapid t=");
  }

  @Test
  void shouldRemoveTrailingPaddingFromCryptoKeyHeader() throws Exception {
    Notification notification = createNotification(FCM_ENDPOINT);

    HttpPost request = pushService.preparePost(notification, Encoding.AES128GCM);

    Header cryptoKey = request.getFirstHeader("Crypto-Key");

    assertThat(cryptoKey).isNotNull();
    assertThat(cryptoKey.getValue()).startsWith("p256ecdsa=");
    assertThat(cryptoKey.getValue()).doesNotEndWith("=");
  }

  @Test
  void shouldPreserveOriginalEndpointForNonFcmSubscription() throws Exception {
    Notification notification = createNotification(PUSH_ENDPOINT);

    HttpPost request = pushService.preparePost(notification, Encoding.AES128GCM);

    assertThat(request.getURI().toString()).isEqualTo(PUSH_ENDPOINT);
  }

  @Test
  void shouldPreserveCryptoKeyHeaderWithoutTrailingPadding() throws Exception {
    Notification notification = createNotification(FCM_ENDPOINT);

    HttpPost request = pushService.preparePost(notification, Encoding.AES128GCM);

    String cryptoKey = request.getFirstHeader("Crypto-Key").getValue();

    assertThat(cryptoKey).startsWith("p256ecdsa=").doesNotEndWith("=").isNotEmpty();
  }

  private Notification createNotification(String endpoint) throws Exception {

    return new Notification(endpoint, P256DH, AUTH, "Integration test notification");
  }
}
