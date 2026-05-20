package org.jahia.community.centralcsp.service;

import org.jahia.community.centralcsp.service.model.SiteSettings;

import javax.jcr.RepositoryException;
import java.time.Instant;
import java.util.List;

/**
 * Per-site CentralCSP settings service. Implementations expect callers to perform any
 * caller-session permission check before invoking these methods.
 */
public interface CentralCspSettingsService {

    /** Returns the persisted settings (never the secret values) or a fresh empty bean if the node does not exist. */
    SiteSettings read(String siteKey) throws RepositoryException;

    /** Returns the raw API key for a site, used internally by the digest job and the GraphQL probe. */
    String readApiKey(String siteKey) throws RepositoryException;

    String readWebhookSecret(String siteKey) throws RepositoryException;

    String readSlackWebhookUrl(String siteKey) throws RepositoryException;

    /** Partial update: only non-null builder fields are persisted, except the explicit clear methods. */
    SiteSettings save(String siteKey, SiteSettingsPatch patch) throws RepositoryException;

    void clearApiKey(String siteKey) throws RepositoryException;

    void clearWebhookSecret(String siteKey) throws RepositoryException;

    void clearSlackWebhookUrl(String siteKey) throws RepositoryException;

    void advanceCursor(String siteKey, Instant cursor) throws RepositoryException;

    void recordDigestRun(String siteKey, String status, String error, List<String> channelStatuses) throws RepositoryException;

    /** Resolves the default site administrator email (used when digestRecipients is empty). */
    String resolveDefaultRecipient(String siteKey);

    /** Returns all sites with a centralcsp configuration; used by the scheduler at activation. */
    List<String> listConfiguredSites() throws RepositoryException;
}
