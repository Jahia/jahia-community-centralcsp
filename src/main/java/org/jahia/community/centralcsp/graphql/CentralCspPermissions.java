package org.jahia.community.centralcsp.graphql;

import org.jahia.community.centralcsp.CentralCspConstants;
import org.jahia.services.content.JCRSessionFactory;
import org.jahia.services.content.JCRSessionWrapper;

import javax.jcr.AccessDeniedException;
import javax.jcr.RepositoryException;

/** Static helper performing the caller-session permission check used by every GraphQL op. */
final class CentralCspPermissions {

    private CentralCspPermissions() {
    }

    static void requireSiteAdmin(String siteKey) throws RepositoryException {
        final String sitePath = "/sites/" + siteKey;
        JCRSessionWrapper callerSession = JCRSessionFactory.getInstance().getCurrentUserSession();
        if (!callerSession.nodeExists(sitePath)
                || !callerSession.getNode(sitePath).hasPermission(CentralCspConstants.PERMISSION)) {
            throw new AccessDeniedException(CentralCspConstants.PERMISSION);
        }
    }
}
