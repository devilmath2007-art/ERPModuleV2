package jin.boot.erp.repository;

import java.util.List;
import jin.boot.erp.entity.Dept;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeptRepository extends JpaRepository<Dept, Integer> {
    List<Dept> findAllByOrderByDeptnoAsc();
}
