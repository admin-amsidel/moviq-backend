/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.config.AppProperties;
import com.moviq.backend.exception.BusinessRuleException;
import com.moviq.backend.util.Hashing;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Razorpay's REST API, as in Company Portal: orders for the checkout window, the payment it made (with the card's
 * network and last 4 digits, or the UPI ID), capture of an authorized payment, and refunds. Each brand may have its own
 * account (its money settles to its own bank); otherwise the company's default keys (RAZORPAY_KEY_ID / _SECRET) are used.
 * Card numbers never reach the portal: they are typed into Razorpay's window.
 */
@Slf4j
@Component
public class RazorpayClient {

    private final AppProperties.Razorpay config;
    private final RestClient client;

    public RazorpayClient(AppProperties props, RestClient.Builder externalRestClientBuilder) {
        this.config = props.razorpay();
        this.client = externalRestClientBuilder.baseUrl(config.api()).build();
    }

    /** A Razorpay account: the key id shown to the checkout and the secret used to call the API. */
    public record Keys(String keyId, String keySecret) {

        public boolean ready() {
            return keyId != null && !keyId.isBlank() && keySecret != null && !keySecret.isBlank();
        }

        /** TEST or LIVE, from the key id. */
        public String mode() {
            return keyId != null && keyId.startsWith("rzp_live_") ? "LIVE" : "TEST";
        }
    }

    /** A payment as Razorpay reports it (amount in the smallest unit, e.g. paise). */
    public record GatewayPayment(String id, String orderId, String status, long amount, String currency, String method, String cardNetwork,
            String cardLast4, String vpa, String bank, String wallet, String errorDescription) {

        /** Where the money came from, for the payment record (and refunds). */
        public String detail() {
            if (cardLast4 != null) {
                return (cardNetwork == null ? "Card" : cardNetwork) + " •••• " + cardLast4;
            }
            if (vpa != null) {
                return vpa;
            }
            return bank != null ? bank : wallet;
        }
    }

    public record GatewayRefund(String id, long amount, String status) {
    }

    public boolean configured() {
        return config.configured();
    }

    /** The brand's own account when it has one, else the company's default account (RAZORPAY_KEY_ID / _SECRET). */
    public Keys keysFor(com.moviq.backend.entity.Brand brand) {
        if (brand != null && brand.razorpayReady()) {
            return new Keys(brand.getRazorpayKeyId(), brand.getRazorpayKeySecret());
        }
        return new Keys(config.keyId(), config.keySecret());
    }

    /** Makes the order the checkout window pays; notes are shown in the Razorpay dashboard. */
    @SuppressWarnings("unchecked")
    public String createOrder(Keys keys, long amountMinor, String currency, String receipt, Map<String, String> notes) {
        Map<String, Object> response = call(keys, "POST", "/orders",
                Map.of("amount", amountMinor, "currency", currency, "receipt", receipt, "notes", notes));
        return (String) response.get("id");
    }

    public String createOrder(Keys keys, long amountMinor, String currency, String receipt) {
        return createOrder(keys, amountMinor, currency, receipt, Map.of());
    }

    /** One payment, with its card details. */
    public GatewayPayment payment(Keys keys, String paymentId) {
        return payment(call(keys, "GET", "/payments/" + paymentId + "?expand[]=card", null));
    }

    /** Every attempt to pay an order. */
    @SuppressWarnings("unchecked")
    public List<GatewayPayment> orderPayments(Keys keys, String orderId) {
        Map<String, Object> r = call(keys, "GET", "/orders/" + orderId + "/payments", null);
        List<GatewayPayment> out = new ArrayList<>();
        Object items = r.get("items");
        if (items instanceof List<?> list) {
            list.forEach(p -> out.add(payment((Map<String, Object>) p)));
        }
        return out;
    }

    /** Takes an authorized payment (when the account does not capture by itself). */
    public GatewayPayment capture(Keys keys, String paymentId, long amountMinor, String currency) {
        return payment(call(keys, "POST", "/payments/" + paymentId + "/capture", Map.of("amount", amountMinor, "currency", currency)));
    }

    /** Gives money back to the card or UPI ID it came from. */
    public GatewayRefund refund(Keys keys, String paymentId, long amountMinor, Map<String, String> notes) {
        Map<String, Object> r = call(keys, "POST", "/payments/" + paymentId + "/refund", Map.of("amount", amountMinor, "notes", notes));
        return new GatewayRefund((String) r.get("id"), num(r.get("amount")), (String) r.get("status"));
    }

    /** Checkout signature = HMAC-SHA256(orderId + "|" + paymentId, key secret). */
    public boolean verifySignature(Keys keys, String orderId, String paymentId, String signature) {
        if (signature == null) {
            return false;
        }
        String expected = Hashing.hmacSha256Hex(keys.keySecret(), orderId + "|" + paymentId);
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> call(Keys keys, String method, String path, Object body) {
        if (!keys.ready()) {
            throw new BusinessRuleException("PAYMENTS_NOT_CONFIGURED",
                    "Online payment is not set up yet: add the brand's Razorpay keys on the Brands page (or the company's RAZORPAY_KEY_ID / RAZORPAY_KEY_SECRET)");
        }
        try {
            RestClient.RequestBodySpec spec = client.method(org.springframework.http.HttpMethod.valueOf(method)).uri(path)
                    .headers(h -> h.setBasicAuth(keys.keyId(), keys.keySecret()));
            if (body != null) {
                spec.body(body);
            }
            Map<String, Object> r = spec.retrieve().body(Map.class);
            return r == null ? Map.of() : r;
        } catch (RestClientResponseException e) {
            log.warn("Razorpay {} {} answered {}: {}", method, path, e.getStatusCode(), e.getResponseBodyAsString());
            String why = e.getStatusCode().value() == 401 ? "the Razorpay keys were refused (check them on the Brands page)" : "Razorpay refused the request";
            throw new BusinessRuleException("PAYMENT_PROVIDER_ERROR", "Online payment failed: " + why);
        } catch (RestClientException e) {
            log.warn("Razorpay {} {} failed: {}", method, path, e.getMessage());
            throw new BusinessRuleException("PAYMENT_PROVIDER_ERROR", "Razorpay could not be reached; try again in a moment");
        }
    }

    @SuppressWarnings("unchecked")
    private static GatewayPayment payment(Map<String, Object> p) {
        Map<String, Object> card = p.get("card") instanceof Map<?, ?> c ? (Map<String, Object>) c : Map.of();
        return new GatewayPayment((String) p.get("id"), (String) p.get("order_id"), (String) p.get("status"), num(p.get("amount")),
                (String) p.get("currency"), (String) p.get("method"), (String) card.get("network"), (String) card.get("last4"), (String) p.get("vpa"),
                (String) p.get("bank"), (String) p.get("wallet"), (String) p.get("error_description"));
    }

    private static long num(Object o) {
        return o instanceof Number n ? n.longValue() : o == null ? 0 : Long.parseLong(o.toString());
    }
}
