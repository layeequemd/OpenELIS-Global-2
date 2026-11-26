package org.openelisglobal.payment.gateway;

/**
 * A payment link as the gateway currently sees it: its status (Razorpay:
 * created, partially_paid, paid, cancelled or expired) and, once paid, the id
 * of the captured payment. capturedPaymentId is null until then.
 */
public record PaymentLinkState(String status, String capturedPaymentId) {
}
