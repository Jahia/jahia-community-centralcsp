package org.jahia.community.centralcsp.service.impl;

import org.apache.commons.lang3.StringUtils;
import org.jahia.community.centralcsp.CentralCspConstants;
import org.jahia.community.centralcsp.service.CentralCspSettingsService;
import org.jahia.community.centralcsp.service.SiteSettingsPatch;
import org.jahia.community.centralcsp.service.model.SiteSettings;
import org.jahia.services.content.JCRCallback;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRTemplate;
import org.jahia.services.mail.MailService;
import org.jahia.services.usermanager.JahiaUser;
import org.jahia.services.usermanager.JahiaUserManagerService;
import org.osgi.service.component.annotations.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jcr.NodeIterator;
import javax.jcr.PathNotFoundException;
import javax.jcr.RepositoryException;
import javax.jcr.Value;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.List;

@Component(service = CentralCspSettingsService.class, immediate = true)
public class CentralCspSettingsServiceImpl implements CentralCspSettingsService {

    private static final Logger LOGGER = LoggerFactory.getLogger(CentralCspSettingsServiceImpl.class);

    private static final String SETTINGS_REL_PATH = CentralCspConstants.MODULE_KEY;
    private static final String P_API_KEY = "apiKey";
    private static final String P_WORKSPACE_ID = "workspaceId";
    private static final String P_WORKSPACE_NAME = "workspaceName";
    private static final String P_APPLICATION_ID = "applicationId";
    private static final String P_APPLICATION_NAME = "applicationName";
    private static final String P_DIGEST_ENABLED = "digestEnabled";
    private static final String P_DIGEST_CRON = "digestCronExpression";
    private static final String P_DIGEST_RECIPIENTS = "digestRecipients";
    private static final String P_WEBHOOK_ENABLED = "webhookEnabled";
    private static final String P_WEBHOOK_URL = "webhookUrl";
    private static final String P_WEBHOOK_SECRET = "webhookSecret";
    private static final String P_SLACK_ENABLED = "slackEnabled";
    private static final String P_SLACK_URL = "slackWebhookUrl";
    private static final String P_VALIDATION_STATUS = "apiKeyValidationStatus";
    private static final String P_LAST_CURSOR = "lastCursor";
    private static final String P_LAST_RUN_AT = "lastDigestRunAt";
    private static final String P_LAST_STATUS = "lastDigestStatus";
    private static final String P_LAST_ERROR = "lastDigestError";
    private static final String P_CHANNEL_STATUSES = "channelStatuses";

    @Override
    public SiteSettings read(String siteKey) throws RepositoryException {
        return JCRTemplate.getInstance().doExecuteWithSystemSession(session -> readInternal(session, siteKey));
    }

    private SiteSettings readInternal(JCRSessionWrapper session, String siteKey) throws RepositoryException {
        final SiteSettings.Builder b = SiteSettings.builder(siteKey)
                .digestCronExpression(CentralCspConstants.DEFAULT_DIGEST_CRON)
                .apiKeyValidationStatus(CentralCspConstants.STATUS_UNVALIDATED);
        final JCRNodeWrapper node = settingsNodeOrNull(session, siteKey);
        if (node == null) {
            return b.build();
        }
        b.apiKey(getString(node, P_API_KEY))
                .workspaceId(getString(node, P_WORKSPACE_ID))
                .workspaceName(getString(node, P_WORKSPACE_NAME))
                .applicationId(getString(node, P_APPLICATION_ID))
                .applicationName(getString(node, P_APPLICATION_NAME))
                .digestEnabled(getBool(node, P_DIGEST_ENABLED, false))
                .digestCronExpression(StringUtils.defaultIfBlank(
                        getString(node, P_DIGEST_CRON), CentralCspConstants.DEFAULT_DIGEST_CRON))
                .digestRecipients(getStringMulti(node, P_DIGEST_RECIPIENTS))
                .webhookEnabled(getBool(node, P_WEBHOOK_ENABLED, false))
                .webhookUrl(getString(node, P_WEBHOOK_URL))
                .webhookSecret(getString(node, P_WEBHOOK_SECRET))
                .slackEnabled(getBool(node, P_SLACK_ENABLED, false))
                .slackWebhookUrl(getString(node, P_SLACK_URL))
                .apiKeyValidationStatus(StringUtils.defaultIfBlank(
                        getString(node, P_VALIDATION_STATUS), CentralCspConstants.STATUS_UNVALIDATED))
                .lastCursor(getInstant(node, P_LAST_CURSOR))
                .lastDigestRunAt(getInstant(node, P_LAST_RUN_AT))
                .lastDigestStatus(getString(node, P_LAST_STATUS))
                .lastDigestError(getString(node, P_LAST_ERROR))
                .channelStatuses(getStringMulti(node, P_CHANNEL_STATUSES));
        return b.build();
    }

