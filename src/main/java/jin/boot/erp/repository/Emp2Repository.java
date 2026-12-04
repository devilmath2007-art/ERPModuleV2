package jin.boot.erp.repository;

import java.util.List;
import java.time.LocalDateTime;
import jin.boot.erp.entity.Emp2;
import org.springframework.data.jpa.repository.JpaRepository;

public interface Emp2Repository extends JpaRepository<Emp2, Long> {
    List<Emp2> findAllByOrderByNoAsc();
    boolean existsByNameAndPointAndScoreDate(String name, Long point, LocalDateTime scoreDate);
}
