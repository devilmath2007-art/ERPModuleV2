package jin.boot.erp.controller;

import jin.boot.erp.entity.Emp2;
import jin.boot.erp.service.Emp2Service;
import jin.boot.erp.service.CsvUploadException;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/emp2")
public class Emp2RestController {
    private final Emp2Service service;
    public Emp2RestController(Emp2Service service) { this.service = service; }
    // Keep the JSON token until integer validation has completed; Long binding truncates decimals.
    public record ScoreRequest(String name, tools.jackson.databind.JsonNode point,
                               java.time.LocalDateTime scoreDate, Long no) {
        Emp2 toEntity() {
            String value = point == null || point.isNull() ? "" : point.asText();
            if (point == null || (!point.isIntegralNumber() && !point.isString()) || !value.matches("[+-]?\\d+"))
                throw new ResponseStatusException(BAD_REQUEST, "점수는 0~1,000,000,000 정수로 입력하세요.");
            java.math.BigInteger number = new java.math.BigInteger(value);
            if (number.signum() < 0 || number.compareTo(java.math.BigInteger.valueOf(1_000_000_000L)) > 0)
                throw new ResponseStatusException(BAD_REQUEST, "점수는 0~1,000,000,000 정수로 입력하세요.");
            Emp2 entity = new Emp2();
            entity.setNo(no); entity.setName(name); entity.setPoint(number.longValueExact()); entity.setScoreDate(scoreDate);
            return entity;
        }
    }
    @GetMapping("/selectAll")
    public List<Emp2> all(@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate start,
                          @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate end) {
        return service.findAll(start, end);
    }
    @GetMapping("/select/{no}")
    public Emp2 one(@PathVariable Long no) {
        return service.findById(no).orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "해당 점수가 없습니다."));
    }
    @GetMapping("/statistics")
    public Emp2Service.Statistics statistics(
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate end,
            @RequestParam(defaultValue="sum") String basis, @RequestParam(required=false) BigDecimal threshold) {
        return service.statistics(start, end, basis, threshold);
    }
    @PostMapping("/insert")
    public ResponseEntity<Emp2> create(@RequestBody ScoreRequest request) {
        Emp2 emp = request.toEntity();
        Long no = service.create(emp);
        emp.setNo(no);
        return ResponseEntity.status(CREATED).body(emp);
    }
    @PutMapping("/update/{no}")
    public Emp2 update(@PathVariable Long no, @RequestBody ScoreRequest request) {
        Emp2 emp = request.toEntity();
        one(no);
        service.update(no, emp);
        emp.setNo(no);
        return emp;
    }
    @DeleteMapping("/delete/{no}")
    public ResponseEntity<Void> delete(@PathVariable Long no) {
        one(no);
        service.delete(no);
        return ResponseEntity.noContent().build();
    }
    @PostMapping("/upload")
    public ResponseEntity<?> upload(@RequestParam("file") MultipartFile file,
                                    @RequestParam(defaultValue="auto") String dateMode,
                                    @RequestParam(required=false) String uploadDate) {
        if (file.isEmpty()) return ResponseEntity.badRequest().body(Map.of("successCount",0,"failureCount",0,"errors",List.of("빈 파일입니다.")));
        java.time.LocalDateTime selectedAt;
        if ("auto".equals(dateMode)) {
            selectedAt = java.time.LocalDateTime.now().withSecond(0).withNano(0);
        } else if ("manual".equals(dateMode)) {
            try {
                if (uploadDate == null || !uploadDate.matches("\\d{4}-\\d{2}-\\d{2}[T ]\\d{2}:\\d{2}(:\\d{2}(\\.\\d{1,9})?)?"))
                    throw new IllegalArgumentException();
                selectedAt = java.time.LocalDateTime.parse(uploadDate.replace(' ', 'T')).withSecond(0).withNano(0);
                if (selectedAt.getYear() < 1 || selectedAt.getYear() > 9999) throw new IllegalArgumentException();
            } catch (IllegalArgumentException | java.time.format.DateTimeParseException e) {
                throw new ResponseStatusException(BAD_REQUEST, "수동 날짜·시간을 년·월·일·시·분까지 올바르게 입력하세요.");
            }
        } else {
            throw new ResponseStatusException(BAD_REQUEST, "자동 또는 수동 날짜·시간 입력을 선택하세요.");
        }
        try (var input = file.getInputStream()) {
            int count = service.importCsv(input, selectedAt);
            return ResponseEntity.ok(Map.of("successCount",count,"failureCount",0,"errors",List.of()));
        } catch (CsvUploadException e) {
            return ResponseEntity.badRequest().body(Map.of("successCount",0,"failureCount",e.getTotalRows() < 0 ? "산정 불가 (CSV 형식 오류)" : e.getTotalRows(),"errors",e.getErrors()));
        } catch (IOException e) {
            return ResponseEntity.badRequest().body(Map.of("successCount",0,"failureCount","산정 불가","errors",List.of("UTF-8 파일을 읽지 못했습니다. 저장하지 않았습니다.")));
        } catch (DataAccessException e) {
            return ResponseEntity.status(CONFLICT).body(Map.of("successCount",0,"failureCount","전체 취소","errors",List.of("DB 저장을 완료하지 못했습니다. 전체 취소했습니다.")));
        }
    }
}