    @Override
    public String readApiKey(String siteKey) throws RepositoryException {
        return JCRTemplate.getInstance().doExecuteWithSystemSession(session -> {
            JCRNodeWrapper n = settingsNodeOrNull(session, siteKey);
            return n == null ? null : getString(n, P_API_KEY);
        });
    }

    @Override
    public String readWebhookSecret(String siteKey) throws RepositoryException {
        return JCRTemplate.getInstance().doExecuteWithSystemSession(session -> {
            JCRNodeWrapper n = settingsNodeOrNull(session, siteKey);
            return n == null ? null : getString(n, P_WEBHOOK_SECRET);
        });
    }

    @Override
    public String readSlackWebhookUrl(String siteKey) throws RepositoryException {
        return JCRTemplate.getInstance().doExecuteWithSystemSession(session -> {
            JCRNodeWrapper n = settingsNodeOrNull(session, siteKey);
            return n == null ? null : getString(n, P_SLACK_URL);
        });
    }

    @Override
    public SiteSettings save(String siteKey, SiteSettingsPatch patch) throws RepositoryException {
        return JCRTemplate.getInstance().doExecuteWithSystemSession((JCRCallback<SiteSettings>) session -> {
            JCRNodeWrapper node = getOrCreateSettings(session, siteKey);
            if (StringUtils.isNotBlank(patch.apiKey)) {
                node.setProperty(P_API_KEY, patch.apiKey);
            }
            if (patch.workspaceId != null) {
                setOrRemove(node, P_WORKSPACE_ID, patch.workspaceId);
            }
            if (patch.workspaceName != null) {
                setOrRemove(node, P_WORKSPACE_NAME, patch.workspaceName);
            }
            if (patch.applicationId != null) {
                setOrRemove(node, P_APPLICATION_ID, patch.applicationId);
            }
            if (patch.applicationName != null) {
                setOrRemove(node, P_APPLICATION_NAME, patch.applicationName);
            }
            if (patch.digestEnabled != null) {
                node.setProperty(P_DIGEST_ENABLED, patch.digestEnabled);
            }
            if (StringUtils.isNotBlank(patch.digestCronExpression)) {
                node.setProperty(P_DIGEST_CRON, patch.digestCronExpression);
            }
            if (patch.digestRecipients != null) {
                node.setProperty(P_DIGEST_RECIPIENTS, patch.digestRecipients.toArray(new String[0]));
            }
            if (patch.webhookEnabled != null) {
                node.setProperty(P_WEBHOOK_ENABLED, patch.webhookEnabled);
            }
            if (patch.webhookUrl != null) {
                setOrRemove(node, P_WEBHOOK_URL, patch.webhookUrl);
            }
            if (StringUtils.isNotBlank(patch.webhookSecret)) {
                node.setProperty(P_WEBHOOK_SECRET, patch.webhookSecret);
            }
            if (patch.slackEnabled != null) {
                node.setProperty(P_SLACK_ENABLED, patch.slackEnabled);
            }
            if (StringUtils.isNotBlank(patch.slackWebhookUrl)) {
                node.setProperty(P_SLACK_URL, patch.slackWebhookUrl);
            }
            if (patch.apiKeyValidationStatus != null) {
                node.setProperty(P_VALIDATION_STATUS, patch.apiKeyValidationStatus);
            }
            session.save();
            return readInternal(session, siteKey);
        });
    }

