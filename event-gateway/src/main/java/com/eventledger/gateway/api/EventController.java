package com.eventledger.gateway.api;

import com.eventledger.gateway.domain.EventEntity;
import com.eventledger.gateway.domain.EventLedgerService;
import com.eventledger.gateway.domain.EventSubmissionResult;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/events")
public class EventController {

    private final EventLedgerService eventLedgerService;

    public EventController(EventLedgerService eventLedgerService) {
        this.eventLedgerService = eventLedgerService;
    }

    @PostMapping
    public ResponseEntity<EventResponse> submit(@Valid @RequestBody EventRequest request) {
        EventSubmissionResult result = eventLedgerService.submitEvent(request);
        HttpStatus status = result.duplicate() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(toResponse(result.event()));
    }

    @GetMapping("/{eventId}")
    public EventResponse getEvent(@PathVariable String eventId) {
        return toResponse(eventLedgerService.getEvent(eventId));
    }

    @GetMapping
    public List<EventResponse> listEvents(@RequestParam("account") String accountId) {
        return eventLedgerService.listEvents(accountId).stream().map(this::toResponse).toList();
    }

    private EventResponse toResponse(EventEntity event) {
        return new EventResponse(
                event.getEventId(),
                event.getAccountId(),
                event.getType(),
                event.getAmount(),
                event.getCurrency(),
                event.getEventTimestamp(),
                event.getMetadata(),
                event.getStatus(),
                event.getTraceId(),
                event.getCreatedAt()
        );
    }
}