package com.infracare.api.report.web;

import com.infracare.api.incident.domain.IncidentService;
import com.infracare.api.inventory.domain.InventoryService;
import com.infracare.api.ticket.domain.TicketService;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/search")
public class SearchController {

    private final IncidentService incidentService;
    private final InventoryService inventoryService;
    private final TicketService ticketService;

    public SearchController(
            IncidentService incidentService,
            InventoryService inventoryService,
            TicketService ticketService) {
        this.incidentService = incidentService;
        this.inventoryService = inventoryService;
        this.ticketService = ticketService;
    }

    @GetMapping
    public SearchResults search(@RequestParam("q") String q) {
        String term = q == null ? "" : q.trim();
        if (term.isEmpty()) {
            return new SearchResults(List.of(), List.of(), List.of(), List.of(), List.of());
        }
        String lower = term.toLowerCase(Locale.ROOT);

        var incidents =
                incidentService
                        .search(
                                new IncidentService.IncidentFilter(
                                        null, null, null, null, null, null, null, null, null, null,
                                        null, term),
                                PageRequest.of(0, 8))
                        .getContent()
                        .stream()
                        .map(
                                i ->
                                        new SearchHit(
                                                i.getId(),
                                                i.getReference(),
                                                i.getTitle(),
                                                i.getStatus().name()))
                        .toList();

        var services =
                inventoryService.allServices().stream()
                        .filter(
                                s ->
                                        s.getServiceKey().toLowerCase(Locale.ROOT).contains(lower)
                                                || s.getName()
                                                        .toLowerCase(Locale.ROOT)
                                                        .contains(lower))
                        .limit(8)
                        .map(
                                s ->
                                        new SearchHit(
                                                s.getId(),
                                                s.getServiceKey(),
                                                s.getName(),
                                                s.getServiceType().name()))
                        .toList();

        var customers =
                inventoryService.allCustomers().stream()
                        .filter(
                                c ->
                                        c.getCustomerKey().toLowerCase(Locale.ROOT).contains(lower)
                                                || c.getName()
                                                        .toLowerCase(Locale.ROOT)
                                                        .contains(lower))
                        .limit(8)
                        .map(
                                c ->
                                        new SearchHit(
                                                c.getId(),
                                                c.getCustomerKey(),
                                                c.getName(),
                                                c.getKind().name()))
                        .toList();

        var tickets =
                ticketService
                        .searchTickets(null, null, term, PageRequest.of(0, 8))
                        .getContent()
                        .stream()
                        .map(
                                t ->
                                        new SearchHit(
                                                t.getId(),
                                                t.getReference(),
                                                t.getSubject(),
                                                t.getStatus().name()))
                        .toList();

        var articles =
                ticketService.searchKnowledge(term, PageRequest.of(0, 8)).getContent().stream()
                        .map(a -> new SearchHit(a.getId(), "KB", a.getTitle(), "ARTICLE"))
                        .toList();

        return new SearchResults(incidents, services, customers, tickets, articles);
    }

    public record SearchHit(UUID id, String key, String label, String badge) {}

    public record SearchResults(
            List<SearchHit> incidents,
            List<SearchHit> services,
            List<SearchHit> customers,
            List<SearchHit> tickets,
            List<SearchHit> knowledge) {}
}
