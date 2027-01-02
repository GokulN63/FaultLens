package com.faultlensAI.faultlens.incident.controller;

import com.faultlensAI.faultlens.exception.IncidentNotFoundException;
import com.faultlensAI.faultlens.exception.InvalidIncidentIdException;
import com.faultlensAI.faultlens.incident.dto.IncidentDetailResponse;
import com.faultlensAI.faultlens.incident.dto.IncidentSummaryResponse;
import com.faultlensAI.faultlens.incident.service.IncidentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/incidents")
public class IncidentController {

    private final IncidentService incidentService;

    public IncidentController(IncidentService incidentService) {
        this.incidentService = incidentService;
    }

    @GetMapping
    public List<IncidentSummaryResponse> getHistory() {
        return incidentService.getHistory();
    }

    @GetMapping("/{id}")
    public IncidentDetailResponse getDetail(@PathVariable("id") String rawId) {
        long id = parseIncidentId(rawId);
        return incidentService.getDetail(id).orElseThrow(IncidentNotFoundException::new);
    }

    private static long parseIncidentId(String rawId) {
        if (!rawId.matches("[0-9]+")) {
            throw new InvalidIncidentIdException();
        }
        try {
            long id = Long.parseLong(rawId);
            if (id == 0) {
                throw new InvalidIncidentIdException();
            }
            return id;
        } catch (NumberFormatException overflow) {
            throw new InvalidIncidentIdException();
        }
    }
}
