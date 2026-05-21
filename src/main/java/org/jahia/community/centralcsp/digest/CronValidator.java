package org.jahia.community.centralcsp.digest;

import org.jahia.community.centralcsp.CentralCspConstants;
import org.quartz.CronExpression;

import java.text.ParseException;
import java.util.Date;

/** Validates Quartz cron expressions and enforces the 15-minute minimum interval. */
public final class CronValidator {

    private CronValidator() {
    }

    public static class InvalidCronException extends Exception {
        public InvalidCronException(String msg) { super(msg); }
    }

    public static void validate(String expression) throws InvalidCronException {
        if (expression == null || expression.isEmpty()) {
            throw new InvalidCronException("empty");
        }
        CronExpression ce;
        try {
            ce = new CronExpression(expression);
        } catch (ParseException e) {
            throw new InvalidCronException("invalid_syntax");
        }
        Date now = new Date();
        Date n1 = ce.getNextValidTimeAfter(now);
        if (n1 == null) {
            throw new InvalidCronException("never_fires");
        }
        Date n2 = ce.getNextValidTimeAfter(n1);
        if (n2 == null) {
            return; // single future fire - accept
        }
        long deltaSec = (n2.getTime() - n1.getTime()) / 1000L;
        if (deltaSec < CentralCspConstants.MIN_DIGEST_INTERVAL_SECONDS) {
            throw new InvalidCronException("interval_too_short");
        }
    }
}
