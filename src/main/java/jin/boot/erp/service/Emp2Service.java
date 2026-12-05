
package jin.boot.erp.service;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.io.InputStream;
import java.io.IOException;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jin.boot.erp.entity.Emp2;
import jin.boot.erp.repository.Emp2Repository;

@Service
@Transactional(readOnly = true)
public class Emp2Service {
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private jin.boot.erp.audit.AuditTrail audit;


    private final Emp2Repository scores;

    public Emp2Service(Emp2Repository scores) {
        this.scores = scores;
    }

    public List<Emp2> findAll() {
        return scores.findAllByOrderByNoAsc();
    }

    public List<Emp2> findAll(LocalDate start, LocalDate end) {
        validateRange(start, end);

        return findAll().stream().filter(row -> {
            if (start == null && end == null) {
                return true;
            }

            if (row.getScoreDate() == null) {
                return false;
            }

            LocalDate date = row.getScoreDate().toLocalDate();

            return (start == null || !date.isBefore(start))
                    && (end == null || !date.isAfter(end));
        }).toList();
    }

    public Optional<Emp2> findById(Long id) {
        return scores.findById(id);
    }

    public record PersonStats(
            String name,
            long recordCount,
            long pointCount,
            BigDecimal total,
            BigDecimal average
    ) {}

    public record Statistics(
            List<PersonStats> people,
            long recordCount,
            long pointCount,
            BigDecimal total,
            BigDecimal average
    ) {}

    public Statistics statistics() {
        return summarize(findAll());
    }

    public Statistics statistics(
            LocalDate start,
            LocalDate end,
            String basis,
            BigDecimal threshold
    ) {
        if (!"sum".equals(basis) && !"average".equals(basis)) {
            throw new IllegalArgumentException(
                    "합계 또는 평균 기준을 선택하세요."
            );
        }

        if (threshold != null && threshold.signum() < 0) {
            throw new IllegalArgumentException(
                    "기준 점수는 0 이상으로 입력하세요."
            );
        }

        Statistics stats = summarize(findAll(start, end));

        if (threshold == null) {
            return stats;
        }

        var people = stats.people().stream()
                .filter(person -> "sum".equals(basis)
                        ? person.total().compareTo(threshold) < 0
                        : person.pointCount() > 0
                        && person.total().compareTo(
                        threshold.multiply(
                                BigDecimal.valueOf(
                                        person.pointCount()
                                )
                        )
                ) < 0)
                .toList();

        return new Statistics(
                people,
                stats.recordCount(),
                stats.pointCount(),
                stats.total(),
                stats.average()
        );
    }

    public static void validateRange(LocalDate start, LocalDate end) {
        if ((start != null
                && (start.getYear() < 1 || start.getYear() > 9999))
                || (end != null
                && (end.getYear() < 1 || end.getYear() > 9999))) {

            throw new IllegalArgumentException(
                    "검색 연도는 1~9999로 입력하세요."
            );
        }

        if (start != null && end != null && start.isAfter(end)) {
            throw new IllegalArgumentException(
                    "시작일은 종료일 이후일 수 없습니다."
            );
        }
    }

    private Statistics summarize(List<Emp2> rows) {
        var groups = new LinkedHashMap<String, List<Emp2>>();

        for (Emp2 row : rows) {
            groups.computeIfAbsent(
                    row.getName(),
                    key -> new ArrayList<>()
            ).add(row);
        }

        List<PersonStats> people = new ArrayList<>();

        for (var entry : groups.entrySet()) {
            BigDecimal total = BigDecimal.ZERO;
            long count = 0;

            for (Emp2 row : entry.getValue()) {
                if (row.getPoint() != null) {
                    total = total.add(
                            BigDecimal.valueOf(row.getPoint())
                    );
                    count++;
                }
            }

            people.add(
                    new PersonStats(
                            entry.getKey(),
                            entry.getValue().size(),
                            count,
                            total,
                            average(total, count)
                    )
            );
        }

        BigDecimal total = people.stream()
                .map(PersonStats::total)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long pointCount = people.stream()
                .mapToLong(PersonStats::pointCount)
                .sum();

        return new Statistics(
                List.copyOf(people),
                rows.size(),
                pointCount,
                total,
                average(total, pointCount)
        );
    }

    private BigDecimal average(BigDecimal total, long count) {
        return count == 0
                ? null
                : total.divide(
                BigDecimal.valueOf(count),
                2,
                RoundingMode.HALF_UP
        );
    }

    @Transactional
    public Long create(Emp2 input) {
        if (input.getNo() != null) {
            throw new IllegalArgumentException(
                    "번호는 자동 생성됩니다."
            );
        }

        // 등록 시 날짜가 없으면 현재 날짜·시간 사용
        if (input.getScoreDate() == null) {
            input.setScoreDate(LocalDateTime.now().withNano(0));
        }

        validate(input);

        Long created = scores.saveAndFlush(input).getNo();
        if (audit != null) audit.success(jin.boot.erp.audit.AuditEntry.Domain.EMP2, jin.boot.erp.audit.AuditEntry.Action.CREATE, created);
        return created;
    }

