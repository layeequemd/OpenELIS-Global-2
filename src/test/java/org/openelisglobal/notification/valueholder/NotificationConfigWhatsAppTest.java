package org.openelisglobal.notification.valueholder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.openelisglobal.notification.valueholder.NotificationConfigOption.NotificationMethod;
import org.openelisglobal.notification.valueholder.NotificationConfigOption.NotificationNature;
import org.openelisglobal.notification.valueholder.NotificationConfigOption.NotificationPersonType;

/**
 * Result notifications can go by WhatsApp as well as email and SMS. Each way
 * and each recipient (patient, requester) is its own option, so switching one
 * on never switches another on.
 */
public class NotificationConfigWhatsAppTest {

    private static void checkIndependentOptions(NotificationConfig<?> config) {
        NotificationConfigOption patient = config.getPatientWhatsApp();
        NotificationConfigOption provider = config.getProviderWhatsApp();

        assertEquals(NotificationMethod.WHATSAPP, patient.getNotificationMethod());
        assertEquals(NotificationPersonType.PATIENT, patient.getNotificationPersonType());
        assertEquals(NotificationNature.RESULT_VALIDATION, patient.getNotificationNature());
        assertEquals(NotificationMethod.WHATSAPP, provider.getNotificationMethod());
        assertEquals(NotificationPersonType.PROVIDER, provider.getNotificationPersonType());
        assertFalse("off until someone turns it on", patient.getActive());
        assertFalse(provider.getActive());

        patient.setActive(true);

        assertTrue(config.getPatientWhatsApp().getActive());
        assertFalse(config.getProviderWhatsApp().getActive());
        assertFalse(config.getPatientEmail().getActive());
        assertFalse(config.getPatientSMS().getActive());
        assertFalse(config.getProviderEmail().getActive());
        assertFalse(config.getProviderSMS().getActive());
    }

    @Test
    public void testConfigKeepsWhatsAppApartFromTheOtherWays() {
        checkIndependentOptions(new TestNotificationConfig());
    }

    @Test
    public void orderConfigKeepsWhatsAppApartFromTheOtherWays() {
        checkIndependentOptions(new AnalysisNotificationConfig());
    }

    @Test
    public void askingTwiceGivesTheSameOption() {
        TestNotificationConfig config = new TestNotificationConfig();

        assertSame(config.getPatientWhatsApp(), config.getPatientWhatsApp());
        assertNotSame(config.getPatientWhatsApp(), config.getProviderWhatsApp());
        assertEquals(2, config.getOptions().size());
    }

    @Test
    public void aSavedWhatsAppOptionIsFoundAgain() {
        TestNotificationConfig config = new TestNotificationConfig();
        NotificationConfigOption saved = new NotificationConfigOption(NotificationMethod.WHATSAPP,
                NotificationPersonType.PROVIDER, NotificationNature.RESULT_VALIDATION, true);
        config.getOptions().add(saved);

        assertSame(saved, config.getProviderWhatsApp());
        assertTrue(config.getProviderWhatsApp().getActive());
        assertEquals(1, config.getOptions().size());
    }
}
