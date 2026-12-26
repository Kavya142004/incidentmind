package com.incidentmind.live;

import java.util.UUID;

/** The service sends this event for every change. See LiveUpdates. */
public record IncidentChanged(Long id, UUID reporter) {}
