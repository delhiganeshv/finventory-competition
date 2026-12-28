package com.personalfinance.controller;

import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.pojo.request.TransactionFilter;
import com.personalfinance.service.BackupService;
import com.personalfinance.service.CsvService;
import com.personalfinance.service.DashboardService;
import com.personalfinance.service.ReportService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.time.LocalDate;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/data")
public class DataController {
    private final CsvService csv;
    private final ReportService reports;
    private final BackupService backups;
    private final int csvBytes;
    private final int backupBytes;

    public DataController(CsvService csv, ReportService reports, BackupService backups,
                          @Value("${data.csv-bytes:524288}") int csvBytes,
                          @Value("${data.backup-bytes:8388608}") int backupBytes) {
        this.csv = csv;
        this.reports = reports;
        this.backups = backups;
        this.csvBytes = csvBytes;
        this.backupBytes = backupBytes;
    }

    private static byte[] upload(HttpServletRequest request, int limit) throws IOException {
        if (request.getContentLengthLong() > limit) throw new InvalidFieldException("fileSize");
        var bytes = request.getInputStream().readNBytes(limit + 1);
        if (bytes.length == 0 || bytes.length > limit) throw new InvalidFieldException("fileSize");
        return bytes;
    }

    private static ResponseEntity<String> download(String name, String csv) {
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + name)
                .header(HttpHeaders.CONTENT_TYPE, "text/csv;charset=UTF-8").body(csv);
    }

    @GetMapping("/template.csv")
    public ResponseEntity<String> template() {
        return download("template.csv", csv.template());
    }

    @PostMapping(value = "/preview", consumes = "text/csv")
    public CsvService.Preview preview(HttpServletRequest request) throws IOException {
        return csv.preview(upload(request, csvBytes));
    }

    @PostMapping(value = "/import", consumes = "text/csv")
    public int confirm(HttpServletRequest request, @RequestParam String token, @RequestParam Set<Integer> selected,
                       @RequestParam(defaultValue = "") Set<Integer> duplicates) throws IOException {
        return csv.confirm(upload(request, csvBytes), token, selected, duplicates);
    }

    @GetMapping("/transactions.csv")
    public ResponseEntity<String> transactions(@RequestParam MultiValueMap<String, String> params) throws IOException {
        return download("transactions.csv", csv.history(TransactionFilter.parse(params)));
    }

    @GetMapping("/reports.csv")
    public ResponseEntity<String> report(@RequestParam(required = false) DashboardService.Period period,
                                         @RequestParam(required = false) LocalDate from,
                                         @RequestParam(required = false) LocalDate to,
                                         @RequestParam(required = false) String currency,
                                         @RequestParam MultiValueMap<String, String> params) throws IOException {
        DashboardController.validate(params);
        var result = reports.report(period == null ? DashboardService.Period.CURRENT_MONTH : period, from, to, currency);
        return download("reports.csv", csv.report(result));
    }

    @GetMapping("/backup.json")
    public ResponseEntity<byte[]> backup() {
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=finventory.json")
                .header(HttpHeaders.CONTENT_TYPE, "application/json").body(backups.export(backupBytes));
    }

    @PostMapping(value = "/restore/preview", consumes = "application/json")
    public BackupService.Preview inspect(HttpServletRequest request) throws IOException {
        return backups.inspect(upload(request, backupBytes));
    }

    @PostMapping(value = "/restore", consumes = "application/json")
    public BackupService.Preview restore(HttpServletRequest request, @RequestParam String token,
                                         @RequestParam boolean confirmed) throws IOException {
        if (!confirmed) throw new InvalidFieldException("confirmation");
        return backups.restore(upload(request, backupBytes), token);
    }
}
