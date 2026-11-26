package org.openelisglobal.payment;

import static org.junit.Assert.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.Before;
import org.junit.Test;
import org.openelisglobal.payment.gateway.PaymentGatewayClient;
import org.openelisglobal.payment.gateway.PaymentGatewayDisabledException;
import org.openelisglobal.payment.gateway.PaymentGatewayProvider;
import org.openelisglobal.payment.gateway.PaymentLinkState;
import org.openelisglobal.payment.service.PaymentRefreshService;
import org.openelisglobal.payment.service.PaymentRefreshServiceImpl;
import org.openelisglobal.payment.service.PaymentService;
import org.openelisglobal.payment.valueholder.Payment;
import org.openelisglobal.payment.valueholder.PaymentStatus;

/**
 * "Check with Razorpay": asks Razorpay for a payment's current state and
 * applies it with the same status rules as the webhooks, for when a webhook was
 * missed.
 */
public class PaymentRefreshServiceTest {

    private PaymentService paymentService;
    private PaymentGatewayClient gateway;
    private PaymentRefreshService service;

    @Before
    public void setUp() {
        paymentService = mock(PaymentService.class);
        gateway = mock(PaymentGatewayClient.class);
        PaymentGatewayProvider provider = mock(PaymentGatewayProvider.class);
        when(provider.current()).thenReturn(gateway);
        when(gateway.isEnabled()).thenReturn(true);
        service = new PaymentRefreshServiceImpl(paymentService, provider);
    }

    private static Payment payment(PaymentStatus status) {
        Payment p = new Payment();
        p.setId("pay-1");
        p.setStatus(status);
        p.setAmountPaise(47200L);
        p.setGatewayLinkId("plink_1");
        return p;
    }

    private void stored(Payment p) {
        when(paymentService.get("pay-1")).thenReturn(p);
    }

    @Test(expected = PaymentGatewayDisabledException.class)
    public void disabledGatewayRefusesWithoutAskingRazorpay() {
        when(gateway.isEnabled()).thenReturn(false);
        try {
            service.refresh("pay-1", "A-1");
        } finally {
            verify(gateway, never()).fetchPaymentLink(anyString());
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void missingPaymentIsNotFound() {
        service.refresh("pay-1", "A-1");
    }

    @Test
    public void pendingLinkThatRazorpayShowsPaidBecomesPaidWithItsPaymentId() {
        stored(payment(PaymentStatus.PENDING));
        when(gateway.fetchPaymentLink("plink_1")).thenReturn(new PaymentLinkState("paid", "pay_ok"));
        Payment updated = payment(PaymentStatus.PAID);
        when(paymentService.transition("pay-1", PaymentStatus.PAID, "pay_ok", "A-1")).thenReturn(updated);

        assertSame(updated, service.refresh("pay-1", "A-1"));
    }

    @Test
    public void cancelledLinkBecomesCancelled() {
        stored(payment(PaymentStatus.PENDING));
        when(gateway.fetchPaymentLink("plink_1")).thenReturn(new PaymentLinkState("cancelled", null));

        service.refresh("pay-1", "A-1");

        verify(paymentService).transition(eq("pay-1"), eq(PaymentStatus.CANCELLED), isNull(), eq("A-1"));
    }

    @Test
    public void expiredLinkBecomesCancelled() {
        stored(payment(PaymentStatus.PENDING));
        when(gateway.fetchPaymentLink("plink_1")).thenReturn(new PaymentLinkState("expired", null));

        service.refresh("pay-1", "A-1");

        verify(paymentService).transition(eq("pay-1"), eq(PaymentStatus.CANCELLED), isNull(), eq("A-1"));
    }

    @Test
    public void unpaidLinkLeavesThePaymentAsItIs() {
        Payment pending = payment(PaymentStatus.PENDING);
        stored(pending);
        when(gateway.fetchPaymentLink("plink_1")).thenReturn(new PaymentLinkState("created", null));

        assertSame(pending, service.refresh("pay-1", "A-1"));
        verify(paymentService, never()).transition(anyString(), any(), any(), anyString());
    }

    @Test
    public void paidLinkWithoutACapturedPaymentIsNotMarkedPaid() {
        // Without a payment id the payment could never be refunded, so wait for
        // Razorpay (or the webhook) to report the captured payment.
        Payment pending = payment(PaymentStatus.PENDING);
        stored(pending);
        when(gateway.fetchPaymentLink("plink_1")).thenReturn(new PaymentLinkState("paid", null));

        assertSame(pending, service.refresh("pay-1", "A-1"));
        verify(paymentService, never()).transition(anyString(), any(), any(), anyString());
    }

    @Test
    public void paidPaymentThatRazorpayRefundedInFullBecomesRefunded() {
        Payment paid = payment(PaymentStatus.PAID);
        paid.setGatewayPaymentId("pay_ok");
        stored(paid);
        when(gateway.isFullyRefunded("pay_ok")).thenReturn(true);

        service.refresh("pay-1", "A-1");

        verify(paymentService).transition(eq("pay-1"), eq(PaymentStatus.REFUNDED), isNull(), eq("A-1"));
        verify(gateway, never()).fetchPaymentLink(anyString());
    }

    @Test
    public void paidPaymentNotRefundedStaysPaid() {
        Payment paid = payment(PaymentStatus.PAID);
        paid.setGatewayPaymentId("pay_ok");
        stored(paid);
        when(gateway.isFullyRefunded("pay_ok")).thenReturn(false);

        assertSame(paid, service.refresh("pay-1", "A-1"));
        verify(paymentService, never()).transition(anyString(), any(), any(), anyString());
    }

    @Test(expected = IllegalStateException.class)
    public void finishedPaymentCannotBeRefreshed() {
        stored(payment(PaymentStatus.REFUNDED));
        try {
            service.refresh("pay-1", "A-1");
        } finally {
            verify(gateway, never()).fetchPaymentLink(anyString());
            verify(gateway, never()).isFullyRefunded(anyString());
        }
    }

    @Test(expected = IllegalStateException.class)
    public void pendingPaymentWithoutLinkIdCannotBeRefreshed() {
        Payment pending = payment(PaymentStatus.PENDING);
        pending.setGatewayLinkId(null);
        stored(pending);

        service.refresh("pay-1", "A-1");
    }

    @Test
    public void webhookThatGotThereFirstWins() {
        // Razorpay's webhook applied the same change while we were asking: the
        // move is no longer allowed, so return the payment as it now is.
        stored(payment(PaymentStatus.PENDING));
        when(gateway.fetchPaymentLink("plink_1")).thenReturn(new PaymentLinkState("paid", "pay_ok"));
        when(paymentService.transition("pay-1", PaymentStatus.PAID, "pay_ok", "A-1"))
                .thenThrow(new IllegalStateException("Cannot move payment from PAID to PAID"));
        Payment nowPaid = payment(PaymentStatus.PAID);
        when(paymentService.get("pay-1")).thenReturn(payment(PaymentStatus.PENDING), nowPaid);

        assertSame(nowPaid, service.refresh("pay-1", "A-1"));
    }
}