    @Transactional
    public void update(Long id, Emp2 input) {
        if (input.getNo() != null && !id.equals(input.getNo())) {
            throw new IllegalArgumentException(
                    "번호는 변경할 수 없습니다."
            );
        }

        Emp2 existing = scores.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "수정할 점수가 없습니다."
                        )
                );

        // 수정 시 날짜가 비어 있으면 기존 날짜 유지
        if (input.getScoreDate() == null) {
            input.setScoreDate(existing.getScoreDate());
        }

        validate(input);

        existing.setName(input.getName());
        existing.setPoint(input.getPoint());
        existing.setScoreDate(input.getScoreDate());

        scores.saveAndFlush(existing);
        if (audit != null) audit.success(jin.boot.erp.audit.AuditEntry.Domain.EMP2, jin.boot.erp.audit.AuditEntry.Action.UPDATE, id);
    }

    @Transactional
    public void delete(Long id) {
        Emp2 existing = scores.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "삭제할 점수가 없습니다."
                        )
                );

        scores.delete(existing);
        scores.flush();
        if (audit != null) audit.success(jin.boot.erp.audit.AuditEntry.Domain.EMP2, jin.boot.erp.audit.AuditEntry.Action.DELETE, id);
    }

    @Transactional(rollbackFor = IOException.class)
    public int importCsv(InputStream input) throws IOException {
        return importCsv(input, null);
    }

    @Transactional(rollbackFor = IOException.class)
    public int importCsv(InputStream input, java.time.LocalDateTime selectedAt) throws IOException {
        Emp2Csv.Batch batch;

        try {
            batch = new Emp2Csv().parse(input, selectedAt);
        } catch (IllegalArgumentException e) {
            throw new CsvUploadException(
                    -1,
                    List.of(e.getMessage())
            );
        }

        if (!batch.errors().isEmpty()) {
            throw new CsvUploadException(
                    batch.totalRows(),
                    batch.errors()
            );
        }

        record CsvKey(
                String name,
                Long point,
                java.time.LocalDateTime date
        ) {}

        var seen = new java.util.HashSet<CsvKey>();
        var duplicateErrors = new ArrayList<String>();

        for (var row : batch.rows()) {
            Emp2 score = row.score();

            if (!seen.add(
                    new CsvKey(
                            score.getName(),
                            score.getPoint(),
                            score.getScoreDate()
                    )
            ) || scores.existsByNameAndPointAndScoreDate(
                    score.getName(),
                    score.getPoint(),
                    score.getScoreDate()
            )) {
                duplicateErrors.add(
                        row.line()
                                + "행: 이름·점수·일시가 같은 기록이 파일 또는 DB에 이미 있습니다."
                );
            }
        }

        if (!duplicateErrors.isEmpty()) {
            throw new CsvUploadException(
                    batch.totalRows(),
                    duplicateErrors
            );
        }

        for (var row : batch.rows()) {
            try {
                scores.saveAndFlush(row.score());
            } catch (DataAccessException e) {
                throw new CsvUploadException(
                        batch.totalRows(),
                        List.of(
                                row.line()
                                        + "행: DB 저장 실패. 번호 충돌, 길이 또는 제약조건을 확인하세요. 전체 취소했습니다."
                        )
                );
            }
        }

        if (audit != null) audit.success(jin.boot.erp.audit.AuditEntry.Domain.EMP2, jin.boot.erp.audit.AuditEntry.Action.CSV_IMPORT, null, (long) batch.totalRows());
        return batch.totalRows();
    }

    static void validate(Emp2 input) {
        if (input.getName() == null
                || input.getName().isBlank()) {
            throw new IllegalArgumentException(
                    "이름을 입력하세요."
            );
        }

        if (input.getName()
                .getBytes(StandardCharsets.UTF_8).length > 50) {
            throw new IllegalArgumentException(
                    "이름은 UTF-8 기준 50바이트 이내로 입력하세요."
            );
        }

        if (input.getPoint() == null
                || input.getPoint() < 0
                || input.getPoint() > 1_000_000_000L) {
            throw new IllegalArgumentException(
                    "점수는 0~1,000,000,000 정수로 입력하세요."
            );
        }

        // 날짜가 없으면 등록 시점의 날짜·시간 자동 입력
        if (input.getScoreDate() == null) {
            input.setScoreDate(
                    LocalDateTime.now().withNano(0)
            );
        }

        if (input.getScoreDate().getYear() < 1
                || input.getScoreDate().getYear() > 9999) {
            throw new IllegalArgumentException(
                    "점수 일시를 올바르게 입력하세요(연도 1~9999)."
            );
        }

        input.setScoreDate(
                input.getScoreDate().withNano(0)
        );
    }
}
