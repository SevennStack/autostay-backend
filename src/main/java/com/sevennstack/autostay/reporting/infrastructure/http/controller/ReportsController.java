package com.sevennstack.autostay.reporting.infrastructure.http.controller;

import com.sevennstack.autostay.reporting.infrastructure.db.DbReportingRepository;
import com.sevennstack.autostay.reporting.infrastructure.http.dto.ReportFilter;
import com.sevennstack.autostay.reporting.infrastructure.http.dto.ReportResponses.*;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class ReportsController {
    private final DbReportingRepository repository;
    public ReportsController(DbReportingRepository repository) { this.repository = repository; }

    public record OccupancyResponse(List<OccupancyRow> rows) { }
    @GetMapping("/occupancy")
    public OccupancyResponse occupancy(@ModelAttribute ReportFilter filter) { return new OccupancyResponse(repository.occupancy(filter)); }

    @GetMapping("/revenue")
    public Revenue revenue(@ModelAttribute ReportFilter filter) { return repository.revenue(filter); }

    public record RotationResponse(List<RotationRow> rows) { }
    @GetMapping("/rotation")
    public RotationResponse rotation(@ModelAttribute ReportFilter filter) { return new RotationResponse(repository.rotation(filter)); }

    public record PeakResponse(List<PeakCell> cells) { }
    @GetMapping("/peak-hours")
    public PeakResponse peak(@ModelAttribute ReportFilter filter) { return new PeakResponse(repository.peak(filter)); }

    @GetMapping("/cleaning-times")
    public CleaningTimes cleaning(@ModelAttribute ReportFilter filter) { return repository.cleaning(filter); }

    @GetMapping("/consumption")
    public Consumption consumption(@ModelAttribute ReportFilter filter) { return repository.consumption(filter); }

    @GetMapping("/rankings")
    public Rankings rankings(@ModelAttribute ReportFilter filter) { return repository.rankings(filter); }
}
