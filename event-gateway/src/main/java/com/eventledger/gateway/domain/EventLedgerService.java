package com.eventledger.gateway.domain;

import com.eventledger.gateway.api.EventRequest;
import com.eventledger.gateway.client.AccountServiceUnavailableException;
import com.eventledger.gateway.client.AccountServiceClient;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class EventLedgerService {

    private final EventRepository eventRepository;
    private final AccountServiceClient accountServiceClient;
    private final Counter acceptedEventsCounter;
    private final Counter failedEventApplicationsCounter;

    public EventLedgerService(EventRepository eventRepository,
                              AccountServiceClient accountServiceClient,
                              MeterRegistry meterRegistry) {
        this.eventRepository = eventRepository;
        this.accountServiceClient = accountServiceClient;
        this.acceptedEventsCounter = meterRegistry.counter("gateway.events.accepted");
        this.failedEventApplicationsCounter = meterRegistry.counter("gateway.events.account_service_failures");
    }

    @Transactional(noRollbackFor = AccountServiceUnavailableException.class)
    public EventSubmissionResult submitEvent(EventRequest request) {
        EventEntity event = eventRepository.findByEventId(request.eventId()).orElse(null);
        boolean duplicate = event != null;
        if (event == null) {
            event = eventRepository.saveAndFlush(new EventEntity(
                request.eventId(),
                request.accountId(),
                request.type(),
                request.amount(),
                request.currency(),
                request.eventTimestamp(),
                request.metadata(),
                currentTraceId(),
                EventStatus.PENDING
            ));
        }

        if (event.getStatus() == EventStatus.APPLIED) {
            return new EventSubmissionResult(event, true);
        }

        try {
            accountServiceClient.applyTransaction(event, currentTraceId());
            event.markApplied();
            acceptedEventsCounter.increment();
            return new EventSubmissionResult(event, duplicate);
        } catch (RuntimeException exception) {
            failedEventApplicationsCounter.increment();
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public EventEntity getEvent(String eventId) {
        return eventRepository.findByEventId(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
    }

    @Transactional(readOnly = true)
    public List<EventEntity> listEvents(String accountId) {
        return eventRepository.findAllByAccountIdOrderByEventTimestampAscEventIdAsc(accountId);
    }

    @Transactional(readOnly = true)
    public long totalEvents() {
        return eventRepository.count();
    }

    private String currentTraceId() {
        String traceId = MDC.get("traceId");
        return traceId == null || traceId.isBlank() ? "missing-trace-id" : traceId;
    }
}