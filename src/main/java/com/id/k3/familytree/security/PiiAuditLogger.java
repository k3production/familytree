package com.id.k3.familytree.security;

import java.util.Collection;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Dedicated audit logger for tracking who accessed, modified, or exported person PII records.
 * Logs only actor identity, action, and entity IDs—never raw PII values.
 */
@Component
public class PiiAuditLogger {

    public static final String LOGGER_NAME = "AUDIT.PII";
    private static final Logger AUDIT_LOG = LoggerFactory.getLogger(LOGGER_NAME);

    public void logPersonAccess(String action, Long personId) {
        AUDIT_LOG.info(
                "actor={} familyId={} action={} personId={}",
                resolveActor(),
                resolveFamilyId(),
                action,
                personId);
    }

    public void logPersonPhotoAccess(String action, Long personId, Long photoId) {
        AUDIT_LOG.info(
                "actor={} familyId={} action={} personId={} photoId={}",
                resolveActor(),
                resolveFamilyId(),
                action,
                personId,
                photoId);
    }

    public void logPersonBatchAccess(String action, Collection<Long> personIds) {
        List<Long> ids = personIds == null ? List.of() : List.copyOf(personIds);
        AUDIT_LOG.info(
                "actor={} familyId={} action={} count={} personIds={}",
                resolveActor(),
                resolveFamilyId(),
                action,
                ids.size(),
                ids);
    }

    public void logTreeAccess(Long rootPersonId, Collection<Long> personIds) {
        List<Long> ids = personIds == null ? List.of() : List.copyOf(personIds);
        AUDIT_LOG.info(
                "actor={} familyId={} action=TREE_READ rootPersonId={} count={} personIds={}",
                resolveActor(),
                resolveFamilyId(),
                rootPersonId,
                ids.size(),
                ids);
    }

    public void logChangeRequest(
            String action, Long changeRequestId, String requestType, Long targetPersonId, Long secondaryPersonId) {
        AUDIT_LOG.info(
                "actor={} familyId={} action={} changeRequestId={} requestType={} targetPersonId={} secondaryPersonId={}",
                resolveActor(),
                resolveFamilyId(),
                action,
                changeRequestId,
                requestType,
                targetPersonId,
                secondaryPersonId);
    }

    public void logFamilyReset(Long targetFamilyId, int personsDeleted, int membershipsUnlinked) {
        AUDIT_LOG.info(
                "actor={} familyId={} action=FAMILY_RESET targetFamilyId={} personsDeleted={} membershipsUnlinked={}",
                resolveActor(),
                resolveFamilyId(),
                targetFamilyId,
                personsDeleted,
                membershipsUnlinked);
    }

    private String resolveActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return "anonymous";
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof AppUserDetails userDetails) {
            return userDetails.getUsername() + "(id=" + userDetails.getId() + ")";
        }
        String name = authentication.getName();
        return (name == null || name.isBlank()) ? "anonymous" : name;
    }

    private String resolveFamilyId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AppUserDetails userDetails) {
            return userDetails.getActiveFamilyId() == null
                    ? "global"
                    : userDetails.getActiveFamilyId().toString();
        }
        return "none";
    }
}
