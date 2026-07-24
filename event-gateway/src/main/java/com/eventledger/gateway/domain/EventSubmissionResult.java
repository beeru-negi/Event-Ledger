package com.eventledger.gateway.domain;

public record EventSubmissionResult(EventEntity event, boolean duplicate) {
}