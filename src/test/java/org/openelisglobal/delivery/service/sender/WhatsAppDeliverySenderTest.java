package org.openelisglobal.delivery.service.sender;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.openelisglobal.delivery.valueholder.DeliveryChannel;
import org.openelisglobal.notification.valueholder.NotificationChannel;

/**
 * The WhatsApp sender talks to Twilio's messages API. These tests stand a small
 * server in for Twilio and read what the sender posts to it.
 */
public class WhatsAppDeliverySenderTest {

    private HttpServer twilio;
    private final AtomicReference<Map<String, String>> posted = new AtomicReference<>();
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final WhatsAppDeliverySender sender = new WhatsAppDeliverySender();

    @Before
    public void startFakeTwilio() throws IOException {
        twilio = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        twilio.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, String> fields = new HashMap<>();
            for (String pair : body.split("&")) {
                String[] keyAndValue = pair.split("=", 2);
                fields.put(keyAndValue[0],
                        URLDecoder.decode(keyAndValue.length > 1 ? keyAndValue[1] : "", StandardCharsets.UTF_8));
            }
            posted.set(fields);
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] answer = "{\"sid\":\"SM123\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(201, answer.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(answer);
            }
        });
        twilio.start();
    }

    @After
    public void stopFakeTwilio() {
        twilio.stop(0);
    }

    private DeliveryChannel channel(String countryCode) {
        DeliveryChannel channel = new DeliveryChannel();
        channel.setActive(true);
        channel.setHost("http://127.0.0.1:" + twilio.getAddress().getPort() + "/Messages.json");
        channel.setUsername("ACtest");
        channel.setSecret("token");
        channel.setSenderAddress("+14155550100");
        channel.setCountryCode(countryCode);
        return channel;
    }

    private DeliveryMessage message(String address, String templateId, Map<String, String> variables) {
        return new DeliveryMessage(NotificationChannel.WHATSAPP, address, "Glucose results ready",
                "Glucose results are ready. Please contact your clinician or the laboratory.", templateId, variables);
    }

    @Test
    public void putsTheLabsCountryCodeInFrontOfALocalNumber() {
        sender.send(channel("+91"), message("098765 43210", null, null));

        assertEquals("whatsapp:+919876543210", posted.get().get("To"));
        assertEquals("whatsapp:+14155550100", posted.get().get("From"));
    }

    @Test
    public void keepsANumberThatAlreadyHasItsCountryCode() {
        sender.send(channel("+91"), message("+44 7700 900123", null, null));

        assertEquals("whatsapp:+447700900123", posted.get().get("To"));
    }

    @Test
    public void sendsTheApprovedTemplateWithItsVariables() {
        String id = sender.send(channel("+91"), message("9876543210", "HXabc123", Map.of("1", "Glucose")));

        assertEquals("SM123", id);
        assertEquals("HXabc123", posted.get().get("ContentSid"));
        assertEquals("{\"1\":\"Glucose\"}", posted.get().get("ContentVariables"));
        assertFalse("a template message carries no free text", posted.get().containsKey("Body"));
        assertTrue(authorization.get().startsWith("Basic "));
    }

    @Test
    public void sendsPlainTextWhenThereIsNoTemplate() {
        sender.send(channel("+91"), message("9876543210", null, null));

        assertEquals("Glucose results are ready. Please contact your clinician or the laboratory.",
                posted.get().get("Body"));
        assertNull(posted.get().get("ContentSid"));
    }
}
