package org.jahia.community.centralcsp.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLNonNull;
import graphql.annotations.annotationTypes.GraphQLTypeExtension;
import org.apache.commons.lang3.StringUtils;
import org.jahia.community.centralcsp.CentralCspConstants;
import org.jahia.community.centralcsp.client.CentralCspClient;
import org.jahia.community.centralcsp.client.CentralCspException;
import org.jahia.community.centralcsp.client.dto.Application;
import org.jahia.community.centralcsp.client.dto.CspViolationPage;
import org.jahia.community.centralcsp.client.dto.Workspace;
import org.jahia.community.centralcsp.service.CentralCspSettingsService;
import org.jahia.community.centralcsp.service.model.SiteSettings;
import org.jahia.modules.graphql.provider.dxm.DXGraphQLProvider;
import org.jahia.osgi.BundleUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@GraphQLTypeExtension(DXGraphQLProvider.Query.class)
@GraphQLName("CentralCspQueries")
@GraphQLDescription("CentralCSP queries")
public class CentralCspQueryExtension {

    private static final Logger LOGGER = LoggerFactory.getLogger(CentralCspQueryExtension.class);

    private CentralCspQueryExtension() {
    }

    @GraphQLField
    @GraphQLName("centralCspSettings")
    public static GqlCentralCspSettings centralCspSettings(
            @GraphQLName("siteKey") @GraphQLNonNull String siteKey) {
        try {
            CentralCspPermissions.requireSiteAdmin(siteKey);
            CentralCspSettingsService svc = service();
            SiteSettings s = svc.read(siteKey);
            List<String> effective = computeEffectiveRecipients(svc, s);
            return new GqlCentralCspSettings(s, effective);
        } catch (javax.jcr.AccessDeniedException e) {
            throw new CentralCspGraphQLException(CentralCspConstants.GQL_ERROR_ACCESS_DENIED, e.getMessage());
        } catch (javax.jcr.RepositoryException e) {
            LOGGER.error("Error reading CentralCSP settings for site {}", siteKey, e);
            return null;
        }
    }

    private static List<String> computeEffectiveRecipients(CentralCspSettingsService svc, SiteSettings s) {
        if (s.getDigestRecipients() != null && !s.getDigestRecipients().isEmpty()) {
            return s.getDigestRecipients();
        }
        String fallback = svc.resolveDefaultRecipient(s.getSiteKey());
        return StringUtils.isBlank(fallback) ? Collections.emptyList() : Collections.singletonList(fallback);
    }

    @GraphQLField
    @GraphQLName("centralCspWorkspaces")
    @GraphQLNonNull
    public static List<GqlCentralCspWorkspace> centralCspWorkspaces(
            @GraphQLName("siteKey") @GraphQLNonNull String siteKey) {
        try {
            CentralCspPermissions.requireSiteAdmin(siteKey);
            String apiKey = service().readApiKey(siteKey);
            if (StringUtils.isBlank(apiKey)) {
                return Collections.emptyList();
            }
            List<Workspace> ws = client().listWorkspaces(apiKey);
            List<GqlCentralCspWorkspace> out = new ArrayList<>(ws.size());
            for (Workspace w : ws) {
                out.add(new GqlCentralCspWorkspace(w.getId(), w.getName()));
            }
            return out;
        } catch (javax.jcr.AccessDeniedException e) {
            throw new CentralCspGraphQLException(CentralCspConstants.GQL_ERROR_ACCESS_DENIED, e.getMessage());
        } catch (CentralCspException e) {
            LOGGER.warn("centralCspWorkspaces failed for {}: kind={}", siteKey, e.getKind());
            return Collections.emptyList();
        } catch (Exception e) {
            LOGGER.error("centralCspWorkspaces unexpected error for {}", siteKey, e);
            return Collections.emptyList();
        }
    }

