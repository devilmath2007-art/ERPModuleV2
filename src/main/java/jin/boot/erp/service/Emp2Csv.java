
package jin.boot.erp.service;

import jin.boot.erp.entity.Emp2;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.*;

public class Emp2Csv {

    public record Row(int line, Emp2 score) {}
    public record Batch(int totalRows, List<Row> rows, List<String> errors) {}
    private record RawRow(int line, List<String> fields) {}

    public Batch parse(InputStream input) throws IOException {
        return parse(input, null);
    }

    public Batch parse(InputStream input, LocalDateTime selectedAt) throws IOException {
        // One upload timestamp for the entire file also keeps duplicate checks deterministic.
        LocalDateTime uploadedAt = selectedAt == null ? LocalDateTime.now().withNano(0)
                : selectedAt.withSecond(0).withNano(0);
        List<RawRow> raw;

        try (var reader = new PushbackReader(
                new InputStreamReader(
                        input,
                        StandardCharsets.UTF_8.newDecoder()
                ), 1)) {
            raw = readRows(reader);
        }

        if (raw.isEmpty()) {
            return new Batch(
                    0,
                    List.of(),
                    List.of("1행: CSV 헤더가 없습니다.")
            );
        }

        var header = raw.getFirst()
                .fields()
                .stream()
                .map(v -> v.trim().toUpperCase(Locale.ROOT))
                .toList();

        boolean standard = header.size() == 3
                && new HashSet<>(header).equals(Set.of("NAME", "POINT", "SCORE_DATE"));
        boolean original = header.size() == 3
                && new HashSet<>(header).equals(Set.of("순위", "닉네임", "점수"));
        if (!standard && !original) {

            return new Batch(
                    Math.max(0, raw.size() - 1),
                    List.of(),
                    List.of(
                            "1행: 지원하는 헤더는 NAME,POINT,SCORE_DATE 또는 순위,닉네임,점수입니다. 각 열은 한 개여야 하며 NO는 입력하지 않습니다."
                    )
            );
        }

        List<Row> rows = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        for (int i = 1; i < raw.size(); i++) {
            RawRow row = raw.get(i);

            try {
                if (row.fields().size() != 3) {
                    throw new IllegalArgumentException(
                            "열 개수가 헤더와 다릅니다."
                    );
                }

                Emp2 e = new Emp2();

                // 이름
                e.setName(
                        row.fields().get(header.indexOf(original ? "닉네임" : "NAME"))
                );

                // 점수: 정수만 허용
                String point = row.fields()
                        .get(header.indexOf(original ? "점수" : "POINT"))
                        .trim();

                try {
                    if (point.contains(",") && !point.matches("[+]?\\d{1,3}(,\\d{3})+")) {
                        throw new NumberFormatException("잘못된 천 단위 구분");
                    }
                    e.setPoint(Long.valueOf(point.replace(",", "")));
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException(
                            "점수는 정수로 입력하세요."
                    );
                }

                // 날짜: 빈칸이면 업로드 시점 자동 입력
                String date = original ? "" : row.fields()
                        .get(header.indexOf("SCORE_DATE"))
                        .trim();

                try {
                    if (selectedAt != null || date.isEmpty()) {
                        e.setScoreDate(
                                uploadedAt
                        );
                    } else {
                        e.setScoreDate(
                                date.length() == 10
                                        ? LocalDate.parse(date).atStartOfDay()
                                        : LocalDateTime.parse(date)
                        );
                    }
                } catch (DateTimeParseException ex) {
                    throw new IllegalArgumentException(
                            "날짜는 yyyy-MM-dd 또는 yyyy-MM-ddTHH:mm:ss 형식으로 입력하세요."
                    );
                }

                // 기존 입력 검증
                Emp2Service.validate(e);

                rows.add(new Row(row.line(), e));

            } catch (IllegalArgumentException ex) {
                errors.add(
                        row.line() + "행: " + ex.getMessage()
                );
            }
        }

        if (raw.size() == 1) {
            errors.add("2행: 업로드할 데이터가 없습니다.");
        }

        return new Batch(
                raw.size() - 1,
                List.copyOf(rows),
                List.copyOf(errors)
        );
    }

    private List<RawRow> readRows(PushbackReader reader)
            throws IOException {

        List<RawRow> rows = new ArrayList<>();
        List<String> fields = new ArrayList<>();
        StringBuilder value = new StringBuilder();

        int line = 1;
        int rowStart = 1;

        boolean quoted = false;
        boolean closed = false;
        boolean touched = false;

        int next = reader.read();

        // UTF-8 BOM 제거
        if (next == 0xFEFF) {
            next = reader.read();
        }

        while (next != -1) {
            char ch = (char) next;

            if (ch == '\r') {
                int following = reader.read();

                if (following != '\n' && following != -1) {
                    reader.unread(following);
                }

                ch = '\n';
            }

            if (quoted) {
                if (ch == '"') {
                    quoted = false;
                    closed = true;
                } else {
                    value.append(ch);

                    if (ch == '\n') {
                        line++;
                    }
                }
            } else if (closed && ch == '"') {
                value.append('"');
                quoted = true;
                closed = false;
            } else if (ch == ',') {
                fields.add(value.toString());
                value.setLength(0);
                closed = false;
                touched = true;
            } else if (ch == '\n') {
                fields.add(value.toString());

                rows.add(
                        new RawRow(
                                rowStart,
                                List.copyOf(fields)
                        )
                );

                fields.clear();
                value.setLength(0);

                closed = false;
                touched = false;

                line++;
                rowStart = line;

            } else if (ch == '"' && value.isEmpty() && !closed) {
                quoted = true;
                touched = true;

            } else {
                if (closed || ch == '"') {
                    throw new IllegalArgumentException(
                            line + "행: CSV 따옴표 형식이 올바르지 않습니다."
                    );
                }

                value.append(ch);
                touched = true;
            }

            next = reader.read();
        }

        if (quoted) {
            throw new IllegalArgumentException(
                    rowStart + "행: 닫히지 않은 CSV 따옴표입니다."
            );
        }

        if (touched || closed || !fields.isEmpty()) {
            fields.add(value.toString());

            rows.add(
                    new RawRow(
                            rowStart,
                            List.copyOf(fields)
                    )
            );
        }

        return rows;
    }
}
