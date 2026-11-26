package org.openelisglobal.payment;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.openelisglobal.payment.gateway.PaymentGatewayException;
import org.openelisglobal.payment.gateway.PaymentLinkState;
import org.openelisglobal.payment.gateway.RazorpayPaymentGatewayClient;

/**
 * Reading Razorpay's payment link and payment responses for the "check with
 * Razorpay" refresh. Shapes follow Razorpay's fetch-payment-link and
 * fetch-payment responses, trimmed to the fields that matter.
 */
public class RazorpayPaymentStateTest {

    @Test
    public void paidLinkGivesTheCapturedPaymentId() {
        PaymentLinkState state = RazorpayPaymentGatewayClient.parsePaymentLinkState(
                "{\"id\":\"plink_1\",\"status\":\"paid\",\"payments\":[{\"payment_id\":\"pay_failed\","
                        + "\"status\":\"failed\"},{\"payment_id\":\"pay_ok\",\"status\":\"captured\"}]}");

        assertEquals("paid", state.status());
        assertEquals("pay_ok", state.capturedPaymentId());
    }

    @Test
    public void unpaidLinkHasNoPaymentId() {
        PaymentLinkState state = RazorpayPaymentGatewayClient
                .parsePaymentLinkState("{\"id\":\"plink_1\",\"status\":\"created\",\"payments\":null}");

        assertEquals("created", state.status());
        assertNull(state.capturedPaymentId());
    }

    @Test
    public void linkWithoutPaymentsFieldHasNoPaymentId() {
        PaymentLinkState state = RazorpayPaymentGatewayClient
                .parsePaymentLinkState("{\"id\":\"plink_1\",\"status\":\"expired\"}");

        assertEquals("expired", state.status());
        assertNull(state.capturedPaymentId());
    }

    @Test(expected = PaymentGatewayException.class)
    public void linkWithoutStatusIsRejected() {
        RazorpayPaymentGatewayClient.parsePaymentLinkState("{\"id\":\"plink_1\"}");
    }

    @Test
    public void fullRefundIsRecognised() {
        assertTrue(RazorpayPaymentGatewayClient.parseFullyRefunded(
                "{\"id\":\"pay_1\",\"status\":\"refunded\",\"refund_status\":\"full\",\"amount_refunded\":47200}"));
    }

    @Test
    public void partialOrNoRefundIsNotAFullRefund() {
        assertFalse(RazorpayPaymentGatewayClient
                .parseFullyRefunded("{\"id\":\"pay_1\",\"status\":\"captured\",\"refund_status\":\"partial\"}"));
        assertFalse(RazorpayPaymentGatewayClient
                .parseFullyRefunded("{\"id\":\"pay_1\",\"status\":\"captured\",\"refund_status\":null}"));
        assertFalse(RazorpayPaymentGatewayClient.parseFullyRefunded("{\"id\":\"pay_1\",\"status\":\"captured\"}"));
    }
}
