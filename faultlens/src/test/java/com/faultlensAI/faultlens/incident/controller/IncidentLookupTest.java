package com.faultlensAI.faultlens.incident.controller;

import com.faultlensAI.faultlens.exception.IncidentNotFoundException;
import com.faultlensAI.faultlens.incident.repository.IncidentRepository;
import com.faultlensAI.faultlens.incident.service.IncidentService;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class IncidentLookupTest {
    @Test
    void missingIncidentRaisesTheSpecificExceptionAfterOneDetailQuery() {
        var repository = mock(IncidentRepository.class);
        when(repository.findWithNeighborsById(41L)).thenReturn(Optional.empty());
        var controller = new IncidentController(new IncidentService(repository, "step14-synthetic"));

        var error = assertThrows(IncidentNotFoundException.class, () -> controller.getDetail("41"));

        assertEquals("Incident not found", error.getMessage());
        verify(repository).findWithNeighborsById(41L);
        verifyNoMoreInteractions(repository);
    }
}
