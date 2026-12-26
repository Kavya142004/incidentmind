package com.incidentmind.account;

import org.springframework.stereotype.Service;

@Service
public class AuditService {

    private final AuditLogRepository logs;

    public AuditService(AuditLogRepository logs) {
        this.logs = logs;
    }

    public void add(User actor, String action, String target, String detail) {
        logs.save(new AuditLog(actor, action, target, detail));
    }
}
