package jin.boot.erp.service;

import java.util.List;

public class CsvUploadException extends RuntimeException {
    private final int totalRows;
    private final List<String> errors;
    public CsvUploadException(int totalRows, List<String> errors) {
        super("CSV 전체 취소"); this.totalRows=totalRows; this.errors=List.copyOf(errors);
    }
    public int getTotalRows() { return totalRows; }
    public List<String> getErrors() { return errors; }
}
