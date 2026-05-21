package org.jahia.community.centralcsp.graphql;

import org.jahia.community.centralcsp.CentralCspConstants;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionFactory;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.usermanager.JahiaUser;

import javax.jcr.AccessDeniedException;
import javax.jcr.RepositoryException;

/**
 * Static helper performing the caller-session permission check used by every GraphQL op.
 *
 * <p>Two gates:
 * <ol>
 *   <li>Reject guest / unauthenticated callers up front (defence-in-depth).</li>
 *   <li>The caller MUST hold {@code siteAdminCentralCsp} on the site node.</li>
 * </ol>
 *
 * <p>Root (server admin) passes via the implicit {@code jcr:all} privilege.
 * Site administrators pass via the {@code site-administrator} role mapping
 * (which Jahia registers automatically for every permission declared under
 * the {@code site-admin} parent in {@code permissions.xml}).
 */
final class CentralCspPermissions {

    private CentralCspPermissions() {
    }

    static void requireSiteAdmin(String siteKey) throws RepositoryException {
        if (siteKey == null || siteKey.isEmpty()) {
            throw new AccessDeniedException("Access denied: missing required permission " + CentralCspConstants.PERMISSION);
        }
        JCRSessionWrapper callerSession = JCRSessionFactory.getInstance().getCurrentUserSession();
        JahiaUser user = callerSession.getUser();
        if (user == null || user.getName() == null || "guest".equals(user.getName())) {
            throw new AccessDeniedException("Access denied: missing required permission " + CentralCspConstants.PERMISSION);
        }
        final String sitePath = "/sites/" + siteKey;
        if (!callerSession.nodeExists(sitePath)) {
            throw new AccessDeniedException("Access denied: missing required permission " + CentralCspConstants.PERMISSION);
        }
        JCRNodeWrapper siteNode = callerSession.getNode(sitePath);
        if (!siteNode.hasPermission(CentralCspConstants.PERMISSION)) {
            throw new AccessDeniedException("Access denied: missing required permission " + CentralCspConstants.PERMISSION);
        }
    }
}
