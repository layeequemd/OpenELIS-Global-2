package org.openelisglobal.payment.service;

import org.openelisglobal.payment.valueholder.Payment;

/**
 * "Check with Razorpay": brings a payment up to date when a webhook was missed
 * (for example while the server or its tunnel was down).
 */
public interface PaymentRefreshService {

    /**
     * Asks the gateway for the payment's current state and applies it with the same
     * status rules as the webhooks. A PENDING payment whose link is paid becomes
     * PAID (with the captured payment's id); one whose link is cancelled or expired
     * becomes CANCELLED. A PAID payment that the gateway shows as fully refunded
     * becomes REFUNDED. Otherwise nothing changes.
     *
     * @return the payment as it now is
     * @throws org.openelisglobal.payment.gateway.PaymentGatewayDisabledException when
     *                                                                            online
     *                                                                            payment
     *                                                                            is
     *                                                                            off
     * @throws IllegalArgumentException                                           when
     *                                                                            the
     *                                                                            payment
     *                                                                            does
     *                                                                            not
     *                                                                            exist
     * @throws IllegalStateException                                              when
     *                                                                            the
     *                                                                            payment
     *                                                                            is
     *                                                                            finished
     *                                                                            or
     *                                                                            has
     *                                                                            no
     *                                                                            gateway
     *                                                                            id
     *                                                                            to
     *                                                                            check
     */
    Payment refresh(String paymentId, String sysUserId);
}