    @Override
    public void clearApiKey(String siteKey) throws RepositoryException {
        clearProperty(siteKey, P_API_KEY);
    }

    @Override
    public void clearWebhookSecret(String siteKey) throws RepositoryException {
        clearProperty(siteKey, P_WEBHOOK_SECRET);
    }

    @Override
    public void clearSlackWebhookUrl(String siteKey) throws RepositoryException {
        JCRTemplate.getInstance().doExecuteWithSystemSession(session -> {
            JCRNodeWrapper n = settingsNodeOrNull(session, siteKey);
            if (n != null) {
                if (n.hasProperty(P_SLACK_URL)) {
                    n.getProperty(P_SLACK_URL).remove();
                }
                n.setProperty(P_SLACK_ENABLED, false);
                session.save();
            }
            return null;
        });
    }

    private void clearProperty(String siteKey, String prop) throws RepositoryException {
        JCRTemplate.getInstance().doExecuteWithSystemSession(session -> {
            JCRNodeWrapper n = settingsNodeOrNull(session, siteKey);
            if (n != null && n.hasProperty(prop)) {
                n.getProperty(prop).remove();
                session.save();
            }
            return null;
        });
    }

    @Override
    public void advanceCursor(String siteKey, Instant cursor) throws RepositoryException {
        if (cursor == null) {
            return;
        }
        JCRTemplate.getInstance().doExecuteWithSystemSession(session -> {
            JCRNodeWrapper n = getOrCreateSettings(session, siteKey);
            n.setProperty(P_LAST_CURSOR, toCalendar(cursor));
            session.save();
            return null;
        });
    }

    @Override
    public void recordDigestRun(String siteKey, String status, String error, List<String> channelStatuses)
            throws RepositoryException {
        JCRTemplate.getInstance().doExecuteWithSystemSession(session -> {
            JCRNodeWrapper n = getOrCreateSettings(session, siteKey);
            n.setProperty(P_LAST_RUN_AT, toCalendar(Instant.now()));
            if (status != null) {
                n.setProperty(P_LAST_STATUS, status);
            }
            if (error == null) {
                if (n.hasProperty(P_LAST_ERROR)) {
                    n.getProperty(P_LAST_ERROR).remove();
                }
            } else {
                n.setProperty(P_LAST_ERROR, StringUtils.left(error, CentralCspConstants.MAX_ERROR_MSG_LENGTH));
            }
            if (channelStatuses != null) {
                n.setProperty(P_CHANNEL_STATUSES, channelStatuses.toArray(new String[0]));
            }
            session.save();
            return null;
        });
    }

    @Override
    public String resolveDefaultRecipient(String siteKey) {
        try {
            return JCRTemplate.getInstance().doExecuteWithSystemSession(session -> {
                // First user with siteAdmin permission on the site, alphabetically
                final String sitePath = "/sites/" + siteKey;
                if (!session.nodeExists(sitePath)) {
                    return defaultMailRecipient();
                }
                JCRNodeWrapper siteNode = session.getNode(sitePath);
                if (siteNode.hasNode("users")) {
                    NodeIterator it = siteNode.getNode("users").getNodes();
                    List<String> candidates = new ArrayList<>();
                    while (it.hasNext()) {
                        JCRNodeWrapper u = (JCRNodeWrapper) it.nextNode();
                        if (u.isNodeType("jnt:user") && u.hasPermission("siteAdmin")) {
                            String email = getString(u, "j:email");
                            if (StringUtils.isNotBlank(email)) {
                                candidates.add(email);
                            }
                        }
                    }
                    Collections.sort(candidates);
                    if (!candidates.isEmpty()) {
                        return candidates.get(0);
                    }
                }
                return defaultMailRecipient();
            });
        } catch (RepositoryException e) {
            LOGGER.warn("Failed to resolve default recipient for site {}: {}", siteKey, e.getMessage());
            return defaultMailRecipient();
        }
    }

