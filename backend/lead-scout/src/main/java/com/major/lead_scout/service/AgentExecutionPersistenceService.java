package com.major.lead_scout.service;

import com.major.lead_scout.entity.AgentExecutionLog;
import com.major.lead_scout.repository.AgentExecutionLogRepository;
import com.major.lead_scout.repository.AppUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AgentExecutionPersistenceService {
    private final AgentExecutionLogRepository agentLogs;
    private final AppUserRepository users;

    public AgentExecutionPersistenceService(AgentExecutionLogRepository agentLogs,
                                            AppUserRepository users) {
        this.agentLogs = agentLogs;
        this.users = users;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Long start(Long ownerId, String agentName, Long leadId) {
        var owner = users.findById(ownerId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return agentLogs.save(new AgentExecutionLog(owner, agentName, leadId)).getId();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void succeed(Long logId, String message) {
        AgentExecutionLog log = getLog(logId);
        log.success(message);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(Long logId, String message) {
        AgentExecutionLog log = getLog(logId);
        log.failure(message);
    }

    private AgentExecutionLog getLog(Long logId) {
        return agentLogs.findById(logId)
                .orElseThrow(() -> new IllegalArgumentException("Agent execution log not found"));
    }
}