    @GraphQLField
    @GraphQLName("centralCspApplications")
    @GraphQLNonNull
    public static List<GqlCentralCspApplication> centralCspApplications(
            @GraphQLName("siteKey") @GraphQLNonNull String siteKey,
            @GraphQLName("workspaceId") @GraphQLNonNull String workspaceId) {
        try {
            CentralCspPermissions.requireSiteAdmin(siteKey);
            String apiKey = service().readApiKey(siteKey);
            if (StringUtils.isBlank(apiKey)) {
                return Collections.emptyList();
            }
            List<Application> apps = client().listApplications(apiKey, workspaceId);
            return apps.stream().map(a -> new GqlCentralCspApplication(a.getId(), a.getName(), a.getUrl()))
                    .collect(Collectors.toList());
        } catch (javax.jcr.AccessDeniedException e) {
            throw new CentralCspGraphQLException(CentralCspConstants.GQL_ERROR_ACCESS_DENIED, e.getMessage());
        } catch (CentralCspException e) {
            LOGGER.warn("centralCspApplications failed for {}: kind={}", siteKey, e.getKind(), e);
            return Collections.emptyList();
        } catch (Exception e) {
            LOGGER.error("centralCspApplications unexpected error for {}", siteKey, e);
            return Collections.emptyList();
        }
    }

    @GraphQLField
    @GraphQLName("centralCspViolations")
    public static GqlCentralCspViolationPage centralCspViolations(
            @GraphQLName("siteKey") @GraphQLNonNull String siteKey,
            @GraphQLName("after") String after,
            @GraphQLName("limit") Integer limit) {
        try {
            CentralCspPermissions.requireSiteAdmin(siteKey);
            CentralCspSettingsService svc = service();
            String apiKey = svc.readApiKey(siteKey);
            SiteSettings s = svc.read(siteKey);
            if (StringUtils.isBlank(apiKey) || StringUtils.isBlank(s.getApplicationId())) {
                return new GqlCentralCspViolationPage(Collections.emptyList(), null,
                        limit == null ? 0 : limit);
            }
            Instant afterInstant = null;
            if (StringUtils.isNotBlank(after)) {
                try {
                    afterInstant = Instant.parse(after);
                } catch (Exception ignored) {
                    // ignore malformed cursor
                }
            }
            int l = limit == null ? CentralCspConstants.MAX_VIOLATIONS_PER_DIGEST : limit;
            CspViolationPage p = client().listViolations(apiKey, s.getApplicationId(), afterInstant, l);
            List<GqlCentralCspViolation> data = p.getData().stream()
                    .map(GqlCentralCspViolation::new)
                    .collect(Collectors.toList());
            return new GqlCentralCspViolationPage(data, p.getNextCursor(), p.getLimit() == 0 ? l : p.getLimit());
        } catch (javax.jcr.AccessDeniedException e) {
            throw new CentralCspGraphQLException(CentralCspConstants.GQL_ERROR_ACCESS_DENIED, e.getMessage());
        } catch (Exception e) {
            LOGGER.warn("centralCspViolations failed for {}: {}", siteKey, e.getClass().getSimpleName());
            return new GqlCentralCspViolationPage(Collections.emptyList(), null, 0);
        }
    }

    @GraphQLField
    @GraphQLName("centralCspDigestStatus")
    public static GqlCentralCspDigestStatus centralCspDigestStatus(
            @GraphQLName("siteKey") @GraphQLNonNull String siteKey) {
        try {
            CentralCspPermissions.requireSiteAdmin(siteKey);
            SiteSettings s = service().read(siteKey);
            return new GqlCentralCspDigestStatus(
                    s.getLastDigestRunAt() == null ? null : s.getLastDigestRunAt().toString(),
                    s.getLastDigestStatus(),
                    s.getLastDigestError(),
                    s.getLastCursor() == null ? null : s.getLastCursor().toString(),
                    null);
        } catch (javax.jcr.AccessDeniedException e) {
            throw new CentralCspGraphQLException(CentralCspConstants.GQL_ERROR_ACCESS_DENIED, e.getMessage());
        } catch (Exception e) {
            LOGGER.error("centralCspDigestStatus failed for {}", siteKey, e);
            return null;
        }
    }

    private static CentralCspSettingsService service() {
        return BundleUtils.getOsgiService(CentralCspSettingsService.class, null);
    }

    private static CentralCspClient client() {
        return BundleUtils.getOsgiService(CentralCspClient.class, null);
    }
}