    private String defaultMailRecipient() {
        try {
            return MailService.getInstance().defaultRecipient();
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Override
    public List<String> listConfiguredSites() throws RepositoryException {
        return JCRTemplate.getInstance().doExecuteWithSystemSession(session -> {
            List<String> sites = new ArrayList<>();
            if (!session.nodeExists("/sites")) {
                return sites;
            }
            NodeIterator it = session.getNode("/sites").getNodes();
            while (it.hasNext()) {
                JCRNodeWrapper s = (JCRNodeWrapper) it.nextNode();
                if (s.hasNode(SETTINGS_REL_PATH)) {
                    sites.add(s.getName());
                }
            }
            return sites;
        });
    }

    // ===== helpers =====
    private JCRNodeWrapper settingsNodeOrNull(JCRSessionWrapper session, String siteKey) throws RepositoryException {
        final String sitePath = "/sites/" + siteKey;
        if (!session.nodeExists(sitePath)) {
            return null;
        }
        JCRNodeWrapper site = session.getNode(sitePath);
        if (!site.hasNode(SETTINGS_REL_PATH)) {
            return null;
        }
        try {
            return site.getNode(SETTINGS_REL_PATH);
        } catch (PathNotFoundException e) {
            return null;
        }
    }

    private JCRNodeWrapper getOrCreateSettings(JCRSessionWrapper session, String siteKey) throws RepositoryException {
        final String sitePath = "/sites/" + siteKey;
        if (!session.nodeExists(sitePath)) {
            throw new RepositoryException("Site not found: " + siteKey);
        }
        JCRNodeWrapper site = session.getNode(sitePath);
        if (site.hasNode(SETTINGS_REL_PATH)) {
            return site.getNode(SETTINGS_REL_PATH);
        }
        return site.addNode(SETTINGS_REL_PATH, CentralCspConstants.NODETYPE_SETTINGS);
    }

    private static void setOrRemove(JCRNodeWrapper node, String prop, String value) throws RepositoryException {
        if (StringUtils.isBlank(value)) {
            if (node.hasProperty(prop)) {
                node.getProperty(prop).remove();
            }
        } else {
            node.setProperty(prop, value);
        }
    }

    private static String getString(JCRNodeWrapper n, String prop) throws RepositoryException {
        return n.hasProperty(prop) ? n.getPropertyAsString(prop) : null;
    }

    private static boolean getBool(JCRNodeWrapper n, String prop, boolean def) throws RepositoryException {
        return n.hasProperty(prop) ? n.getProperty(prop).getBoolean() : def;
    }

    private static List<String> getStringMulti(JCRNodeWrapper n, String prop) throws RepositoryException {
        if (!n.hasProperty(prop)) {
            return Collections.emptyList();
        }
        Value[] values = n.getProperty(prop).getValues();
        List<String> out = new ArrayList<>(values.length);
        for (Value v : values) {
            out.add(v.getString());
        }
        return out;
    }

    private static Instant getInstant(JCRNodeWrapper n, String prop) throws RepositoryException {
        if (!n.hasProperty(prop)) {
            return null;
        }
        Calendar c = n.getProperty(prop).getDate();
        return c == null ? null : c.toInstant();
    }

    private static Calendar toCalendar(Instant i) {
        Calendar c = new GregorianCalendar();
        c.setTime(Date.from(i));
        return c;
    }
}
