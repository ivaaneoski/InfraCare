package com.infracare.api.notification.domain;

import com.infracare.api.common.domain.IncidentDomainEvent;
import com.infracare.api.common.domain.InfraCareProperties;
import com.infracare.api.incident.domain.IncidentService;
import com.infracare.api.incident.persistence.IncidentEntity;
import com.infracare.api.notification.persistence.NotificationOutboxEntity;
import com.infracare.api.notification.persistence.NotificationOutboxRepository;
import com.infracare.api.security.domain.UserService;
import com.infracare.api.security.persistence.AppUserEntity;
import com.infracare.contracts.IncidentStatus;
import com.infracare.contracts.Severity;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final int MAX_ATTEMPTS = 3;

    private final NotificationOutboxRepository repository;
    private final IncidentService incidentService;
    private final UserService userService;
    private final JavaMailSender mailSender;
    private final InfraCareProperties properties;
    private final Clock clock;

    public NotificationService(
            NotificationOutboxRepository repository,
            IncidentService incidentService,
            UserService userService,
            JavaMailSender mailSender,
            InfraCareProperties properties,
            Clock clock) {
        this.repository = repository;
        this.incidentService = incidentService;
        this.userService = userService;
        this.mailSender = mailSender;
        this.properties = properties;
        this.clock = clock;
    }

    @EventListener
    public void onIncidentEvent(IncidentDomainEvent event) {
        if (event.incidentId() == null) {
            return;
        }
        IncidentEntity inc = incidentService.requireIncident(event.incidentId());
        String link =
                (properties.publicBaseUrl() != null
                                ? properties.publicBaseUrl()
                                : "http://127.0.0.1:8080")
                        + "/incidents/"
                        + inc.getId();

        if ("incident.created".equals(event.type())
                && (inc.getSeverity() == Severity.HIGH || inc.getSeverity() == Severity.CRITICAL)) {
            enqueueToLeads(
                    "[InfraCare] " + inc.getSeverity() + " Incident " + inc.getReference(),
                    "Incident " + inc.getReference() + ": " + inc.getTitle() + "\nLink: " + link);
        } else if ("task.updated".equals(event.type())) {
            if (inc.getStatus() == IncidentStatus.AWAITING_APPROVAL) {
                enqueueToLeads(
                        "[InfraCare] Recovery approval requested (" + inc.getReference() + ")",
                        "Recovery task "
                                + event.reference()
                                + " for incident "
                                + inc.getReference()
                                + " is awaiting approval.\nLink: "
                                + link);
            } else if (inc.getStatus() == IncidentStatus.RESOLVED) {
                enqueueToLeads(
                        "[InfraCare] Recovery verified (" + inc.getReference() + ")",
                        "Recovery task "
                                + event.reference()
                                + " verified and incident "
                                + inc.getReference()
                                + " resolved.\nLink: "
                                + link);
            }
        }
    }

    @Transactional
    public void enqueue(String recipient, String subject, String body) {
        repository.save(
                new NotificationOutboxEntity(
                        UUID.randomUUID(),
                        "EMAIL",
                        recipient,
                        subject,
                        body,
                        "PENDING",
                        clock.instant()));
    }

    @Transactional(readOnly = true)
    public Page<NotificationOutboxEntity> list(Pageable pageable) {
        return repository.findAllByOrderByCreatedAtDesc(pageable);
    }

    @Scheduled(fixedDelay = 10000)
    @Transactional
    public void dispatchPending() {
        Instant now = clock.instant();
        List<NotificationOutboxEntity> due =
                repository.findByStatusAndNextAttemptAtBeforeOrderByCreatedAtAsc(
                        "PENDING", now.plusSeconds(1));
        String from =
                properties.smtpFrom() != null ? properties.smtpFrom() : "infracare@local.demo";
        for (NotificationOutboxEntity item : due) {
            try {
                SimpleMailMessage msg = new SimpleMailMessage();
                msg.setFrom(from);
                msg.setTo(item.getRecipient());
                msg.setSubject(item.getSubject());
                msg.setText(item.getBody());
                mailSender.send(msg);
                item.setStatus("SENT");
                item.setSentAt(now);
                item.setLastError(null);
            } catch (Exception ex) {
                int attempts = item.getAttempts() + 1;
                item.setAttempts(attempts);
                item.setLastError(ex.getMessage());
                if (attempts >= MAX_ATTEMPTS) {
                    item.setStatus("FAILED");
                } else {
                    item.setNextAttemptAt(now.plusSeconds(15L * attempts));
                }
                log.warn(
                        "Notification {} dispatch attempt {} failed: {}",
                        item.getId(),
                        attempts,
                        ex.getMessage());
            }
            repository.save(item);
        }
    }

    private void enqueueToLeads(String subject, String body) {
        List<AppUserEntity> leads = userService.findLeadsAndAdmins();
        if (leads.isEmpty()) {
            enqueue("ops-leads@infracare.local", subject, body);
            return;
        }
        for (AppUserEntity lead : leads) {
            enqueue(lead.getEmail(), subject, body);
        }
    }
}
