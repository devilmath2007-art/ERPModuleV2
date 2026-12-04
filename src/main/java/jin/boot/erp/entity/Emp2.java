package jin.boot.erp.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.SequenceGenerator;
import java.time.LocalDateTime;
import org.springframework.format.annotation.DateTimeFormat;

@Entity
@Table(name = "EMP2")
public class Emp2 {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "emp2_sequence")
    @SequenceGenerator(name = "emp2_sequence", sequenceName = "EMP2_SEQ", allocationSize = 1)
    @Column(name = "NO", precision = 10)
    private Long no;
    @Column(name = "NAME", length = 50)
    private String name;
    @Column(name = "POINT", precision = 10)
    private Long point;
    @Column(name = "SCORE_DATE")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime scoreDate;

    public Long getNo() { return no; }
    public void setNo(Long no) { this.no = no; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Long getPoint() { return point; }
    public void setPoint(Long point) { this.point = point; }
    public LocalDateTime getScoreDate() { return scoreDate; }
    public void setScoreDate(LocalDateTime scoreDate) { this.scoreDate = scoreDate; }
}
