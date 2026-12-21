package jin.boot.erp.emp3;

import java.math.BigDecimal;
import java.util.*;

/**
 * Pure, read-only projection of already authorized and audited department rows.
 * Never fetches data or widens a policy scope. The caller must verify permissions
 * again before returning the projected result.
 */
final class Emp3ChatbotAggregate {
    private Emp3ChatbotAggregate() {}

    enum Operation { MAX, MIN, TOP_N, BOTTOM_N, DIFFERENCE, AT_LEAST }

    /** Direct-primary department counts only, never descendant totals. */
    static List<Map<String,Object>> headcountRows(List<Map<String,Object>> authorized,
                                                   Operation operation, int limit) {
        Objects.requireNonNull(authorized);
        if (operation != Operation.MAX && operation != Operation.MIN
                && operation != Operation.TOP_N && operation != Operation.BOTTOM_N)
            throw new IllegalArgumentException("Unsupported headcount operation");
        if (authorized.size() > 500) throw new IllegalArgumentException("Too many rows");
        var rows = new ArrayList<Map<String,Object>>();
        var seen = new HashSet<String>();
        for (var row : authorized) {
            if (!(row.get("id") instanceof String id) || id.isBlank() || !seen.add(id)
                    || !(row.get("name") instanceof String name) || name.isBlank()
                    || !(row.get("headcount") instanceof Number count)
                    || !(count instanceof Long || count instanceof Integer)
                    || count.longValue() < 0)
                throw new IllegalArgumentException("Invalid authorized headcount row");
            rows.add(Map.of("id",id,"name",name,"headcount",count.longValue()));
        }
        boolean ascending = operation == Operation.MIN || operation == Operation.BOTTOM_N;
        rows.sort((a,b) -> {
            int c = Long.compare((Long)a.get("headcount"),(Long)b.get("headcount"));
            if (!ascending) c = -c;
            return c != 0 ? c : ((String)a.get("id")).compareTo((String)b.get("id"));
        });
        if (operation == Operation.TOP_N || operation == Operation.BOTTOM_N) {
            if (limit < 1 || limit > 500) throw new IllegalArgumentException("Invalid ranking limit");
            return List.copyOf(rows.subList(0, Math.min(limit,rows.size())));
        }
        return rows.isEmpty() ? List.of() : List.copyOf(rows.stream().filter(row -> row.get("headcount").equals(rows.getFirst().get("headcount"))).toList());
    }

    static List<Map<String,Object>> salaryRows(List<Map<String,Object>> authorized,
                                                Operation operation, int limit,
                                                String leftId, String rightId,
                                                BigDecimal threshold) {
        Objects.requireNonNull(authorized);
        Objects.requireNonNull(operation);
        if (authorized.size() > 500) throw new IllegalArgumentException("Too many rows");
        var rows = new ArrayList<Map<String,Object>>();
        var seen = new HashSet<String>();
        for (var row : authorized) {
            if (!(row.get("id") instanceof String id) || id.isBlank() || !seen.add(id)
                    || !(row.get("name") instanceof String name) || name.isBlank())
                throw new IllegalArgumentException("Invalid department identity");
            Object average = row.get("average");
            if (average == null) continue; // Excluded/missing contracts are never treated as zero.
            BigDecimal value = new BigDecimal(average.toString());
            if (value.signum() < 0) throw new IllegalArgumentException("Invalid salary");
            rows.add(Map.of("id", id, "name", name, "average", value.toPlainString()));
        }
        if (operation == Operation.DIFFERENCE) {
            if (leftId == null || rightId == null || leftId.equals(rightId))
                throw new IllegalArgumentException("Two distinct authorized departments required");
            Map<String,Object> left = null, right = null;
            for (var row : rows) {
                if (leftId.equals(row.get("id"))) left = row;
                if (rightId.equals(row.get("id"))) right = row;
            }
            if (left == null || right == null) throw new IllegalArgumentException("Department not in authorized results");
            var difference = new BigDecimal((String)left.get("average"))
                    .subtract(new BigDecimal((String)right.get("average")));
            return List.of(Map.of("leftId",leftId,"rightId",rightId,
                    "difference",difference.toPlainString()));
        }
        if (operation == Operation.AT_LEAST) {
            if (threshold == null || threshold.signum() < 0) throw new IllegalArgumentException("Invalid threshold");
            rows.removeIf(row -> new BigDecimal((String)row.get("average")).compareTo(threshold) < 0);
        }
        boolean ascending = operation == Operation.MIN || operation == Operation.BOTTOM_N;
        rows.sort((a,b) -> {
            int c = new BigDecimal((String)a.get("average"))
                    .compareTo(new BigDecimal((String)b.get("average")));
            if (!ascending) c = -c;
            return c != 0 ? c : ((String)a.get("id")).compareTo((String)b.get("id"));
        });
        if (operation == Operation.TOP_N || operation == Operation.BOTTOM_N) {
            if (limit < 1 || limit > 500) throw new IllegalArgumentException("Invalid ranking limit");
            return List.copyOf(rows.subList(0, Math.min(limit,rows.size())));
        }
        if (operation == Operation.MAX || operation == Operation.MIN)
            return rows.isEmpty() ? List.of() : List.copyOf(rows.stream().filter(row -> new BigDecimal((String)row.get("average")).compareTo(new BigDecimal((String)rows.getFirst().get("average"))) == 0).toList());
        return List.copyOf(rows);
    }
}
