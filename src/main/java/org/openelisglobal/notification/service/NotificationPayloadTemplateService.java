package org.openelisglobal.notification.service;

import org.openelisglobal.common.service.BaseObjectService;
import org.openelisglobal.notification.valueholder.NotificationPayloadTemplate;
import org.openelisglobal.notification.valueholder.NotificationPayloadTemplate.NotificationPayloadType;

public interface NotificationPayloadTemplateService extends BaseObjectService<NotificationPayloadTemplate, Integer> {

    public NotificationPayloadTemplate getSystemDefaultPayloadTemplateForType(NotificationPayloadType type);

    void updatePayloadTemplateMessagesAndSubject(NotificationPayloadTemplate newPayloadTemplate, String sysUserId);

    /**
     * Sets the gateway's id for this template (for WhatsApp, the approved
     * template's id). A blank id clears it. Texts are left alone.
     */
    void updateTemplateExternalId(NotificationPayloadTemplate template, String templateExternalId, String sysUserId);
}
