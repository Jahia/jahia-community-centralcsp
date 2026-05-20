package org.jahia.community.centralcsp.digest;

import org.jahia.community.centralcsp.CentralCspConstants;
import org.jahia.community.centralcsp.service.CentralCspSettingsService;
import org.jahia.community.centralcsp.service.model.SiteSettings;
import org.jahia.services.scheduler.SchedulerService;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;
import org.quartz.CronScheduleBuilder;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.quartz.TriggerKey;
import org.quartz.impl.matchers.GroupMatcher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Set;

/**
 * Owns the lifecycle of per-site Quartz triggers for the digest job. Re-reads
 * each site's settings at activation and re-schedules on demand via
 * {@link #rescheduleSite(String)} / {@link #unscheduleSite(String)}.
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
            Set<JobKey> jobKeys = q.getJobKeys(GroupMatcher.jobGroupEquals(CentralCspConstants.JOB_GROUP));
            for (JobKey jk : jobKeys) {
                q.deleteJob(jk);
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
            JobKey jobKey = JobKey.jobKey(jobName, CentralCspConstants.JOB_GROUP);
            JobDetail jd = JobBuilder.newJob(CentralCspDigestJob.class)
                    .withIdentity(jobKey)
                    .withDescription("CentralCSP digest job for site " + siteKey)
                    .usingJobData(CentralCspConstants.JOB_DATA_SITE_KEY, siteKey)
                    .storeDurably(false)
                    .build();
            Trigger trigger = TriggerBuilder.newTrigger()
                    .withIdentity(TriggerKey.triggerKey("trigger-" + jobName, CentralCspConstants.JOB_GROUP))
                    .forJob(jobKey)
                    .withSchedule(CronScheduleBuilder.cronSchedule(s.getDigestCronExpression()))
                    .build();
            jahiaSchedulerService.getScheduler().scheduleJob(jd, trigger);
        } catch (Exception e) {
            LOGGER.warn("rescheduleSite({}) failed: {}", siteKey, e.getMessage());
        }
    }

    public void unscheduleSite(String siteKey) {
        try {
            String jobName = CentralCspConstants.JOB_NAME_PREFIX + siteKey;
            JobKey jobKey = JobKey.jobKey(jobName, CentralCspConstants.JOB_GROUP);
            Scheduler q = jahiaSchedulerService.getScheduler();
            if (q.getJobDetail(jobKey) != null) {
                q.deleteJob(jobKey);
            }
        } catch (SchedulerException e) {
            LOGGER.warn("unscheduleSite({}) failed: {}", siteKey, e.getMessage());
        }
    }
}
