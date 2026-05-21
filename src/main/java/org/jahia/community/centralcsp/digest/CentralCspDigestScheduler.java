package org.jahia.community.centralcsp.digest;

import org.jahia.community.centralcsp.CentralCspConstants;
import org.jahia.community.centralcsp.service.CentralCspSettingsService;
import org.jahia.community.centralcsp.service.model.SiteSettings;
import org.jahia.services.scheduler.SchedulerService;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.quartz.CronTrigger;
import org.quartz.JobDetail;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Owns the lifecycle of per-site Quartz triggers for the digest job. Re-reads
 * each site's settings at activation and re-schedules on demand via
 * {@link #rescheduleSite(String)} / {@link #unscheduleSite(String)}.
 *
 * Uses the Quartz 1.x API (Jahia 8.2 ships Quartz 1.8.6).
 */
@Component(service = CentralCspDigestScheduler.class, immediate = true)
public class CentralCspDigestScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger(CentralCspDigestScheduler.class);

    @Reference
    private CentralCspSettingsService settingsService;

    @Reference
    private SchedulerService jahiaSchedulerService;

    @Activate
    void activate() {
        try {
            List<String> sites = settingsService.listConfiguredSites();
            for (String siteKey : sites) {
                try {
                    rescheduleSite(siteKey);
                } catch (Exception e) {
                    LOGGER.warn("Failed to (re)schedule CentralCSP digest for site {}: {}", siteKey, e.getMessage());
                }
            }
        } catch (Exception e) {
            LOGGER.warn("CentralCSP scheduler activation: failed to list sites", e);
        }
    }

    @Deactivate
    void deactivate() {
        try {
            Scheduler q = jahiaSchedulerService.getScheduler();
            String[] jobNames = q.getJobNames(CentralCspConstants.JOB_GROUP);
            if (jobNames != null) {
                for (String name : jobNames) {
                    q.deleteJob(name, CentralCspConstants.JOB_GROUP);
                }
            }
        } catch (SchedulerException e) {
            LOGGER.warn("CentralCSP scheduler deactivation cleanup failed", e);
        }
    }

    public void rescheduleSite(String siteKey) {
        try {
            SiteSettings s = settingsService.read(siteKey);
            unscheduleSite(siteKey);
            if (!s.isDigestEnabled()) {
                return;
            }
            String jobName = CentralCspConstants.JOB_NAME_PREFIX + siteKey;
            JobDetail jd = new JobDetail(jobName, CentralCspConstants.JOB_GROUP, CentralCspDigestJob.class);
            jd.setDescription("CentralCSP digest job for site " + siteKey);
            jd.setDurability(false);
            jd.setVolatility(false);
            jd.getJobDataMap().put(CentralCspConstants.JOB_DATA_SITE_KEY, siteKey);

            CronTrigger trigger = new CronTrigger(
                    "trigger-" + jobName,
                    CentralCspConstants.JOB_GROUP,
                    jobName,
                    CentralCspConstants.JOB_GROUP,
                    s.getDigestCronExpression()
            );
            jahiaSchedulerService.getScheduler().scheduleJob(jd, trigger);
        } catch (Exception e) {
            LOGGER.warn("rescheduleSite({}) failed: {}", siteKey, e.getMessage());
        }
    }

    public void unscheduleSite(String siteKey) {
        try {
            String jobName = CentralCspConstants.JOB_NAME_PREFIX + siteKey;
            Scheduler q = jahiaSchedulerService.getScheduler();
            if (q.getJobDetail(jobName, CentralCspConstants.JOB_GROUP) != null) {
                q.deleteJob(jobName, CentralCspConstants.JOB_GROUP);
            }
        } catch (SchedulerException e) {
            LOGGER.warn("unscheduleSite({}) failed: {}", siteKey, e.getMessage());
        }
    }
}
