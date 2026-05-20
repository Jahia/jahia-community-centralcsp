package org.jahia.community.centralcsp.notification;

import org.jahia.community.centralcsp.service.model.SiteSettings;

/** A delivery channel for digest notifications. */
public interface NotificationChannel {

    /** Stable channel name. One of email/webhook/slack. */
    String name();

    boolean isEnabled(SiteSettings settings);

    DeliveryResult deliver(DigestPayload payload, SiteSettings settings) throws DeliveryException;
}
