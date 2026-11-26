package org.openelisglobal.payment.service;

import org.hibernate.ObjectNotFoundException;
import org.openelisglobal.payment.gateway.PaymentGatewayClient;
import org.openelisglobal.payment.gateway.PaymentGatewayDisabledException;
import org.openelisglobal.payment.gateway.PaymentGatewayProvider;
import org.openelisglobal.payment.gateway.PaymentLinkState;
import org.openelisglobal.payment.valueholder.Payment;
import org.openelisglobal.payment.valueholder.PaymentStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Not transactional itself: it calls the gateway over HTTP, then applies any
 * change through {@link PaymentService#transition}, which loads, checks and
 * saves the payment in one transaction.
 */
@Service
public class PaymentRefreshServiceImpl implements PaymentRefreshService {

    private final PaymentService paymentService;
    private final PaymentGatewayProvider gatewayProvider;

    @Autowired
    public PaymentRefreshServiceImpl(PaymentService paymentService, PaymentGatewayProvider gatewayProvider) {
        this.paymentService = paymentService;
        this.gatewayProvider = gatewayProvider;
    }

    @Override
    public Payment refresh(String paymentId, String sysUserId) {
        PaymentGatewayClient gateway = gatewayProvider.current();
        if (!gateway.isEnabled()) {
            throw new PaymentGatewayDisabledException();
        }
        Payment payment = find(paymentId);
        if (payment == null) {
            throw new IllegalArgumentException("Payment not found: " + paymentId);
        }
        PaymentStatus status = payment.getStatus();
        if (status == PaymentStatus.CREATED || status == PaymentStatus.PENDING) {
            return refreshLink(gateway, payment, sysUserId);
        }
        if (status == PaymentStatus.PAID) {
            return refreshRefund(gateway, payment, sysUserId);
        }
        throw new IllegalStateException("A " + status + " payment has nothing to check with the gateway");
    }

    private Payment refreshLink(PaymentGatewayClient gateway, Payment payment, String sysUserId) {
        if (isBlank(payment.getGatewayLinkId())) {
            throw new IllegalStateException("Payment has no gateway link to check");
        }
        PaymentLinkState link = gateway.fetchPaymentLink(payment.getGatewayLinkId());
        switch (link.status()) {
        case "paid":
            // Without the captured payment's id the payment could never be refunded,
            // so leave it until Razorpay (or its webhook) reports one.
            return link.capturedPaymentId() == null ? payment
                    : apply(payment, PaymentStatus.PAID, link.capturedPaymentId(), sysUserId);
        case "cancelled":
        case "expired":
            return apply(payment, PaymentStatus.CANCELLED, null, sysUserId);
        default:
            // created or partially_paid: still waiting for the patient.
            return payment;
        }
    }

    private Payment refreshRefund(PaymentGatewayClient gateway, Payment payment, String sysUserId) {
        if (isBlank(payment.getGatewayPaymentId())) {
            throw new IllegalStateException("Payment has no gateway payment id to check");
        }
        return gateway.isFullyRefunded(payment.getGatewayPaymentId())
                ? apply(payment, PaymentStatus.REFUNDED, null, sysUserId)
                : payment;
    }

    /**
     * A webhook can apply the same change while we wait for the gateway; the status
     * rules then refuse the move, and the payment as it now is is returned.
     */
    private Payment apply(Payment payment, PaymentStatus target, String gatewayPaymentId, String sysUserId) {
        try {
            return paymentService.transition(payment.getId(), target, gatewayPaymentId, sysUserId);
        } catch (IllegalStateException e) {
            Payment current = find(payment.getId());
            return current == null ? payment : current;
        }
    }

    private Payment find(String paymentId) {
        try {
            // get() throws for a missing row outside a transaction.
            return paymentService.get(paymentId);
        } catch (ObjectNotFoundException e) {
            return null;
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
